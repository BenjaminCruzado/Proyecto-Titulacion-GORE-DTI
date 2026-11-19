import { CommonModule } from '@angular/common';
import { Component, DestroyRef, EventEmitter, Input, OnInit, Output, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { Subject, catchError, debounceTime, of, switchMap } from 'rxjs';
import { FuncionarioApiService } from '../../funcionarios/services/funcionario-api.service';
import { FuncionarioResumen } from '../../funcionarios/models/funcionario.model';
import { Activo } from '../models/activo.model';
import { AsignacionVigente, DevolucionActivoRequest } from '../models/asignacion.model';
import { AsignacionApiService } from '../services/asignacion-api.service';
import { BodegaApiService } from '../../bodega/services/bodega-api.service';
import { UbicacionBodega } from '../../bodega/models/bodega.model';
import { OperacionBodegaDialogComponent } from '../../bodega/components/operacion-bodega-dialog.component';

@Component({
  selector: 'app-asignacion-dialog', standalone: true,
  imports: [CommonModule, FormsModule, OperacionBodegaDialogComponent],
  template: `
    <div class="overlay" role="presentation" (click)="cancelado.emit()">
      <section class="dialog" role="dialog" aria-modal="true" [attr.aria-labelledby]="'asignacion-title'" (click)="$event.stopPropagation()">
        @if (delegandoBodega()) {
          <app-operacion-bodega-dialog tipo="ingreso" [activoPreferidoId]="asignacion?.idActivo ?? activo?.idActivo ?? null"
            [ubicaciones]="bodegaDti() ? [bodegaDti()!] : []" [motivoInicial]="motivo"
            [observacionInicial]="'Devolución registrada desde RF-ACT-03'"
            (cancelado)="delegandoBodega.set(false)" (guardado)="finalizar()" />
        } @else {
          <header><span class="material-symbols-outlined">{{ modo === 'asignar' ? 'assignment_ind' : 'assignment_return' }}</span>
            <div><h2 id="asignacion-title">{{ modo === 'asignar' ? 'Asignar activo' : 'Desasignar activo' }}</h2>
              <p>{{ modo === 'asignar' ? 'Solo se muestran activos disponibles o funcionarios activos.' : 'La operación cerrará la custodia vigente.' }}</p></div>
            <button class="close" type="button" aria-label="Cerrar" (click)="cancelado.emit()">×</button>
          </header>
          @if (modo === 'asignar') {
            @if (funcionarioId === null) {
              <label>Buscar funcionario activo por nombre o RUT<input type="search" [value]="qFuncionario()" (input)="buscarFuncionario($event)" placeholder="Nombre, apellido o RUT" /></label>
              @if (buscandoFuncionarios()) { <p role="status">Buscando funcionarios…</p> }
              <div class="choices" aria-label="Funcionarios encontrados">
                @for (f of funcionarios(); track f.id) { <button type="button" [class.selected]="funcionarioSeleccionado()?.id === f.id" (click)="funcionarioSeleccionado.set(f)">
                  <strong>{{ f.nombreCompleto }}</strong><span>{{ f.rut }} · {{ f.cargo }} · {{ f.estadoOperativo }}</span></button> }
                @if (!funcionarios().length && qFuncionario().trim() && !buscandoFuncionarios()) { <p>No hay funcionarios activos con esa búsqueda.</p> }
              </div>
            } @else { <p class="fixed-person"><strong>Funcionario:</strong> {{ funcionarioNombre || ('ID ' + funcionarioId) }}</p> }
            @if (!activo) {
              <label>Buscar activo de stock<input type="search" [value]="qActivo()" (input)="buscarActivo($event)" placeholder="Tipo, marca, modelo, serie o ID" /></label>
              @if (buscandoActivos()) { <p role="status">Buscando activos…</p> }
              <div class="choices" aria-label="Activos disponibles">
                @for (a of activos(); track a.idActivo) { <button type="button" [class.selected]="activoSeleccionado()?.idActivo === a.idActivo" (click)="activoSeleccionado.set(a)">
                  <strong>{{ a.tipoEquipo }} · {{ a.marca }} {{ a.modelo }}</strong><span>ID {{ a.idActivo }} · {{ a.categoriaEquipo }} · S/N {{ a.numeroSerie || '—' }}</span></button> }
              </div>
              @if (totalPaginasActivos() > 1) { <nav class="asset-pages" aria-label="Paginación de activos"><button type="button" (click)="cambiarPaginaActivos(activosPagina()-1)" [disabled]="activosPagina()===0 || buscandoActivos()">Anterior</button><span>Página {{activosPagina()+1}} de {{totalPaginasActivos()}}</span><button type="button" (click)="cambiarPaginaActivos(activosPagina()+1)" [disabled]="activosPagina()+1>=totalPaginasActivos() || buscandoActivos()">Siguiente</button></nav> }
            } @else { <article class="selected-asset"><strong>{{ activo.tipoEquipo }} · {{ activo.marca }} {{ activo.modelo }}</strong><span>ID {{ activo.idActivo }} · {{ activo.categoriaEquipo }} · S/N {{ activo.numeroSerie || '—' }}</span></article> }
            @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
            <footer><button type="button" class="secondary" (click)="cancelado.emit()" [disabled]="guardando()">Cancelar</button>
              <button type="button" class="primary" (click)="confirmarAsignacion()" [disabled]="guardando() || !idFuncionarioDestino() || !activoSeleccionado()">{{ guardando() ? 'Guardando…' : 'Confirmar asignación' }}</button></footer>
          } @else {
            @if (confirmando()) {
              <section class="review" aria-label="Confirmación de devolución"><h3>Confirma la desasignación</h3>
                <p><strong>Activo:</strong> {{ asignacion?.tipoEquipo }} · {{ asignacion?.marca }} {{ asignacion?.modelo }} (ID {{ asignacion?.idActivo }})</p>
                <p><strong>Funcionario:</strong> {{ asignacion?.funcionario }}</p>
                <p><strong>Destino:</strong> {{ destino === 'STOCK' ? 'Stock Operativo' : 'Bodega DTI' }}</p>
                <p><strong>Motivo:</strong> {{ motivo }}</p>
                <p>Se cerrará la custodia vigente y el activo dejará el equipamiento actual del funcionario.</p>
                @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
                <footer><button type="button" class="secondary" (click)="confirmando.set(false)" [disabled]="guardando()">Volver</button>
                  <button type="button" class="primary" (click)="guardarDevolucion()" [disabled]="guardando()">{{ destino === 'BODEGA_DTI' ? 'Continuar a ingreso de Bodega' : 'Confirmar y guardar' }}</button></footer>
              </section>
            } @else {
            <article class="selected-asset"><strong>{{ asignacion?.tipoEquipo }} · {{ asignacion?.marca }} {{ asignacion?.modelo }}</strong>
              <span>ID {{ asignacion?.idActivo }} · {{ asignacion?.categoriaEquipo }} · Funcionario: {{ asignacion?.funcionario }}</span></article>
            <label>Motivo de desasignación <b>*</b><textarea name="motivo" [(ngModel)]="motivo" required maxlength="1000" rows="3" placeholder="Escribe el motivo de la devolución"></textarea></label>
            <label>Destino del activo <b>*</b><select name="destino" [(ngModel)]="destino" required><option value="">Selecciona el destino</option><option value="STOCK">Devolver a Stock Operativo</option><option value="BODEGA_DTI">Enviar a Bodega DTI</option></select></label>
            @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
            <footer><button type="button" class="secondary" (click)="cancelado.emit()" [disabled]="guardando()">Cancelar</button>
              <button type="button" class="primary" (click)="confirmarDevolucion()" [disabled]="guardando() || !motivo.trim() || !destino">Revisar devolución</button></footer>
            }
          }
        }
      </section>
    </div>
  `,
  styles: [`
    .overlay{position:fixed;inset:0;z-index:1200;background:#10182899;display:grid;place-items:center;padding:1rem}.dialog{width:min(100%,620px);max-height:92vh;overflow:auto;background:#fff;border-radius:.8rem;padding:1.25rem;box-shadow:0 24px 48px #10182833;color:#1d2939}
    header{display:flex;align-items:flex-start;gap:.8rem;border-bottom:1px solid #eaecf0;padding-bottom:.8rem;margin-bottom:1rem}header>.material-symbols-outlined{color:#175cd3;font-size:1.7rem}h2{margin:0;font-size:1.2rem}header p{margin:.3rem 0 0;color:#667085}.close{margin-left:auto;border:0;background:none;font-size:1.5rem;cursor:pointer;color:#667085}
    label{display:grid;gap:.35rem;margin:.8rem 0;font-weight:600}input,textarea,select{font:inherit;border:1px solid #d0d5dd;border-radius:.4rem;padding:.6rem;color:#344054}textarea{resize:vertical}.choices{max-height:220px;overflow:auto;border:1px solid #eaecf0;border-radius:.5rem;margin:.55rem 0}.choices button{width:100%;display:grid;text-align:left;gap:.2rem;padding:.65rem;border:0;border-bottom:1px solid #eaecf0;background:#fff;cursor:pointer}.choices button:hover,.choices button.selected{background:#eff8ff}.choices span,.selected-asset span{font-size:.85rem;color:#667085}.selected-asset,.fixed-person{padding:.75rem;background:#f8fafc;border:1px solid #eaecf0;border-radius:.5rem;display:grid;gap:.25rem;margin:.8rem 0}.asset-pages{display:flex;justify-content:center;align-items:center;gap:.7rem;margin:.6rem 0;color:#667085;font-size:.82rem}.asset-pages button{padding:.4rem .65rem;border:1px solid #d0d5dd;border-radius:.4rem;background:white;color:#175cd3;cursor:pointer}.error{color:#b42318;background:#fef3f2;padding:.65rem;border-radius:.4rem}.review{margin-top:.8rem;padding:1rem;border:1px solid #d7e0ee;border-left:3px solid #175cd3;border-radius:.55rem;background:#f8fafc}.review h3{margin:0 0 .6rem;font-size:1rem}.review p{margin:.4rem 0}footer{display:flex;justify-content:flex-end;gap:.6rem;margin-top:1rem}.primary,.secondary{padding:.6rem .9rem;border-radius:.45rem;font:inherit;font-weight:600;cursor:pointer}.primary{border:0;background:#175cd3;color:#fff}.secondary{border:1px solid #d0d5dd;background:#fff;color:#344054}button:disabled{opacity:.55;cursor:not-allowed}
  `],
})
export class AsignacionDialogComponent implements OnInit {
  @Input({ required: true }) modo!: 'asignar' | 'devolver';
  @Input() funcionarioId: number | null = null;
  @Input() funcionarioNombre = '';
  @Input() activo: Activo | null = null;
  @Input() asignacion: AsignacionVigente | null = null;
  @Output() cancelado = new EventEmitter<void>();
  @Output() guardado = new EventEmitter<void>();

  private readonly api = inject(AsignacionApiService);
  private readonly funcionariosApi = inject(FuncionarioApiService);
  private readonly bodegaApi = inject(BodegaApiService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly busquedaActivos$ = new Subject<string>();
  private readonly busquedaFuncionarios$ = new Subject<string>();
  readonly activos = signal<Activo[]>([]);
  readonly activosPagina = signal(0);
  readonly totalPaginasActivos = signal(0);
  readonly buscandoActivos = signal(false);
  readonly qActivo = signal('');
  readonly funcionarios = signal<FuncionarioResumen[]>([]);
  readonly funcionarioSeleccionado = signal<FuncionarioResumen | null>(null);
  readonly buscandoFuncionarios = signal(false);
  readonly qFuncionario = signal('');
  readonly activoSeleccionado = signal<Activo | null>(null);
  readonly error = signal('');
  readonly guardando = signal(false);
  readonly confirmando = signal(false);
  destino = '';
  motivo = '';
  readonly delegandoBodega = signal(false);
  readonly bodegaDti = signal<UbicacionBodega | null>(null);

  constructor() {
    this.busquedaActivos$.pipe(debounceTime(250), switchMap(q => {
      this.buscandoActivos.set(true);
      return this.api.asignables(q, this.activosPagina(), 100).pipe(catchError(() => { this.error.set('No se pudo consultar el stock operativo.'); return of(null); }));
    }), takeUntilDestroyed(this.destroyRef)).subscribe(page => {
      this.buscandoActivos.set(false);
      if (page) { this.activos.set(page.contenido); this.totalPaginasActivos.set(page.totalPaginas); }
    });
    this.busquedaFuncionarios$.pipe(debounceTime(250), switchMap(q => {
      this.buscandoFuncionarios.set(true);
      return this.funcionariosApi.buscarFuncionarios({ q, unidadId: null, page: 0, size: 30 })
        .pipe(catchError(() => { this.error.set('No se pudo buscar funcionarios.'); return of(null); }));
    }), takeUntilDestroyed(this.destroyRef)).subscribe(page => {
      this.buscandoFuncionarios.set(false);
      this.funcionarios.set((page?.contenido ?? []).filter(f => f.estadoOperativo === 'Activo'));
    });
  }

  ngOnInit(): void {
    if (this.activo) this.activoSeleccionado.set(this.activo);
    if (this.modo === 'asignar' && this.funcionarioId !== null) this.busquedaActivos$.next('');
    if (this.modo === 'devolver') this.bodegaApi.catalogos().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: value => this.bodegaDti.set(value.ubicaciones.find(u => u.nombre.trim().toLocaleLowerCase() === 'bodega dti') ?? null),
      error: () => this.error.set('No se pudo consultar la ubicación Bodega DTI.'),
    });
  }

  buscarActivo(event: Event): void { this.qActivo.set((event.target as HTMLInputElement).value); this.activosPagina.set(0); this.busquedaActivos$.next(this.qActivo()); }
  cambiarPaginaActivos(pagina: number): void {
    if (pagina < 0 || pagina >= this.totalPaginasActivos()) return;
    this.activosPagina.set(pagina); this.busquedaActivos$.next(this.qActivo());
  }
  buscarFuncionario(event: Event): void { this.qFuncionario.set((event.target as HTMLInputElement).value); this.busquedaFuncionarios$.next(this.qFuncionario()); }
  idFuncionarioDestino(): number | null { return this.funcionarioId ?? this.funcionarioSeleccionado()?.id ?? null; }

  confirmarAsignacion(): void {
    const funcionarioId = this.idFuncionarioDestino();
    const activo = this.activoSeleccionado();
    if (!funcionarioId || !activo || this.guardando()) return;
    if (this.funcionarioId === null && this.funcionarioSeleccionado()?.estadoOperativo !== 'Activo') {
      this.error.set('Solo los funcionarios activos pueden recibir equipos.'); return;
    }
    this.guardando.set(true); this.error.set('');
    this.api.asignar(funcionarioId, activo.idActivo).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => this.finalizar(),
      error: e => { this.guardando.set(false); this.error.set(this.mensajeHttp(e, 'No se pudo completar la asignación. Recarga los datos e intenta nuevamente.')); },
    });
  }

  confirmarDevolucion(): void {
    if (!this.asignacion || !this.motivo.trim() || !this.destino) return;
    this.error.set('');
    this.confirmando.set(true);
  }

  guardarDevolucion(): void {
    if (!this.asignacion || !this.motivo.trim() || !this.destino || !this.confirmando()) return;
    this.error.set('');
    if (this.destino === 'BODEGA_DTI') {
      if (!this.bodegaDti()) { this.error.set('No está configurada la Bodega DTI en el catálogo de ubicaciones.'); return; }
      this.delegandoBodega.set(true);
      return;
    }
    const payload: DevolucionActivoRequest = { motivo: this.motivo.trim(), destino: 'STOCK', observacion: 'Devolución a stock operativo desde RF-ACT-03.' };
    this.guardando.set(true);
    this.api.devolver(this.asignacion.idAsignacion, payload).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => this.finalizar(),
      error: e => { this.guardando.set(false); this.error.set(this.mensajeHttp(e, 'No se pudo devolver el activo a stock.')); },
    });
  }

  finalizar(): void { this.guardando.set(false); this.delegandoBodega.set(false); this.guardado.emit(); }
  private mensajeHttp(error: unknown, fallback: string): string {
    const e = error as { error?: { detail?: string; message?: string }; message?: string };
    return e.error?.detail || e.error?.message || e.message || fallback;
  }
}
