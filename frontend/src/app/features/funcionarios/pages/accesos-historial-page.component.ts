import { CommonModule } from '@angular/common';
import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { catchError, map, of, switchMap } from 'rxjs';
import { EventoHistorialAcceso, FuncionarioDetalle, Pagina } from '../models/funcionario.model';
import { FuncionarioApiService } from '../services/funcionario-api.service';
import { RutFormatPipe } from '../../../shared/pipes/rut-format.pipe';

@Component({
  selector: 'app-accesos-historial-page',
  standalone: true,
  imports: [CommonModule, RouterLink, RutFormatPipe],
  template: `
    <main class="history-page">
      <a [routerLink]="['/funcionarios', funcionarioId()]" [queryParams]="{ tab: 'accesos' }">← Volver a accesos institucionales</a>
      @if (cargandoFuncionario()) {
        <p role="status">Cargando funcionario…</p>
      } @else if (errorFuncionario()) {
        <p role="alert">No se pudo cargar el funcionario.</p>
      } @else if (funcionario(); as item) {
        <header><p>Ficha de funcionario</p><h1><span class="material-symbols-outlined" aria-hidden="true">history</span>Historial de accesos</h1><p>{{ nombreCompleto(item) }} · {{ item.rut | rutFormat }}</p></header>
        @if (cargandoHistorial()) { <p role="status">Cargando historial…</p> }
        @if (errorHistorial()) { <p class="error" role="alert">No se pudo cargar el historial. Intenta nuevamente.</p> }
        @if (pagina(); as page) {
          @if (!page.totalElementos) {
            <p class="empty">No hay cambios de acceso registrados para este funcionario.</p>
          } @else {
            <p class="summary">{{ page.totalElementos }} operación(es) registradas · más recientes primero</p>
            <div class="events">
              @for (evento of page.contenido; track evento.idAuditoria) {
                <article class="event-card" [class.approval-card]="evento.tipoEvento === 'APROBACION_SOLICITUD'" [class.disable-card]="evento.tipoEvento === 'DESHABILITACION'">
                  <header class="event-heading">
                    <div><h2 class="event-type" [class.approval-type]="evento.tipoEvento === 'APROBACION_SOLICITUD' || evento.tipoEvento === 'DESHABILITACION'">
                      {{ evento.tipoEvento === 'APROBACION_SOLICITUD' ? 'Aprobación de solicitud' : evento.tipoEvento === 'DESHABILITACION' ? 'Deshabilitación por solicitud' : 'Edición directa' }}
                    </h2></div>
                    <time [attr.datetime]="evento.fecha">{{ evento.fecha | date:'yyyy-MM-dd HH:mm:ss' }}</time>
                  </header>
                  <p class="actor">Responsable DTI: <strong>{{ evento.funcionarioTecnico || 'No disponible' }}</strong></p>
                  @if (evento.tipoEvento === 'DESHABILITACION') {
                    <p class="request-meta">Solicitud de origen: <strong>{{ evento.codigoSolicitud || 'Sin código disponible' }}</strong></p>
                    <h3>Accesos y grupos revocados</h3>
                    @if (evento.cambios.length || evento.cambiosGruposCorreo?.length) {
                      <ul>
                        @for (cambio of evento.cambios; track cambio.idSistema) { <li><strong>{{ cambio.nombreSistema }}</strong><span>Estado: {{ cambio.estadoAnterior }} → {{ cambio.estadoNuevo }}</span></li> }
                        @for (cambio of evento.perfiles ?? []; track cambio.idSistema) { <li><strong>{{ cambio.nombreSistema || ('Sistema ' + cambio.idSistema) }}</strong><span>Perfiles revocados: {{ cambio.perfilesEliminados.join(', ') }}</span></li> }
                        @for (cambio of evento.permisosCarpeta ?? []; track cambio.idAcceso) { <li><strong>{{ cambio.nombreSistema || ('Recurso ' + cambio.idSistema) }}</strong><span>Permiso revocado: {{ cambio.permisoAnterior }} → no vigente</span></li> }
                        @for (cambio of evento.cambiosGruposCorreo ?? []; track cambio.idGrupoCorreo) { <li><strong>{{ cambio.nombre }} · Grupo de correo</strong><span>Estado: {{ cambio.estadoAnterior }} → {{ cambio.estadoNuevo }} · {{ cambio.correo }}</span></li> }
                      </ul>
                    } @else { <p class="muted">No hay accesos activos registrados en el snapshot de esta operación.</p> }
                  } @else if (evento.tipoEvento === 'APROBACION_SOLICITUD') {
                    <p class="request-meta">Solicitud: <strong>{{ evento.codigoSolicitud || 'Sin código disponible' }}</strong>
                      @if (evento.tipoSolicitud) { <span> · {{ evento.tipoSolicitud }}</span> }
                    </p>
                    <h3>Sistemas y recursos aprobados</h3>
                    @if (evento.sistemasAprobados.length) {
                      <ul>
                        @for (sistema of evento.sistemasAprobados; track sistema.idSistema ?? sistema.codigoCatalogo) {
                          <li class="approved-resource"><div><strong>{{ sistema.nombreSistema || sistema.codigoCatalogo }}</strong>
                            @if (sistema.nombreSistema) { <small>Código: {{ sistema.codigoCatalogo }}</small> }
                            @if (sistema.perfilesHabilitados.length) { <small>Perfiles: {{ sistema.perfilesHabilitados.join(', ') }}</small> }
                            @if (sistema.observaciones && !sistema.perfilesHabilitados.length) { <small>{{ sistema.observaciones }}</small> }
                          </div>
                          @if (sistema.permisoCarpeta) { <span>Permiso carpeta: {{ sistema.permisoCarpeta }}</span> }
                          </li>
                        }
                      </ul>
                    } @else { <p class="muted">La auditoría no contiene sistemas aprobados.</p> }
                    @if (evento.gruposCorreo.length) {
                      <h3>Grupos de correo aprobados</h3>
                      <ul>@for (grupo of evento.gruposCorreo; track grupo.idGrupoCorreo ?? $index) {
                        <li><strong>{{ grupo.nombre || 'Grupo no disponible en catálogo' }}</strong>
                          <span>{{ grupo.correo || 'Correo no disponible' }}</span>
                        </li>
                      }</ul>
                    }
                  } @else {
                    @if (evento.cambios.length || evento.perfiles?.length || evento.permisosCarpeta?.length || evento.cambiosGruposCorreo?.length) {
                      <h3>Cambios realizados</h3>
                      <ul>
                        @for (cambio of evento.cambios; track cambio.idSistema) {
                          <li><strong>{{ cambio.nombreSistema }}</strong><span>Estado: {{ cambio.estadoAnterior }} → {{ cambio.estadoNuevo }}</span></li>
                        }
                        @for (cambio of evento.perfiles ?? []; track cambio.idSistema) {
                          <li class="profile-change"><strong>{{ cambio.nombreSistema || ('Sistema ' + cambio.idSistema) }}</strong>
                            <span>
                              @if (cambio.perfilesAgregados.length) { <span>Perfiles agregados: {{ cambio.perfilesAgregados.join(', ') }}</span> }
                              @if (cambio.perfilesEliminados.length) { <span>Perfiles eliminados: {{ cambio.perfilesEliminados.join(', ') }}</span> }
                            </span>
                          </li>
                        }
                        @for (cambio of evento.permisosCarpeta ?? []; track cambio.idAcceso) {
                          <li class="folder-permission-change">
                            <strong>{{ cambio.nombreSistema || ('Recurso ' + cambio.idSistema) }}</strong>
                            <span>Permiso de carpeta: {{ cambio.permisoAnterior ?? 'sin permiso' }} → {{ cambio.permisoNuevo ?? 'sin permiso' }}</span>
                          </li>
                        }
                        @for (cambio of evento.cambiosGruposCorreo ?? []; track cambio.idGrupoCorreo) {
                          <li class="mail-group-change">
                            <strong>{{ cambio.nombre }} · Grupo de correo</strong>
                            <span>Estado: {{ cambio.estadoAnterior }} → {{ cambio.estadoNuevo }} · {{ cambio.correo }}</span>
                          </li>
                        }
                      </ul>
                    }
                  }
                </article>
              }
            </div>
            <nav class="pagination" aria-label="Paginación del historial">
              <button type="button" (click)="cargar(page.pagina - 1)" [disabled]="cargandoHistorial() || page.pagina <= 0">Anterior</button>
              <span>Página {{ page.totalPaginas ? page.pagina + 1 : 0 }} de {{ page.totalPaginas }}</span>
              <button type="button" (click)="cargar(page.pagina + 1)" [disabled]="cargandoHistorial() || page.pagina + 1 >= page.totalPaginas">Siguiente</button>
            </nav>
          }
        }
      }
    </main>
  `,
  styles: [`
    .history-page { width: 100%; max-width: 900px; margin: 0 auto; padding: 2rem; color: #1d2939; }
    a { color: #175cd3; text-decoration: none; } header { margin: 1.5rem 0; }
    header p { color: #667085; } h1 { margin: .25rem 0; } h2 { margin: 0; font-size: 1.05rem; }
    .summary, .actor { color: #667085; } .events { display: grid; gap: .8rem; }
    .event-card { border: 1px solid #eaecf0; border-radius: .65rem; padding: 1rem; }
    .approval-card { border-left: 4px solid #175cd3; }
    .event-heading { display: flex; justify-content: space-between; align-items: center; gap: 1rem; }
    .event-type { display: inline-block; margin-bottom: .3rem; color: #475467; font-size: .78rem; font-weight: 650; text-transform: uppercase; letter-spacing: .03em; }
    .approval-type { color: #1849a9; } .request-meta, .muted { color: #667085; }
    h3 { margin: 1rem 0 .2rem; font-size: .98rem; }
    time { color: #475467; font-variant-numeric: tabular-nums; }
    ul { list-style: none; padding: 0; margin: .75rem 0 0; }
    li { display: flex; justify-content: space-between; gap: 1rem; padding: .55rem 0; border-top: 1px solid #f2f4f7; }
    .approved-resource { align-items: flex-start; } .approved-resource small { display: block; margin-top: .2rem; color: #667085; }
    .profile-change > span { display: grid; gap: .2rem; text-align: right; }
    .mail-group-change > span { color: #475467; text-align: right; }
    .pagination { display: flex; align-items: center; justify-content: center; gap: 1rem; margin: 1rem 0; }
    .pagination button { border: 1px solid #d0d5dd; border-radius: .45rem; padding: .55rem .8rem; background: white; font: inherit; cursor: pointer; }
    .pagination button:disabled { color: #98a2b3; cursor: default; }
    .empty { padding: 1rem; background: #f8fafc; border-radius: .5rem; color: #667085; }
    .error { color: #b42318; }
    @media (max-width: 600px) { .history-page { padding: 1rem; } .event-heading, li { align-items: flex-start; flex-direction: column; } }
  `],
})
export class AccesosHistorialPageComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly api = inject(FuncionarioApiService);
  private readonly destroyRef = inject(DestroyRef);

  readonly funcionarioId = signal(0);
  readonly funcionario = signal<FuncionarioDetalle | null>(null);
  readonly pagina = signal<Pagina<EventoHistorialAcceso> | null>(null);
  readonly cargandoFuncionario = signal(true);
  readonly cargandoHistorial = signal(false);
  readonly errorFuncionario = signal(false);
  readonly errorHistorial = signal(false);

  ngOnInit(): void {
    this.route.paramMap.pipe(
      map((params) => Number(params.get('id'))),
      switchMap((id) => {
        this.funcionarioId.set(id);
        this.cargandoFuncionario.set(true);
        if (!Number.isInteger(id) || id < 1) return of(null);
        return this.api.obtenerFuncionario(id).pipe(catchError(() => of(null)));
      }),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((item) => {
      this.funcionario.set(item);
      this.errorFuncionario.set(item === null);
      this.cargandoFuncionario.set(false);
      if (item) this.cargar(0);
    });
  }

  cargar(page: number): void {
    const id = this.funcionarioId();
    if (id < 1 || page < 0) return;
    this.cargandoHistorial.set(true);
    this.errorHistorial.set(false);
    this.api.historialAccesos(id, page).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (resultado) => { this.pagina.set(resultado); this.cargandoHistorial.set(false); },
      error: () => { this.errorHistorial.set(true); this.cargandoHistorial.set(false); },
    });
  }

  nombreCompleto(item: FuncionarioDetalle): string {
    return [item.primerNombre, item.segundoNombre, item.primerApellido, item.segundoApellido].filter(Boolean).join(' ');
  }
}
