import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { Component, DestroyRef, Input, OnChanges, OnInit, SimpleChanges, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { EquipamientoFuncionario, EventoHistorialActivo, Pagina } from '../models/funcionario.model';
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
        <div><h2 id="equipment-title"><span class="material-symbols-outlined" aria-hidden="true">{{ viendoHistorial() ? 'history' : 'devices' }}</span>{{ viendoHistorial() ? 'Historial de activos' : 'Equipamiento asignado' }}</h2><p>{{ viendoHistorial() ? 'Movimientos de asignación y devolución registrados para este funcionario.' : 'Activos con custodia vigente para este funcionario.' }}</p></div>
        @if (!viendoHistorial() && puedeConsultarHistorial()) {
          <button type="button" class="history-button" (click)="abrirHistorial()">Ver historial</button>
        } @else if (viendoHistorial() && puedeConsultarHistorial()) {
          <button type="button" class="history-button" (click)="volverAEquipamiento()">Volver a equipamiento</button>
        }
        @if (!viendoHistorial() && puedeGestionar()) { @if (funcionarioEstado === 'Activo') { <button type="button" class="history-button" (click)="abrirAsignacion()">Asignar activo</button> } @else { <span class="empty-section" title="Solo funcionarios activos pueden recibir equipos">No asignable · {{ funcionarioEstado || 'estado desconocido' }}</span> } }
      </div>
      @if (viendoHistorial() && puedeConsultarHistorial()) {
        @if (cargandoHistorial()) { <p role="status">Cargando historial…</p> }
        @if (errorHistorial()) { <p class="error" role="alert">No se pudo cargar el historial de activos.</p><button class="retry" type="button" (click)="cargarHistorial(paginaActual())">Reintentar</button> }
        @if (historial(); as pagina) {
          @if (!pagina.contenido.length) {
            <p class="empty">Este funcionario no tiene movimientos de activos registrados.</p>
          } @else {
            <ol class="history-list" aria-label="Historial de movimientos de activos">
              @for (evento of pagina.contenido; track evento.idHistorialActivo) {
                <li class="history-event" [class.assignment]="evento.tipoEvento === 'Asignación'" [class.return]="evento.tipoEvento === 'Devolución'">
                  <div class="event-heading">
                    <span class="event-type">{{ evento.tipoEvento }}</span>
                    <time [attr.datetime]="evento.fechaMovimiento">{{ evento.fechaMovimiento | date:'yyyy-MM-dd HH:mm' }}</time>
                  </div>
                  <h3>{{ evento.activo.tipoEquipo }} · {{ evento.activo.marca }} {{ evento.activo.modelo }}</h3>
                  <dl class="metadata history-metadata">
                    <dt>Categoría</dt><dd>{{ evento.activo.categoriaEquipo }}</dd>
                    @if (evento.activo.numeroSerie) { <dt>Número de serie</dt><dd>{{ evento.activo.numeroSerie }}</dd> }
                    @if (evento.activo.codigoInventario) { <dt>Código de inventario</dt><dd>{{ evento.activo.codigoInventario }}</dd> }
                    <dt>Responsable</dt><dd>{{ evento.responsable.nombreCompleto }}@if (evento.responsable.rut) { · {{ evento.responsable.rut | rutFormat }} }</dd>
                    <dt>Observación</dt><dd>{{ observacionVisible(evento.observacion) }}</dd>
                  </dl>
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
          <span class="operational-state">{{ activo.estadoOperativo }}</span>
        </div>
        <button type="button" class="details-toggle" [attr.aria-expanded]="activoAbierto(activo.idActivo)"
                (click)="alternarActivo(activo.idActivo)">
          {{ activoAbierto(activo.idActivo) ? 'Ocultar especificaciones' : 'Ver especificaciones' }}
        </button>
        <a class="asset-history-link" [routerLink]="['/activos', activo.idActivo, 'historial']">Ver historial completo</a>
        @if (puedeConsultarHistorial()) { <a class="asset-history-link" [routerLink]="['/activos']" [queryParams]="{editar: activo.idActivo}">Editar información técnica</a> }
        @if (puedeGestionar()) { <button type="button" class="asset-history-link" (click)="abrirDevolucion(activo)">Desasignar</button><button type="button" class="asset-history-link" (click)="abrirCorreccion(activo)">Solicitar corrección</button> }
        @if (activoAbierto(activo.idActivo)) {
          <dl class="metadata">
            <dt>Fecha de ingreso</dt><dd>{{ activo.fechaIngreso | date:'yyyy-MM-dd' }}</dd>
            <dt>Fecha de entrega</dt><dd>{{ activo.fechaEntrega | date:'yyyy-MM-dd HH:mm' }}</dd>
            @if (activo.ubicacionBodega) { <dt>Ubicación de bodega</dt><dd>{{ activo.ubicacionBodega }}</dd> }
          </dl>
          @if (activo.detalleComputador; as detalle) {
            <h5>Especificaciones de computador</h5>
            <dl class="metadata">
              @if (detalle.marcaProcesador) { <dt>Marca del procesador</dt><dd>{{ detalle.marcaProcesador }}</dd> }
              @if (detalle.modeloFamiliaProcesador) { <dt>Familia del procesador</dt><dd>{{ detalle.modeloFamiliaProcesador }}</dd> }
              @if (detalle.modeloEspecificoProcesador) { <dt>Modelo específico del procesador</dt><dd>{{ detalle.modeloEspecificoProcesador }}</dd> }
              @if (detalle.memoriaRamGb !== null) { <dt>Memoria RAM</dt><dd>{{ detalle.memoriaRamGb }} GB</dd> }
              @if (detalle.almacenamientoDisco !== null) { <dt>Almacenamiento</dt><dd>{{ detalle.almacenamientoDisco }}</dd> }
              @if (detalle.sistemaOperativo) { <dt>Sistema operativo</dt><dd>{{ detalle.sistemaOperativo }}</dd> }
              @if (detalle.versionSo) { <dt>Versión del sistema operativo</dt><dd>{{ detalle.versionSo }}</dd> }
              @if (detalle.antivirus) { <dt>Antivirus</dt><dd>{{ detalle.antivirus }}</dd> }
            </dl>
          } @else if (activo.requiereDetalleComputador) {
            <p class="missing-detail">No hay detalle de computador registrado para este activo.</p>
          }
          @if (activo.interfacesRed.length) {
            <h5>Interfaces de red</h5>
            <div class="interfaces-list">
              @for (interfaz of activo.interfacesRed; track $index) {
                <dl class="metadata interface-metadata">
                  <dt>Tipo de interfaz</dt><dd>{{ interfaz.tipoInterfaz }}</dd>
                  @if (interfaz.direccionMac) { <dt>Dirección MAC</dt><dd>{{ interfaz.direccionMac }}</dd> }
                  @if (interfaz.direccionIp) { <dt>Dirección IP</dt><dd>{{ interfaz.direccionIp }}</dd> }
                </dl>
              }
            </div>
          }
        }
      </article>
    </ng-template>
  `,
  styles: [`
    .heading { margin-bottom: 1rem; display: flex; align-items: flex-start; justify-content: space-between; gap: 1rem; } h2 { margin: 0; font-size: 1.2rem; }
    .history-button, .pagination button { border: 1px solid #d0d5dd; border-radius: .45rem; padding: .55rem .8rem; background: white; color: #175cd3; cursor: pointer; font: inherit; font-weight: 600; }
    .history-button:hover, .pagination button:hover:not(:disabled) { background: #f8fafc; }
    .history-list { list-style: none; margin: 1rem 0; padding: 0 0 0 1.15rem; border-left: 2px solid #eaecf0; display: grid; gap: .85rem; }
    .history-event { position: relative; border: 1px solid #eaecf0; border-radius: .65rem; padding: 1rem; background: white; }
    .history-event::before { content: ''; position: absolute; width: .65rem; height: .65rem; border-radius: 50%; left: -1.58rem; top: 1.2rem; background: #12b76a; }
    .history-event.return::before { background: #f79009; }
    .event-heading { display: flex; align-items: center; justify-content: space-between; gap: .75rem; color: #667085; font-size: .88rem; }
    .event-type { font-weight: 700; color: #027a48; } .return .event-type { color: #b54708; }
    .history-event h3 { margin: .55rem 0; font-size: 1rem; color: #1d2939; }
    .history-metadata { max-width: 760px; }
    .observation { margin-top: .75rem; color: #475467; } .observation summary { cursor: pointer; font-weight: 600; }
    .pagination { display: flex; align-items: center; justify-content: center; gap: 1rem; margin: 1.25rem 0; }
    .pagination button:disabled { color: #98a2b3; cursor: not-allowed; }
    .heading p { color: #667085; margin: .35rem 0; }
    .pending-warning { margin: 1rem 0; padding: .75rem; border-left: 3px solid #f79009; background: #fffaeb; color: #93370d; }
    .asset-group { margin-top: 1.35rem; } .asset-group h3 { margin: 0 0 .6rem; }
    .asset-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 330px), 1fr)); gap: .85rem; }
    .asset-card { border: 1px solid #eaecf0; border-radius: .65rem; padding: 1rem; background: white; }
    .asset-summary { display: flex; align-items: flex-start; justify-content: space-between; gap: .75rem; }
    .asset-summary h4 { margin: 0; color: #1d2939; font-size: 1rem; }
    .asset-summary p { margin: .35rem 0 0; color: #475467; }
    .asset-identifier { color: #667085 !important; font-size: .85rem; overflow-wrap: anywhere; }
    .operational-state { flex: none; border-radius: 999px; background: #f2f4f7; color: #344054; padding: .25rem .55rem; font-size: .8rem; }
    .details-toggle, .retry, .asset-history-link { display: inline-block; margin-top: .85rem; margin-right: .8rem; padding: .45rem 0; border: 0; background: none; color: #175cd3; cursor: pointer; font: inherit; font-weight: 600; text-decoration: none; }
    .metadata { display: grid; grid-template-columns: minmax(135px, .8fr) 1.2fr; margin: .65rem 0 0; border-top: 1px solid #eaecf0; }
    .metadata dt, .metadata dd { margin: 0; padding: .45rem .25rem; overflow-wrap: anywhere; }
    .metadata dt { color: #667085; font-size: .88rem; } .metadata dd { font-size: .9rem; }
    h5 { margin: 1rem 0 .25rem; font-size: .95rem; } .interface-metadata { margin-top: .75rem; }
    .empty { padding: 1.2rem; color: #667085; background: #f8fafc; border-radius: .5rem; }
    .empty-section, .missing-detail { color: #667085; font-size: .92rem; } .error { color: #b42318; }
    @media (max-width: 650px) { .heading { flex-direction: column; } .metadata { grid-template-columns: 1fr; } .metadata dd { padding-top: 0; } .event-heading { align-items: flex-start; flex-direction: column; } .pagination { gap: .5rem; font-size: .9rem; } }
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
  readonly abiertos = signal(new Set<number>());
  readonly viendoHistorial = signal(false);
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
    this.abiertos.set(new Set());
    this.api.obtenerEquipamiento(this.funcionarioId).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (value) => { this.equipamiento.set(value); this.abiertos.set(new Set()); this.cargando.set(false); },
      error: () => { this.error.set(true); this.cargando.set(false); },
    });
  }

  abrirHistorial(): void {
    if (!this.puedeConsultarHistorial()) return;
    this.viendoHistorial.set(true);
    this.paginaActual.set(0);
    this.historial.set(null);
    this.cargarHistorial(0);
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

  activoAbierto(idActivo: number): boolean { return this.abiertos().has(idActivo); }

  alternarActivo(idActivo: number): void {
    const copia = new Set(this.abiertos());
    if (copia.has(idActivo)) copia.delete(idActivo); else copia.add(idActivo);
    this.abiertos.set(copia);
  }
}
