import { CommonModule, DatePipe } from '@angular/common';
import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Subject, debounceTime, distinctUntilChanged } from 'rxjs';
import { FiltroTipoSolicitud, SolicitudPagina, SolicitudResumen, TipoSolicitud } from '../models/solicitud.model';
import { SolicitudesApiService } from '../services/solicitudes-api.service';
import { RutFormatPipe } from '../../../shared/pipes/rut-format.pipe';
import { PreventLinkSelectionNavigationDirective } from '../../../shared/directives/prevent-link-selection-navigation.directive';

@Component({
  selector: 'app-solicitudes-page',
  standalone: true,
  imports: [CommonModule, DatePipe, RutFormatPipe, RouterLink, PreventLinkSelectionNavigationDirective],
  templateUrl: './solicitudes-page.component.html',
  styleUrl: './solicitudes-page.component.scss',
})
export class SolicitudesPageComponent implements OnInit {
  private readonly api = inject(SolicitudesApiService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  private readonly busquedaEntrada = new Subject<string>();

  readonly resultados = signal<SolicitudPagina | null>(null);
  readonly cargando = signal(true);
  readonly error = signal(false);
  readonly q = signal('');
  readonly tipo = signal<FiltroTipoSolicitud>('');
  readonly incluirProcesadas = signal(false);
  readonly pagina = signal(0);
  readonly tamano = 20;
  readonly tipos: { valor: TipoSolicitud; etiqueta: string }[] = [
    { valor: 'Habilitacion', etiqueta: 'Habilitación' },
    { valor: 'Modificacion', etiqueta: 'Modificación' },
    { valor: 'Deshabilitacion', etiqueta: 'Deshabilitación' },
  ];

  constructor() {
    this.busquedaEntrada.pipe(
      debounceTime(300),
      distinctUntilChanged(),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((texto) => {
      this.q.set(texto.trim());
      this.pagina.set(0);
      this.cargar();
    });
  }

  ngOnInit(): void {
    const query = this.route.snapshot.queryParamMap;
    this.q.set(query.get('q') ?? '');
    const tipo = query.get('tipo') as TipoSolicitud | null;
    this.tipo.set(this.tipos.some((item) => item.valor === tipo) ? tipo! : '');
    this.incluirProcesadas.set(query.get('procesadas') === 'true');
    const pagina = Number(query.get('page') ?? 0);
    this.pagina.set(Number.isInteger(pagina) && pagina >= 0 ? pagina : 0);
    this.cargar();
  }

  onBusqueda(event: Event): void {
    this.busquedaEntrada.next((event.target as HTMLInputElement).value);
  }

  seleccionarTipo(value: string): void {
    this.tipo.set(value as FiltroTipoSolicitud);
    this.pagina.set(0);
    this.cargar();
  }

  alternarProcesadas(incluir: boolean): void {
    this.incluirProcesadas.set(incluir);
    this.pagina.set(0);
    this.cargar();
  }

  cambiarPagina(pagina: number): void {
    const total = this.resultados()?.totalPaginas ?? 0;
    if (pagina < 0 || pagina >= total || pagina === this.pagina()) return;
    this.pagina.set(pagina);
    this.cargar();
  }

  reintentar(): void { this.cargar(); }

  abrir(solicitud: SolicitudResumen): void {
    void this.router.navigate(['/solicitudes', solicitud.idSolicitud], {
      queryParams: { page: this.pagina(), q: this.q() || null, tipo: this.tipo() || null, procesadas: this.incluirProcesadas() ? true : null },
    });
  }

  abrirDesdeFila(solicitud: SolicitudResumen, event: MouseEvent): void {
    const selection = window.getSelection();
    if (selection && selection.toString().trim().length > 0) return;
    if (event.button !== 0) return;
    this.abrir(solicitud);
  }

  etiquetaTipo(tipo: string): string {
    return this.tipos.find((item) => item.valor === tipo)?.etiqueta ?? tipo;
  }

  cargar(): void {
    this.cargando.set(true);
    this.error.set(false);
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: { page: this.pagina(), q: this.q() || null, tipo: this.tipo() || null, procesadas: this.incluirProcesadas() ? true : null },
      queryParamsHandling: 'merge',
      replaceUrl: true,
    });
    this.api.listar({ q: this.q(), tipo: this.tipo(), page: this.pagina(), size: this.tamano, incluirProcesadas: this.incluirProcesadas() })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (page) => {
          const contenido = page.contenido.filter((solicitud) => this.incluirProcesadas()
            ? solicitud.estadoSolicitud === 'Procesada' || solicitud.estadoSolicitud === 'Rechazado'
            : solicitud.estadoSolicitud === 'Recibida' || solicitud.estadoSolicitud === 'Pendiente');
          this.resultados.set({ ...page, contenido });
          this.cargando.set(false);
        },
        error: () => {
          this.error.set(true);
          this.resultados.set(null);
          this.cargando.set(false);
        },
      });
  }
}
