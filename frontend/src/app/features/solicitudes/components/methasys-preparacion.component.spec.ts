import { TestBed } from '@angular/core/testing';
import { of, Subject } from 'rxjs';
import { FuncionarioApiService } from '../../funcionarios/services/funcionario-api.service';
import { MethasysPreparacionComponent } from './methasys-preparacion.component';
import { MethasysSolicitudApiService } from '../services/methasys-solicitud-api.service';

describe('MethasysPreparacionComponent: perfiles por funcionario de referencia', () => {
  const funcionario = { id: 7, rut: '12345678-5', nombreCompleto: 'Ana Prueba', cargo: 'Profesional',
    correoInstitucional: 'ana@example.cl', unidad: { nombre: 'DTI' }, codigoMethasys: null, pisoUbicacion: null, estadoOperativo: 'Activo' };
  let consulta: Subject<any>;
  let endpoint: { listarPerfilesHabilitados: ReturnType<typeof vi.fn> };
  let directorio: { buscarCoincidenciasJefatura: ReturnType<typeof vi.fn>; listarPerfilesMethasys: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    consulta = new Subject();
    endpoint = { listarPerfilesHabilitados: vi.fn(() => consulta) };
    directorio = { buscarCoincidenciasJefatura: vi.fn(() => of({ contenido: [funcionario], totalPaginas: 1 })),
      listarPerfilesMethasys: vi.fn(() => of([])) };
    TestBed.configureTestingModule({ imports: [MethasysPreparacionComponent], providers: [
      { provide: MethasysSolicitudApiService, useValue: endpoint },
      { provide: FuncionarioApiService, useValue: directorio },
    ] });
  });

  it('vacía perfiles y decisiones al cambiar la referencia y no exporta resultados anteriores durante la consulta', () => {
    const fixture = TestBed.createComponent(MethasysPreparacionComponent);
    const c = fixture.componentInstance;
    fixture.componentRef.setInput('payload', { methasysSolicitado: true });
    fixture.componentRef.setInput('modoHabilitacion', true);
    fixture.detectChanges();
    c.elegirFuncionario(funcionario as any);
    expect(c.estadoConsulta()).toBe('CARGANDO');
    expect(c.exportarSeleccion().perfiles).toEqual([]);
    consulta.next([{ idSistema: 90, codigoCatalogo: 'M-90', subgrupo: 'RRHH', nombreSistema: 'Perfil', estadoSistema: 'Activo' }]);
    expect(c.estadoConsulta()).toBe('COMPLETA');
    expect(c.perfilesSeleccionados()[0].decision).toBe('PENDIENTE');

    c.escribirBusqueda('Otra persona');
    expect(c.estadoConsulta()).toBe('SIN_SELECCION');
    expect(c.perfilesSeleccionados()).toEqual([]);
    expect(c.exportarSeleccion()).toMatchObject({ idFuncionarioReferencia: null, perfiles: [], estadoConsulta: 'SIN_SELECCION' });
  });

  it('considera consulta vacía como válida y requiere decisión para perfiles vigentes', () => {
    const fixture = TestBed.createComponent(MethasysPreparacionComponent);
    const c = fixture.componentInstance;
    fixture.componentRef.setInput('payload', { methasysSolicitado: true });
    fixture.componentRef.setInput('modoHabilitacion', true);
    fixture.detectChanges();
    c.elegirFuncionario(funcionario as any);
    consulta.next([]);
    expect(c.estadoConsulta()).toBe('SIN_PERFILES');
    expect(c.motivosValidacionAprobacion()).toHaveLength(1);
    c.aplicarDecisionGlobal('HABILITAR');
    expect(c.motivosValidacionAprobacion()).toHaveLength(1);
    expect(c.motivosValidacionAprobacion()[0]).toContain('no tiene perfiles habilitados');

    c.elegirFuncionario({ ...funcionario, id: 8 } as any);
    consulta.next([{ idSistema: 91, codigoCatalogo: 'M-91', subgrupo: 'RRHH', nombreSistema: 'Perfil', estadoSistema: 'Activo' }]);
    expect(c.estadoConsulta()).toBe('COMPLETA');
    expect(c.perfilesSeleccionados()[0].decision).toBe('PENDIENTE');
    expect({ solicitado: c.methasysSolicitado(), usaReferencia: c.usaReferencia(), motivos: c.motivosValidacionAprobacion() }).toEqual({ solicitado: true, usaReferencia: true, motivos: ['Falta decidir el perfil Methasys M-91.'] });
    c.cambiarDecision(91, 'HABILITAR');
    expect(c.motivosValidacionAprobacion()).toEqual([]);
  });

  it('muestra funcionario y unidad en el input y clasifica la referencia contra AppScript', () => {
    const fixture = TestBed.createComponent(MethasysPreparacionComponent);
    const c = fixture.componentInstance;
    fixture.componentRef.setInput('payload', { methasysSolicitado: true, perfilSimilarMethasys: 'Ana Prueba' });
    fixture.componentRef.setInput('modoHabilitacion', true);
    fixture.detectChanges();
    c.elegirFuncionario(funcionario as any);

    expect(c.textoBusqueda()).toBe('Ana Prueba · DTI');
    expect(c.estadoReferenciaAppscript()).toBe('Concordancia BD');
    expect(c.valorAppscriptReferencia()).toBe('Ana Prueba');
    c.elegirFuncionario({ ...funcionario, id: 8, nombreCompleto: 'Otra Persona' } as any);
    expect(c.estadoReferenciaAppscript()).toBe('Editado');
    fixture.destroy();
  });

  it('busca por nombre parcial como el directorio y carga perfiles al seleccionar una coincidencia', () => {
    const benjamin = { ...funcionario, id: 20, rut: '20354384-0', nombreCompleto: 'Benjamín Jared Cruzado Fuentes' };
    const otro = { ...funcionario, id: 21, rut: '99000012-3', nombreCompleto: 'Benjamín Araya Lagos' };
    directorio.buscarCoincidenciasJefatura.mockReturnValue(of({ contenido: [benjamin, otro], totalPaginas: 1 }));

    const fixture = TestBed.createComponent(MethasysPreparacionComponent);
    const c = fixture.componentInstance;
    fixture.componentRef.setInput('payload', { methasysSolicitado: true });
    fixture.componentRef.setInput('modoHabilitacion', true);
    fixture.detectChanges();

    vi.useFakeTimers();
    c.escribirBusqueda('benjamin');
    vi.advanceTimersByTime(300);

    expect(directorio.buscarCoincidenciasJefatura).toHaveBeenCalledWith('benjamin', 0, 100);
    expect(c.resultados().map((item) => item.nombreCompleto)).toEqual([
      'Benjamín Jared Cruzado Fuentes', 'Benjamín Araya Lagos',
    ]);

    c.escribirBusqueda('benjamin cruzado');
    vi.advanceTimersByTime(300);
    expect(c.resultados().map((item) => item.nombreCompleto)).toEqual(['Benjamín Jared Cruzado Fuentes']);

    c.elegirFuncionario(c.resultados()[0]);
    expect(endpoint.listarPerfilesHabilitados).toHaveBeenCalledWith(20);
    expect(c.textoBusqueda()).toBe('Benjamín Jared Cruzado Fuentes · DTI');
    vi.useRealTimers();
    fixture.destroy();
  });

  it('permite rechazar Methasys sin funcionario y sincroniza la decisión global con perfiles', () => {
    const fixture = TestBed.createComponent(MethasysPreparacionComponent);
    const c = fixture.componentInstance;
    fixture.componentRef.setInput('payload', { methasysSolicitado: true });
    fixture.componentRef.setInput('modoHabilitacion', true);
    fixture.detectChanges();
    expect(c.decisionGlobalMethasys()).toBe('PENDIENTE');
    expect(c.puedeAprobarGlobal()).toBe(false);
    c.aplicarDecisionGlobal('NO_HABILITAR');
    expect(c.decisionGlobalMethasys()).toBe('NO_HABILITAR');
    expect(c.exportarSeleccion()).toMatchObject({ decisionGlobal: 'NO_HABILITAR', idFuncionarioReferencia: null });
    expect(c.motivosValidacionAprobacion()).toEqual([]);

    c.elegirFuncionario(funcionario as any);
    consulta.next([
      { idSistema: 91, codigoCatalogo: 'M-91', subgrupo: 'RRHH', nombreSistema: 'Perfil 91', estadoSistema: 'Activo' },
      { idSistema: 92, codigoCatalogo: 'M-92', subgrupo: 'RRHH', nombreSistema: 'Perfil 92', estadoSistema: 'Activo' },
    ]);
    c.cambiarDecision(91, 'HABILITAR');
    expect(c.decisionGlobalMethasys()).toBe('HABILITAR');
    c.cambiarDecision(91, 'NO_HABILITAR');
    c.cambiarDecision(92, 'NO_HABILITAR');
    expect(c.decisionGlobalMethasys()).toBe('NO_HABILITAR');
    c.aplicarDecisionGlobal('HABILITAR');
    expect(c.perfilesSeleccionados().every(p => p.decision === 'HABILITAR')).toBe(true);
    fixture.destroy();
  });
});
