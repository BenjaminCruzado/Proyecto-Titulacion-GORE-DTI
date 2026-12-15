import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subject, catchError, debounceTime, forkJoin, of, switchMap } from 'rxjs';
import { AsignacionDialogComponent } from '../components/asignacion-dialog.component';
import { AsignacionApiService } from '../services/asignacion-api.service';
import { AsignacionVigente, PaginaAsignaciones } from '../models/asignacion.model';
import { ActivoApiService } from '../services/activo-api.service';
import { ActivoAsignado } from '../../funcionarios/models/funcionario.model';
import { ActivoEspecificacionesDialogComponent } from '../components/activo-especificaciones-dialog.component';
import { SolicitudCorreccionDialogComponent } from '../components/solicitud-correccion-dialog.component';
import { AuthService } from '../../../core/auth/auth.service';
import { FuncionarioApiService } from '../../funcionarios/services/funcionario-api.service';

@Component({
  selector: 'app-parque-computacional-page',
  standalone: true,
  imports: [CommonModule, RouterLink, AsignacionDialogComponent, ActivoEspecificacionesDialogComponent, SolicitudCorreccionDialogComponent],
  template: `
    <main class="parque-page">
      <header class="page-header">
        <div>
          <p class="eyebrow"><span class="material-symbols-outlined" aria-hidden="true">laptop_chromebook</span>Módulo 2</p>
          <h1>Parque computacional</h1>
        </div>
      </header>

      <section class="filters" aria-label="Búsqueda del parque computacional">
        <label class="search-field">
          <span>Buscar computador o custodio</span>
          <span class="control">
            <span class="material-symbols-outlined" aria-hidden="true">search</span>
            <input type="search" [value]="q()" (input)="buscar($event)" placeholder="Serie, marca, nombre, apellidos o RUT">
          </span>
        </label>
      </section>

      <section class="results">
        <header class="results-heading">
          <h2><span class="material-symbols-outlined" aria-hidden="true">laptop_chromebook</span>Parque computacional</h2>
        </header>

        @if (cargando()) {
          <p class="status" role="status">Cargando parque computacional…</p>
        } @else if (error()) {
          <div class="error-state" role="alert"><span>{{ error() }}</span><button type="button" (click)="cargar()">Reintentar</button></div>
        } @else if (pagina()?.contenido?.length) {
          <div class="table-wrap">
            <table class="table-fixed w-full">
              <thead>
                <tr>
                  <th style="width:11%">Computador</th>
                  <th style="width:15%">Marca y modelo</th>
                  <th style="width:13%">N.º serie</th>
                  <th style="width:20%">Funcionario custodio</th>
                  <th style="width:10%">RUT</th>
                  <th style="width:31%">Acciones</th>
                </tr>
              </thead>
              <tbody>
                @for (item of pagina()!.contenido; track item.idAsignacion) {
                  <tr class="clickable-row" tabindex="0" role="button" aria-haspopup="dialog" [attr.aria-label]="'Ver especificaciones de ' + item.tipoEquipo + ' ' + item.marca + ' ' + item.modelo" (click)="abrirFicha(item, $event)" (keydown.enter)="abrirFicha(item, $event)" (keydown.space)="abrirFicha(item, $event)">
                    <td [title]="item.tipoEquipo"><strong class="text-slate-900 font-semibold">{{ item.tipoEquipo }}</strong></td>
                    <td [title]="item.marca + ' ' + item.modelo">{{ item.marca }} {{ item.modelo }}</td>
                    <td class="code" [title]="item.numeroSerie || '—'"><span [class.empty-value]="!item.numeroSerie">{{ item.numeroSerie || '—' }}</span></td>
                    <td [title]="item.funcionario">{{ item.funcionario }}</td>
                    <td class="code" [title]="rutVisible(item.rut)">{{ rutVisible(item.rut) }}</td>
                    <td class="actions"><a [routerLink]="['/parque-computacional', item.idActivo, 'historial']" [queryParams]="{desde:'parque'}" (click)="$event.stopPropagation()">Historial</a>@if(puedeGestionar()){<button type="button" class="correction-button" (click)="$event.stopPropagation(); abrirCorreccion(item)">Solicitar corrección</button>}<button type="button" class="unassign-button" (click)="$event.stopPropagation(); abrirDesasignacion(item)">Desasignar</button></td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
          <nav class="pagination" aria-label="Paginación del parque computacional">
            <button type="button" (click)="cambiar(-1)" [disabled]="paginaActual() === 0">Anterior</button>
            <span>Página {{ paginaActual() + 1 }} de {{ pagina()!.totalPaginas || 1 }}</span>
            <button type="button" (click)="cambiar(1)" [disabled]="paginaActual() + 1 >= pagina()!.totalPaginas">Siguiente</button>
          </nav>
        } @else {
          <div class="empty-state"><span class="material-symbols-outlined" aria-hidden="true">search_off</span><p>No hay computadores asignados que coincidan con la búsqueda.</p></div>
        }
      </section>
    </main>
    @if (asignacionParaDesasignar(); as asignacion) {
      <app-asignacion-dialog modo="devolver" [asignacion]="asignacion" (cancelado)="cerrarDesasignacion()" (guardado)="desasignacionGuardada()" />
    }
    @if (solicitudCorreccion(); as asignacion) {
      <app-solicitud-correccion-dialog [asignacion]="asignacion" (cancelado)="solicitudCorreccion.set(null)" (creada)="correccionCreada()" />
    }
    @if (activoEspecificaciones(); as activo) {
      <app-activo-especificaciones-dialog [activo]="activo" [puedeEditar]="puedeEditar()" [ubicacion]="ubicacionEspecificaciones()" [ultimaObservacion]="ultimaObservacion()" (cerrar)="activoEspecificaciones.set(null)" />
    }
    @if (cargandoEspecificaciones()) {
      <div class="spec-overlay" role="presentation"><section class="spec-dialog loading-dialog" role="dialog" aria-modal="true" aria-label="Cargando especificaciones"><p role="status">Cargando especificaciones del computador…</p></section></div>
    }
    @if (errorEspecificaciones()) {
      <div class="spec-overlay" role="presentation" (click)="errorEspecificaciones.set('')"><section class="spec-dialog loading-dialog" role="alertdialog" aria-modal="true" aria-label="Error al cargar especificaciones" (click)="$event.stopPropagation()"><p>{{ errorEspecificaciones() }}</p><button type="button" (click)="errorEspecificaciones.set('')">Cerrar</button></section></div>
    }
  `,
  styles: [`
    .parque-page{width:100%;max-width:1480px;margin:0 auto;padding:2rem clamp(1rem,3vw,2.5rem);color:var(--civic-ink)}
    .page-header{display:flex;align-items:flex-end;justify-content:space-between;gap:1.5rem;margin:1.25rem 0 1.5rem}
    .eyebrow{display:flex;align-items:center;gap:.35rem;margin:0 0 .35rem;color:var(--civic-cobalt);font-size:.72rem;font-weight:700;letter-spacing:.1em;text-transform:uppercase}
    h1{margin:0;color:var(--civic-navy);font-size:clamp(1.65rem,3vw,2.2rem);font-weight:700;letter-spacing:-.035em}
    .filters,.results{width:100%;border:1px solid var(--civic-border);border-radius:.8rem;background:#fff}
    .filters{display:flex;flex-wrap:wrap;align-items:flex-end;gap:1rem;margin:0 0 1rem;padding:1.15rem}
    .search-field{display:flex;flex:1 1 320px;flex-direction:column;gap:.375rem;min-width:min(260px,100%);color:#0f172a;font-size:.875rem;font-weight:600;line-height:1.2}
    .control{box-sizing:border-box;display:flex;align-items:center;gap:.4rem;min-width:0;height:40px;min-height:40px;padding:0 .65rem;border:1px solid #cbd5e1;border-radius:.5rem;color:#334155}
    .control:focus-within{border-color:var(--civic-cobalt);outline:3px solid rgb(29 91 216 / 14%)}
    .control input{box-sizing:border-box;width:100%;min-width:0;height:40px;min-height:40px;padding:0;border:0;outline:0;background:transparent;color:#0f172a;font:inherit}
    .control input[type="search"]{-webkit-appearance:none;appearance:none}
    .control .material-symbols-outlined{flex:0 0 auto;color:#334155}
    .results{padding:1rem}
    .results-heading{display:flex;align-items:center;justify-content:space-between;gap:1rem;margin-bottom:.9rem;padding-bottom:.8rem;border-bottom:1px solid #e9eef6}
    .results-heading h2{display:flex;align-items:center;gap:.45rem;margin:0;color:var(--civic-navy);font-size:1.05rem;font-weight:700}
    .results-heading h2 .material-symbols-outlined{color:var(--civic-cobalt)}
    .table-wrap{overflow-x:auto;border:1px solid #e7edf5;border-radius:.6rem}
    table{width:100%;min-width:1150px;table-layout:fixed;border-collapse:collapse;text-align:left}
    th,td{padding:.55rem .5rem;border-bottom:1px solid #e9eef6;vertical-align:middle;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
    th{background:#f7f9fd;color:#596b83;font-size:.68rem;font-weight:700;letter-spacing:.04em;text-transform:uppercase}
    td{color:#33445d;font-size:.82rem}
    .code{font-family:ui-monospace,Consolas,monospace;font-size:.78rem}
    .empty-value{color:#98a2b3}
    tbody tr:last-child td{border-bottom:0}
    tbody tr.clickable-row{cursor:pointer}
    tbody tr.clickable-row:hover{background:#f8fafc}
    tbody tr.clickable-row:focus-visible{outline:2px solid var(--civic-cobalt);outline-offset:-2px}
    .actions{display:flex;align-items:center;gap:.3rem;white-space:nowrap}
    .actions a,.actions button{display:inline-flex;align-items:center;justify-content:center;max-width:100%;min-height:1.9rem;padding:.25rem .42rem;overflow:hidden;border:1px solid #cbd6e5;border-radius:.45rem;background:#fff;color:var(--civic-cobalt);font:inherit;font-size:.68rem;font-weight:650;text-decoration:none;text-overflow:ellipsis;white-space:nowrap;cursor:pointer;transition:background-color .15s ease,border-color .15s ease}
    .actions a:hover{border-color:#bfdbfe;background:#eff6ff}
    .actions .correction-button{flex:none;border-color:#fcd34d;background:#fff;color:#b45309}
    .actions .correction-button:hover{border-color:#fcd34d;background:#fffbeb;color:#92400e}
    .actions .unassign-button{flex:none;border-color:#fecaca;background:#fff;color:#dc2626}
    .actions .unassign-button:hover{border-color:#fca5a5;background:#fef2f2}
    .pagination{display:flex;justify-content:center;align-items:center;gap:.8rem;margin-top:.9rem;color:var(--civic-muted);font-size:.8rem}
    .pagination button,.error-state button{min-height:2.25rem;padding:.45rem .7rem;border:1px solid #cbd6e5;border-radius:.45rem;background:#fff;color:var(--civic-cobalt);font:inherit;cursor:pointer}
    .pagination button:disabled{color:#98a2b3;cursor:default}
    .status{color:var(--civic-muted)}
    .error-state{display:flex;align-items:center;justify-content:space-between;gap:1rem;padding:.75rem;border:1px solid #fecaca;border-radius:.55rem;background:#fef2f2;color:var(--civic-error);font-size:.85rem}
    .empty-state{display:grid;justify-items:center;gap:.45rem;padding:2rem 1rem;color:var(--civic-muted);text-align:center}
    .empty-state .material-symbols-outlined{color:#94a3b8;font-size:1.5rem}
    .empty-state p{margin:0}
    .loading-dialog{width:min(100%,620px);padding:1.5rem;color:var(--civic-muted);font-size:.9rem}.loading-dialog p{margin:0}.loading-dialog button{margin-top:1rem;padding:.5rem .8rem;border:1px solid #ccd6e4;border-radius:.5rem;background:#fff;color:#34445c;font:inherit;cursor:pointer}
    .spec-overlay{position:fixed;inset:0;z-index:1200;display:grid;place-items:center;padding:1rem;background:rgb(11 28 48 / 58%)}
    .spec-dialog{display:flex;flex-direction:column;width:100%;max-width:620px;max-height:90vh;overflow:hidden;border:1px solid var(--civic-border);border-radius:.9rem;background:#fff;box-shadow:0 20px 40px rgb(15 23 42 / 20%)}
    @media(max-width:650px){.parque-page{padding:1.25rem 1rem}.page-header{align-items:flex-start;flex-direction:column}.filters,.results{padding:1rem}.search-field{min-width:0}.results-heading{align-items:flex-start;flex-direction:column}.results-count{white-space:normal}.pagination{gap:.55rem;font-size:.75rem}}
  `],
})
export class ParqueComputacionalPageComponent implements OnInit {
  private readonly api = inject(AsignacionApiService);
  private readonly activosApi = inject(ActivoApiService, { optional: true });
  private readonly funcionariosApi = inject(FuncionarioApiService, { optional: true });
  private readonly auth = inject(AuthService, { optional: true });
  private readonly destroyRef = inject(DestroyRef);
  private readonly busqueda = new Subject<string>();

  readonly pagina = signal<PaginaAsignaciones | null>(null);
  readonly q = signal('');
  readonly paginaActual = signal(0);
  readonly cargando = signal(false);
  readonly error = signal('');
  readonly asignacionParaDesasignar = signal<AsignacionVigente | null>(null);
  readonly solicitudCorreccion = signal<AsignacionVigente | null>(null);
  readonly activoEspecificaciones = signal<ActivoAsignado | null>(null);
  readonly ubicacionEspecificaciones = signal('');
  readonly ultimaObservacion = signal<string | null>(null);
  readonly cargandoEspecificaciones = signal(false);
  readonly errorEspecificaciones = signal('');

  ngOnInit(): void {
    this.busqueda.pipe(
      debounceTime(300),
      switchMap(value => {
        this.q.set(value.trim());
        this.paginaActual.set(0);
        return this.api.listarVigentes(this.q(), 0, 20, true).pipe(
          catchError(() => {
            this.error.set('No se pudo cargar el parque computacional.');
            return of(null);
          }),
        );
      }),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe(value => {
      this.cargando.set(false);
      if (value) this.pagina.set(value);
    });
    this.cargar();
  }

  buscar(event: Event): void {
    this.cargando.set(true);
    this.error.set('');
    this.busqueda.next((event.target as HTMLInputElement).value);
  }

  cargar(): void {
    this.cargando.set(true);
    this.error.set('');
    this.api.listarVigentes(this.q(), this.paginaActual(), 20, true)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: value => { this.pagina.set(value); this.cargando.set(false); },
        error: () => { this.error.set('No se pudo cargar el parque computacional.'); this.cargando.set(false); },
      });
  }

  cambiar(delta: number): void {
    const next = this.paginaActual() + delta;
    if (next >= 0 && next < (this.pagina()?.totalPaginas ?? 0)) {
      this.paginaActual.set(next);
      this.cargar();
    }
  }

  rutVisible(rut: string | null | undefined): string {
    const limpio = rut?.replace(/[^0-9kK]/g, '').toUpperCase() ?? '';
    if (!limpio) return '—';
    const cuerpo = limpio.slice(0, -1);
    const digitoVerificador = limpio.slice(-1);
    return cuerpo ? `${cuerpo.replace(/\B(?=(\d{3})+(?!\d))/g, '.')}-${digitoVerificador}` : digitoVerificador;
  }
  puedeEditar(): boolean { return this.auth?.usuario()?.rol === 'PersonalDTI' || this.auth?.usuario()?.rol === 'JefeDTI'; }
  puedeGestionar(): boolean { return this.auth?.usuario()?.rol === 'PersonalDTI' || this.auth?.usuario()?.rol === 'JefeDTI'; }

  abrirFicha(asignacion: AsignacionVigente, event: Event): void {
    if (event.target instanceof HTMLElement && event.target.closest('button,a')) return;
    if (event instanceof KeyboardEvent && event.key === ' ') event.preventDefault();
    const selection = window.getSelection();
    if (selection?.toString().trim()) return;
    this.activoEspecificaciones.set(null);
    this.ubicacionEspecificaciones.set('');
    this.ultimaObservacion.set(null);
    this.errorEspecificaciones.set('');
    this.cargandoEspecificaciones.set(true);
    if (!this.activosApi) {
      this.cargandoEspecificaciones.set(false);
      this.errorEspecificaciones.set('No se pudieron cargar las especificaciones de este computador.');
      return;
    }
    const funcionario$ = this.funcionariosApi
      ? this.funcionariosApi.obtenerFuncionario(asignacion.idFuncionario).pipe(catchError(() => of(null)))
      : of(null);
    const historial$ = this.activosApi.historial(asignacion.idActivo, 0, 1, 'movimientos').pipe(catchError(() => of(null)));
    forkJoin({ activo: this.activosApi.obtener(asignacion.idActivo), funcionario: funcionario$, historial: historial$ })
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: ({ activo, funcionario, historial }) => {
        this.cargandoEspecificaciones.set(false);
        this.activoEspecificaciones.set({
        idActivo: activo.idActivo,
        idAsignacion: asignacion.idAsignacion,
        identificadorVisual: activo.identificadorVisual,
        tipoEquipo: activo.tipoEquipo,
        requiereDetalleComputador: activo.requiereDetallePc,
        categoria: activo.categoriaEquipo === 'Accesorio' ? 'Accesorio' : 'Principal',
        marca: activo.marca,
        modelo: activo.modelo,
        numeroSerie: activo.numeroSerie,
        estadoOperativo: activo.estadoOperativo,
        fechaIngreso: activo.fechaIngreso,
        fechaEntrega: asignacion.fechaEntrega,
        ubicacionBodega: activo.ubicacionBodega,
        detalleComputador: activo.detalleComputador ? {
          marcaProcesador: activo.detalleComputador.marcaProcesador ?? null,
          modeloFamiliaProcesador: activo.detalleComputador.modeloFamiliaProcesador ?? null,
          modeloEspecificoProcesador: activo.detalleComputador.modeloEspecificoProcesador ?? null,
          memoriaRamGb: activo.detalleComputador.memoriaRamGb ?? null,
          almacenamientoDisco: activo.detalleComputador.almacenamientoDisco ?? null,
          sistemaOperativo: activo.detalleComputador.sistemaOperativo ?? null,
          versionSo: activo.detalleComputador.versionSo ?? null,
          antivirus: activo.detalleComputador.antivirus ?? null,
        } : null,
        interfacesRed: activo.interfacesRed.map(item => ({ tipoInterfaz: item.tipoInterfaz, direccionMac: item.direccionMac, direccionIp: item.direccionIp })),
        });
        this.ubicacionEspecificaciones.set(funcionario?.unidad?.nombre
          ?? (activo.ubicacionBodega ? `Bodega ${activo.ubicacionBodega.replace(/^Bodega\s*/i, '')}` : 'Asignado'));
        this.ultimaObservacion.set(this.extraerUltimaObservacion(historial?.contenido?.[0]?.observacion ?? null));
      },
      error: () => { this.cargandoEspecificaciones.set(false); this.errorEspecificaciones.set('No se pudieron cargar las especificaciones de este computador.'); },
    });
  }

  private extraerUltimaObservacion(valor: string | null): string | null {
    if (!valor?.trim()) return null;
    const motivo = valor.match(/(?:^|\n)Motivo:\s*([^\n]+)/i)?.[1]?.trim();
    return motivo || valor.trim();
  }

  abrirDesasignacion(asignacion: AsignacionVigente): void {
    this.asignacionParaDesasignar.set(asignacion);
  }

  abrirCorreccion(asignacion: AsignacionVigente): void {
    if (this.puedeGestionar()) this.solicitudCorreccion.set(asignacion);
  }

  correccionCreada(): void {
    this.solicitudCorreccion.set(null);
  }

  cerrarDesasignacion(): void {
    this.asignacionParaDesasignar.set(null);
  }

  desasignacionGuardada(): void {
    this.cerrarDesasignacion();
    this.cargar();
  }
}
