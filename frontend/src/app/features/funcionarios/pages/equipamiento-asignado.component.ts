import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { Component, DestroyRef, Input, OnChanges, OnInit, SimpleChanges, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivoAsignado, DetalleComputador, EquipamientoFuncionario, EventoHistorialActivo, Pagina } from '../models/funcionario.model';
import { FuncionarioApiService } from '../services/funcionario-api.service';
import { RutFormatPipe } from '../../../shared/pipes/rut-format.pipe';
import { AuthService } from '../../../core/auth/auth.service';
import { AsignacionDialogComponent } from '../../activos/components/asignacion-dialog.component';
import { AsignacionVigente } from '../../activos/models/asignacion.model';
import { SolicitudCorreccionDialogComponent } from '../../activos/components/solicitud-correccion-dialog.component';

@Component({
  selector: 'app-equipamiento-asignado',
  standalone: true,
  imports: [CommonModule, RutFormatPipe, RouterLink, AsignacionDialogComponent, SolicitudCorreccionDialogComponent],
  template: `
    <section class="equipment-section" aria-labelledby="equipment-title">
      <div class="heading">
        <div><h2 id="equipment-title"><span class="material-symbols-outlined" aria-hidden="true">{{ viendoHistorial() ? 'history' : 'devices' }}</span>{{ viendoHistorial() ? 'Historial de activos' : 'Equipamiento asignado' }}</h2><p>{{ viendoHistorial() ? 'Movimientos de asignación y devolución registrados para este funcionario.' : 'Activos con custodia vigente para este funcionario.' }}</p>
          @if (viendoHistorial() && puedeConsultarHistorial()) {
            <div class="history-filter" role="group" aria-label="Filtrar historial por categoría">
              <button type="button" [class.selected]="filtroHistorial() === 'principales'" [attr.aria-pressed]="filtroHistorial() === 'principales'" (click)="seleccionarFiltroHistorial('principales')">Solo principales</button>
              <button type="button" [class.selected]="filtroHistorial() === 'todos'" [attr.aria-pressed]="filtroHistorial() === 'todos'" (click)="seleccionarFiltroHistorial('todos')">Todos</button>
            </div>
          }
        </div>
        <div class="heading-actions">
          @if (!viendoHistorial() && puedeConsultarHistorial()) {
            <button type="button" class="history-button" (click)="abrirHistorial()">Ver historial</button>
          } @else if (viendoHistorial() && puedeConsultarHistorial()) {
            <button type="button" class="history-button return-button" (click)="volverAEquipamiento()">Volver a equipamiento</button>
          }
          @if (!viendoHistorial() && puedeGestionar()) { @if (funcionarioEstado === 'Activo') { <button type="button" class="assign-button" (click)="abrirAsignacion()">Asignar activo</button> } @else { <span class="empty-section" title="Solo funcionarios activos pueden recibir equipos">No asignable · {{ funcionarioEstado || 'estado desconocido' }}</span> } }
        </div>
      </div>
      @if (viendoHistorial() && puedeConsultarHistorial()) {
        @if (cargandoHistorial()) { <p role="status">Cargando historial…</p> }
        @if (errorHistorial()) { <p class="error" role="alert">No se pudo cargar el historial de activos.</p><button class="retry" type="button" (click)="cargarHistorial(paginaActual())">Reintentar</button> }
        @if (historial(); as pagina) {
          @if (eventosHistorialVisibles(pagina.contenido); as eventos) {
          @if (!eventos.length) {
            <p class="empty">{{ filtroHistorial() === 'principales' ? 'No hay movimientos de equipos principales en este historial.' : 'Este funcionario no tiene movimientos de activos registrados.' }}</p>
          } @else {
            <ol class="history-list" aria-label="Historial de movimientos de activos">
              @for (evento of eventos; track evento.idHistorialActivo) {
                <li class="history-event" [class.assignment]="evento.tipoEvento === 'Asignación'" [class.return]="evento.tipoEvento === 'Devolución'" [class.warehouse-return]="evento.tipoEvento === 'Devolución a Bodega'">
                  <div class="event-heading">
                    <span class="event-type">{{ evento.tipoEvento }}</span>
                    <time [attr.datetime]="evento.fechaMovimiento">{{ evento.fechaMovimiento | date:'yyyy-MM-dd HH:mm' }}</time>
                  </div>
                  <h3>{{ evento.activo.tipoEquipo }} · {{ evento.activo.marca }} {{ evento.activo.modelo }}</h3>
                  <div class="history-metadata">
                    <div class="history-facts">
                      <div class="history-fact"><span>Número de serie</span><strong>{{ evento.activo.numeroSerie || '—' }}</strong></div>
                      <div class="history-fact"><span>Etiqueta</span><strong>{{ evento.activo.codigoInventario || '—' }}</strong></div>
                      <div class="history-fact"><span>Responsable</span><strong>{{ evento.responsable.nombreCompleto }}</strong>@if (evento.responsable.rut) { <small class="history-rut">{{ evento.responsable.rut | rutFormat }}</small> }</div>
                    </div>
                    @if (evento.observacion) {
                      <div class="history-observation"><span>Observación</span><p>{{ observacionVisible(evento.observacion) }}</p></div>
                    }
                  </div>
                </li>
              }
            </ol>
            <nav class="pagination" aria-label="Paginación del historial de activos">
              <button type="button" (click)="cargarHistorial(paginaActual() - 1)" [disabled]="paginaActual() === 0 || cargandoHistorial()">Anterior</button>
              <span>Página {{ paginaActual() + 1 }} de {{ maxPaginas(pagina.totalPaginas) }}</span>
              <button type="button" (click)="cargarHistorial(paginaActual() + 1)" [disabled]="paginaActual() + 1 >= pagina.totalPaginas || cargandoHistorial()">Siguiente</button>
            </nav>
          }
          }
        }
      } @else {
      @if (cargando()) { <p role="status">Cargando equipamiento…</p> }
      @if (error()) { <p class="error" role="alert">No se pudo obtener el equipamiento. Intenta nuevamente.</p><button class="retry" type="button" (click)="cargar()">Reintentar</button> }
      @if (equipamiento(); as inventario) {
        @if (inventario.registrosPendientesRevision > 0) {
          <p class="pending-warning" role="status">Hay {{ inventario.registrosPendientesRevision }} registro(s) pendiente(s) de revisión. No se incluyen como equipamiento actual.</p>
        }
        @if (!inventario.equiposPrincipales.length && !inventario.accesorios.length) {
          <p class="empty">Este funcionario no tiene equipamiento asignado actualmente.</p>
        } @else {
          <section class="asset-group" aria-labelledby="principales-title">
            <h3 id="principales-title"><span class="material-symbols-outlined" aria-hidden="true">laptop_chromebook</span>Equipos principales</h3>
            @if (!inventario.equiposPrincipales.length) { <p class="empty-section">No hay equipos principales vigentes.</p> }
            <div class="asset-grid">
              @for (activo of inventario.equiposPrincipales; track activo.idActivo) { <ng-container *ngTemplateOutlet="tarjetaActivo; context: { $implicit: activo }"></ng-container> }
            </div>
          </section>
          <section class="asset-group" aria-labelledby="accessories-title">
            <h3 id="accessories-title"><span class="material-symbols-outlined" aria-hidden="true">devices_other</span>Accesorios y periféricos</h3>
            @if (!inventario.accesorios.length) { <p class="empty-section">No hay accesorios ni periféricos vigentes.</p> }
            <div class="asset-grid">
              @for (activo of inventario.accesorios; track activo.idActivo) { <ng-container *ngTemplateOutlet="tarjetaActivo; context: { $implicit: activo }"></ng-container> }
            </div>
          </section>
        }
      }
      }
    </section>
    @if (dialogo(); as modo) {
      <app-asignacion-dialog [modo]="modo" [funcionarioId]="funcionarioId" [funcionarioNombre]="nombreFuncionario()"
        [asignacion]="asignacionSeleccionada()" (cancelado)="cerrarDialogo()" (guardado)="operacionGuardada()" />
    }
    @if (solicitudCorreccion(); as asignacionCorreccion) {
      <app-solicitud-correccion-dialog [asignacion]="asignacionCorreccion" (cancelado)="solicitudCorreccion.set(null)" (creada)="correccionCreada()" />
    }

    <ng-template #tarjetaActivo let-activo>
      <article class="asset-card">
        <div class="asset-summary">
          <div>
            <h4>{{ activo.tipoEquipo }}</h4>
            <p>{{ activo.marca }} {{ activo.modelo }}</p>
            @if (activo.numeroSerie || activo.identificadorVisual) {
              @if (activo.identificadorVisual) { <p class="asset-identifier">Etiqueta: {{ activo.identificadorVisual }}</p> }
              @if (activo.numeroSerie) { <p class="asset-identifier">S/N: {{ activo.numeroSerie }}</p> }
            }
          </div>
        </div>
        <div class="asset-actions">
          <button type="button" class="asset-action" aria-haspopup="dialog"
                  (click)="abrirEspecificaciones(activo)">
            Especificaciones
          </button>
          <a class="asset-action" [routerLink]="['/activos', activo.idActivo, 'historial']">Historial</a>
          @if (puedeConsultarHistorial()) { <a class="asset-action" [routerLink]="['/activos']" [queryParams]="{editar: activo.idActivo}">Editar ficha</a> }
        </div>
        @if (puedeGestionar()) {
          <div class="asset-exception-actions">
            <button type="button" class="asset-action warning" (click)="abrirCorreccion(activo)">Solicitar corrección</button>
            <button type="button" class="asset-action danger" (click)="abrirDevolucion(activo)">Desasignar</button>
          </div>
        }
      </article>
    </ng-template>
    @if (activoEspecificaciones(); as activo) {
      <div class="spec-overlay" role="presentation" (click)="cerrarEspecificaciones()">
        <section class="spec-dialog" role="dialog" aria-modal="true" aria-labelledby="asset-spec-title" (click)="$event.stopPropagation()">
          <header class="spec-dialog-header">
            <div>
              <h2 id="asset-spec-title">{{ activo.tipoEquipo }}</h2>
              <p>{{ activo.marca }} {{ activo.modelo }}</p>
              <div class="asset-identifiers">
                @if (activo.identificadorVisual) { <span>Etiqueta: {{ activo.identificadorVisual }}</span> }
                @if (activo.numeroSerie) { <span>S/N: {{ activo.numeroSerie }}</span> }
              </div>
            </div>
            <button type="button" class="spec-close-icon" aria-label="Cerrar especificaciones" (click)="cerrarEspecificaciones()">×</button>
          </header>
          <div class="spec-dialog-body">
            <div class="spec-panel">
              <h3>Información administrativa</h3>
              <dl class="spec-grid admin-grid">
                <div class="spec-item"><dt>Fecha de ingreso</dt><dd>{{ activo.fechaIngreso | date:'yyyy-MM-dd' }}</dd></div>
                <div class="spec-item"><dt>Fecha de entrega</dt><dd>{{ activo.fechaEntrega | date:'yyyy-MM-dd HH:mm' }}</dd></div>
                @if (activo.ubicacionBodega) { <div class="spec-item"><dt>Ubicación de bodega</dt><dd>{{ activo.ubicacionBodega }}</dd></div> }
              </dl>
            </div>
            @if (activo.detalleComputador; as detalle) {
              <div class="spec-panel">
                <h3>Especificaciones técnicas</h3>
                <div class="spec-grid technical-primary">
                  @if (procesadorTexto(detalle); as procesador) { <div class="spec-item"><dt>Procesador</dt><dd>{{ procesador }}</dd></div> }
                  @if (detalle.memoriaRamGb !== null) { <div class="spec-item"><dt>Memoria RAM</dt><dd>{{ detalle.memoriaRamGb }} GB</dd></div> }
                  @if (detalle.almacenamientoDisco !== null) { <div class="spec-item"><dt>Almacenamiento</dt><dd>{{ detalle.almacenamientoDisco }}</dd></div> }
                </div>
                <div class="spec-grid technical-secondary">
                  @if (sistemaOperativoTexto(detalle); as sistemaOperativo) { <div class="spec-item"><dt>Sistema operativo</dt><dd>{{ sistemaOperativo }}</dd></div> }
                  @if (detalle.antivirus) { <div class="spec-item"><dt>Antivirus</dt><dd>{{ detalle.antivirus }}</dd></div> }
                </div>
              </div>
            } @else if (activo.requiereDetalleComputador) {
              <p class="missing-detail">No hay detalle de computador registrado para este activo.</p>
            }
            @if (activo.interfacesRed.length) {
              <div class="spec-panel network-panel">
                <h3>Interfaces de red</h3>
                <div class="interface-list">
                  @for (interfaz of activo.interfacesRed; track $index) {
                    <div class="interface-row">
                      <strong>{{ interfaz.tipoInterfaz }}</strong>
                      <div class="interface-addresses">
                        @if (interfaz.direccionMac) { <span><b>MAC:</b> <code>{{ interfaz.direccionMac }}</code></span> }
                        @if (interfaz.direccionIp) { <span><b>IP:</b> <code>{{ interfaz.direccionIp }}</code></span> }
                      </div>
                    </div>
                  }
                </div>
              </div>
            }
          </div>
          <footer class="spec-dialog-footer">
            <button type="button" class="spec-secondary" (click)="cerrarEspecificaciones()">Cerrar</button>
            @if (puedeConsultarHistorial()) {
              <a class="spec-primary" [routerLink]="['/activos']" [queryParams]="{editar: activo.idActivo}">Editar información técnica</a>
            }
          </footer>
        </section>
      </div>
    }
  `,
  styles: [`
    .heading { margin-bottom: 1rem; display: flex; align-items: center; justify-content: space-between; gap: 1rem; } .heading > div:first-child { flex: 1; min-width: 0; } h2 { margin: 0; font-size: 1.2rem; }
    .pagination button { border: 1px solid #d0d5dd; border-radius: .45rem; padding: .55rem .8rem; background: white; color: #175cd3; font: inherit; font-weight: 600; }
    .pagination button:hover:not(:disabled) { background: #f8fafc; }
    .history-list { list-style: none; margin: 1rem 0; padding: 0 0 0 1.15rem; border-left: 2px solid #eaecf0; display: grid; gap: .85rem; }
    .history-event { position: relative; display: block; border: 1px solid #eaecf0; border-radius: .65rem; padding: 1rem; background: white; }
    .history-event::before { content: ''; position: absolute; width: .65rem; height: .65rem; border-radius: 50%; left: -1.58rem; top: 1.2rem; background: #16a34a; }
    .history-event.return::before { background: #f59e0b; }
    .history-event.warehouse-return::before { background: #2563eb; }
    .event-heading { display: flex; align-items: center; justify-content: space-between; gap: .75rem; color: #667085; font-size: .88rem; }
    .event-type { font-weight: 700; color: #15803d; } .return .event-type { color: #b45309; } .warehouse-return .event-type { color: #1d4ed8; }
    .history-event h3 { margin: .55rem 0 12px; padding: 0; font-size: 15px; font-weight: 700; color: #1d2939; }
    .history-metadata { max-width: none; margin: 0; }
    .history-facts { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px 16px; }
    .history-fact { display: grid; min-width: 0; align-content: start; gap: 2px; }
    .history-fact > span, .history-observation > span { color: #64748b; font-size: 11.5px; }
    .history-fact > strong { color: #0f172a; font-size: 13.5px; font-weight: 600; overflow-wrap: anywhere; }
    .history-observation { margin-top: 12px; padding-top: 10px; border-top: 1px solid #f1f5f9; }
    .history-observation p { margin: 2px 0 0; color: #0f172a; font-size: 13.5px; overflow-wrap: anywhere; white-space: pre-line; }
    .observation { margin-top: .75rem; color: #475467; } .observation summary { cursor: pointer; font-weight: 600; }
    .pagination { display: flex; align-items: center; justify-content: center; gap: 1rem; margin: 1.25rem 0; }
    .pagination button:disabled { color: #98a2b3; cursor: not-allowed; }
    .heading p { color: #667085; margin: .35rem 0; }
    .pending-warning { margin: 1rem 0; padding: .75rem; border-left: 3px solid #f79009; background: #fffaeb; color: #93370d; }
    .asset-group { margin-top: 1.35rem; } .asset-group h3 { margin: 0 0 .6rem; }
    .asset-grid { display: grid; grid-template-columns: minmax(0, 1fr); gap: 16px; align-items: start; }
    .asset-card { border: 1px solid #eaecf0; border-radius: .65rem; padding: 1rem; background: white; }
    .asset-summary { display: flex; align-items: flex-start; justify-content: space-between; gap: .75rem; }
    .asset-summary h4 { margin: 0; color: #1d2939; font-size: 1rem; }
    .asset-summary p { margin: .35rem 0 0; color: #475467; }
    .asset-identifier { color: #667085 !important; font-size: .85rem; overflow-wrap: anywhere; }
    @media (min-width: 768px) { .asset-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
    @media (min-width: 1024px) { .asset-grid { grid-template-columns: repeat(3, minmax(0, 1fr)); } }
    .retry { display: inline-block; margin-top: .85rem; padding: .45rem 0; border: 0; background: none; color: #175cd3; cursor: pointer; font: inherit; font-weight: 600; }
    .pagination button { cursor: pointer; }
    .metadata { display: grid; grid-template-columns: minmax(135px, .8fr) 1.2fr; margin: .65rem 0 0; border-top: 1px solid #eaecf0; }
    .metadata dt, .metadata dd { margin: 0; padding: .45rem .25rem; overflow-wrap: anywhere; }
    .metadata dt { color: #667085; font-size: .88rem; } .metadata dd { font-size: .9rem; }
    h5 { margin: 1rem 0 .25rem; font-size: .95rem; } .interface-metadata { margin-top: .75rem; }
    .empty { padding: 1.2rem; color: #667085; background: #f8fafc; border-radius: .5rem; }
    .empty-section, .missing-detail { color: #667085; font-size: .92rem; } .error { color: #b42318; }
    @media (max-width: 650px) { .heading { flex-direction: column; align-items: flex-start; } .heading-actions { flex-wrap: wrap; } .metadata { grid-template-columns: 1fr; } .metadata dd { padding-top: 0; } .history-facts { grid-template-columns: repeat(2, minmax(0, 1fr)); } .event-heading { align-items: flex-start; flex-direction: column; } .pagination { gap: .5rem; font-size: .9rem; } }
  `],
})
export class EquipamientoAsignadoComponent implements OnInit, OnChanges {
  @Input({ required: true }) funcionarioId!: number;
  @Input() funcionarioEstado = '';

  private readonly api = inject(FuncionarioApiService);
  private readonly auth = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);
  readonly equipamiento = signal<EquipamientoFuncionario | null>(null);
  readonly cargando = signal(true);
  readonly error = signal(false);
  readonly activoEspecificaciones = signal<ActivoAsignado | null>(null);
  readonly viendoHistorial = signal(false);
  readonly filtroHistorial = signal<'todos' | 'principales'>('principales');
  readonly historial = signal<Pagina<EventoHistorialActivo> | null>(null);
  readonly cargandoHistorial = signal(false);
  readonly errorHistorial = signal(false);
  readonly paginaActual = signal(0);
  readonly dialogo = signal<'asignar' | 'devolver' | null>(null);
  readonly asignacionSeleccionada = signal<AsignacionVigente | null>(null);
  readonly solicitudCorreccion = signal<AsignacionVigente | null>(null);

  puedeConsultarHistorial(): boolean { return this.auth.usuario()?.rol === 'PersonalDTI'; }
  puedeGestionar(): boolean { return this.auth.usuario()?.rol === 'PersonalDTI'; }
  nombreFuncionario(): string { return this.auth.usuario()?.nombre ?? ''; }
  procesadorTexto(detalle: DetalleComputador): string {
    return [detalle.marcaProcesador, detalle.modeloFamiliaProcesador, detalle.modeloEspecificoProcesador]
      .map((parte) => parte?.trim()).filter((parte): parte is string => Boolean(parte)).join(' ');
  }
  sistemaOperativoTexto(detalle: DetalleComputador): string {
    return [detalle.sistemaOperativo, detalle.versionSo]
      .map((parte) => parte?.trim()).filter((parte): parte is string => Boolean(parte)).join(' ');
  }

  abrirEspecificaciones(activo: ActivoAsignado): void { this.activoEspecificaciones.set(activo); }
  cerrarEspecificaciones(): void { this.activoEspecificaciones.set(null); }

  abrirAsignacion(): void {
    if (!this.puedeGestionar()) return;
    this.asignacionSeleccionada.set(null);
    this.dialogo.set('asignar');
  }

  abrirDevolucion(activo: import('../models/funcionario.model').ActivoAsignado): void {
    if (!this.puedeGestionar()) return;
    this.asignacionSeleccionada.set({
      idAsignacion: activo.idAsignacion, idActivo: activo.idActivo, identificadorVisual: activo.identificadorVisual,
      tipoEquipo: activo.tipoEquipo, categoriaEquipo: activo.categoria, marca: activo.marca, modelo: activo.modelo,
      numeroSerie: activo.numeroSerie, idFuncionario: this.funcionarioId, funcionario: this.nombreFuncionario(),
      rut: '', estadoOperativo: activo.estadoOperativo, fechaEntrega: activo.fechaEntrega,
    });
    this.dialogo.set('devolver');
  }

  abrirCorreccion(activo: import('../models/funcionario.model').ActivoAsignado): void {
    if (!this.puedeGestionar()) return;
    this.solicitudCorreccion.set({
      idAsignacion: activo.idAsignacion, idActivo: activo.idActivo, identificadorVisual: activo.identificadorVisual,
      tipoEquipo: activo.tipoEquipo, categoriaEquipo: activo.categoria, marca: activo.marca, modelo: activo.modelo,
      numeroSerie: activo.numeroSerie, idFuncionario: this.funcionarioId, funcionario: this.nombreFuncionario(),
      rut: '', estadoOperativo: activo.estadoOperativo, fechaEntrega: activo.fechaEntrega,
    });
  }
  correccionCreada(): void { this.solicitudCorreccion.set(null); }

  cerrarDialogo(): void { this.dialogo.set(null); this.asignacionSeleccionada.set(null); }
  operacionGuardada(): void { this.cerrarDialogo(); this.cargar(); }

  ngOnInit(): void { this.cargar(); }

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['funcionarioId'] && !changes['funcionarioId'].firstChange) this.cargar();
  }

  cargar(): void {
    this.viendoHistorial.set(false);
    this.cargando.set(true);
    this.error.set(false);
    this.equipamiento.set(null);
    this.activoEspecificaciones.set(null);
    this.api.obtenerEquipamiento(this.funcionarioId).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (value) => { this.equipamiento.set(value); this.cargando.set(false); },
      error: () => { this.error.set(true); this.cargando.set(false); },
    });
  }

  abrirHistorial(): void {
    if (!this.puedeConsultarHistorial()) return;
    this.viendoHistorial.set(true);
    this.filtroHistorial.set('principales');
    this.paginaActual.set(0);
    this.historial.set(null);
    this.cargarHistorial(0);
  }

  seleccionarFiltroHistorial(filtro: 'todos' | 'principales'): void { this.filtroHistorial.set(filtro); }

  eventosHistorialVisibles(eventos: EventoHistorialActivo[]): EventoHistorialActivo[] {
    if (this.filtroHistorial() === 'todos') return eventos;
    return eventos.filter((evento) => ['principal', 'equipos principales'].includes(evento.activo.categoriaEquipo.trim().toLocaleLowerCase()));
  }

  volverAEquipamiento(): void {
    this.viendoHistorial.set(false);
    this.historial.set(null);
    this.errorHistorial.set(false);
  }

  cargarHistorial(pagina: number): void {
    if (!this.puedeConsultarHistorial()) return;
    if (pagina < 0) return;
    this.paginaActual.set(pagina);
    this.cargandoHistorial.set(true);
    this.errorHistorial.set(false);
    this.historial.set(null);
    this.api.historialEquipamiento(this.funcionarioId, pagina).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (value) => { this.historial.set(value); this.cargandoHistorial.set(false); },
      error: () => { this.errorHistorial.set(true); this.cargandoHistorial.set(false); },
    });
  }

  maxPaginas(total: number): number { return Math.max(total, 1); }

  observacionVisible(value: string | null): string { return value?.trim() || '—'; }

}
