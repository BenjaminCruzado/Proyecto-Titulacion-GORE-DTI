import { CommonModule } from '@angular/common';
import { ChangeDetectorRef, Component, EventEmitter, Input, OnInit, Output, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DestroyRef } from '@angular/core';
import { Subject, catchError, debounceTime, distinctUntilChanged, finalize, of, switchMap } from 'rxjs';
import { BodegaApiService } from '../services/bodega-api.service';
import { CandidatoIngreso, OperacionBodega, UbicacionBodega } from '../models/bodega.model';

@Component({
  selector: 'app-operacion-bodega-dialog',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './operacion-bodega-dialog.component.html',
  styleUrl: './operacion-bodega-dialog.component.scss',
})
export class OperacionBodegaDialogComponent implements OnInit {
  @Input({ required: true }) tipo!: OperacionBodega;
  @Input() activoId: number | null = null;
  @Input() nombreActivo = '';
  @Input() ubicacionActualId: number | null = null;
  @Input() ubicaciones: UbicacionBodega[] = [];
  @Input() activoPreferidoId: number | null = null;
  @Input() motivoInicial = '';
  @Input() observacionInicial = '';
  @Output() cancelado = new EventEmitter<void>();
  @Output() guardado = new EventEmitter<void>();

  private readonly api = inject(BodegaApiService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly changeDetector = inject(ChangeDetectorRef);
  private readonly busquedaActivos$ = new Subject<string>();
  candidatos: CandidatoIngreso[] = [];
  candidatoId: number | null = null;
  candidatoElegido: CandidatoIngreso | null = null;
  busquedaActivos = '';
  idBodega = '';
  motivo = '';
  motivoFormal = '';
  numeroResolucion = '';
  fechaResolucion = this.fechaLocalISO();
  observacion = '';
  esReparacionMantenimiento = false;
  cargandoCandidatos = false;
  guardando = false;
  confirmando = false;
  error = '';

  constructor() {
    this.busquedaActivos$.pipe(
      debounceTime(180),
      distinctUntilChanged(),
      switchMap((query) => {
        const term = query.trim();
        if (!term) {
          this.cargandoCandidatos = false;
          this.candidatos = [];
          return of([] as CandidatoIngreso[]);
        }
        this.cargandoCandidatos = true;
        this.error = '';
        return this.api.candidatosIngreso(term).pipe(
          catchError(() => {
            this.error = 'No se pudieron consultar los activos.';
            return of([] as CandidatoIngreso[]);
          }),
          finalize(() => {
            this.cargandoCandidatos = false;
            this.changeDetector.markForCheck();
          }),
        );
      }),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((items) => this.actualizarCandidatos(items));
  }

  ngOnInit(): void {
    if (this.tipo === 'ingreso') {
      this.seleccionarUbicacionDti();
      this.motivo = this.motivoInicial;
      this.observacion = this.observacionInicial;
      if (this.ubicaciones.length === 0) {
        this.api.catalogos().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
          next: catalogos => { this.ubicaciones = catalogos.ubicaciones; this.seleccionarUbicacionDti(); this.changeDetector.markForCheck(); },
          error: () => { this.error = 'No se pudieron cargar las ubicaciones de bodega.'; this.changeDetector.markForCheck(); },
        });
      }
    }
    if (this.tipo === 'ingreso' && this.activoPreferidoId !== null) {
      this.busquedaActivos = String(this.activoPreferidoId);
      this.cargandoCandidatos = true;
      this.api.candidatosIngreso(this.busquedaActivos).pipe(
        catchError(() => { this.error = 'No se pudo validar el activo seleccionado desde Stock operativo.'; return of([] as CandidatoIngreso[]); }),
        takeUntilDestroyed(this.destroyRef),
      ).subscribe(items => this.actualizarCandidatos(items));
    }
  }

  private seleccionarUbicacionDti(): void {
    const bodegaDti = this.ubicacionesIngreso().find(item => this.normalizarNombreBodega(item.nombre).includes('dti'));
    this.idBodega = bodegaDti ? String(bodegaDti.id) : '';
  }

  ubicacionesIngreso(): UbicacionBodega[] {
    return this.ubicaciones
      .filter(item => {
        const nombre = this.normalizarNombreBodega(item.nombre);
        return nombre.includes('dti') || nombre.includes('maquehue');
      })
      .sort((a, b) => Number(this.normalizarNombreBodega(a.nombre).includes('maquehue')) - Number(this.normalizarNombreBodega(b.nombre).includes('maquehue')));
  }

  etiquetaUbicacionIngreso(nombre: string): string {
    return this.normalizarNombreBodega(nombre).includes('maquehue') ? 'Maquehue' : 'DTI';
  }

  bodegaSeleccionada(id: number): boolean { return this.idBodega === String(id); }

  seleccionarBodega(id: number): void {
    if (this.ubicacionesIngreso().some(item => item.id === id)) this.idBodega = String(id);
  }

  private normalizarNombreBodega(nombre: string): string {
    return nombre.normalize('NFD').replace(/[\u0300-\u036f]/g, '').trim().toLowerCase();
  }

  private fechaLocalISO(): string {
    const hoy = new Date();
    hoy.setMinutes(hoy.getMinutes() - hoy.getTimezoneOffset());
    return hoy.toISOString().slice(0, 10);
  }

  get fechaResolucionFormateada(): string {
    const [year, month, day] = this.fechaResolucion.split('-');
    return year && month && day ? `${day}-${month}-${year}` : '';
  }

  private actualizarCandidatos(items: CandidatoIngreso[]): void {
    this.candidatos = items;
    this.cargandoCandidatos = false;
    const preferred = this.activoPreferidoId === null ? null : items.find(item => item.idActivo === this.activoPreferidoId);
    if (preferred && preferred.asignacionConsistente) this.seleccionarCandidato(preferred);
    else if (this.activoPreferidoId !== null && preferred) {
      this.error = 'El estado del activo seleccionado no coincide con su asignación vigente. No se puede ingresar hasta revisar el registro.';
    } else if (this.activoPreferidoId !== null && items.length === 0 && !this.error) {
      this.error = 'El activo seleccionado ya no cumple las condiciones para ingresar a Bodega. Actualiza Stock operativo e inténtalo nuevamente.';
    }
    this.changeDetector.markForCheck();
  }

  get activoBloqueado(): boolean { return this.tipo === 'ingreso' && this.activoPreferidoId !== null; }
  get canReviewOperation(): boolean {
    return this.tipo !== 'ingreso' || (this.candidatoElegido !== null && this.candidatoId !== null && this.observacion.trim().length > 0 && this.ubicacionesIngreso().some(item => String(item.id) === this.idBodega));
  }

  get titulo(): string {
    return ({ ingreso: 'Registrar ingreso a bodega', traslado: 'Trasladar entre bodegas',
      reparacion: 'Enviar a reparación', 'cierre-reparacion': 'Finalizar reparación',
      'salida-stock': 'Enviar a stock operativo', baja: 'Baja definitiva' } as Record<OperacionBodega, string>)[this.tipo];
  }

  nombreBodegaDestino(): string { return this.ubicaciones.find((item) => item.id === Number(this.idBodega))?.nombre ?? ''; }
  destinoTrasladoId(): number | null {
    const actual = this.ubicaciones.find((item) => item.id === this.ubicacionActualId);
    if (!actual) return null;
    const actualEsMaquehue = this.normalizarNombreBodega(actual.nombre).includes('maquehue');
    const destino = this.ubicaciones.find((item) => {
      const nombre = this.normalizarNombreBodega(item.nombre);
      return item.id !== actual.id && (actualEsMaquehue ? nombre.includes('dti') : nombre.includes('maquehue'));
    });
    return destino?.id ?? null;
  }
  nombreDestinoTraslado(): string {
    const destinoId = this.destinoTrasladoId();
    return this.ubicaciones.find((item) => item.id === destinoId)?.nombre ?? '';
  }
  nombreCandidatoSeleccionado(): string {
    const item = this.candidatoElegido;
    return item ? `ID ${item.idActivo} · ${item.identificadorVisual || 'Sin identificador visual'} · ${item.tipoEquipo} · ${item.marca} ${item.modelo}` : '';
  }

  buscarCandidatos(event: Event): void {
    if (this.activoBloqueado) return;
    const q = (event.target as HTMLInputElement).value;
    this.busquedaActivos = q;
    this.candidatoId = null;
    this.candidatoElegido = null;
    this.cargandoCandidatos = q.trim().length > 0;
    this.busquedaActivos$.next(q);
  }

  seleccionarCandidato(candidato: CandidatoIngreso): void {
    if (this.activoBloqueado && candidato.idActivo !== this.activoPreferidoId) {
      this.error = 'El activo fue seleccionado desde Stock operativo y no se puede cambiar en este formulario.';
      return;
    }
    if (!candidato.asignacionConsistente) {
      this.error = 'El estado del activo no coincide con su asignación vigente. No se puede ingresar hasta revisar el registro.';
      return;
    }
    this.error = '';
    this.candidatoElegido = candidato;
    this.candidatoId = candidato.idActivo;
  }

  borrarSeleccion(): void {
    if (this.activoBloqueado) return;
    this.candidatoId = null;
    this.candidatoElegido = null;
  }

  continuar(formValido: boolean): void {
    if (!formValido || !this.canReviewOperation || this.guardando) return;
    if (this.tipo === 'baja') {
      if (!this.motivoFormal.trim()) {
        this.error = 'Ingresa el motivo formal para confirmar la baja.';
        return;
      }
      this.confirmar();
      return;
    }
    if (this.tipo === 'salida-stock' && !this.observacion.trim()) {
      this.error = 'Ingresa la observación de salida para continuar.';
      return;
    }
    if (this.tipo === 'traslado') {
      if (!this.observacion.trim()) {
        this.error = 'Ingresa la observación del traslado.';
        return;
      }
      if (this.destinoTrasladoId() === null) {
        this.error = 'No se pudo determinar la bodega de destino.';
        return;
      }
      this.confirmar();
      return;
    }
    if (this.activoBloqueado && this.candidatoId !== this.activoPreferidoId) {
      this.error = 'El activo seleccionado desde Stock operativo todavía no está validado.';
      return;
    }
    if (this.tipo === 'ingreso' && this.candidatoId === null) {
      this.error = this.activoBloqueado
        ? 'No se pudo validar el activo seleccionado desde Stock operativo. Espera la búsqueda o vuelve a intentarlo.'
        : 'Selecciona un activo de la lista.';
      return;
    }
    if (this.tipo === 'ingreso' && !this.ubicacionesIngreso().some(item => String(item.id) === this.idBodega)) {
      this.error = 'Selecciona DTI o Maquehue como ubicación de ingreso.';
      return;
    }
    this.error = '';
    if (this.tipo === 'ingreso') {
      this.confirmar();
      return;
    }
    if (this.tipo === 'salida-stock') {
      this.confirmar();
      return;
    }
    this.confirmando = true;
  }

  confirmar(): void {
    const payload: Record<string, unknown> = this.tipo === 'ingreso'
      ? { idActivo: this.activoPreferidoId ?? this.candidatoId, idBodega: Number(this.idBodega), motivo: '', observacion: this.observacion }
      : this.tipo === 'traslado'
        ? { idBodegaDestino: this.destinoTrasladoId(), motivo: 'Traslado entre bodegas', observacion: this.observacion.trim() }
        : this.tipo === 'baja'
          ? { motivoFormal: this.motivoFormal.trim(), numeroResolucion: this.numeroResolucion.trim() || null,
              fechaResolucion: this.fechaResolucion, observacion: this.observacion.trim() || null }
          : this.tipo === 'salida-stock'
            ? { observacion: this.observacion.trim() || null, esReparacionMantenimiento: this.esReparacionMantenimiento }
            : { observacion: this.observacion };
    this.guardando = true;
    this.error = '';
    this.api.operar(this.tipo, this.activoId ?? this.activoPreferidoId ?? this.candidatoId, payload).pipe(
      finalize(() => {
        this.guardando = false;
        this.changeDetector.markForCheck();
      }),
    ).subscribe({
      next: () => { this.guardado.emit(); this.changeDetector.markForCheck(); },
      error: (err: unknown) => {
        this.confirmando = false;
        this.error = this.mensajeError(err);
        this.changeDetector.markForCheck();
      },
    });
  }

  private mensajeError(error: unknown): string {
    const httpError = error as { error?: { detail?: string; message?: string; error?: string }; message?: string };
    return httpError?.error?.detail || httpError?.error?.message || httpError?.error?.error || httpError?.message ||
      'No se pudo guardar la operación. Revisa el activo e intenta nuevamente.';
  }
}
