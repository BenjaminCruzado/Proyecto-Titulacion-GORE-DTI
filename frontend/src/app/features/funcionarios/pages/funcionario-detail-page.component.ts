import { CommonModule } from '@angular/common';
import { Component, DestroyRef, OnInit, WritableSignal, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { catchError, map, of, switchMap } from 'rxjs';
import {
  AccesosFuncionario,
  CambioAcceso,
  FuncionarioDetalle,
  SistemaAcceso,
} from '../models/funcionario.model';
import { FuncionarioApiService } from '../services/funcionario-api.service';
import { EquipamientoAsignadoComponent } from './equipamiento-asignado.component';

type EstadoAcceso = SistemaAcceso['estadoAcceso'];
type PestanaFicha = 'generales' | 'accesos' | 'equipamiento';

@Component({
  selector: 'app-funcionario-detail-page',
  standalone: true,
  imports: [CommonModule, RouterLink, EquipamientoAsignadoComponent],
  template: `
    <main class="detail-page">
      <a routerLink="/funcionarios">← Volver al directorio</a>
      @if (cargando()) {
        <p role="status">Cargando ficha…</p>
      } @else if (error()) {
        <p role="alert">No se pudo cargar la ficha. Verifica el identificador e intenta nuevamente.</p>
      } @else if (funcionario(); as item) {
        <header>
          <p>Ficha de funcionario</p>
          <h1>{{ nombreCompleto(item) }}</h1>
          <p>{{ item.rut }} · {{ item.cargo }}</p>
        </header>

        <nav class="tabs" aria-label="Secciones de la ficha">
          <button type="button" [class.selected]="pestana() === 'generales'"
                  [attr.aria-selected]="pestana() === 'generales'" (click)="seleccionarPestana('generales')">
            Datos generales
          </button>
          <button type="button" [class.selected]="pestana() === 'accesos'"
                  [attr.aria-selected]="pestana() === 'accesos'" (click)="seleccionarPestana('accesos')">
            Accesos institucionales
          </button>
          <button type="button" [class.selected]="pestana() === 'equipamiento'"
                  [attr.aria-selected]="pestana() === 'equipamiento'" (click)="seleccionarPestana('equipamiento')">
            Equipamiento asignado
          </button>
        </nav>

        @if (pestana() === 'generales') {
          <dl>
            <dt>Nombre</dt><dd>{{ nombreCompleto(item) }}</dd>
            <dt>Cargo</dt><dd>{{ item.cargo }}</dd>
            <dt>Unidad</dt><dd>{{ item.unidad.nombre }}</dd>
            <dt>Correo institucional</dt><dd>{{ item.correoInstitucional }}</dd>
            <dt>Vínculo institucional</dt><dd>{{ item.vinculoInstitucional }}</dd>
            <dt>Estado</dt><dd>{{ item.estadoOperativo }}</dd>
            <dt>Rol del sistema</dt><dd>{{ item.rolSistema ?? 'Sin rol asignado' }}</dd>
            <dt>Fecha de ingreso</dt><dd>{{ item.fechaIngreso }}</dd>
            <dt>Ubicación</dt><dd>{{ item.pisoUbicacion ?? 'No informada' }}</dd>
            <dt>Jefatura directa</dt><dd>{{ item.jefeDirecto?.nombreCompleto ?? 'No informada' }}</dd>
            @if (item.codigoMethasys !== null) { <dt>Código Methasys</dt><dd>{{ item.codigoMethasys }}</dd> }
          </dl>
        } @else if (pestana() === 'accesos') {
          <section class="access-section" aria-labelledby="access-title">
            <div class="section-heading">
              <div><h2 id="access-title">Accesos institucionales</h2><p>Se muestran los recursos habilitados para este funcionario.</p></div>
              <div class="actions">
                <a class="button secondary" [routerLink]="['/funcionarios', item.id, 'accesos', 'historial']"
                   [queryParams]="{ tab: 'accesos' }">Ver historial</a>
                @if (!editando()) {
                  <button class="button primary" type="button" (click)="iniciarEdicion(item.id)" [disabled]="cargandoAccesos()">
                    Editar accesos
                  </button>
                }
              </div>
            </div>

            @if (mensaje()) { <p class="notice" role="status">{{ mensaje() }}</p> }
            @if (errorAccesos()) { <p class="error" role="alert">{{ errorAccesos() }}</p> }
            @if (cargandoAccesos()) { <p role="status">Cargando accesos…</p> }

            @if (!editando() && accesos(); as consulta) {
              @if (!tieneSistemas(consulta)) {
                <p class="empty">Este funcionario no tiene accesos habilitados.</p>
              } @else {
                <div class="groups-read">
                  @for (grupo of consulta.grupos; track grupo.nombre) {
                    @if (grupo.sistemas.length || grupo.subgrupos.length) {
                      <section class="group-card">
                        <h3>{{ grupo.nombre }}</h3>
                        @for (sistema of grupo.sistemas; track sistema.idSistema) { <p class="enabled">{{ sistema.nombre }} <span>Habilitado</span></p> }
                        @for (subgrupo of grupo.subgrupos; track subgrupo.nombre) {
                          <div class="subgroup-read"><h4>{{ subgrupo.nombre }}</h4>
                            @for (sistema of subgrupo.sistemas; track sistema.idSistema) { <p class="enabled">{{ sistema.nombre }} <span>Habilitado</span></p> }
                          </div>
                        }
                      </section>
                    }
                  }
                </div>
              }
            }

            @if (editando() && catalogo(); as editor) {
              <div class="edit-toolbar">
                <p>Expande grupos y subgrupos para revisar los recursos. Los sistemas inactivos no se pueden modificar.</p>
                <div class="actions">
                  <button class="button secondary" type="button" (click)="cancelarEdicion()" [disabled]="guardando()">Cancelar</button>
                  <button class="button primary" type="button" (click)="abrirConfirmacion(item)" [disabled]="guardando() || !cambiosPendientes().length">Guardar cambios</button>
                </div>
              </div>
              <div class="groups-edit">
                @for (grupo of editor.grupos; track grupo.nombre) {
                  <section class="edit-group">
                    <button type="button" class="tree-toggle group-toggle" [attr.aria-expanded]="grupoExpandido(grupo.nombre)"
                            (click)="alternarGrupo(grupo.nombre)">
                      <span>{{ grupoExpandido(grupo.nombre) ? '▾' : '▸' }}</span>{{ grupo.nombre }}
                    </button>
                    @if (grupoExpandido(grupo.nombre)) {
                      @for (sistema of grupo.sistemas; track sistema.idSistema) { <ng-container *ngTemplateOutlet="recurso; context: { $implicit: sistema }"></ng-container> }
                      @for (subgrupo of grupo.subgrupos; track subgrupo.nombre) {
                        <div class="edit-subgroup">
                          <button type="button" class="tree-toggle subgroup-toggle"
                                  [attr.aria-expanded]="subgrupoExpandido(grupo.nombre, subgrupo.nombre)"
                                  (click)="alternarSubgrupo(grupo.nombre, subgrupo.nombre)">
                            <span>{{ subgrupoExpandido(grupo.nombre, subgrupo.nombre) ? '▾' : '▸' }}</span>{{ subgrupo.nombre }}
                          </button>
                          @if (subgrupoExpandido(grupo.nombre, subgrupo.nombre)) {
                            @for (sistema of subgrupo.sistemas; track sistema.idSistema) { <ng-container *ngTemplateOutlet="recurso; context: { $implicit: sistema }"></ng-container> }
                          }
                        </div>
                      }
                    }
                  </section>
                }
              </div>
            }
          </section>
        } @else {
          <app-equipamiento-asignado [funcionarioId]="item.id" />
        }
      }

      <ng-template #recurso let-sistema>
        <label class="system-row" [class.inactive]="sistema.estadoSistema !== 'Activo'">
          <span><strong>{{ sistema.nombre }}</strong><small>{{ sistema.codigoCatalogo }} · {{ sistema.estadoSistema === 'Activo' ? 'Activo' : 'Inactivo (solo consulta)' }}</small></span>
          <span class="toggle-wrap"><span>{{ estadoBorrador(sistema.idSistema) }}</span>
            <label class="switch" [attr.aria-label]="'Acceso ' + sistema.nombre">
              <input type="checkbox" [checked]="estadoBorrador(sistema.idSistema) === 'Habilitado'"
                     [disabled]="sistema.estadoSistema !== 'Activo' || guardando()"
                     [attr.aria-label]="'Acceso ' + sistema.nombre"
                     (change)="cambiarEstado(sistema, $event)">
              <span class="slider" aria-hidden="true"></span>
            </label>
          </span>
        </label>
      </ng-template>

      @if (confirmacion(); as confirm) {
        <div class="overlay" role="presentation">
          <section class="confirm-dialog" role="dialog" aria-modal="true" aria-labelledby="confirm-title">
            <h2 id="confirm-title">Confirmar cambios de acceso</h2>
            <p>Funcionario: <strong>{{ nombreCompleto(confirm) }}</strong> · {{ confirm.rut }}</p>
            <p>Se aplicarán estos cambios:</p>
            <ul>
              @for (cambio of cambiosPendientes(); track cambio.idSistema) {
                <li><strong>{{ cambio.nombreSistema }}</strong>: {{ cambio.estadoAnterior }} → {{ cambio.estadoNuevo }}</li>
              }
            </ul>
            @if (errorAccesos()) { <p class="error" role="alert">{{ errorAccesos() }}</p> }
            <div class="actions end">
              <button class="button secondary" type="button" (click)="cerrarConfirmacion()" [disabled]="guardando()">Volver a editar</button>
              <button class="button primary" type="button" (click)="confirmarYGuardar(confirm.id)" [disabled]="guardando()">
                {{ guardando() ? 'Guardando…' : 'Confirmar y guardar' }}
              </button>
            </div>
          </section>
        </div>
      }
    </main>
  `,
  styles: [`
    .detail-page { max-width: 1000px; margin: 0 auto; padding: 2rem; color: #1d2939; }
    a { color: #175cd3; text-decoration: none; }
    header { margin: 1.5rem 0; } header p { color: #667085; } h1 { margin: .25rem 0; }
    .tabs { display: flex; gap: .35rem; border-bottom: 1px solid #d0d5dd; margin: 1.5rem 0; }
    .tabs button { background: none; border: 0; border-bottom: 3px solid transparent; color: #475467; cursor: pointer; font: inherit; padding: .8rem 1rem; }
    .tabs button.selected { border-bottom-color: #175cd3; color: #1849a9; font-weight: 650; }
    dl { display: grid; grid-template-columns: minmax(170px, 1fr) 2fr; border-top: 1px solid #eaecf0; }
    dt, dd { margin: 0; padding: .8rem .5rem; border-bottom: 1px solid #eaecf0; } dt { color: #475467; font-weight: 600; }
    .section-heading, .edit-toolbar { display: flex; justify-content: space-between; align-items: center; gap: 1rem; }
    h2 { margin: 0; font-size: 1.2rem; } .section-heading p, .edit-toolbar p { color: #667085; margin: .35rem 0; }
    .actions { display: flex; flex-wrap: wrap; gap: .6rem; align-items: center; }
    .button { border-radius: .45rem; padding: .6rem .85rem; font: inherit; cursor: pointer; }
    .button:disabled { opacity: .55; cursor: default; }
    .primary { color: white; border: 1px solid #175cd3; background: #175cd3; }
    .secondary { color: #344054; border: 1px solid #d0d5dd; background: white; }
    .groups-read, .groups-edit { display: grid; gap: .75rem; margin-top: 1rem; }
    .group-card, .edit-group { border: 1px solid #eaecf0; border-radius: .65rem; padding: .9rem 1rem; }
    h3 { margin: 0 0 .5rem; } h4 { margin: .6rem 0 .35rem; color: #475467; }
    .enabled { display: flex; justify-content: space-between; padding: .45rem 0; margin: 0; }
    .enabled span { color: #067647; font-size: .9rem; }
    .subgroup-read { margin-left: 1rem; padding-left: .8rem; border-left: 2px solid #eaecf0; }
    .empty { padding: 1.2rem; color: #667085; background: #f8fafc; border-radius: .5rem; }
    .tree-toggle { display: flex; align-items: center; gap: .55rem; width: 100%; border: 0; background: transparent; color: #1d2939; cursor: pointer; font: inherit; text-align: left; padding: .4rem 0; }
    .group-toggle { font-weight: 650; } .subgroup-toggle { color: #475467; margin-left: .9rem; width: calc(100% - .9rem); }
    .edit-subgroup { border-left: 2px solid #eaecf0; margin-left: .6rem; padding-left: .5rem; }
    .system-row { display: flex; justify-content: space-between; align-items: center; gap: 1rem; padding: .65rem .6rem; margin-left: 1.25rem; border-top: 1px solid #f2f4f7; }
    .system-row strong, .system-row small { display: block; } .system-row small { margin-top: .2rem; color: #667085; }
    .system-row.inactive { color: #667085; background: #f9fafb; }
    .toggle-wrap { display: flex; align-items: center; gap: .6rem; white-space: nowrap; }
    .switch { position: relative; display: inline-block; width: 2.5rem; height: 1.4rem; }
    .switch input { position: absolute; width: 1px; height: 1px; opacity: 0; }
    .slider { position: absolute; inset: 0; border-radius: 999px; background: #d0d5dd; cursor: pointer; transition: background .15s; }
    .slider::before { position: absolute; content: ''; width: 1rem; height: 1rem; left: .2rem; top: .2rem; border-radius: 50%; background: white; transition: transform .15s; box-shadow: 0 1px 2px #10182833; }
    .switch input:checked + .slider { background: #175cd3; }
    .switch input:checked + .slider::before { transform: translateX(1.1rem); }
    .switch input:focus-visible + .slider { outline: 3px solid #84caff; outline-offset: 2px; }
    .switch input:disabled + .slider { cursor: not-allowed; opacity: .6; }
    .notice { padding: .75rem; background: #ecfdf3; color: #067647; border-radius: .4rem; }
    .error { color: #b42318; } .overlay { position: fixed; inset: 0; z-index: 10; display: grid; place-items: center; padding: 1rem; background: #10182899; }
    .confirm-dialog { max-width: 620px; width: 100%; max-height: 85vh; overflow: auto; background: white; border-radius: .8rem; padding: 1.4rem; box-shadow: 0 20px 40px #10182833; }
    .confirm-dialog h2 { margin-bottom: .8rem; } .confirm-dialog li { margin: .45rem 0; } .end { justify-content: flex-end; margin-top: 1.2rem; }
    @media (max-width: 650px) { .detail-page { padding: 1rem; } .section-heading, .edit-toolbar { align-items: flex-start; flex-direction: column; } dl { grid-template-columns: 1fr; } dd { padding-top: 0; } .system-row { margin-left: .35rem; } }
  `],
})
export class FuncionarioDetailPageComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly api = inject(FuncionarioApiService);
  private readonly destroyRef = inject(DestroyRef);

  readonly funcionario = signal<FuncionarioDetalle | null>(null);
  readonly cargando = signal(true);
  readonly error = signal(false);
  readonly pestana = signal<PestanaFicha>('generales');
  readonly accesos = signal<AccesosFuncionario | null>(null);
  readonly catalogo = signal<AccesosFuncionario | null>(null);
  readonly cargandoAccesos = signal(false);
  readonly editando = signal(false);
  readonly guardando = signal(false);
  readonly errorAccesos = signal('');
  readonly mensaje = signal('');
  readonly confirmacion = signal<FuncionarioDetalle | null>(null);
  readonly original = signal(new Map<number, EstadoAcceso>());
  readonly borrador = signal(new Map<number, EstadoAcceso>());
  readonly gruposAbiertos = signal(new Set<string>());
  readonly subgruposAbiertos = signal(new Set<string>());

  ngOnInit(): void {
    this.route.paramMap.pipe(
      map((params) => Number(params.get('id'))),
      switchMap((id) => {
        this.cargando.set(true);
        this.error.set(false);
        if (!Number.isInteger(id) || id < 1) return of(null);
        return this.api.obtenerFuncionario(id).pipe(catchError(() => of(null)));
      }),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((item) => {
      this.funcionario.set(item);
      this.error.set(item === null);
      this.cargando.set(false);
      if (item && this.route.snapshot.queryParamMap.get('tab') === 'accesos') this.seleccionarPestana('accesos');
    });
  }

  seleccionarPestana(tab: PestanaFicha): void {
    this.pestana.set(tab);
    this.mensaje.set('');
    if (tab === 'accesos' && !this.accesos() && !this.cargandoAccesos()) this.cargarConsulta();
  }

  iniciarEdicion(id: number): void {
    this.errorAccesos.set('');
    this.mensaje.set('');
    this.cargandoAccesos.set(true);
    this.api.obtenerAccesos(id, 'edicion').pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (catalogo) => {
        const estados = this.estados(catalogo);
        this.catalogo.set(catalogo);
        this.original.set(new Map(estados));
        this.borrador.set(new Map(estados));
        this.gruposAbiertos.set(new Set());
        this.subgruposAbiertos.set(new Set());
        this.editando.set(true);
        this.cargandoAccesos.set(false);
      },
      error: () => { this.cargandoAccesos.set(false); this.errorAccesos.set('No se pudo cargar el catálogo de accesos para editar.'); },
    });
  }

  cancelarEdicion(): void {
    this.editando.set(false);
    this.confirmacion.set(null);
    this.catalogo.set(null);
    this.original.set(new Map());
    this.borrador.set(new Map());
    this.errorAccesos.set('');
  }

  abrirConfirmacion(item: FuncionarioDetalle): void {
    if (this.cambiosPendientes().length) {
      this.errorAccesos.set('');
      this.confirmacion.set(item);
    }
  }

  cerrarConfirmacion(): void { if (!this.guardando()) this.confirmacion.set(null); }

  confirmarYGuardar(id: number): void {
    const cambios = this.cambiosPendientes();
    if (!cambios.length) { this.cancelarEdicion(); return; }
    this.guardando.set(true);
    this.errorAccesos.set('');
    this.api.actualizarAccesos(id, cambios.map((cambio) => ({
      idSistema: cambio.idSistema,
      estadoAnterior: cambio.estadoAnterior,
      estadoNuevo: cambio.estadoNuevo,
    }))).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (respuesta) => {
        this.guardando.set(false);
        this.confirmacion.set(null);
        this.editando.set(false);
        this.catalogo.set(null);
        this.accesos.set(null);
        this.mensaje.set(respuesta.cambios.length
          ? `Se guardaron ${respuesta.cambios.length} cambio(s) de acceso.`
          : 'No había cambios que guardar.');
        this.cargarConsulta();
      },
      error: (error: HttpErrorResponse) => {
        this.guardando.set(false);
        this.errorAccesos.set(error.status === 409
          ? (error.error?.detail ?? error.error?.message ?? 'Los datos cambiaron o el sistema no admite modificaciones. Recarga los accesos e inténtalo nuevamente.')
          : 'No se pudieron guardar los accesos. Los cambios pendientes se conservaron para que puedas corregirlos o cancelar.');
      },
    });
  }

  cargarConsulta(): void {
    const item = this.funcionario();
    if (!item) return;
    this.cargandoAccesos.set(true);
    this.errorAccesos.set('');
    this.api.obtenerAccesos(item.id, 'consulta').pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (accesos) => { this.accesos.set(accesos); this.cargandoAccesos.set(false); },
      error: () => { this.cargandoAccesos.set(false); this.errorAccesos.set('No se pudieron cargar los accesos institucionales.'); },
    });
  }

  cambiarEstado(sistema: SistemaAcceso, event: Event): void {
    if (sistema.estadoSistema !== 'Activo') return;
    const habilitado = (event.target as HTMLInputElement).checked;
    const nuevo = habilitado ? 'Habilitado' : 'Deshabilitado';
    const estados = new Map(this.borrador());
    estados.set(sistema.idSistema, nuevo);
    this.borrador.set(estados);
  }

  estadoBorrador(idSistema: number): EstadoAcceso { return this.borrador().get(idSistema) ?? 'Deshabilitado'; }

  cambiosPendientes(): CambioAcceso[] {
    const original = this.original();
    const borrador = this.borrador();
    const todos = this.catalogo()?.grupos.flatMap((grupo) => [
      ...grupo.sistemas,
      ...grupo.subgrupos.flatMap((subgrupo) => subgrupo.sistemas),
    ]) ?? [];
    return todos.flatMap((sistema) => {
      const antes = original.get(sistema.idSistema) ?? 'Deshabilitado';
      const despues = borrador.get(sistema.idSistema) ?? antes;
      return antes === despues ? [] : [{
        idSistema: sistema.idSistema,
        nombreSistema: sistema.nombre,
        estadoAnterior: antes,
        estadoNuevo: despues,
      }];
    });
  }

  grupoExpandido(nombre: string): boolean { return this.gruposAbiertos().has(nombre); }
  subgrupoExpandido(grupo: string, subgrupo: string): boolean { return this.subgruposAbiertos().has(`${grupo}::${subgrupo}`); }
  alternarGrupo(nombre: string): void { this.alternarSet(this.gruposAbiertos, nombre); }
  alternarSubgrupo(grupo: string, subgrupo: string): void { this.alternarSet(this.subgruposAbiertos, `${grupo}::${subgrupo}`); }

  tieneSistemas(accesos: AccesosFuncionario): boolean {
    return accesos.grupos.some((grupo) => grupo.sistemas.length > 0 || grupo.subgrupos.some((subgrupo) => subgrupo.sistemas.length > 0));
  }

  nombreCompleto(item: FuncionarioDetalle): string {
    return [item.primerNombre, item.segundoNombre, item.primerApellido, item.segundoApellido].filter(Boolean).join(' ');
  }

  private estados(accesos: AccesosFuncionario): Map<number, EstadoAcceso> {
    const sistemas = accesos.grupos.flatMap((grupo) => [
      ...grupo.sistemas,
      ...grupo.subgrupos.flatMap((subgrupo) => subgrupo.sistemas),
    ]);
    return new Map(sistemas.map((sistema) => [sistema.idSistema, sistema.estadoAcceso]));
  }

  private alternarSet(signalSet: WritableSignal<Set<string>>, valor: string): void {
    const copia = new Set(signalSet());
    if (copia.has(valor)) copia.delete(valor); else copia.add(valor);
    signalSet.set(copia);
  }
}
