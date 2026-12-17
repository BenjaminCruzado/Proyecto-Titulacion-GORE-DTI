import { TestBed } from '@angular/core/testing';
import { signal } from '@angular/core';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { FuncionarioApiService } from '../services/funcionario-api.service';
import { FuncionariosPageComponent } from './funcionarios-page.component';
import { AuthService } from '../../../core/auth/auth.service';
import { vi } from 'vitest';

describe('FuncionariosPageComponent: presentación de piso', () => {
  beforeEach(() => TestBed.configureTestingModule({
    imports: [FuncionariosPageComponent],
    providers: [provideRouter([]), { provide: AuthService, useValue: { usuario: signal({ rol: 'PersonalDTI' }) } }, { provide: FuncionarioApiService, useValue: {
      buscarFuncionarios: () => of({ contenido: [], pagina: 0, tamano: 20, totalElementos: 0, totalPaginas: 0 }),
      listarUnidades: () => of([]),
      listarHijas: () => of([]),
    } }],
  }));

  it('muestra Oficina de Partes, pisos canónicos y compatibilidad con Piso N histórico', () => {
    const fixture = TestBed.createComponent(FuncionariosPageComponent);
    fixture.detectChanges();
    const componente = fixture.componentInstance;
    expect(componente.ubicacionVisible('0')).toBe('OP');
    expect(componente.ubicacionVisible('3')).toBe('3');
    expect(componente.ubicacionVisible('Piso 10')).toBe('10');
    expect(componente.ubicacionVisible(null)).toBe('—');
    fixture.destroy();
  });

  it('inicia sin filtros y Limpiar filtros restaura la consulta completa', () => {
    const fixture = TestBed.createComponent(FuncionariosPageComponent);
    const api = TestBed.inject(FuncionarioApiService);
    const root = { idUnidad: 15, nombre: 'División', tipoNivel: 'División', sigla: null, idUnidadPadre: null };
    vi.spyOn(api, 'listarUnidades').mockReturnValue(of([root]));
    const buscar = vi.spyOn(api, 'buscarFuncionarios');
    fixture.detectChanges();
    const componente = fixture.componentInstance;
    const input = fixture.nativeElement.querySelector('.search-field input') as HTMLInputElement;
    const categoria = fixture.nativeElement.querySelector('.category-field select') as HTMLSelectElement;

    expect(input.value).toBe('');
    expect(categoria.value).toBe('');
    expect(fixture.nativeElement.querySelectorAll('.unit-select').length).toBe(1);
    expect(fixture.nativeElement.querySelector('.search-label-heading button')).toBeNull();

    componente.seleccionarCategoria('DIVISIONES');
    fixture.detectChanges();
    componente.seleccionarNivel(0, '15');
    input.value = 'Andrea';
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.search-label-heading button')?.textContent.trim()).toBe('Limpiar filtros');

    (fixture.nativeElement.querySelector('.search-label-heading button') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(input.value).toBe('');
    expect(categoria.value).toBe('');
    expect(componente.categoria()).toBeNull();
    expect(componente.unidadSeleccionada()).toBeNull();
    expect(componente.niveles()).toEqual([]);
    expect(fixture.nativeElement.querySelectorAll('.unit-select').length).toBe(1);
    expect(fixture.nativeElement.querySelector('.search-label-heading button')).toBeNull();
    expect(fixture.nativeElement.querySelector('.active-filter')).toBeNull();
    expect(buscar.mock.calls.at(-1)?.[0]).toMatchObject({ q: '', unidadId: null, page: 0 });
    fixture.destroy();
  });

  it('mantiene disponible el directorio para el rol Practicante', () => {
    const fixture = TestBed.createComponent(FuncionariosPageComponent);
    const auth = TestBed.inject(AuthService) as unknown as { usuario: ReturnType<typeof signal> };
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('main.directory')).not.toBeNull();
    auth.usuario.set({ rol: 'Practicante' });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('main.directory')).not.toBeNull();
    fixture.destroy();
  });

  it('recorre cualquier cantidad de niveles y filtra por el ID de la unidad elegida', () => {
    const fixture = TestBed.createComponent(FuncionariosPageComponent);
    const api = TestBed.inject(FuncionarioApiService);
    const root = { idUnidad: 5, nombre: 'División', tipoNivel: 'División', sigla: null, idUnidadPadre: null };
    const child = { idUnidad: 6, nombre: 'Departamento', tipoNivel: 'Departamento', sigla: null, idUnidadPadre: 5 };
    const leaf = { idUnidad: 7, nombre: 'Unidad', tipoNivel: 'Unidad', sigla: null, idUnidadPadre: 6 };
    vi.spyOn(api, 'listarUnidades').mockReturnValue(of([root]));
    vi.spyOn(api, 'listarHijas').mockImplementation((id) => of(id === 5 ? [child] : id === 6 ? [leaf] : []));
    const buscar = vi.spyOn(api, 'buscarFuncionarios');
    fixture.detectChanges();
    const componente = fixture.componentInstance;
    expect(fixture.nativeElement.querySelector('.directory-filter-card').getAttribute('aria-label')).toBe('Filtros del directorio');
    const initialControls = fixture.nativeElement.querySelector('.filter-controls').children as HTMLCollection;
    expect(Array.from(initialControls).map((item) => item.className)).toEqual([
      'search-field', 'unit-select category-field', 'unit-slot-placeholder', 'unit-slot-placeholder',
    ]);

    componente.seleccionarCategoria('DIVISIONES');
    fixture.detectChanges();
    const twoDropdownSlots = fixture.nativeElement.querySelector('.filter-controls').children as HTMLCollection;
    expect(twoDropdownSlots.length).toBe(4);
    expect(Array.from(twoDropdownSlots).map((slot) => slot.className)).toEqual([
      'search-field', 'unit-select category-field', 'unit-select', 'unit-slot-placeholder',
    ]);
    componente.seleccionarNivel(0, '5');
    expect(componente.niveles().length).toBe(2);
    fixture.detectChanges();
    const threeSlots = fixture.nativeElement.querySelector('.filter-controls').children as HTMLCollection;
    expect(threeSlots.length).toBe(4);
    expect(Array.from(threeSlots).map((slot) => slot.className)).toEqual([
      'search-field', 'unit-select category-field', 'unit-select', 'unit-select',
    ]);
    componente.seleccionarNivel(1, '6');
    expect(componente.niveles().length).toBe(3);
    fixture.detectChanges();
    const slots = fixture.nativeElement.querySelector('.filter-controls').children as HTMLCollection;
    expect(slots.length).toBe(5);
    expect(Array.from(slots).slice(0, 4).map((slot) => slot.className)).toEqual([
      'search-field', 'unit-select category-field', 'unit-select', 'unit-select',
    ]);
    expect(buscar.mock.calls.at(-1)?.[0].unidadId).toBe(6);

    componente.seleccionarNivel(0, '');
    expect(componente.niveles().length).toBe(1);
    expect(componente.unidadSeleccionada()).toBeNull();
    fixture.destroy();
  });

  it('no carga ni muestra niveles dependientes para la categoría Otros', () => {
    const fixture = TestBed.createComponent(FuncionariosPageComponent);
    const api = TestBed.inject(FuncionarioApiService);
    const other = { idUnidad: 55, nombre: 'Consejo Regional', tipoNivel: 'Consejo Regional', sigla: null, idUnidadPadre: null };
    const listarUnidades = vi.spyOn(api, 'listarUnidades').mockReturnValue(of([other]));
    const listarHijas = vi.spyOn(api, 'listarHijas').mockReturnValue(of([
      { idUnidad: 56, nombre: 'Secretaría Ejecutiva', tipoNivel: 'Secretaría Ejecutiva del Consejo Regional', sigla: null, idUnidadPadre: 55 },
    ]));
    fixture.detectChanges();
    const componente = fixture.componentInstance;
    componente.seleccionarCategoria('OTRAS');
    fixture.detectChanges();
    componente.seleccionarNivel(0, '55');
    fixture.detectChanges();

    expect(listarUnidades).toHaveBeenCalledWith('OTRAS');
    expect(listarHijas).not.toHaveBeenCalled();
    expect(fixture.nativeElement.querySelectorAll('.unit-select').length).toBe(2);
    expect(fixture.nativeElement.textContent).not.toContain('Nivel dependiente');
    fixture.destroy();
  });

  it('usa Unidad de Control como raíz seleccionada y muestra sus hijas sin repetir el selector raíz', () => {
    const fixture = TestBed.createComponent(FuncionariosPageComponent);
    const api = TestBed.inject(FuncionarioApiService);
    const control = { idUnidad: 45, nombre: 'Unidad de Control', tipoNivel: 'Unidad de Control', sigla: null, idUnidadPadre: null };
    const child = { idUnidad: 46, nombre: 'Auditoría', tipoNivel: 'Unidad', sigla: null, idUnidadPadre: 45 };
    const grandchild = { idUnidad: 47, nombre: 'Auditoría Interna', tipoNivel: 'Sección', sigla: null, idUnidadPadre: 46 };
    vi.spyOn(api, 'listarUnidades').mockReturnValue(of([control]));
    vi.spyOn(api, 'listarHijas').mockImplementation((id) => of(id === 45 ? [child] : id === 46 ? [grandchild] : []));
    const buscar = vi.spyOn(api, 'buscarFuncionarios');
    fixture.detectChanges();
    const componente = fixture.componentInstance;

    componente.seleccionarCategoria('UNIDAD_CONTROL');
    fixture.detectChanges();
    const labelNodes = fixture.nativeElement.querySelectorAll('.filter-controls>label>span:first-child') as NodeListOf<Element>;
    const labels = Array.from(labelNodes).map((item) => item.textContent?.trim());
    expect(labels).toEqual(['Buscar funcionarioLimpiar filtros', 'Categoría organizacional', 'Nivel dependiente 1']);
    expect(componente.unidadSeleccionada()?.idUnidad).toBe(45);
    expect(buscar.mock.calls.at(-1)?.[0].unidadId).toBe(45);

    componente.seleccionarNivel(1, '46');
    expect(buscar.mock.calls.at(-1)?.[0].unidadId).toBe(46);
    componente.seleccionarNivel(1, '');
    expect(buscar.mock.calls.at(-1)?.[0].unidadId).toBe(45);
    fixture.destroy();
  });
});
