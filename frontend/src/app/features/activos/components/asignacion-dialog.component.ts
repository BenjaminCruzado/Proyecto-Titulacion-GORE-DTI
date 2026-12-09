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
          <header class="dialog-header"><div><p class="eyebrow">MÓDULO 2 · STOCK OPERATIVO</p>
              <h2 id="asignacion-title">{{ modo === 'asignar' ? 'Asignar activo' : 'Desasignar activo' }}</h2>
              @if (modo === 'asignar' && activoSeleccionado(); as seleccionado) {
                <p class="asset-summary">{{ seleccionado.identificadorVisual || seleccionado.tipoEquipo }} · {{ seleccionado.marca }} {{ seleccionado.modelo }}@if (seleccionado.numeroSerie) { <span class="serial-number">S/N: {{ seleccionado.numeroSerie }}</span> }</p>
              } @else if (modo === 'devolver' && asignacion) {
                <p class="asset-summary">{{ asignacion.tipoEquipo }} · {{ asignacion.marca }} {{ asignacion.modelo }}@if (asignacion.numeroSerie) { <span class="serial-number">S/N: {{ asignacion.numeroSerie }}</span> }</p>
              } @else if (modo === 'devolver') { <p class="asset-summary">La operación cerrará la custodia vigente.</p> }
            </div>
            <button class="modal-close-icon" type="button" aria-label="Cerrar" (click)="cancelado.emit()">×</button>
          </header>
          @if (modo === 'asignar') {
            @if (funcionarioId === null) {
              @if (funcionarioSeleccionado(); as seleccionado) {
                <article class="selected-asset selected-person"><div><strong>Funcionario seleccionado</strong><span>{{ seleccionado.nombreCompleto }}</span><span>{{ rutVisible(seleccionado.rut) }} · {{ seleccionado.cargo }}</span><span>{{ seleccionado.unidad.nombre }}</span></div>
                  <button type="button" class="change-selection" (click)="cambiarFuncionario()">Cambiar</button></article>
              } @else {
                <label>Buscar funcionario<input type="search" [value]="qFuncionario()" (input)="buscarFuncionario($event)" placeholder="Nombre, apellido o RUT" /></label>
                @if (buscandoFuncionarios()) { <p role="status">Buscando funcionarios…</p> }
                @if (qFuncionario().trim()) {
                  @if (funcionarios().length) {
                    <div class="choices" aria-label="Funcionarios encontrados">
                      @for (f of funcionarios(); track f.id) { <button type="button" (click)="funcionarioSeleccionado.set(f)">
                        <strong>{{ f.nombreCompleto }}</strong><span>{{ rutVisible(f.rut) }} · {{ f.cargo }}</span><span>{{ f.unidad.nombre }}</span></button> }
                    </div>
                  } @else if (!buscandoFuncionarios()) { <p class="no-results">No hay funcionarios activos con esa búsqueda.</p> }
                }
              }
            } @else { <p class="fixed-person"><strong>Funcionario:</strong> {{ funcionarioNombre || ('ID ' + funcionarioId) }}</p> }
            @if (!activo) {
              <label>Buscar activo de stock<input type="search" [value]="qActivo()" (input)="buscarActivo($event)" placeholder="Tipo, marca, modelo, serie o ID" /></label>
              @if (buscandoActivos()) { <p role="status">Buscando activos…</p> }
              <div class="choices" aria-label="Activos disponibles">
                @for (a of activos(); track a.idActivo) { <button type="button" [class.selected]="activoSeleccionado()?.idActivo === a.idActivo" (click)="activoSeleccionado.set(a)">
                  <strong>{{ a.tipoEquipo }} · {{ a.marca }} {{ a.modelo }}</strong><span>ID {{ a.idActivo }} · {{ a.categoriaEquipo }} · S/N {{ a.numeroSerie || '—' }}</span></button> }
              </div>
              @if (totalPaginasActivos() > 1) { <nav class="asset-pages" aria-label="Paginación de activos"><button type="button" (click)="cambiarPaginaActivos(activosPagina()-1)" [disabled]="activosPagina()===0 || buscandoActivos()">Anterior</button><span>Página {{activosPagina()+1}} de {{totalPaginasActivos()}}</span><button type="button" (click)="cambiarPaginaActivos(activosPagina()+1)" [disabled]="activosPagina()+1>=totalPaginasActivos() || buscandoActivos()">Siguiente</button></nav> }
            }
            @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
            <footer><button type="button" class="secondary" (click)="cancelado.emit()" [disabled]="guardando()">Cancelar</button>
              <button type="button" class="primary" (click)="confirmarAsignacion()" [disabled]="guardando() || !idFuncionarioDestino() || !activoSeleccionado()">{{ guardando() ? 'Guardando…' : 'Confirmar asignación' }}</button></footer>
          } @else {
            <label><span class="field-label">Motivo de desasignación <b>*</b></span><textarea name="motivo" [(ngModel)]="motivo" required maxlength="1000" rows="3" placeholder="Escribe el motivo de la devolución"></textarea></label>
            <label><span class="field-label">Destino del activo <b>*</b></span><div class="destination-switch" role="group" aria-label="Destino del activo">
              <button type="button" [class.selected]="destino === 'STOCK'" [attr.aria-pressed]="destino === 'STOCK'" (click)="destino = 'STOCK'">Stock operativo</button>
              <button type="button" [class.selected]="destino === 'BODEGA_DTI'" [attr.aria-pressed]="destino === 'BODEGA_DTI'" (click)="destino = 'BODEGA_DTI'">Bodega DTI</button>
            </div></label>
            @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
            <footer><button type="button" class="secondary" (click)="cancelado.emit()" [disabled]="guardando()">Cancelar</button>
              <button type="button" class="primary" (click)="guardarDevolucion()" [disabled]="guardando() || !motivo.trim() || !destino">{{ guardando() ? 'Guardando…' : 'Confirmar y guardar' }}</button></footer>
          }
        }
      </section>
    </div>
  `,
  styles: [`
    .overlay{position:fixed;inset:0;z-index:1200;background:#10182899;display:grid;place-items:center;padding:1rem}.dialog{width:min(100%,620px);height:auto;max-height:92vh;overflow:auto;background:#fff;border-radius:.8rem;padding:1.25rem;box-shadow:0 24px 48px #10182833;color:#1d2939}
    header{display:flex;align-items:flex-start;justify-content:space-between;gap:.8rem;border-bottom:1px solid #eaecf0;padding-bottom:.8rem;margin-bottom:1rem}.eyebrow{margin:0 0 .3rem;color:#667085;font-size:.7rem;font-weight:700;letter-spacing:.1em;text-transform:uppercase}h2{margin:0;font-size:1.2rem}header p{margin:.3rem 0 0;color:#667085}.asset-summary{font-size:.95rem}.serial-number{display:block;margin-top:.15rem}
    label{display:grid;gap:.35rem;margin:.8rem 0;font-weight:600}.field-label{display:block}.field-label b{color:#d92d20;font-weight:700}input,textarea,select{font:inherit;border:1px solid #d0d5dd;border-radius:.4rem;padding:.6rem;color:#344054}textarea{resize:vertical}.choices{max-height:160px;overflow:auto;border:1px solid #eaecf0;border-radius:.5rem;margin:.55rem 0}.choices button{width:100%;display:grid;text-align:left;gap:.2rem;padding:.65rem;border:0;border-bottom:1px solid #eaecf0;background:#fff;cursor:pointer}.choices button:hover,.choices button.selected{background:#eff8ff}.choices[aria-label="Funcionarios encontrados"] button{height:80px;box-sizing:border-box;align-content:center}.choices span,.selected-asset span{font-size:.85rem;color:#667085}.selected-asset,.fixed-person{padding:.75rem;background:#f8fafc;border:1px solid #eaecf0;border-radius:.5rem;display:grid;gap:.25rem;margin:.8rem 0}.asset-pages{display:flex;justify-content:center;align-items:center;gap:.7rem;margin:.6rem 0;color:#667085;font-size:.82rem}.asset-pages button{padding:.4rem .65rem;border:1px solid #d0d5dd;border-radius:.4rem;background:white;color:#175cd3;cursor:pointer}.destination-switch{display:inline-flex;align-items:center;gap:.15rem;width:max-content;max-width:100%;padding:.15rem;border:1px solid #e2e8f0;border-radius:.6rem;background:#f1f5f9}.destination-switch button{min-height:2rem;padding:0 .65rem;border:0;border-radius:.4rem;background:transparent;color:#1e293b;font:inherit;font-size:.82rem;font-weight:500;white-space:nowrap;cursor:pointer}.destination-switch button.selected{background:#fff;color:#0f172a;font-weight:650;box-shadow:0 1px 2px rgb(15 23 42 / 12%)}.destination-switch button:hover{color:#0f172a}.error{color:#b42318;background:#fef3f2;padding:.65rem;border-radius:.4rem}.review{margin-top:.8rem;padding:1rem;border:1px solid #d7e0ee;border-left:3px solid #175cd3;border-radius:.55rem;background:#f8fafc}.review h3{margin:0 0 .6rem;font-size:1rem}.review p{margin:.4rem 0}footer{display:flex;justify-content:flex-end;gap:.6rem;margin-top:1rem}.primary,.secondary{padding:.6rem .9rem;border-radius:.45rem;font:inherit;font-weight:600;cursor:pointer}.primary{border:0;background:#175cd3;color:#fff}.secondary{border:1px solid #d0d5dd;background:#fff;color:#344054}button:disabled{opacity:.55;cursor:not-allowed}
    .selected-person{grid-template-columns:minmax(0,1fr) auto;align-items:center}.selected-person>div{display:grid;gap:.2rem}.change-selection{padding:.4rem .7rem;border:1px solid #d0d5dd;border-radius:.4rem;background:#fff;color:#175cd3;font:inherit;font-size:.82rem;font-weight:600;cursor:pointer}.change-selection:hover{background:#eff8ff}.no-results{margin:.55rem 0;color:#667085}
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
  destino = 'STOCK';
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

  rutVisible(rut: string | null | undefined): string {
    const limpio = rut?.replace(/[^0-9kK]/g, '').toUpperCase() ?? '';
    if (!limpio) return '—';
    const cuerpo = limpio.slice(0, -1);
    const digitoVerificador = limpio.slice(-1);
    if (!cuerpo) return digitoVerificador;
    return `${cuerpo.replace(/\B(?=(\d{3})+(?!\d))/g, '.')}-${digitoVerificador}`;
  }
  cambiarFuncionario(): void { this.funcionarioSeleccionado.set(null); this.qFuncionario.set(''); this.funcionarios.set([]); }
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

  guardarDevolucion(): void {
    if (!this.asignacion || !this.motivo.trim() || !this.destino || this.guardando()) return;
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
