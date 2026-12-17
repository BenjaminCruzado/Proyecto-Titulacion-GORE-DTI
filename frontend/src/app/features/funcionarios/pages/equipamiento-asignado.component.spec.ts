import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { FuncionarioApiService } from '../services/funcionario-api.service';
import { AuthService } from '../../../core/auth/auth.service';
import { EquipamientoAsignadoComponent } from './equipamiento-asignado.component';
import { AsignacionApiService } from '../../activos/services/asignacion-api.service';
import { BodegaApiService } from '../../bodega/services/bodega-api.service';

describe('EquipamientoAsignadoComponent', () => {
  const api = {
    obtenerFuncionario: vi.fn(() => of({ unidad: { nombre: 'DTI' } })),
    obtenerEquipamiento: vi.fn(),
    historialEquipamiento: vi.fn(() => of({ contenido: [], pagina: 0, tamanio: 20, totalElementos: 0, totalPaginas: 0 })),
  };

  beforeEach(() => {
    api.obtenerEquipamiento.mockReset();
    TestBed.configureTestingModule({
      imports: [EquipamientoAsignadoComponent],
      providers: [{ provide: FuncionarioApiService, useValue: api }, provideRouter([]),
        { provide: AsignacionApiService, useValue: { asignables: vi.fn(() => of({ contenido: [] })), asignar: vi.fn(() => of({})), devolver: vi.fn(() => of({})), listarVigentes: vi.fn(() => of({ contenido: [] })) } },
        { provide: BodegaApiService, useValue: { catalogos: vi.fn(() => of({ ubicaciones: [] })), operar: vi.fn(() => of({})) } }],
    });
  });

  it('muestra guion cuando la observación es nula, vacía o solo espacios', () => {
    const fixture = TestBed.createComponent(EquipamientoAsignadoComponent);
    const component = fixture.componentInstance;

    expect(component.observacionVisible(null)).toBe('—');
    expect(component.observacionVisible('')).toBe('—');
    expect(component.observacionVisible('   \t  ')).toBe('—');

    fixture.destroy();
  });

  it('mantiene el contenido de la observación cuando existe', () => {
    const fixture = TestBed.createComponent(EquipamientoAsignadoComponent);

    expect(fixture.componentInstance.observacionVisible('Equipo entregado')).toBe('Equipo entregado');

    fixture.destroy();
  });

  it('reserva la consulta del historial de activos a PersonalDTI', () => {
    const fixture = TestBed.createComponent(EquipamientoAsignadoComponent);
    const component = fixture.componentInstance;
    const auth = TestBed.inject(AuthService);

    expect(component.puedeConsultarHistorial()).toBe(false);
    auth.usuario.set({ idFuncionario: 1, correoInstitucional: 'dti@gore.cl', nombre: 'Persona', rol: 'PersonalDTI' });
    expect(component.puedeConsultarHistorial()).toBe(true);

    fixture.destroy();
  });

  it('muestra la marca, familia y modelo específico cuando están disponibles', () => {
    api.obtenerEquipamiento.mockReturnValue(of(equipamientoConProcesador('13700K')));
    const fixture = TestBed.createComponent(EquipamientoAsignadoComponent);
    fixture.componentRef.setInput('funcionarioId', 29);
    fixture.detectChanges();
    abrirModalEspecificaciones(fixture);
    fixture.detectChanges();

    const modal = fixture.nativeElement.querySelector('[role="dialog"]') as HTMLElement | null;
    expect(modal).not.toBeNull();
    expect(modal?.textContent).toContain('Especificaciones técnicas');
    expect(modal?.querySelector('.technical-processor')?.textContent).toContain('Intel Core i7 13700K');

    fixture.destroy();
  });

  it('omite la línea de modelo específico cuando es null y conserva la familia', () => {
    api.obtenerEquipamiento.mockReturnValue(of(equipamientoConProcesador(null)));
    const fixture = TestBed.createComponent(EquipamientoAsignadoComponent);
    fixture.componentRef.setInput('funcionarioId', 29);
    fixture.detectChanges();
    abrirModalEspecificaciones(fixture);
    fixture.detectChanges();

    const modal = fixture.nativeElement.querySelector('[role="dialog"]') as HTMLElement | null;
    expect(modal).not.toBeNull();
    const procesador = modal?.querySelector('.technical-processor');
    expect(procesador?.textContent).toContain('Intel Core i7');
    expect(procesador?.textContent).not.toContain('null');
    expect(procesador?.textContent).not.toContain('undefined');
    expect(modal?.textContent).not.toContain('Modelo específico del procesador');
    expect(procesador?.querySelector('dd')?.textContent?.trim()).toBe('Intel Core i7');

    fixture.destroy();
  });
});

function abrirModalEspecificaciones(fixture: { nativeElement: HTMLElement }): void {
  const boton = Array.from(fixture.nativeElement.querySelectorAll('button'))
    .find((element) => (element.textContent as string).trim() === 'Especificaciones') as HTMLButtonElement | undefined;
  expect(boton).toBeDefined();
  boton?.click();
}

function equipamientoConProcesador(modeloEspecificoProcesador: string | null) {
  return {
    funcionarioId: 29,
    equiposPrincipales: [{
      idActivo: 7,
      idAsignacion: 2,
      identificadorVisual: null,
      tipoEquipo: 'Notebook',
      requiereDetalleComputador: true,
      categoria: 'Principal',
      marca: 'Dell',
      modelo: 'Latitude',
      numeroSerie: 'ABC-7',
      estadoOperativo: 'Asignado',
      fechaIngreso: '2025-01-01',
      fechaEntrega: '2025-01-01T09:00:00Z',
      ubicacionBodega: null,
      detalleComputador: {
        marcaProcesador: 'Intel',
        modeloFamiliaProcesador: 'Core i7',
        modeloEspecificoProcesador,
        memoriaRamGb: 16,
        almacenamientoDisco: 512,
        sistemaOperativo: null,
        versionSo: null,
        antivirus: null,
      },
      interfacesRed: [],
    }],
    accesorios: [],
    registrosPendientesRevision: 0,
  };
}
