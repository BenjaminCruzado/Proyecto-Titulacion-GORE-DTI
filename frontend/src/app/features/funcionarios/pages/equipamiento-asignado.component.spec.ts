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

  it('muestra equipo principal, tipo, marca, modelo, etiqueta y número de serie', () => {
    const equipamiento: any = equipamientoConProcesador('13700K', 'INV-TEST-007');
    equipamiento.accesorios.push({
      ...equipamiento.equiposPrincipales[0],
      idActivo: 8,
      tipoEquipo: 'Mouse',
      categoria: 'Accesorio',
      marca: 'Logitech',
      modelo: 'M100',
      identificadorVisual: 'INV-TEST-008',
      numeroSerie: null,
      requiereDetalleComputador: false,
      detalleComputador: null,
      interfacesRed: [],
    });
    api.obtenerEquipamiento.mockReturnValue(of(equipamiento));
    const fixture = TestBed.createComponent(EquipamientoAsignadoComponent);
    fixture.componentRef.setInput('funcionarioId', 29);
    fixture.detectChanges();

    const root = fixture.nativeElement as HTMLElement;
    expect(root.querySelector('#principales-title')?.textContent).toContain('Equipos principales');
    expect(root.querySelector('.asset-card')?.textContent).toContain('Notebook');
    expect(root.querySelector('.asset-card')?.textContent).toContain('Dell Latitude');
    expect(root.querySelector('.asset-card')?.textContent).toContain('INV-TEST-007');
    expect(root.querySelector('.asset-card')?.textContent).toContain('ABC-7');
    expect(root.querySelector('#accessories-title')?.textContent).toContain('Accesorios y periféricos');
    expect(root.textContent).toContain('Mouse');
    fixture.destroy();
  });

  it('informa cuando el funcionario no tiene equipamiento asignado actualmente', () => {
    api.obtenerEquipamiento.mockReturnValue(of({
      funcionarioId: 29,
      equiposPrincipales: [],
      accesorios: [],
      registrosPendientesRevision: 0,
    }));
    const fixture = TestBed.createComponent(EquipamientoAsignadoComponent);
    fixture.componentRef.setInput('funcionarioId', 29);
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).textContent)
      .toContain('Este funcionario no tiene equipamiento asignado actualmente.');
    fixture.destroy();
  });

  it('no presenta asignaciones pendientes como equipo vigente y mantiene el aviso de ausencia', () => {
    api.obtenerEquipamiento.mockReturnValue(of({
      funcionarioId: 29,
      equiposPrincipales: [],
      accesorios: [],
      registrosPendientesRevision: 2,
    }));
    const fixture = TestBed.createComponent(EquipamientoAsignadoComponent);
    fixture.componentRef.setInput('funcionarioId', 29);
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('2 registro(s) pendiente(s) de revisión');
    expect(text).toContain('Este funcionario no tiene equipamiento asignado actualmente.');
    expect(fixture.nativeElement.querySelector('.asset-card')).toBeNull();
    fixture.destroy();
  });

  it('muestra la marca, familia y modelo específico cuando están disponibles', () => {
    const equipo: any = equipamientoConProcesador('13700K');
    equipo.equiposPrincipales[0].interfacesRed = [{ tipoInterfaz: 'Ethernet', direccionMac: '02:00:00:00:01:02', direccionIp: '192.0.2.10' }];
    api.obtenerEquipamiento.mockReturnValue(of(equipo));
    const fixture = TestBed.createComponent(EquipamientoAsignadoComponent);
    fixture.componentRef.setInput('funcionarioId', 29);
    fixture.detectChanges();
    abrirModalEspecificaciones(fixture);
    fixture.detectChanges();

    const modal = fixture.nativeElement.querySelector('[role="dialog"]') as HTMLElement | null;
    expect(modal).not.toBeNull();
    expect(modal?.textContent).toContain('Especificaciones técnicas');
    expect(modal?.querySelector('.technical-processor')?.textContent).toContain('Intel Core i7 13700K');
    expect(modal?.textContent).toContain('Interfaces de red');
    expect(modal?.textContent).toContain('Ethernet');
    expect(modal?.textContent).toContain('02:00:00:00:01:02');

    fixture.destroy();
  });

  it('muestra sistema operativo, antivirus, memoria RAM y almacenamiento registrados', () => {
    const equipo: any = equipamientoConProcesador('13700K');
    Object.assign(equipo.equiposPrincipales[0].detalleComputador, {
      sistemaOperativo: 'Windows 11',
      versionSo: 'Pro',
      antivirus: 'Microsoft Defender',
      memoriaRamGb: 16,
      almacenamientoDisco: 512,
    });
    api.obtenerEquipamiento.mockReturnValue(of(equipo));
    const fixture = TestBed.createComponent(EquipamientoAsignadoComponent);
    fixture.componentRef.setInput('funcionarioId', 29);
    fixture.detectChanges();
    abrirModalEspecificaciones(fixture);
    fixture.detectChanges();

    const modal = fixture.nativeElement.querySelector('[role="dialog"]') as HTMLElement;
    expect(modal.querySelector('.technical-os')?.textContent).toContain('Windows 11 Pro');
    expect(modal.querySelector('.technical-antivirus')?.textContent).toContain('Microsoft Defender');
    expect(modal.querySelector('.technical-ram')?.textContent).toContain('16 GB');
    expect(modal.querySelector('.technical-storage')?.textContent).toContain('512 GB');
    fixture.destroy();
  });

  it('presenta todas las interfaces de red con sus direcciones registradas', () => {
    const equipo: any = equipamientoConProcesador('13700K');
    equipo.equiposPrincipales[0].interfacesRed = [
      { tipoInterfaz: 'Ethernet', direccionMac: '02:00:00:00:01:02', direccionIp: '192.0.2.10' },
      { tipoInterfaz: 'Wi-Fi', direccionMac: '02:00:00:00:01:03', direccionIp: '192.0.2.11' },
    ];
    api.obtenerEquipamiento.mockReturnValue(of(equipo));
    const fixture = TestBed.createComponent(EquipamientoAsignadoComponent);
    fixture.componentRef.setInput('funcionarioId', 29);
    fixture.detectChanges();
    abrirModalEspecificaciones(fixture);
    fixture.detectChanges();

    const modal = fixture.nativeElement.querySelector('[role="dialog"]') as HTMLElement;
    const interfaces = Array.from(modal.querySelectorAll('.interface-row'));
    expect(interfaces).toHaveLength(2);
    expect(interfaces[0].textContent).toContain('Wi-Fi');
    expect(interfaces[0].textContent).toContain('192.0.2.11');
    expect(interfaces[1].textContent).toContain('Ethernet');
    expect(interfaces[1].textContent).toContain('192.0.2.10');
    fixture.destroy();
  });

  it('omite el panel de interfaces de red si el activo no tiene interfaces registradas', () => {
    api.obtenerEquipamiento.mockReturnValue(of(equipamientoConProcesador('13700K')));
    const fixture = TestBed.createComponent(EquipamientoAsignadoComponent);
    fixture.componentRef.setInput('funcionarioId', 29);
    fixture.detectChanges();
    abrirModalEspecificaciones(fixture);
    fixture.detectChanges();

    const modal = fixture.nativeElement.querySelector('[role="dialog"]') as HTMLElement;
    expect(modal.textContent).toContain('Especificaciones técnicas');
    expect(modal.querySelector('.network-panel')).toBeNull();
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

function equipamientoConProcesador(modeloEspecificoProcesador: string | null, identificadorVisual: string | null = null) {
  return {
    funcionarioId: 29,
    equiposPrincipales: [{
      idActivo: 7,
      idAsignacion: 2,
      identificadorVisual,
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
