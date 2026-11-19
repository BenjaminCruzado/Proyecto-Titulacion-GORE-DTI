import { CommonModule } from '@angular/common';
import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Subject, catchError, debounceTime, distinctUntilChanged, of, switchMap } from 'rxjs';
import { OperacionBodegaDialogComponent } from '../components/operacion-bodega-dialog.component';
import { ActivoBodega, CatalogosBodega, MetricasBodega, OperacionBodega, Pagina } from '../models/bodega.model';
import { BodegaApiService } from '../services/bodega-api.service';
import { AuthService } from '../../../core/auth/auth.service';

@Component({
  selector: 'app-bodega-page',
  standalone: true,
  imports: [CommonModule, RouterLink, OperacionBodegaDialogComponent],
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
  readonly metricas = signal<MetricasBodega | null>(null);
  readonly resultados = signal<Pagina<ActivoBodega> | null>(null);
  readonly cargando = signal(true);
  readonly error = signal('');
  readonly cargandoMetricas = signal(true);
  readonly errorMetricas = signal(false);
  readonly q = signal('');
  readonly ubicacionId = signal<number | null>(null);
  readonly categoria = signal('');
  readonly estado = signal('');
  readonly pagina = signal(0);
  readonly tamano = 20;
  readonly operacion = signal<OperacionBodega | null>(null);
  readonly activoSeleccionado = signal<ActivoBodega | null>(null);
  readonly activoPreferidoIngreso = signal<number | null>(null);

  constructor() {
    this.busquedaEntrada.pipe(debounceTime(300), distinctUntilChanged(), takeUntilDestroyed(this.destroyRef))
      .subscribe((value) => { this.q.set(value.trim()); this.pagina.set(0); this.recargar.next(); });
    this.recargar.pipe(switchMap(() => {
      this.cargando.set(true); this.error.set('');
      return this.api.listar({ q: this.q(), ubicacionId: this.ubicacionId(), categoria: this.categoria(),
        estado: this.estado(), page: this.pagina(), size: this.tamano }).pipe(catchError((err) => {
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
      next: (value) => this.catalogos.set(value),
      error: () => this.error.set('No se pudieron cargar los catálogos de bodega.'),
    });
    this.cargarMetricas();
    this.recargar.next();
  }

  onBusqueda(event: Event): void { this.busquedaEntrada.next((event.target as HTMLInputElement).value); }
  actualizarUbicacion(value: string): void { this.ubicacionId.set(value ? Number(value) : null); this.reiniciar(); }
  actualizarCategoria(value: string): void { this.categoria.set(value); this.reiniciar(); }
  actualizarEstado(value: string): void { this.estado.set(value); this.reiniciar(); }

  cambiarPagina(next: number): void {
    const total = this.resultados()?.totalPaginas ?? 0;
    if (next < 0 || next >= total || next === this.pagina()) return;
    this.pagina.set(next); this.recargar.next();
  }

  limpiarFiltros(): void {
    this.busquedaEntrada.next(''); this.q.set(''); this.ubicacionId.set(null);
    this.categoria.set(''); this.estado.set(''); this.reiniciar();
  }

  abrir(tipo: OperacionBodega, activo: ActivoBodega | null = null): void {
    if (!this.puedeGestionar()) return;
    this.activoSeleccionado.set(activo); this.operacion.set(tipo);
  }
  registrarIngresoManual(): void { this.activoPreferidoIngreso.set(null); this.abrir('ingreso'); }
  puedeGestionar(): boolean { return this.auth.usuario()?.rol === 'PersonalDTI'; }

  cerrarOperacion(): void { this.operacion.set(null); this.activoSeleccionado.set(null); }

  operacionGuardada(): void {
    this.cerrarOperacion(); this.recargar.next(); this.cargarMetricas();
  }

  reintentar(): void { this.recargar.next(); this.cargarMetricas(); }

  private reiniciar(): void { this.pagina.set(0); this.recargar.next(); }
  cargarMetricas(): void {
    this.cargandoMetricas.set(true); this.errorMetricas.set(false);
    this.api.metricas().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (value) => { this.metricas.set(value); this.cargandoMetricas.set(false); },
      error: () => { this.errorMetricas.set(true); this.cargandoMetricas.set(false); },
    });
  }
}
