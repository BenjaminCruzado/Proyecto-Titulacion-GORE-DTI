import { CommonModule, DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, EventEmitter, HostListener, Input, OnInit, Output, inject, signal } from '@angular/core';
import { EstadoSolicitud, SolicitudDetalle, JsonValue } from '../models/solicitud.model';
import { DeshabilitacionChecklist, DeshabilitacionChecklistTask, DeshabilitacionPreview, DeshabilitacionResult, SolicitudesApiService } from '../services/solicitudes-api.service';

@Component({
  selector: 'app-solicitud-deshabilitacion', standalone: true, imports: [CommonModule, DatePipe],
  templateUrl: './solicitud-deshabilitacion.component.html', styleUrl: './solicitud-deshabilitacion.component.scss',
})
export class SolicitudDeshabilitacionComponent implements OnInit {
  @Input({ required: true }) detalle!: SolicitudDetalle;
  @Output() estadoSolicitudActualizado = new EventEmitter<EstadoSolicitud>();
  @Output() puedeAprobarActualizado = new EventEmitter<boolean>();
  private readonly api = inject(SolicitudesApiService);
  readonly preview = signal<DeshabilitacionPreview | null>(null);
  readonly result = signal<DeshabilitacionResult | null>(null);
  readonly checklist = signal<DeshabilitacionChecklist | null>(null);
  readonly loading = signal(true);
  readonly running = signal(false);
  readonly savingTask = signal<number | null>(null);
  readonly error = signal('');
  readonly notice = signal('');
  readonly confirmOpen = signal(false);
  readonly jsonOpen = signal(false);
  readonly copyMessage = signal('');

  ngOnInit(): void {
    this.reload();
  }

  puedeConfirmarDeshabilitacion(): boolean {
    const preview = this.preview();
    const checklist = this.checklist();
    return Boolean(preview?.puedeEjecutar && checklist?.permiteAprobar
      && !this.loading() && !this.running() && this.savingTask() === null
      && !this.error()
      && !this.result()
      && this.detalle.estadoSolicitud !== 'Procesada');
  }

  private notificarDisponibilidadAprobacion(): void {
    this.puedeAprobarActualizado.emit(this.puedeConfirmarDeshabilitacion());
  }

  abrirConfirmacion(): void {
    if (this.puedeConfirmarDeshabilitacion()) this.confirmOpen.set(true);
  }

  @HostListener('document:keydown.escape')
  cerrarConfirmacionConEscape(): void {
    if (this.confirmOpen()) this.confirmOpen.set(false);
  }

  reload(preserveError = false): void {
    this.loading.set(true);
    this.notificarDisponibilidadAprobacion();
    if (!preserveError) this.error.set('');
    this.api.vistaPreviaDeshabilitacion(this.detalle.idSolicitud).subscribe({
      next: (preview) => {
        this.preview.set(preview);
        this.api.checklistDeshabilitacion(this.detalle.idSolicitud).subscribe({
          next: (checklist) => {
            this.checklist.set(checklist);
            this.loading.set(false);
            this.notificarDisponibilidadAprobacion();
          },
          error: (error: unknown) => {
            this.error.set(this.errorText(error));
            this.loading.set(false);
            this.notificarDisponibilidadAprobacion();
          },
        });
      },
      error: (error: unknown) => {
        this.error.set(this.errorText(error));
        this.loading.set(false);
        this.notificarDisponibilidadAprobacion();
      },
    });
  }

  ejecutar(): void {
    const preview = this.preview();
    const checklist = this.checklist();
    if (!preview?.puedeEjecutar || !checklist?.permiteAprobar || !this.puedeConfirmarDeshabilitacion()) return;
    this.running.set(true); this.error.set(''); this.notice.set('');
    this.notificarDisponibilidadAprobacion();
    this.api.ejecutarDeshabilitacion(this.detalle.idSolicitud, preview.snapshotToken, checklist.revision, checklist.snapshotHash).subscribe({
      next: (result) => {
        this.result.set(result);
        this.confirmOpen.set(false);
        this.running.set(false);
        this.notice.set('Deshabilitación ejecutada y registrada en auditoría.');
        this.estadoSolicitudActualizado.emit('Procesada');
        this.notificarDisponibilidadAprobacion();
      },
      error: (error: unknown) => { const message=this.errorText(error); this.confirmOpen.set(false); this.running.set(false); this.reload(true); this.error.set(message); },
    });
  }

  markTask(task: DeshabilitacionChecklistTask, completed: boolean): void {
    if (this.savingTask() !== null || !task.vigente || task.completada === completed) return;
    this.savingTask.set(task.idTarea);
    this.notificarDisponibilidadAprobacion();
    this.api.marcarTareaDeshabilitacion(this.detalle.idSolicitud, task.idTarea, task.version, completed).subscribe({
      next: (checklist) => {
        this.checklist.set(checklist);
        this.savingTask.set(null);
        this.error.set('');
        if (this.detalle.estadoSolicitud === 'Recibida') this.estadoSolicitudActualizado.emit('Pendiente');
        this.notificarDisponibilidadAprobacion();
      },
      error: (error: unknown) => { const message=this.errorText(error); this.savingTask.set(null); this.reload(true); this.error.set(message); },
    });
  }

  groupedTasks(): { category: string; tasks: DeshabilitacionChecklistTask[] }[] {
    const groups = new Map<string, DeshabilitacionChecklistTask[]>();
    for (const task of this.checklist()?.tareas.filter((item) => item.vigente) ?? []) {
      const tasks = groups.get(task.categoria) ?? [];
      tasks.push(task);
      groups.set(task.categoria, tasks);
    }
    return [...groups.entries()].map(([category, tasks]) => ({ category, tasks }));
  }

  completedIn(tasks: DeshabilitacionChecklistTask[]): number { return tasks.filter((task) => task.completada).length; }
  hasStaleTasks(): boolean { return this.checklist()?.tareas.some((task) => !task.vigente) ?? false; }
  checklistEditable(): boolean { return ['Recibida', 'Pendiente', 'En Proceso'].includes(this.detalle.estadoSolicitud); }

  taskSubtitle(task: DeshabilitacionChecklistTask): string {
    const detail = task.detalle?.trim() ?? '';
    if (task.tipoRelacion === 'ACCESO') return detail ? detail.split('·')[0].trim() : '';
    if (task.tipoRelacion === 'GRUPO_CORREO') return detail;
    const serialValue = task.numeroSerie?.trim()
      || detail.split('·').map((part) => part.trim()).find((part) => /^Serie\s+/i.test(part))?.replace(/^Serie\s+/i, '')
      || '';
    return `S/N: ${serialValue || 'Sin serie'}`;
  }

  taskTitle(task: DeshabilitacionChecklistTask): string {
    if (task.tipoRelacion !== 'ACTIVO') return task.titulo;
    const tipo = task.tipoActivo?.trim();
    if (tipo) return tipo;
    const modelo = task.modeloActivo?.trim();
    if (modelo) return modelo;
    return `Activo #${task.idRelacion}`;
  }

  formatRut(value: string | null | undefined): string {
    if (!value) return '';
    const original = value.trim();
    const normalized = original.replace(/[.\-\s]/g, '').toUpperCase();
    const match = normalized.match(/^(\d{7,8})([0-9K])$/);
    if (!match) return original;
    const body = match[1].replace(/\B(?=(\d{3})+(?!\d))/g, '.');
    return `${body}-${match[2]}`;
  }

  requester(): Record<string, JsonValue> {
    const source = this.preview()?.datosJsonRecibidos;
    return this.isObject(source) && this.isObject(source['solicitante']) ? source['solicitante'] : {};
  }
  requesterName(): string { return this.firstRequesterValue('nombre', 'nombreCompleto', 'nombreSolicitante'); }
  requesterCargo(): string { return this.firstRequesterValue('cargo'); }
  requesterOrganization(): string {
    return [this.displayValue(this.requester()['division']), this.displayValue(this.requester()['unidad'])]
      .filter(Boolean).join(' · ');
  }
  private firstRequesterValue(...keys: string[]): string {
    for (const key of keys) {
      const value = this.displayValue(this.requester()[key]);
      if (value) return value;
    }
    return '';
  }

  janisEmployeeFields(): { label: string; value: string }[] {
    const source = this.preview()?.datosJsonRecibidos;
    if (!this.isObject(source)) return [];
    const employee = this.isObject(source['usuario']) ? source['usuario'] : this.isObject(source['funcionario']) ? source['funcionario'] : {};
    const labels: Record<string, string> = {
      rut: 'RUT', nombre: 'Nombre', nombreCompleto: 'Nombre completo', correoInstitucional: 'Correo institucional',
      emailInstitucional: 'Correo institucional', correoPersonal: 'Correo personal', telefonoPersonal: 'Teléfono personal',
      division: 'División', unidad: 'Unidad', jefeDirecto: 'Jefe directo', calidadJuridica: 'Vínculo institucional',
      cargo: 'Cargo', pisoUbicacion: 'Piso / ubicación', codigoMethasys: 'Código Methasys',
    };
    const entries = Object.entries(employee).map(([key, value]) => ({ label: labels[key] ?? this.labelForKey(key),
      value: key.toLocaleLowerCase() === 'rut' ? this.formatRut(this.displayValue(value)) : this.displayValue(value) }))
      .filter((field) => field.value.length > 0);
    const labelsSeen = new Set<string>();
    return entries.filter((field) => {
      if (labelsSeen.has(field.label)) return false;
      labelsSeen.add(field.label);
      return true;
    });
  }
  observations(): string {
    const source = this.preview()?.datosJsonRecibidos;
    const value = this.isObject(source) ? source['observaciones'] : null;
    if (value === null || value === undefined || value === '') return 'Sin observaciones';
    return typeof value === 'string' ? (value.trim() || 'Sin observaciones') : JSON.stringify(value);
  }
  displayValue(value: JsonValue | undefined): string {
    if (value === null || value === undefined) return '';
    if (typeof value === 'string') {
      const cleaned = value.trim();
      return cleaned.length >= 2 && cleaned.startsWith('"') && cleaned.endsWith('"')
        ? cleaned.slice(1, -1).trim()
        : cleaned;
    }
    if (typeof value === 'object') return JSON.stringify(value);
    return String(value);
  }
  private labelForKey(key: string): string {
    return key.replace(/([a-z0-9])([A-Z])/g, '$1 $2').replace(/^./, (char) => char.toLocaleUpperCase());
  }
  openJson(): void { this.copyMessage.set(''); this.jsonOpen.set(true); }
  prettyJson(): string { return JSON.stringify(this.preview()?.datosJsonRecibidos ?? this.detalle.datosJsonRecibidos, null, 2); }
  isObject(value: JsonValue | undefined): value is { [key: string]: JsonValue } {
    return value !== null && typeof value === 'object' && !Array.isArray(value);
  }
  isArray(value: JsonValue | undefined): value is JsonValue[] { return Array.isArray(value); }
  entries(value: JsonValue): [string, JsonValue][] { return this.isObject(value) ? Object.entries(value) : []; }
  scalar(value: JsonValue, key = ''): string {
    if (value === null) return 'null';
    if (typeof value === 'string' && key.toLocaleLowerCase() === 'rut') return this.formatRut(value);
    if (typeof value === 'string') return JSON.stringify(value);
    return String(value);
  }
  classForKey(key: string): string { return key.replace(/[^a-z0-9_-]/gi, '_'); }
  async copyJson(): Promise<void> {
    try { await navigator.clipboard.writeText(this.prettyJson()); this.copyMessage.set('JSON copiado.'); }
    catch { this.copyMessage.set('No se pudo copiar el JSON en este navegador.'); }
  }
  private errorText(error: unknown): string {
    if (!(error instanceof HttpErrorResponse)) return 'No se pudo completar la operación.';
    const body = error.error as { detail?: string; message?: string; title?: string } | string | null;
    if (typeof body === 'string' && body.trim()) return body;
    if (body && typeof body === 'object') return body.detail ?? body.message ?? body.title ?? `La API respondió con estado ${error.status}.`;
    return `No se pudo completar la operación (HTTP ${error.status}).`;
  }
}
