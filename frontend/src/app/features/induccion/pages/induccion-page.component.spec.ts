import { signal, WritableSignal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { AuthService } from '../../../core/auth/auth.service';
import { CategoriaInduccion, FichaInduccion, PaginaFichasInduccion } from '../models/induccion.model';
import { InduccionApiService } from '../services/induccion-api.service';
import { InduccionPageComponent } from './induccion-page.component';

describe('InduccionPageComponent', () => {
  let fixture: ComponentFixture<InduccionPageComponent>;
  let component: InduccionPageComponent;
  let authUser: WritableSignal<{ rol: string; nombre: string }>;
  let api: {
    categorias: ReturnType<typeof vi.fn>;
    fichas: ReturnType<typeof vi.fn>;
    crearCategoria: ReturnType<typeof vi.fn>;
    crearFicha: ReturnType<typeof vi.fn>;
    editarFicha: ReturnType<typeof vi.fn>;
    cambiarEstado: ReturnType<typeof vi.fn>;
    eliminarFicha: ReturnType<typeof vi.fn>;
    renombrarCategoria: ReturnType<typeof vi.fn>;
    vistaPreviaEliminarCategoria: ReturnType<typeof vi.fn>;
    eliminarCategoria: ReturnType<typeof vi.fn>;
  };
  const categories: CategoriaInduccion[] = [
    { idCategoriaInduccion: 1, nombreCategoria: 'Correo', descripcion: null },
    { idCategoriaInduccion: 2, nombreCategoria: 'Accesos', descripcion: null },
  ];
  const page: PaginaFichasInduccion = { contenido: [], pagina: 0, tamano: 24, totalElementos: 0, totalPaginas: 0 };

  beforeEach(async () => {
    authUser = signal({ rol: 'PersonalDTI', nombre: 'DTI' });
    api = {
      categorias: vi.fn(() => of(categories)), fichas: vi.fn(() => of(page)),
      crearCategoria: vi.fn((name: string) => of({ categoria: { idCategoriaInduccion: 3, nombreCategoria: name, descripcion: null }, creada: true })),
      crearFicha: vi.fn(() => of({} as FichaInduccion)), editarFicha: vi.fn(() => of({} as FichaInduccion)),
      cambiarEstado: vi.fn(() => of({} as FichaInduccion)), eliminarFicha: vi.fn(() => of(void 0)),
      renombrarCategoria: vi.fn(() => of(categories[0])), vistaPreviaEliminarCategoria: vi.fn(() => of({})),
      eliminarCategoria: vi.fn(() => of({})),
    };
    await TestBed.configureTestingModule({
      imports: [InduccionPageComponent],
      providers: [
        { provide: InduccionApiService, useValue: api },
        { provide: AuthService, useValue: { usuario: authUser } },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(InduccionPageComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('starts administrators in the practitioner presentation with published fichas only', () => {
    expect(component.administracionActiva()).toBe(false);
    expect(api.fichas.mock.calls.at(-1)?.[0].estado).toBe('Publicado');
    const buttons = Array.from(fixture.nativeElement.querySelectorAll('button')) as HTMLButtonElement[];
    const labels = buttons.map(button => button.textContent?.trim());
    expect(labels).toContain('Administrar contenido');
    expect(labels).not.toContain('Agregar ficha');
    expect(labels).not.toContain('Administrar categorías');
    expect(fixture.nativeElement.querySelector('[aria-label="Filtrar por estado"]')).toBeNull();
  });

  it('switches to administration and back to the published read view', () => {
    const button = (label: string) => (Array.from(fixture.nativeElement.querySelectorAll('button')) as HTMLButtonElement[])
      .find(item => item.textContent?.trim() === label)!;

    button('Administrar contenido').click();
    fixture.detectChanges();
    expect(component.administracionActiva()).toBe(true);
    expect(api.fichas.mock.calls.at(-1)?.[0].estado).toBeUndefined();
    expect(fixture.nativeElement.querySelector('[aria-label="Filtrar por estado"]')).not.toBeNull();
    expect(fixture.nativeElement.textContent).toContain('Agregar ficha');
    expect(fixture.nativeElement.textContent).toContain('Administrar categorías');

    button('Volver a vista de practicante').click();
    fixture.detectChanges();
    expect(component.administracionActiva()).toBe(false);
    expect(api.fichas.mock.calls.at(-1)?.[0].estado).toBe('Publicado');
    expect(fixture.nativeElement.querySelector('[aria-label="Filtrar por estado"]')).toBeNull();
  });

  it('keeps practitioners in read-only mode without an administration button', () => {
    authUser.set({ rol: 'Practicante', nombre: 'Practicante' });
    fixture.detectChanges();
    component.cargarFichas();

    expect(component.administracionActiva()).toBe(false);
    expect(api.fichas.mock.calls.at(-1)?.[0].estado).toBe('Publicado');
    expect(fixture.nativeElement.textContent).not.toContain('Administrar contenido');
    expect(fixture.nativeElement.textContent).not.toContain('Agregar ficha');
    expect(fixture.nativeElement.textContent).not.toContain('Administrar categorías');
  });

  it('selects multiple categories, creates one from the selector, and allows removing individual selections', () => {
    component.abrirCrear();
    component.categoriaExistente.setValue('1'); component.agregarCategoriaExistente();
    component.categoriaExistente.setValue('2'); component.agregarCategoriaExistente();
    component.nombreCategoriaNueva.setValue('Procedimientos'); component.crearCategoriaParaFicha();
    component.quitarCategoria(1);

    expect(component.idsSeleccionados()).toEqual([2, 3]);
    expect(api.crearCategoria).toHaveBeenCalledWith('Procedimientos');
  });

  it('allows saving a ficha without any category', () => {
    component.abrirCrear();
    component.form.controls.titulo.setValue('Guía general');
    component.form.controls.bajadaResumen.setValue('Descripción breve');
    component.guardarFicha();

    expect(api.crearFicha).toHaveBeenCalledWith(expect.objectContaining({
      titulo: 'Guía general', bajadaResumen: 'Descripción breve', categoriaIds: [],
    }));
  });

  it('asks for confirmation in an in-app modal before deleting a ficha', () => {
    const ficha: FichaInduccion = {
      idFicha: 42, titulo: 'Guía de prueba', bajadaResumen: 'Resumen', categorias: [],
      urlManualExterno: null, estadoFicha: 'Publicado', fechaCreacion: '2026-01-01', fechaUltimaModificacion: null,
    };

    component.entrarModoAdministracion();
    component.eliminarFicha(ficha);
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('[role="alertdialog"]')?.textContent).toContain('Guía de prueba');
    expect(api.eliminarFicha).not.toHaveBeenCalled();

    const buttons = Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('button')) as HTMLButtonElement[];
    const confirm = buttons.find(button => button.textContent?.trim() === 'Eliminar ficha')!;
    confirm.click();
    fixture.detectChanges();

    expect(api.eliminarFicha).toHaveBeenCalledWith(42);
    expect(component.fichaPendienteEliminar()).toBeNull();
  });

  it('closes the ficha deletion confirmation without deleting when cancelled', () => {
    const ficha: FichaInduccion = {
      idFicha: 43, titulo: 'Otra guía', bajadaResumen: 'Resumen', categorias: [],
      urlManualExterno: null, estadoFicha: 'Publicado', fechaCreacion: '2026-01-01', fechaUltimaModificacion: null,
    };

    component.entrarModoAdministracion();
    component.eliminarFicha(ficha);
    fixture.detectChanges();
    const buttons = Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('button')) as HTMLButtonElement[];
    const cancel = buttons.find(button => button.textContent?.trim() === 'Cancelar')!;
    cancel.click();
    fixture.detectChanges();

    expect(api.eliminarFicha).not.toHaveBeenCalled();
    expect(fixture.nativeElement.querySelector('[role="alertdialog"]')).toBeNull();
  });

  it('filters the category deletion review list by ficha title and preserved categories', () => {
    const preview = {
      categoria: categories[0], revision: 'revision', fichas: [
        { idFicha: 1, titulo: 'Cuenta institucional', categorias: [categories[1]], fechaUltimaModificacion: null },
        { idFicha: 2, titulo: 'Normas internas', categorias: [], fechaUltimaModificacion: null },
      ],
    };
    component.filtroFichasCategoria.setValue('accesos');

    expect(component.fichasFiltradas(preview).map(ficha => ficha.idFicha)).toEqual([1]);
    component.filtroFichasCategoria.setValue('normas');
    expect(component.fichasFiltradas(preview).map(ficha => ficha.idFicha)).toEqual([2]);
  });
});
