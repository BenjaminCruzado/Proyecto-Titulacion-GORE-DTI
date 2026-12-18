import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { AsignacionApiService } from '../services/asignacion-api.service';
import { FuncionarioApiService } from '../../funcionarios/services/funcionario-api.service';
import { BodegaApiService } from '../../bodega/services/bodega-api.service';
import { AsignacionDialogComponent } from './asignacion-dialog.component';

describe('AsignacionDialogComponent', () => {
  const api = { asignables: vi.fn(), asignar: vi.fn(), devolver: vi.fn(), listarVigentes: vi.fn() };
  const funcionariosApi = { buscarFuncionarios: vi.fn() };
  const bodegaApi = { catalogos: vi.fn(), operar: vi.fn(), candidatosIngreso: vi.fn() };

  beforeEach(() => {
    api.asignables.mockReset().mockReturnValue(of({ contenido: [], pagina: 0, tamano: 100, totalElementos: 0, totalPaginas: 0 }));
    api.asignar.mockReset().mockReturnValue(of({})); api.devolver.mockReset().mockReturnValue(of({}));
    funcionariosApi.buscarFuncionarios.mockReset().mockReturnValue(of({ contenido: [] }));
    bodegaApi.catalogos.mockReset().mockReturnValue(of({ ubicaciones: [{ id: 1, nombre: 'Bodega DTI', descripcion: null }] }));
    bodegaApi.operar.mockReset().mockReturnValue(of({}));
    bodegaApi.candidatosIngreso.mockReset().mockReturnValue(of([{ idActivo: 12, identificadorVisual: null, tipoEquipo: 'Mouse', marca: 'Marca', modelo: 'M1', numeroSerie: null, estadoOperativo: 'Asignado', asignado: true, funcionarioActual: 'Ana', asignacionConsistente: true }]));
    TestBed.configureTestingModule({ imports: [AsignacionDialogComponent], providers: [
      { provide: AsignacionApiService, useValue: api },
      { provide: FuncionarioApiService, useValue: funcionariosApi },
      { provide: BodegaApiService, useValue: bodegaApi },
    ] });
  });

  it.each(['Principal', 'Accesorio'] as const)('asigna un activo %s disponible al funcionario seleccionado', categoria => {
    const fixture = TestBed.createComponent(AsignacionDialogComponent);
    const activo = { idActivo: 12, tipoEquipo: categoria === 'Accesorio' ? 'Mouse' : 'Notebook', categoriaEquipo: categoria,
      marca: 'Marca', modelo: 'Modelo', numeroSerie: 'S-12', identificadorVisual: null } as any;
    fixture.componentRef.setInput('modo', 'asignar'); fixture.componentRef.setInput('funcionarioId', 7);
    fixture.componentRef.setInput('activo', activo); fixture.detectChanges();
    fixture.componentInstance.confirmarAsignacion();
    expect(api.asignar).toHaveBeenCalledWith(7, 12);
    fixture.destroy();
  });

  it('no muestra el ID del activo en los resultados de selección', () => {
    const fixture = TestBed.createComponent(AsignacionDialogComponent);
    fixture.componentRef.setInput('modo', 'asignar'); fixture.componentRef.setInput('funcionarioId', 7);
    fixture.detectChanges();
    fixture.componentInstance.activos.set([{ idActivo: 12, tipoEquipo: 'Mouse', categoriaEquipo: 'Accesorio',
      marca: 'Marca', modelo: 'Modelo', numeroSerie: 'S-12', identificadorVisual: null } as any]);
    fixture.detectChanges();

    const opcion = fixture.nativeElement.querySelector('[aria-label="Activos disponibles"] button') as HTMLButtonElement;
    expect(opcion.textContent).not.toContain('ID 12');
    expect(opcion.textContent).toContain('Accesorio');
    expect(opcion.textContent).toContain('S/N S-12');
    fixture.destroy();
  });

  it('solo mantiene funcionarios Activos en los resultados de selección', () => {
    vi.useFakeTimers();
    funcionariosApi.buscarFuncionarios.mockReturnValue(of({ contenido: [
      { id: 1, estadoOperativo: 'Activo', nombreCompleto: 'Persona Activa', rut: '11111111-1', cargo: 'Profesional' },
      { id: 2, estadoOperativo: 'Pendiente', nombreCompleto: 'Persona Pendiente', rut: '22222222-2', cargo: 'Profesional' },
      { id: 3, estadoOperativo: 'Desactivado', nombreCompleto: 'Persona Desactivada', rut: '33333333-3', cargo: 'Profesional' },
    ] }));
    const fixture = TestBed.createComponent(AsignacionDialogComponent);
    fixture.componentRef.setInput('modo', 'asignar'); fixture.detectChanges();
    fixture.componentInstance.buscarFuncionario({ target: { value: 'Persona' } } as unknown as Event);
    vi.advanceTimersByTime(300);
    expect(fixture.componentInstance.funcionarios().map(f => f.estadoOperativo)).toEqual(['Activo']);
    fixture.destroy(); vi.useRealTimers();
  });

  it('no envía la devolución si falta el motivo', () => {
    const fixture = TestBed.createComponent(AsignacionDialogComponent);
    fixture.componentRef.setInput('modo', 'devolver');
    fixture.componentRef.setInput('asignacion', { idAsignacion: 40, idActivo: 12, tipoEquipo: 'Mouse', marca: 'Marca', modelo: 'M1', categoriaEquipo: 'Accesorio', funcionario: 'Ana' });
    fixture.detectChanges(); fixture.componentInstance.guardarDevolucion();
    expect(api.devolver).not.toHaveBeenCalled();
    fixture.destroy();
  });

  it('devuelve a stock con motivo libre y destino explícito', () => {
    const fixture = TestBed.createComponent(AsignacionDialogComponent);
    fixture.componentRef.setInput('modo', 'devolver');
    fixture.componentRef.setInput('asignacion', { idAsignacion: 40, idActivo: 12, tipoEquipo: 'Mouse', marca: 'Marca', modelo: 'M1', categoriaEquipo: 'Accesorio', funcionario: 'Ana' });
    fixture.detectChanges(); fixture.componentInstance.motivo = 'Cambio de dependencia'; fixture.componentInstance.destino = 'STOCK';
    fixture.componentInstance.guardarDevolucion();
    expect(api.devolver).toHaveBeenCalledWith(40, { motivo: 'Cambio de dependencia', destino: 'STOCK', observacion: 'Devolución a stock operativo desde RF-ACT-03.' });
    fixture.destroy();
  });

  it('dirige el envío a Bodega DTI al formulario de ingreso existente, sin llamar una devolución paralela', () => {
    const fixture = TestBed.createComponent(AsignacionDialogComponent);
    fixture.componentRef.setInput('modo', 'devolver');
    fixture.componentRef.setInput('asignacion', { idAsignacion: 40, idActivo: 12, tipoEquipo: 'Mouse', marca: 'Marca', modelo: 'M1', categoriaEquipo: 'Accesorio', funcionario: 'Ana' });
    fixture.detectChanges(); fixture.componentInstance.motivo = 'Falla reportada'; fixture.componentInstance.destino = 'BODEGA_DTI';
    fixture.componentInstance.guardarDevolucion(); fixture.detectChanges();
    expect(fixture.componentInstance.delegandoBodega()).toBe(true);
    expect(api.devolver).not.toHaveBeenCalled();
    expect(bodegaApi.catalogos).toHaveBeenCalled();
    fixture.destroy();
  });
});
