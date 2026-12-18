import { CommonModule } from '@angular/common';
import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { debounceTime, distinctUntilChanged } from 'rxjs';
import { AuthService } from '../../../core/auth/auth.service';
import { CategoriaInduccion, FichaInduccion, VistaPreviaEliminacionCategoria } from '../models/induccion.model';
import { FichaRequest, InduccionApiService } from '../services/induccion-api.service';

type EstadoFiltro = '' | 'Publicado' | 'Borrador';

@Component({
  selector: 'app-induccion-page',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule],
  templateUrl: './induccion-page.component.html',
  styleUrl: './induccion-page.component.scss',
})
export class InduccionPageComponent implements OnInit {
  private readonly api = inject(InduccionApiService);
  private readonly auth = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);
  readonly usuario = this.auth.usuario;
  readonly administrador = computed(() => ['PersonalDTI', 'JefeDTI'].includes(this.usuario()?.rol ?? ''));
  readonly modoAdministracion = signal(false);
  readonly administracionActiva = computed(() => this.administrador() && this.modoAdministracion());

  readonly categorias = signal<CategoriaInduccion[]>([]);
  readonly fichas = signal<FichaInduccion[]>([]);
  readonly cargando = signal(false);
  readonly error = signal('');
  readonly mensaje = signal('');
  readonly query = new FormControl('', { nonNullable: true });
  readonly categoriaFiltro = new FormControl('todas', { nonNullable: true });
  readonly estadoFiltro = new FormControl<EstadoFiltro>('', { nonNullable: true });
  readonly pagina = signal(0);
  readonly totalPaginas = signal(0);
  readonly totalFichas = signal(0);
  readonly tamanoPagina = 24;

  readonly form = new FormGroup({
    titulo: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.maxLength(200)] }),
    bajadaResumen: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    urlManualExterno: new FormControl('', { nonNullable: true, validators: [Validators.pattern(/^$|^https?:\/\/\S+$/i)] }),
    estadoFicha: new FormControl<'Borrador' | 'Publicado'>('Borrador', { nonNullable: true, validators: [Validators.required] }),
  });
  readonly categoriaExistente = new FormControl('', { nonNullable: true });
  readonly nombreCategoriaNueva = new FormControl('', { nonNullable: true });
  readonly idsSeleccionados = signal<number[]>([]);
  readonly fichaEditando = signal<FichaInduccion | null>(null);
  readonly formularioAbierto = signal(false);
  readonly fichaPendienteEliminar = signal<FichaInduccion | null>(null);
  readonly eliminandoFicha = signal(false);
  readonly categoriasAbiertas = signal(false);
  readonly categoriaEditando = signal<number | null>(null);
  readonly nombreCategoriaEdicion = new FormControl('', { nonNullable: true });
  readonly eliminacionCategoria = signal<VistaPreviaEliminacionCategoria | null>(null);
  readonly eliminandoCategoria = signal(false);
  readonly filtroFichasCategoria = new FormControl('', { nonNullable: true });

  ngOnInit(): void {
    this.query.valueChanges.pipe(debounceTime(250), distinctUntilChanged(), takeUntilDestroyed(this.destroyRef))
      .subscribe(() => { this.pagina.set(0); this.cargarFichas(); });
    this.categoriaFiltro.valueChanges.pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => { this.pagina.set(0); this.cargarFichas(); });
    this.estadoFiltro.valueChanges.pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => { this.pagina.set(0); this.cargarFichas(); });
    this.recargar();
  }

  recargar(): void {
    this.cargarCategorias();
    this.cargarFichas();
  }

  cargarCategorias(): void {
    this.api.categorias().subscribe({ next: rows => this.categorias.set(rows), error: () => this.error.set('No fue posible cargar las categorías.') });
  }

  cargarFichas(): void {
    this.cargando.set(true); this.error.set('');
    const selected = this.categoriaFiltro.value;
    const filters: Parameters<InduccionApiService['fichas']>[0] = {
      q: this.query.value, estado: this.administracionActiva() ? (this.estadoFiltro.value || undefined) : 'Publicado',
      page: this.pagina(), size: this.tamanoPagina,
    };
    if (selected === 'sin-categoria') filters.sinCategoria = true;
    else if (selected !== 'todas') filters.categoriaId = Number(selected);
    this.api.fichas(filters).subscribe({
      next: result => { this.fichas.set(result.contenido); this.totalFichas.set(result.totalElementos); this.totalPaginas.set(result.totalPaginas); this.cargando.set(false); },
      error: () => { this.error.set('No fue posible cargar las fichas.'); this.cargando.set(false); },
    });
  }

  entrarModoAdministracion(): void {
    if (!this.administrador()) return;
    this.modoAdministracion.set(true);
    this.estadoFiltro.setValue('', { emitEvent: false });
    this.pagina.set(0);
    this.cargarFichas();
  }

  volverVistaPracticante(): void {
    this.modoAdministracion.set(false);
    this.estadoFiltro.setValue('', { emitEvent: false });
    this.formularioAbierto.set(false);
    this.categoriasAbiertas.set(false);
    this.eliminacionCategoria.set(null);
    this.pagina.set(0);
    this.cargarFichas();
  }

  abrirCrear(): void {
    this.fichaEditando.set(null); this.idsSeleccionados.set([]);
    this.form.reset({ titulo: '', bajadaResumen: '', urlManualExterno: '', estadoFicha: 'Borrador' });
    this.error.set(''); this.formularioAbierto.set(true);
  }

  abrirEditar(ficha: FichaInduccion): void {
    this.fichaEditando.set(ficha); this.idsSeleccionados.set(ficha.categorias.map(category => category.idCategoriaInduccion));
    this.form.reset({ titulo: ficha.titulo, bajadaResumen: ficha.bajadaResumen, urlManualExterno: ficha.urlManualExterno ?? '', estadoFicha: ficha.estadoFicha });
    this.error.set(''); this.formularioAbierto.set(true);
  }

  cerrarFormulario(): void { this.formularioAbierto.set(false); }

  agregarCategoriaExistente(): void {
    const id = Number(this.categoriaExistente.value);
    if (!id || this.idsSeleccionados().includes(id)) return;
    this.idsSeleccionados.update(ids => [...ids, id]); this.categoriaExistente.setValue('');
  }

  quitarCategoria(id: number): void { this.idsSeleccionados.update(ids => ids.filter(value => value !== id)); }

  crearCategoriaParaFicha(): void {
    const name = this.nombreCategoriaNueva.value.trim();
    if (!name) return;
    this.api.crearCategoria(name).subscribe({
      next: result => {
        this.cargarCategorias();
        this.idsSeleccionados.update(ids => ids.includes(result.categoria.idCategoriaInduccion) ? ids : [...ids, result.categoria.idCategoriaInduccion]);
        this.nombreCategoriaNueva.setValue('');
        this.mensaje.set(result.creada ? 'Categoría creada y agregada a la ficha.' : 'Se agregó la categoría existente.');
      },
      error: err => this.error.set(this.errorDe(err, 'No fue posible crear la categoría.')),
    });
  }

  guardarFicha(): void {
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    const values = this.form.getRawValue();
    const request: FichaRequest = {
      ...values, bajadaResumen: values.bajadaResumen.trim(), titulo: values.titulo.trim(),
      categoriaIds: this.idsSeleccionados(), urlManualExterno: values.urlManualExterno.trim() || null,
    };
    const editing = this.fichaEditando();
    const action = editing ? this.api.editarFicha(editing.idFicha, request) : this.api.crearFicha(request);
    action.subscribe({
      next: () => { this.formularioAbierto.set(false); this.mensaje.set(editing ? 'Ficha actualizada.' : 'Ficha creada.'); this.cargarCategorias(); this.cargarFichas(); },
      error: err => this.error.set(this.errorDe(err, 'No fue posible guardar la ficha.')),
    });
  }

  cambiarEstado(ficha: FichaInduccion): void {
    const estadoFicha = ficha.estadoFicha === 'Publicado' ? 'Borrador' : 'Publicado';
    this.api.cambiarEstado(ficha.idFicha, estadoFicha).subscribe({ next: () => this.cargarFichas(), error: err => this.error.set(this.errorDe(err, 'No fue posible cambiar el estado.')) });
  }

  eliminarFicha(ficha: FichaInduccion): void {
    this.fichaPendienteEliminar.set(ficha);
  }

  cancelarEliminacionFicha(): void {
    if (this.eliminandoFicha()) return;
    this.fichaPendienteEliminar.set(null);
  }

  confirmarEliminacionFicha(): void {
    const ficha = this.fichaPendienteEliminar();
    if (!ficha || this.eliminandoFicha()) return;
    this.eliminandoFicha.set(true);
    this.api.eliminarFicha(ficha.idFicha).subscribe({
      next: () => {
        this.eliminandoFicha.set(false);
        this.fichaPendienteEliminar.set(null);
        this.mensaje.set('Ficha eliminada.');
        this.cargarFichas();
      },
      error: err => {
        this.eliminandoFicha.set(false);
        this.fichaPendienteEliminar.set(null);
        this.error.set(this.errorDe(err, 'No fue posible eliminar la ficha.'));
      },
    });
  }

  abrirCategorias(): void { this.categoriasAbiertas.set(true); this.categoriaEditando.set(null); this.cargarCategorias(); }
  iniciarRenombre(category: CategoriaInduccion): void { this.categoriaEditando.set(category.idCategoriaInduccion); this.nombreCategoriaEdicion.setValue(category.nombreCategoria); }
  cancelarRenombre(): void { this.categoriaEditando.set(null); }

  guardarRenombre(category: CategoriaInduccion): void {
    const name = this.nombreCategoriaEdicion.value.trim(); if (!name) return;
    this.api.renombrarCategoria(category.idCategoriaInduccion, name).subscribe({
      next: () => { this.categoriaEditando.set(null); this.cargarCategorias(); this.cargarFichas(); this.mensaje.set('Nombre de categoría actualizado.'); },
      error: err => this.error.set(this.errorDe(err, 'No fue posible cambiar el nombre.')),
    });
  }

  prepararEliminacionCategoria(category: CategoriaInduccion): void {
    this.filtroFichasCategoria.setValue('');
    this.api.vistaPreviaEliminarCategoria(category.idCategoriaInduccion).subscribe({
      next: preview => this.eliminacionCategoria.set(preview),
      error: err => this.error.set(this.errorDe(err, 'No fue posible cargar las fichas asociadas.')),
    });
  }

  confirmarEliminacionCategoria(): void {
    const preview = this.eliminacionCategoria(); if (!preview) return;
    this.eliminandoCategoria.set(true);
    this.api.eliminarCategoria(preview.categoria.idCategoriaInduccion, preview.revision).subscribe({
      next: result => {
        this.eliminandoCategoria.set(false); this.eliminacionCategoria.set(null);
        this.cargarCategorias(); this.cargarFichas();
        this.mensaje.set(`Categoría eliminada; se quitaron ${result.asociacionesEliminadas} asociaciones. Las demás categorías de las fichas se conservaron.`);
      },
      error: err => {
        this.eliminandoCategoria.set(false);
        if (err instanceof HttpErrorResponse && err.status === 412) {
          this.eliminacionCategoria.set(null);
          this.error.set('Las fichas o sus categorías cambiaron mientras revisaba. Vuelva a abrir la confirmación para revisar la lista actualizada.');
        } else this.error.set(this.errorDe(err, 'No fue posible eliminar la categoría.'));
      },
    });
  }

  cambiarPagina(delta: number): void {
    const next = this.pagina() + delta;
    if (next < 0 || next >= this.totalPaginas()) return;
    this.pagina.set(next); this.cargarFichas();
  }

  nombreCategoria(id: number): string { return this.categorias().find(item => item.idCategoriaInduccion === id)?.nombreCategoria ?? 'Categoría'; }
  nombresCategorias(categories: CategoriaInduccion[]): string { return categories.map(item => item.nombreCategoria).join(', '); }
  fichasFiltradas(preview: VistaPreviaEliminacionCategoria) {
    const query = this.filtroFichasCategoria.value.trim().toLocaleLowerCase();
    return query ? preview.fichas.filter(ficha =>
      ficha.titulo.toLocaleLowerCase().includes(query) || this.nombresCategorias(ficha.categorias).toLocaleLowerCase().includes(query)) : preview.fichas;
  }

  private errorDe(error: unknown, fallback: string): string {
    if (error instanceof HttpErrorResponse && error.status === 409) return error.error?.detail ?? 'Ya existe una categoría con ese nombre.';
    if (error instanceof HttpErrorResponse && error.status === 412) return error.error?.detail ?? 'Los datos cambiaron; vuelva a revisar antes de confirmar.';
    if (error instanceof HttpErrorResponse && error.status === 400) return error.error?.detail ?? 'Revise los datos ingresados.';
    return fallback;
  }
}
