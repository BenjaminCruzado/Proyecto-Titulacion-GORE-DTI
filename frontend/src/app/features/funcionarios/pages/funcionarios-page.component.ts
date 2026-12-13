import { CommonModule } from '@angular/common';
import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router, RouterLink } from '@angular/router';
import { Subject, catchError, debounceTime, distinctUntilChanged, of, switchMap } from 'rxjs';
import {
  FuncionarioResumen,
  Pagina,
  UnidadCategoria,
  UnidadOrganizacional,
} from '../models/funcionario.model';
import { FuncionarioApiService } from '../services/funcionario-api.service';
import { RutFormatPipe } from '../../../shared/pipes/rut-format.pipe';
import { PreventLinkSelectionNavigationDirective } from '../../../shared/directives/prevent-link-selection-navigation.directive';

@Component({
  selector: 'app-funcionarios-page',
  standalone: true,
  imports: [CommonModule, RutFormatPipe, RouterLink, PreventLinkSelectionNavigationDirective],
  templateUrl: './funcionarios-page.component.html',
  styleUrl: './funcionarios-page.component.scss',
})
export class FuncionariosPageComponent implements OnInit {
  private readonly api = inject(FuncionarioApiService);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  private readonly busquedaEntrada = new Subject<string>();
  private readonly recargarFuncionarios = new Subject<void>();
  private readonly cargarUnidades = new Subject<UnidadCategoria | null>();
  private readonly cargarHijas = new Subject<{ id: number; depth: number } | null>();

  readonly categorias: { id: UnidadCategoria; nombre: string }[] = [
    { id: 'DIVISIONES', nombre: 'Divisiones' },
    { id: 'DEPARTAMENTOS', nombre: 'Departamentos' },
    { id: 'UNIDAD_CONTROL', nombre: 'Unidad de Control' },
    { id: 'OTRAS', nombre: 'Otros' },
  ];
  readonly categoria = signal<UnidadCategoria | null>(null);
  readonly textoBusqueda = signal('');
  readonly filtrosActivos = computed(() => Boolean(
    this.textoBusqueda().trim() || this.termino().trim() || this.categoria() || this.unidadSeleccionada(),
  ));
  readonly unidades = signal<UnidadOrganizacional[]>([]);
  readonly niveles = signal<{ opciones: UnidadOrganizacional[]; seleccionada: number | null }[]>([]);
  readonly espaciosReservados = computed(() => Array.from(
    { length: Math.max(0, 2 - Math.max(0, this.niveles().length - (this.categoria() === 'UNIDAD_CONTROL' ? 1 : 0))) },
    (_, index) => index,
  ));
  readonly unidadSeleccionada = signal<UnidadOrganizacional | null>(null);
  readonly estadoGrupo = signal<'ACTIVOS' | 'INACTIVOS'>('ACTIVOS');
  readonly resultados = signal<Pagina<FuncionarioResumen> | null>(null);
  readonly cargando = signal(false);
  readonly cargandoUnidades = signal(false);
  readonly cargandoHijas = signal(false);
  readonly error = signal(false);
  readonly errorUnidades = signal(false);
  readonly termino = signal('');
  readonly pagina = signal(0);
  readonly tamano = 20;

  constructor() {
    this.busquedaEntrada.pipe(
      debounceTime(300),
      distinctUntilChanged(),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((texto) => {
      const termino = texto.trim();
      if (termino === this.termino()) return;
      this.termino.set(termino);
      this.pagina.set(0);
      this.recargarFuncionarios.next();
    });

    this.recargarFuncionarios.pipe(
      switchMap(() => {
        this.cargando.set(true);
        this.error.set(false);
        return this.api.buscarFuncionarios({
          q: this.termino(),
          unidadId: this.unidadSeleccionada()?.idUnidad ?? null,
          estadoGrupo: this.estadoGrupo(),
          page: this.pagina(),
          size: this.tamano,
        }).pipe(catchError(() => {
          this.error.set(true);
          return of(null);
        }));
      }),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((page) => {
      this.cargando.set(false);
      if (page) this.resultados.set(page);
    });

    this.cargarUnidades.pipe(
      switchMap((categoria) => {
        if (!categoria) return of([] as UnidadOrganizacional[]);
        this.cargandoUnidades.set(true);
        this.errorUnidades.set(false);
        return this.api.listarUnidades(categoria).pipe(catchError(() => {
          this.errorUnidades.set(true);
          return of([] as UnidadOrganizacional[]);
        }));
      }),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((unidades) => {
      this.cargandoUnidades.set(false);
      this.unidades.set(unidades);
      if (this.categoria()) this.niveles.set([{ opciones: unidades, seleccionada: null }]);
      if (this.categoria() === 'UNIDAD_CONTROL' && unidades.length === 1) {
        this.seleccionarNivel(0, String(unidades[0].idUnidad));
      }
    });

    this.cargarHijas.pipe(
      switchMap((request) => {
        if (!request) return of({ request, unidades: [] as UnidadOrganizacional[] });
        this.cargandoHijas.set(true);
        return this.api.listarHijas(request.id).pipe(switchMap((unidades) => of({ request, unidades })), catchError(() => {
          this.errorUnidades.set(true);
          return of({ request, unidades: [] as UnidadOrganizacional[] });
        }));
      }),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe(({ request, unidades }) => {
      this.cargandoHijas.set(false);
      if (!request) return;
      const niveles = this.niveles();
      if (niveles[request.depth]?.seleccionada !== request.id) return;
      if (unidades.length) this.niveles.set([...niveles.slice(0, request.depth + 1), { opciones: unidades, seleccionada: null }]);
    });
  }

  ngOnInit(): void {
    this.recargarFuncionarios.next();
  }

  onBusqueda(event: Event): void {
    const texto = (event.target as HTMLInputElement).value;
    this.textoBusqueda.set(texto);
    this.busquedaEntrada.next(texto);
  }

  seleccionarCategoria(value: string): void {
    const categoria = value ? value as UnidadCategoria : null;
    this.categoria.set(categoria);
    this.unidades.set([]);
    this.niveles.set([]);
    this.unidadSeleccionada.set(null);
    this.pagina.set(0);
    this.errorUnidades.set(false);
    this.cargarHijas.next(null);
    this.cargarUnidades.next(categoria);
    if (categoria !== 'UNIDAD_CONTROL') this.recargarFuncionarios.next();
  }

  seleccionarNivel(depth: number, value: string): void {
    const id = value ? Number(value) : null;
    const niveles = this.niveles().slice(0, depth + 1);
    const nivel = niveles[depth];
    if (!nivel) return;
    niveles[depth] = { ...nivel, seleccionada: id };
    this.niveles.set(niveles);
    const unidad = id === null ? null : nivel.opciones.find((item) => item.idUnidad === id) ?? null;
    const nivelRaiz = niveles[0];
    const unidadBaseControl = !unidad && this.categoria() === 'UNIDAD_CONTROL' && nivelRaiz
      ? nivelRaiz.opciones.find((item) => item.idUnidad === nivelRaiz.seleccionada) ?? null
      : null;
    const unidadFiltro = unidad ?? unidadBaseControl;
    this.unidadSeleccionada.set(unidadFiltro);
    this.errorUnidades.set(false);
    this.pagina.set(0);
    this.recargarFuncionarios.next();
    if (this.categoria() === 'OTRAS') {
      this.cargarHijas.next(null);
    } else if (unidad) {
      this.cargarHijas.next({ id: unidad.idUnidad, depth });
    } else if (unidadBaseControl) {
      this.cargarHijas.next({ id: unidadBaseControl.idUnidad, depth: 0 });
    } else {
      this.cargarHijas.next(null);
    }
  }

  seleccionarEstadoGrupo(estado: 'ACTIVOS' | 'INACTIVOS'): void {
    if (this.estadoGrupo() === estado) return;
    this.estadoGrupo.set(estado);
    this.pagina.set(0);
    this.recargarFuncionarios.next();
  }

  cambiarPagina(page: number): void {
    const total = this.resultados()?.totalPaginas ?? 0;
    if (page < 0 || page >= total || page === this.pagina()) return;
    this.pagina.set(page);
    this.recargarFuncionarios.next();
  }

  limpiarFiltros(): void {
    this.busquedaEntrada.next('');
    this.textoBusqueda.set('');
    this.termino.set('');
    this.categoria.set(null);
    this.unidades.set([]);
    this.niveles.set([]);
    this.unidadSeleccionada.set(null);
    this.errorUnidades.set(false);
    this.cargarHijas.next(null);
    this.cargarUnidades.next(null);
    this.pagina.set(0);
    this.recargarFuncionarios.next();
  }

  nombreCategoria(categoria: UnidadCategoria): string {
    return this.categorias.find((item) => item.id === categoria)?.nombre ?? '';
  }

  ubicacionVisible(value: string | number | null | undefined): string {
    if (value === 0) return 'OP';
    const piso = value == null ? '' : String(value).trim();
    if (!piso) return '—';
    const ubicacion = piso.replace(/^piso\s*/i, '').trim();
    if (/oficina de partes/i.test(ubicacion)) return 'OP';
    const numero = ubicacion.match(/^\d+$/)?.[0];
    if (numero === '0') return 'OP';
    return numero ?? piso;
  }

  abrirFicha(funcionario: FuncionarioResumen): void {
    void this.router.navigate(['/funcionarios', funcionario.id]);
  }

  abrirDesdeFila(funcionario: FuncionarioResumen, event: MouseEvent): void {
    const selection = window.getSelection();
    if (selection && selection.toString().trim().length > 0) return;
    if (event.button !== 0) return;
    this.abrirFicha(funcionario);
  }
}
