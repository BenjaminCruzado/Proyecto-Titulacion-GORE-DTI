import { CommonModule } from '@angular/common';
import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Subject, catchError, debounceTime, distinctUntilChanged, of, switchMap } from 'rxjs';
import { OperacionBodegaDialogComponent } from '../components/operacion-bodega-dialog.component';
import { ActivoBodega, ActivoBodegaDetalle, CatalogosBodega, OperacionBodega, Pagina } from '../models/bodega.model';
import { BodegaApiService } from '../services/bodega-api.service';
import { AuthService } from '../../../core/auth/auth.service';
import { ActivoAsignado } from '../../funcionarios/models/funcionario.model';
import { ActivoEspecificacionesDialogComponent } from '../../activos/components/activo-especificaciones-dialog.component';

@Component({
  selector: 'app-bodega-page',
  standalone: true,
  imports: [CommonModule, RouterLink, OperacionBodegaDialogComponent, ActivoEspecificacionesDialogComponent],
  templateUrl: './bodega-page.component.html',
  styleUrl: './bodega-page.component.scss',
})
export class BodegaPageComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly api = inject(BodegaApiService);
  private readonly auth = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly busquedaEntrada = new Subject<string>();
  private readonly recargar = new Subject<void>();

  readonly catalogos = signal<CatalogosBodega | null>(null);
  readonly resultados = signal<Pagina<ActivoBodega> | null>(null);
  readonly cargando = signal(true);
  readonly error = signal('');
  readonly q = signal('');
  readonly ubicacion = signal<'dti' | 'maquehue'>('dti');
  readonly categoria = signal('Principal');
  readonly tipoEquipo = signal('');
  readonly pagina = signal(0);
  readonly tamano = 20;
  readonly operacion = signal<OperacionBodega | null>(null);
  readonly activoSeleccionado = signal<ActivoBodega | null>(null);
  readonly activoPreferidoIngreso = signal<number | null>(null);
  readonly activoEspecificaciones = signal<ActivoAsignado | null>(null);
  readonly ubicacionEspecificaciones = signal('');
  readonly ultimaObservacionEspecificaciones = signal<string | null>(null);

  constructor() {
    this.busquedaEntrada.pipe(debounceTime(300), distinctUntilChanged(), takeUntilDestroyed(this.destroyRef))
      .subscribe((value) => { this.q.set(value.trim()); this.reiniciar(); });
    this.recargar.pipe(switchMap(() => {
      this.cargando.set(true); this.error.set('');
      const ubicacionId = this.ubicacionIdPorNombre(this.ubicacionActual());
      if (ubicacionId === null) {
        this.cargando.set(false);
        this.error.set('No se encontró la ubicación seleccionada en el catálogo de bodegas.');
        return of(null);
      }
      return this.api.listar({ q: this.q(), ubicacionId, categoria: this.categoria(),
        tipoEquipo: this.tipoEquipo(), estado: '', page: this.pagina(), size: this.tamano }).pipe(catchError((err) => {
        this.error.set(err.status === 403 ? 'No tienes permiso para consultar Bodega.' : 'No se pudo cargar Bodega. Intenta nuevamente.');
        return of(null);
      }));
    }), takeUntilDestroyed(this.destroyRef)).subscribe((page) => {
      this.cargando.set(false);
      if (page) this.resultados.set(page);
    });
  }

  ngOnInit(): void {
    const activoIngreso = Number(this.route.snapshot.queryParamMap.get('ingreso'));
    if (activoIngreso > 0 && this.puedeGestionar()) { this.activoPreferidoIngreso.set(activoIngreso); this.abrir('ingreso'); }
    this.api.catalogos().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (value) => {
        this.catalogos.set(value);
        this.recargar.next();
      },
      error: () => {
        this.error.set('No se pudieron cargar los catálogos de bodega.');
        this.recargar.next();
      },
    });
  }

  onBusqueda(event: Event): void { this.busquedaEntrada.next((event.target as HTMLInputElement).value); }
  seleccionarCategoria(categoria: 'Principal' | 'Accesorio'): void {
    if (this.categoria() === categoria) return;
    this.categoria.set(categoria);
    this.reiniciar();
  }
  seleccionarUbicacion(ubicacion: 'dti' | 'maquehue'): void {
    if (this.ubicacion() === ubicacion) return;
    this.ubicacion.set(ubicacion);
    this.reiniciar();
  }
  ubicacionActual(): string { return this.ubicacion() === 'dti' ? 'Bodega DTI' : 'Bodega Maquehue'; }
  actualizarTipoEquipo(value: string): void { this.tipoEquipo.set(value); this.reiniciar(); }

  cambiarPagina(next: number): void {
    const total = this.resultados()?.totalPaginas ?? 0;
    if (next < 0 || next >= total || next === this.pagina()) return;
    this.pagina.set(next);
    this.recargar.next();
  }

  abrir(tipo: OperacionBodega, activo: ActivoBodega | null = null): void {
    if (!this.puedeGestionar()) return;
    this.activoSeleccionado.set(activo); this.operacion.set(tipo);
  }
  registrarIngresoManual(): void { this.activoPreferidoIngreso.set(null); this.abrir('ingreso'); }
  puedeGestionar(): boolean { return this.auth.usuario()?.rol === 'PersonalDTI' || this.auth.usuario()?.rol === 'JefeDTI'; }

  observacionVisible(value: string | null | undefined): string {
    const text = value?.trim();
    if (!text) return '—';

    const observation = text.match(/(?:^|\n)\s*Observaci[oó]n\s*:\s*([\s\S]*)$/i);
    if (observation) return observation[1].trim() || '—';

    const reason = text.match(/(?:^|\n)\s*Motivo\s*:\s*([\s\S]*)$/i);
    return reason ? (reason[1].trim() || '—') : text;
  }

  cerrarOperacion(): void { this.operacion.set(null); this.activoSeleccionado.set(null); }

  operacionGuardada(): void {
    this.cerrarOperacion(); this.recargar.next();
  }

  reintentar(): void { this.recargar.next(); }

  abrirFicha(activo: ActivoBodega, event?: Event): void {
    if (event?.target instanceof HTMLElement && event.target.closest('button,a')) return;
    if (event instanceof KeyboardEvent && event.key === ' ') event.preventDefault();
    const selection = window.getSelection();
    if (selection?.toString().trim()) return;
    this.activoEspecificaciones.set(this.normalizarActivoBodega(activo));
    this.ubicacionEspecificaciones.set(activo.ubicacionBodega || this.ubicacionActual());
    this.ultimaObservacionEspecificaciones.set(this.extraerUltimaObservacion(activo.ultimaObservacion));
    this.api.detalle(activo.idActivo).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: detalle => {
        this.activoEspecificaciones.set(this.normalizarDetalleBodega(detalle));
        this.ubicacionEspecificaciones.set(detalle.activo.ubicacionBodega || this.ubicacionActual());
        this.ultimaObservacionEspecificaciones.set(this.extraerUltimaObservacion(detalle.activo.ultimaObservacion));
      },
    });
  }

  abrirDesdeFila(activo: ActivoBodega, event: Event): void {
    if (event instanceof MouseEvent && event.button !== 0) return;
    this.abrirFicha(activo, event);
  }

  cerrarEspecificaciones(): void {
    this.activoEspecificaciones.set(null);
    this.ubicacionEspecificaciones.set('');
    this.ultimaObservacionEspecificaciones.set(null);
  }

  puedeEditarEspecificaciones(): boolean {
    return this.puedeGestionar() && this.activoEspecificaciones()?.estadoOperativo !== 'Dado de Baja';
  }

  private normalizarActivoBodega(activo: ActivoBodega): ActivoAsignado {
    return {
      idActivo: activo.idActivo, idAsignacion: 0, identificadorVisual: activo.identificadorVisual,
      tipoEquipo: activo.tipoEquipo, requiereDetalleComputador: false,
      categoria: activo.categoriaEquipo === 'Accesorio' ? 'Accesorio' : 'Principal',
      marca: activo.marca, modelo: activo.modelo, numeroSerie: activo.numeroSerie,
      estadoOperativo: activo.estadoOperativo, fechaIngreso: activo.fechaIngreso, fechaEntrega: '',
      ubicacionBodega: activo.ubicacionBodega, detalleComputador: null, interfacesRed: [],
    };
  }

  private normalizarDetalleBodega(detalle: ActivoBodegaDetalle): ActivoAsignado {
    const activo = this.normalizarActivoBodega(detalle.activo);
    return {
      ...activo,
      requiereDetalleComputador: Boolean(detalle.detalleComputador),
      detalleComputador: detalle.detalleComputador ? {
        marcaProcesador: detalle.detalleComputador.marcaProcesador,
        modeloFamiliaProcesador: detalle.detalleComputador.modeloFamiliaProcesador,
        modeloEspecificoProcesador: detalle.detalleComputador.modeloEspecificoProcesador,
        memoriaRamGb: detalle.detalleComputador.memoriaRamGb,
        almacenamientoDisco: detalle.detalleComputador.almacenamientoDisco,
        sistemaOperativo: detalle.detalleComputador.sistemaOperativo,
        versionSo: detalle.detalleComputador.versionSo,
        antivirus: detalle.detalleComputador.antivirus,
      } : null,
      interfacesRed: detalle.interfacesRed.map(interfaz => ({
        tipoInterfaz: interfaz.tipoInterfaz, direccionMac: interfaz.direccionMac, direccionIp: interfaz.direccionIp,
      })),
    };
  }

  private extraerUltimaObservacion(valor: string | null): string | null {
    if (!valor?.trim()) return null;
    return valor.match(/(?:^|\n)Motivo:\s*([^\n]+)/i)?.[1]?.trim() || valor.trim();
  }

  private ubicacionIdPorNombre(nombre: string): number | null {
    return this.catalogos()?.ubicaciones.find((item) => item.nombre.trim().toLocaleLowerCase() === nombre.toLocaleLowerCase())?.id ?? null;
  }

  private reiniciar(): void { this.pagina.set(0); this.recargar.next(); }

}
