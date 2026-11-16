import { CommonModule } from '@angular/common';
import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { Subject, catchError, debounceTime, distinctUntilChanged, of, switchMap } from 'rxjs';
import {
  FuncionarioResumen,
  Pagina,
  UnidadCategoria,
  UnidadOrganizacional,
} from '../models/funcionario.model';
import { FuncionarioApiService } from '../services/funcionario-api.service';
import { RutFormatPipe } from '../../../shared/pipes/rut-format.pipe';
import { AuthService } from '../../../core/auth/auth.service';

@Component({
  selector: 'app-funcionarios-page',
  standalone: true,
  imports: [CommonModule, RouterLink, RutFormatPipe],
  templateUrl: './funcionarios-page.component.html',
  styleUrl: './funcionarios-page.component.scss',
})
export class FuncionariosPageComponent implements OnInit {
  readonly auth = inject(AuthService);
  private readonly api = inject(FuncionarioApiService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly busquedaEntrada = new Subject<string>();
  private readonly recargarFuncionarios = new Subject<void>();
  private readonly cargarUnidades = new Subject<UnidadCategoria | null>();
  private readonly cargarHijas = new Subject<{ id: number; tipoNivel?: string } | null>();

  readonly categorias: { id: UnidadCategoria; nombre: string }[] = [
    { id: 'DIVISIONES', nombre: 'Divisiones' },
    { id: 'DEPARTAMENTOS', nombre: 'Departamentos' },
    { id: 'UNIDAD_CONTROL', nombre: 'Unidad de Control' },
    { id: 'OTRAS', nombre: 'Otros' },
  ];
  readonly categoria = signal<UnidadCategoria | null>(null);
  readonly unidades = signal<UnidadOrganizacional[]>([]);
  readonly hijas = signal<UnidadOrganizacional[]>([]);
  readonly unidadPadreHijas = signal<UnidadOrganizacional | null>(null);
  readonly unidadSeleccionada = signal<UnidadOrganizacional | null>(null);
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
      this.termino.set(texto.trim());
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
      if (this.categoria() === 'UNIDAD_CONTROL' && unidades.length === 1) {
        this.seleccionarUnidad(unidades[0]);
      }
    });

    this.cargarHijas.pipe(
      switchMap((request) => {
        if (!request) return of([] as UnidadOrganizacional[]);
        this.cargandoHijas.set(true);
        return this.api.listarHijas(request.id, request.tipoNivel).pipe(catchError(() => {
          this.errorUnidades.set(true);
          return of([] as UnidadOrganizacional[]);
        }));
      }),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((unidades) => {
      this.cargandoHijas.set(false);
      this.hijas.set(unidades);
    });
  }

  ngOnInit(): void {
    this.recargarFuncionarios.next();
  }

  onBusqueda(event: Event): void {
    this.busquedaEntrada.next((event.target as HTMLInputElement).value);
  }

  seleccionarCategoria(value: string): void {
    const categoria = value ? value as UnidadCategoria : null;
    this.categoria.set(categoria);
    this.unidades.set([]);
    this.hijas.set([]);
    this.unidadPadreHijas.set(null);
    this.unidadSeleccionada.set(null);
    this.pagina.set(0);
    this.errorUnidades.set(false);
    this.cargarHijas.next(null);
    if (categoria) {
      this.cargarUnidades.next(categoria);
      if (categoria === 'UNIDAD_CONTROL') return;
    }
    this.recargarFuncionarios.next();
  }

  seleccionarUnidad(unidad: UnidadOrganizacional): void {
    this.unidadSeleccionada.set(unidad);
    this.hijas.set([]);
    this.unidadPadreHijas.set(null);
    this.errorUnidades.set(false);
    this.pagina.set(0);
    this.recargarFuncionarios.next();

    if (unidad.tipoNivel === 'División') {
      this.unidadPadreHijas.set(unidad);
      this.cargarHijas.next({ id: unidad.idUnidad, tipoNivel: 'Unidad' });
    } else if (unidad.tipoNivel === 'Unidad de Control') {
      this.unidadPadreHijas.set(unidad);
      this.cargarHijas.next({ id: unidad.idUnidad });
    } else {
      this.cargarHijas.next(null);
    }
  }

  seleccionarHija(unidad: UnidadOrganizacional): void {
    this.unidadSeleccionada.set(unidad);
    this.pagina.set(0);
    this.recargarFuncionarios.next();
  }

  cambiarPagina(page: number): void {
    const total = this.resultados()?.totalPaginas ?? 0;
    if (page < 0 || page >= total || page === this.pagina()) return;
    this.pagina.set(page);
    this.recargarFuncionarios.next();
  }

  limpiarUnidad(): void {
    this.unidadSeleccionada.set(null);
    this.hijas.set([]);
    this.unidadPadreHijas.set(null);
    this.pagina.set(0);
    this.recargarFuncionarios.next();
  }

  nombreCategoria(categoria: UnidadCategoria): string {
    return this.categorias.find((item) => item.id === categoria)?.nombre ?? '';
  }

  ubicacionVisible(value: string | null | undefined): string {
    const piso = value?.trim();
    if (!piso) return '—';
    const coincidencia = piso.match(/^(?:piso\s*)?(\d+)$/i);
    if (!coincidencia) return piso;
    const normalizado = coincidencia[1].replace(/^0+(?=\d)/, '');
    return normalizado === '0' ? 'Oficina de Partes' : `Piso ${normalizado}`;
  }
}
