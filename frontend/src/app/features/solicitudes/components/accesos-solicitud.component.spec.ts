import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { FuncionarioApiService } from '../../funcionarios/services/funcionario-api.service';
import { SistemaCatalogo } from '../../funcionarios/models/funcionario.model';
import { SolicitudPreparacion } from '../models/solicitud.model';
import { SolicitudCatalogoApiService } from '../services/solicitud-catalogo-api.service';
import { AccesosSolicitudComponent } from './accesos-solicitud.component';

describe('AccesosSolicitudComponent: perfiles de plataformas', () => {
  let consultasCatalogo: ReturnType<typeof vi.fn>;
  let listarCatalogoCompleto: ReturnType<typeof vi.fn>;
  let listarPerfiles: ReturnType<typeof vi.fn>;
  const catalogo: SistemaCatalogo[] = [{
    idSistema: 11,
    codigoCatalogo: 'APP-001',
    grupo: 'Otras plataformas institucionales',
    subgrupo: null,
    nombre: 'Ley de Lobby',
    descripcion: null,
    estadoSistema: 'Activo',
  }, {
    idSistema: 22,
    codigoCatalogo: 'APP-002',
    grupo: 'Otras plataformas institucionales',
    subgrupo: null,
    nombre: 'DocDigital',
    descripcion: null,
    estadoSistema: 'Activo',
  }, {
    idSistema: 44,
    codigoCatalogo: 'APP-004',
    grupo: 'Otras plataformas institucionales',
    subgrupo: null,
    nombre: 'Preinversión',
    descripcion: null,
    estadoSistema: 'Activo',
  }, {
    idSistema: 66,
    codigoCatalogo: 'APP-006',
    grupo: 'Otras plataformas institucionales',
    subgrupo: null,
    nombre: 'SISREC',
    descripcion: null,
    estadoSistema: 'Activo',
  }, {
    idSistema: 1,
    codigoCatalogo: 'APP-007',
    grupo: 'Otras plataformas institucionales',
    subgrupo: null,
    nombre: 'FirmaGob',
    descripcion: null,
    estadoSistema: 'Activo',
  }, {
    idSistema: 77,
    codigoCatalogo: 'FOLDER-1',
    grupo: 'Carpetas compartidas en Drive',
    subgrupo: null,
    nombre: 'Carpeta de prueba',
    descripcion: null,
    estadoSistema: 'Activo',
    esCarpetaCompartida: true,
  }, {
    idSistema: 5,
    codigoCatalogo: 'APP-005',
    grupo: 'Otras plataformas institucionales',
    subgrupo: null,
    nombre: 'Transparencia',
    descripcion: null,
    estadoSistema: 'Activo',
  }];
  const perfiles = {
    'APP-001': ['Sujeto pasivo', 'Sujeto activo', 'Administrador', 'Asistente técnico'],
    'APP-002': ['Administrador', 'Oficina de Partes', 'Ver reservados'],
    'APP-004': ['Administrador', 'Usuario'],
    'APP-005': ['Encargado Transparencia', 'Generador', 'Revisor'],
    'APP-006': ['Administrador', 'Analista ejecutor', 'Encargado otorgante', 'Ministro de fe', 'Analista otorgante', 'Encargado ejecutor', 'Perfil Lectura'],
  };

  beforeEach(() => {
    consultasCatalogo = vi.fn((codigos: string[]) => of(catalogo.filter((item) => codigos.includes(item.codigoCatalogo))));
    listarCatalogoCompleto = vi.fn(() => of(catalogo));
    listarPerfiles = vi.fn(() => of(perfiles));
    TestBed.configureTestingModule({
      imports: [AccesosSolicitudComponent],
      providers: [{ provide: FuncionarioApiService, useValue: {
        buscarCatalogoSistemas: consultasCatalogo,
        listarPerfilesPlataformas: listarPerfiles,
      } }, { provide: SolicitudCatalogoApiService, useValue: {
        listarSistemas: listarCatalogoCompleto,
        listarGruposCorreo: vi.fn(() => of([])),
      } }],
    });
  });

  function crearFixture(progreso: SolicitudPreparacion | null = null) {
    return crearFixtureConPayload({
      plataformas: [
        { codigo: 'APP-002', recurso: 'DocDigital', perfil: 'ADMINISTRADOR' },
        { codigo: 'APP-002', recurso: 'DocDigital', perfil: 'OFICINA DE PARTES' },
        { codigo: 'APP-002', recurso: 'DocDigital', perfil: 'VER RESERVADOS' },
      ],
    }, progreso);
  }

  function crearFixtureConPayload(payload: object, progreso: SolicitudPreparacion | null = null) {
    const fixture = TestBed.createComponent(AccesosSolicitudComponent);
    fixture.componentRef.setInput('modo', 'preparacion');
    fixture.componentRef.setInput('progreso', progreso);
    fixture.componentRef.setInput('payload', payload);
    fixture.detectChanges();
    return fixture;
  }

  function crearFixtureCarpeta(progreso: SolicitudPreparacion | null = null) {
    const fixture = TestBed.createComponent(AccesosSolicitudComponent);
    fixture.componentRef.setInput('modo', 'carpetas-preparacion');
    fixture.componentRef.setInput('editarPermisoCarpeta', true);
    fixture.componentRef.setInput('payload', { carpetas: [{ codigo: 'FOLDER-1', permiso: 'LECTURA' }] });
    fixture.componentRef.setInput('progreso', progreso);
    fixture.detectChanges();
    return fixture;
  }

  function progresoCon(plataformas: SolicitudPreparacion['plataformas'], revision: number): SolicitudPreparacion {
    return {
      schemaVersion: 1,
      revision,
      usuario: {} as SolicitudPreparacion['usuario'],
      accesos: [],
      intranets: [],
      plataformas,
      gruposCorreo: [],
      carpetas: [],
      methasys: [],
    };
  }

  async function leerDecision(fixture: ReturnType<typeof crearFixtureConPayload>, claveOrigen: string): Promise<string | undefined> {
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture.componentInstance.decisionActual(claveOrigen);
  }

  it('persiste y restaura decisiones de varios perfiles del mismo sistema', () => {
    const fixture = crearFixture();
    for (let indice = 0; indice < 3; indice++) {
      fixture.componentInstance.cambiarDecision(`plataformas:${indice}`, indice === 2 ? 'NO_HABILITAR' : 'HABILITAR');
    }
    const progreso = {
      schemaVersion: 1,
      usuario: {} as SolicitudPreparacion['usuario'],
      accesos: [],
      intranets: [],
      plataformas: fixture.componentInstance.exportarPreparacion().plataformas,
      gruposCorreo: [],
      carpetas: [],
      methasys: [],
    } satisfies SolicitudPreparacion;
    expect(consultasCatalogo).toHaveBeenCalledTimes(1);
    // Equivale a la respuesta exitosa del PUT /progreso. La plantilla no debe
    // reconstruir las filas ni borrar la selección actual al actualizar revision.
    fixture.componentRef.setInput('progreso', { ...progreso, revision: 1 });
    fixture.detectChanges();
    expect(consultasCatalogo).toHaveBeenCalledTimes(1);
    expect(fixture.componentInstance.exportarPreparacion().plataformas.map((perfil) => perfil.decision))
      .toEqual(['HABILITAR', 'HABILITAR', 'NO_HABILITAR']);
    fixture.destroy();

    // Equivale al GET /progreso que sigue al PUT /progreso de la ficha.
    const recargado = crearFixture(progreso);
    const restaurados = recargado.componentInstance.exportarPreparacion().plataformas;
    expect(restaurados.map((perfil) => perfil.decision)).toEqual(['HABILITAR', 'HABILITAR', 'NO_HABILITAR']);
    expect(restaurados.every((perfil) => perfil.codigo === 'APP-002' && perfil.idSistema === 22)).toBe(true);
    recargado.destroy();
  });

  it('conserva varios perfiles bajo el mismo código al exportar la preparación', () => {
    const fixture = crearFixture();

    for (let indice = 0; indice < 3; indice++) {
      fixture.componentInstance.cambiarDecision(`plataformas:${indice}`, 'HABILITAR');
    }
    const perfiles = fixture.componentInstance.exportarPreparacion().plataformas;
    expect(perfiles).toEqual([
      { claveOrigen: 'plataformas:0', codigo: 'APP-002', idSistema: 22, perfil: 'ADMINISTRADOR', decision: 'HABILITAR' },
      { claveOrigen: 'plataformas:1', codigo: 'APP-002', idSistema: 22, perfil: 'OFICINA DE PARTES', decision: 'HABILITAR' },
      { claveOrigen: 'plataformas:2', codigo: 'APP-002', idSistema: 22, perfil: 'VER RESERVADOS', decision: 'HABILITAR' },
    ]);
    fixture.destroy();
  });

  it('expande solo los perfiles de Otras plataformas y persiste las decisiones directas al reabrir', async () => {
    const payload = { plataformas: [
      { codigo: 'APP-001', recurso: 'Ley de Lobby', perfil: ' SUJETO   ACTIVO ' },
      { codigo: 'APP-001', recurso: 'Ley de Lobby', perfil: 'ASISTENTE TECNICO' },
    ] };
    const snapshot = JSON.stringify(payload);
    const fixture = crearFixtureConPayload(payload);
    await fixture.whenStable();
    fixture.detectChanges();

    let grupo = fixture.componentInstance.gruposPreparacion()
      .find((item) => item.nombre === 'Otras plataformas institucionales')!;
    let ley = grupo.recursos.find((item) => item.codigo === 'APP-001')!;
    expect(ley.perfiles).toHaveLength(2);
    expect(fixture.componentInstance.perfilesVisibles(ley).map((item) => item.asignacionDirecta ?? false))
      .toEqual([false, false]);
    expect(fixture.nativeElement.textContent).toContain('Ley de Lobby');

    fixture.componentInstance.alternarCatalogoGrupo('Otras plataformas institucionales');
    await fixture.whenStable();
    fixture.detectChanges();
    grupo = fixture.componentInstance.gruposPreparacion()
      .find((item) => item.nombre === 'Otras plataformas institucionales')!;
    ley = grupo.recursos.find((item) => item.codigo === 'APP-001')!;
    expect(ley.perfiles).toHaveLength(4);
    expect(fixture.componentInstance.perfilesVisibles(ley)).toHaveLength(4);
    expect(ley.perfiles.filter((item) => !item.asignacionDirecta)).toHaveLength(2);
    expect(ley.perfiles.filter((item) => item.asignacionDirecta).map((item) => item.perfil))
      .toEqual(['Sujeto pasivo', 'Administrador']);
    expect(fixture.nativeElement.textContent).toContain('Recursos adicionales del catálogo (asignación directa DTI)');

    const perfilDirecto = ley.perfiles.find((item) => item.perfil === 'Sujeto pasivo')!;
    fixture.componentInstance.cambiarDecision(perfilDirecto.key, 'HABILITAR');
    const perfilesOriginales = fixture.componentInstance.exportarPreparacion().plataformas;
    const directos = fixture.componentInstance.exportarAccesosDirectos();
    expect(perfilesOriginales.map((item) => item.claveOrigen)).toEqual(['plataformas:0', 'plataformas:1']);
    expect(directos).toEqual([{
      fuente: 'plataformas', codigo: 'APP-001', idSistema: 11,
      perfil: 'Sujeto pasivo', decision: 'HABILITAR',
    }]);
    expect(JSON.stringify(payload)).toBe(snapshot);

    fixture.componentInstance.alternarCatalogoGrupo('Otras plataformas institucionales');
    expect(fixture.componentInstance.decisionActual(perfilDirecto.key)).toBe('HABILITAR');
    fixture.componentInstance.alternarCatalogoGrupo('Otras plataformas institucionales');
    expect(fixture.componentInstance.decisionActual(perfilDirecto.key)).toBe('HABILITAR');
    fixture.destroy();

    const guardado = {
      ...progresoCon(perfilesOriginales, 1),
      accesosDirectos: directos,
    } satisfies SolicitudPreparacion;
    const reabierto = crearFixtureConPayload(payload, guardado);
    await reabierto.whenStable();
    reabierto.componentInstance.alternarCatalogoGrupo('Otras plataformas institucionales');
    await reabierto.whenStable();
    reabierto.detectChanges();
    expect(reabierto.componentInstance.decisionActual(perfilDirecto.key)).toBe('HABILITAR');
    reabierto.destroy();
  });

  it('no expande perfiles en Plataformas institucionales', async () => {
    const sistema = {
      idSistema: 88, codigoCatalogo: 'OP-003', grupo: 'Plataformas institucionales',
      subgrupo: 'Módulo Oficina de Partes', nombre: 'Perfil Consultor', descripcion: null,
      estadoSistema: 'Activo',
    } satisfies SistemaCatalogo;
    const recursoOriginal = { codigo: 'OP-003', grupo: 'Plataformas institucionales', recurso: 'Perfil Consultor' };
    consultasCatalogo.mockReturnValueOnce(of([sistema]));
    listarCatalogoCompleto.mockReturnValueOnce(of([...catalogo, sistema]));
    const fixture = crearFixtureConPayload({ accesos: [recursoOriginal] });
    await fixture.whenStable();
    fixture.componentInstance.alternarCatalogoGrupo('Plataformas institucionales');
    await fixture.whenStable();
    const grupo = fixture.componentInstance.gruposPreparacion()
      .find((item) => item.nombre === 'Plataformas institucionales')!;
    expect([...grupo.recursos, ...grupo.subgrupos.flatMap((item) => item.recursos)]
      .find((item) => item.codigo === 'OP-003')?.perfiles).toEqual([]);
    fixture.destroy();
  });

  it('trata FIRMAGOB como decisión del recurso y nunca como perfil', () => {
    const fixture = TestBed.createComponent(AccesosSolicitudComponent);
    fixture.componentRef.setInput('modo', 'preparacion');
    fixture.componentRef.setInput('payload', { plataformas: [{ codigo: 'APP-007', recurso: 'FirmaGob', perfil: 'FIRMAGOB' }] });
    fixture.detectChanges();
    const instancia = fixture.componentInstance;
    expect(instancia.gruposPreparacion().flatMap((g) => g.recursos)[0].perfiles).toEqual([]);
    expect(instancia.exportarPreparacion().plataformas).toEqual([
      { claveOrigen: 'plataformas:0', codigo: 'APP-007', idSistema: 1, perfil: '', decision: 'PENDIENTE' },
    ]);
    instancia.cambiarDecision('plataforma:APP-007', 'HABILITAR');
    expect(instancia.exportarPreparacion().plataformas[0].decision).toBe('HABILITAR');
    fixture.destroy();
  });

  it('valida perfiles canónicos, tildes y combinación de Transparencia sin aproximaciones', () => {
    const fixture = TestBed.createComponent(AccesosSolicitudComponent);
    fixture.componentRef.setInput('modo', 'preparacion');
    fixture.componentRef.setInput('payload', { plataformas: [
      { codigo: 'APP-005', recurso: 'Transparencia', perfil: 'ENCARGADO TRANSPARENCIA / GENERADOR / REVISOR' },
      { codigo: 'APP-001', recurso: 'Ley de Lobby', perfil: '  ASISTENTE   TECNICO  ' },
      { codigo: 'APP-002', recurso: 'DocDigital', perfil: 'Administrador aproximado' },
      { codigo: 'APP-002', recurso: 'DocDigital', perfil: '' },
    ] });
    fixture.detectChanges();
    const instancia = fixture.componentInstance;
    expect(instancia.perfilReconocido('APP-005', 'ENCARGADO TRANSPARENCIA / GENERADOR / REVISOR')).toBe(true);
    expect(instancia.perfilReconocido('APP-001', '  ASISTENTE   TECNICO  ')).toBe(true);
    expect(instancia.perfilReconocido('APP-002', 'Administrador aproximado')).toBe(false);
    expect(instancia.perfilReconocido('APP-002', '  ')).toBe(false);
    for (const key of ['plataformas:0', 'plataformas:1', 'plataformas:2', 'plataformas:3']) {
      instancia.cambiarDecision(key, 'NO_HABILITAR');
    }
    const motivos = instancia.motivosValidacionAprobacion().join(' ');
    expect(motivos).toContain('Administrador aproximado');
    expect(motivos).toContain('perfil está vacío');
    fixture.destroy();
  });

  it('restaura las decisiones si progreso llega después de inicializar las filas', async () => {
    const fixture = crearFixture();
    const componente = fixture.componentInstance;
    expect(await leerDecision(fixture, 'plataformas:0')).toBe('PENDIENTE');
    expect(await leerDecision(fixture, 'plataformas:1')).toBe('PENDIENTE');
    expect(consultasCatalogo).toHaveBeenCalledTimes(1);

    fixture.componentRef.setInput('progreso', progresoCon([
      { claveOrigen: 'plataformas:0', codigo: 'APP-002', idSistema: 22, perfil: 'ADMINISTRADOR', decision: 'HABILITAR' },
      { claveOrigen: 'plataformas:1', codigo: 'APP-002', idSistema: 22, perfil: 'OFICINA DE PARTES', decision: 'NO_HABILITAR' },
    ], 4));
    fixture.detectChanges();
    expect(componente.progreso?.revision).toBe(4);
    expect((componente as any).revisionProgresoAplicada).toBe(4);
    expect(componente.decisionActual('plataformas:0')).toBe('HABILITAR');

    expect(fixture.componentInstance).toBe(componente);
    expect(await leerDecision(fixture, 'plataformas:0')).toBe('HABILITAR');
    expect(await leerDecision(fixture, 'plataformas:1')).toBe('NO_HABILITAR');
    expect(consultasCatalogo).toHaveBeenCalledTimes(1);
    fixture.destroy();
  });

  it('restaura las 18 decisiones de referencia por clave y código, incluidas APP-005 y APP-007', async () => {
    const entradas = [
      ['APP-002', 'DocDigital', 'ADMINISTRADOR'],
      ['APP-002', 'DocDigital', 'OFICINA DE PARTES'],
      ['APP-002', 'DocDigital', 'VER RESERVADOS'],
      ['APP-001', 'Ley de Lobby', 'SUJETO PASIVO'],
      ['APP-001', 'Ley de Lobby', 'SUJETO ACTIVO'],
      ['APP-001', 'Ley de Lobby', 'ADMINISTRADOR'],
      ['APP-001', 'Ley de Lobby', 'ASISTENTE TÉCNICO'],
      ['APP-004', 'Preinversión', 'ADMINISTRADOR'],
      ['APP-004', 'Preinversión', 'USUARIO'],
      ['APP-006', 'SISREC', 'ADMINISTRADOR'],
      ['APP-006', 'SISREC', 'ANALISTA OTORGANTE'],
      ['APP-006', 'SISREC', 'ANALISTA EJECUTOR'],
      ['APP-006', 'SISREC', 'ENCARGADO EJECUTOR'],
      ['APP-006', 'SISREC', 'ENCARGADO OTORGANTE'],
      ['APP-006', 'SISREC', 'PERFIL LECTURA'],
      ['APP-006', 'SISREC', 'MINISTRO DE FE'],
      ['APP-005', 'Transparencia', 'ENCARGADO TRANSPARENCIA / GENERADOR / REVISOR'],
      ['APP-007', 'FirmaGob', 'FIRMAGOB'],
    ];
    const idSistemaPorCodigo: Record<string, number> = {
      'APP-001': 11, 'APP-002': 22, 'APP-004': 44, 'APP-005': 5, 'APP-006': 66, 'APP-007': 1,
    };
    const decisiones: SolicitudPreparacion['plataformas'] = [
      'HABILITAR', 'HABILITAR', 'NO_HABILITAR',
      'HABILITAR', 'HABILITAR', 'NO_HABILITAR', 'NO_HABILITAR',
      'HABILITAR', 'NO_HABILITAR',
      'HABILITAR', 'HABILITAR', 'HABILITAR', 'HABILITAR', 'NO_HABILITAR', 'NO_HABILITAR', 'NO_HABILITAR',
      'HABILITAR', 'HABILITAR',
    ].map((decision, index) => ({
      claveOrigen: `plataformas:${index}`,
      codigo: entradas[index][0],
      idSistema: idSistemaPorCodigo[entradas[index][0]],
      perfil: entradas[index][2],
      decision: decision as 'HABILITAR' | 'NO_HABILITAR',
    }));
    const payload = { plataformas: entradas.map(([codigo, recurso, perfil]) => ({ codigo, recurso, perfil })) };
    const fixture = crearFixtureConPayload(payload, progresoCon(decisiones, 18));

    expect(entradas).toHaveLength(18);
    expect(decisiones.filter((item) => item.decision === 'HABILITAR')).toHaveLength(11);
    expect(decisiones.filter((item) => item.decision === 'NO_HABILITAR')).toHaveLength(7);
    for (const item of decisiones.slice(0, 17)) {
      expect(await leerDecision(fixture, item.claveOrigen)).toBe(item.decision);
    }
    await fixture.whenStable();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[aria-label="Decisión DTI para FirmaGob"] button[aria-pressed="true"]')?.textContent?.trim()).toBe('Aprobar');
    expect(fixture.nativeElement.querySelector('[data-request-key="plataformas:17"]')).toBeNull();
    expect(fixture.componentInstance.exportarPreparacion().plataformas.find((item) => item.codigo === 'APP-007')).toMatchObject({
      claveOrigen: 'plataformas:17', codigo: 'APP-007', perfil: '', decision: 'HABILITAR',
    });
    expect(consultasCatalogo).toHaveBeenCalledTimes(1);
    fixture.destroy();
  });

  it('aplica un progreso más nuevo a filas no modificadas y mantiene la integridad de claves', () => {
    const fixture = crearFixture();
    fixture.componentRef.setInput('progreso', progresoCon([
      { claveOrigen: 'plataformas:0', codigo: 'APP-002', idSistema: 22, perfil: 'ADMINISTRADOR', decision: 'HABILITAR' },
      { claveOrigen: 'plataformas:1', codigo: 'APP-002', idSistema: 22, perfil: 'OFICINA DE PARTES', decision: 'HABILITAR' },
      { claveOrigen: 'plataformas:2', codigo: 'APP-002', idSistema: 22, perfil: 'VER RESERVADOS', decision: 'NO_HABILITAR' },
    ], 3));
    fixture.detectChanges();
    fixture.componentRef.setInput('progreso', progresoCon([
      { claveOrigen: 'plataformas:0', codigo: 'APP-002', idSistema: 22, perfil: 'ADMINISTRADOR', decision: 'NO_HABILITAR' },
      { claveOrigen: 'plataformas:1', codigo: 'APP-002', idSistema: 22, perfil: 'OFICINA DE PARTES', decision: 'HABILITAR' },
      { claveOrigen: 'plataformas:2', codigo: 'APP-002', idSistema: 22, perfil: 'VER RESERVADOS', decision: 'HABILITAR' },
    ], 4));
    fixture.detectChanges();

    expect(fixture.componentInstance.exportarPreparacion().plataformas.map((item) => [item.claveOrigen, item.codigo, item.decision]))
      .toEqual([
        ['plataformas:0', 'APP-002', 'NO_HABILITAR'],
        ['plataformas:1', 'APP-002', 'HABILITAR'],
        ['plataformas:2', 'APP-002', 'HABILITAR'],
      ]);
    expect(consultasCatalogo).toHaveBeenCalledTimes(1);
    fixture.destroy();
  });

  it('no permite que una respuesta antigua sobrescriba una decisión local más reciente', () => {
    const fixture = crearFixture(progresoCon([
      { claveOrigen: 'plataformas:0', codigo: 'APP-002', idSistema: 22, perfil: 'ADMINISTRADOR', decision: 'HABILITAR' },
      { claveOrigen: 'plataformas:1', codigo: 'APP-002', idSistema: 22, perfil: 'OFICINA DE PARTES', decision: 'NO_HABILITAR' },
      { claveOrigen: 'plataformas:2', codigo: 'APP-002', idSistema: 22, perfil: 'VER RESERVADOS', decision: 'HABILITAR' },
    ], 8));
    fixture.componentInstance.cambiarDecision('plataformas:0', 'NO_HABILITAR');
    fixture.componentRef.setInput('progreso', progresoCon([
      { claveOrigen: 'plataformas:0', codigo: 'APP-002', idSistema: 22, perfil: 'ADMINISTRADOR', decision: 'HABILITAR' },
      { claveOrigen: 'plataformas:1', codigo: 'APP-002', idSistema: 22, perfil: 'OFICINA DE PARTES', decision: 'HABILITAR' },
      { claveOrigen: 'plataformas:2', codigo: 'APP-002', idSistema: 22, perfil: 'VER RESERVADOS', decision: 'NO_HABILITAR' },
    ], 7));
    fixture.detectChanges();

    expect(fixture.componentInstance.exportarPreparacion().plataformas.map((item) => item.decision))
      .toEqual(['NO_HABILITAR', 'NO_HABILITAR', 'HABILITAR']);
    expect(consultasCatalogo).toHaveBeenCalledTimes(1);
    fixture.destroy();
  });

  it('inicializa permiso editable desde Janis y conserva original, selección y decisión independientemente', async () => {
    const fixture = crearFixtureCarpeta();
    await fixture.whenStable();
    fixture.detectChanges();
    const recurso = fixture.componentInstance.gruposPreparacion().flatMap((g) => g.recursos)[0];
    expect(recurso.permisoSolicitado).toBe('LECTURA');
    expect(recurso.permisoPreparado).toBe('LECTURA');
    expect(fixture.nativeElement.textContent).toContain('Solicitado: LECTURA');
    expect([...fixture.nativeElement.querySelectorAll('button')]
      .some((elemento: HTMLButtonElement) => elemento.getAttribute('aria-label')?.includes('Permiso final para carpeta'))).toBe(false);

    fixture.componentInstance.cambiarPermiso('carpetas:0', 'LECTURA Y ESCRITURA');
    const sinDecision = fixture.componentInstance.exportarPreparacion().carpetas[0];
    expect(sinDecision).toMatchObject({ permisoSolicitado: 'LECTURA', permisoPreparado: 'LECTURA Y ESCRITURA', decision: 'PENDIENTE' });
    fixture.componentInstance.cambiarDecision('carpetas:0', 'NO_HABILITAR');
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('No se habilitará el permiso solicitado.');
    expect(fixture.componentInstance.exportarPreparacion().carpetas[0].permisoPreparado).toBe('LECTURA Y ESCRITURA');
    fixture.componentInstance.cambiarDecision('carpetas:0', 'HABILITAR');
    await fixture.whenStable();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[aria-label="Permiso final para carpeta Carpeta de prueba"]')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('.permission-options button.active')?.textContent?.trim()).toBe('Solo lectura');
    fixture.componentInstance.cambiarDecision('carpetas:0', 'HABILITAR');
    expect(fixture.componentInstance.exportarPreparacion().carpetas[0].decision).toBe('PENDIENTE');
    fixture.destroy();
  });

  it('restaura permiso editado y admite progreso antiguo sin permisoPreparado', async () => {
    const progresoEditado: SolicitudPreparacion = {
      schemaVersion: 1, revision: 2, usuario: {} as SolicitudPreparacion['usuario'],
      accesos: [], intranets: [], plataformas: [], gruposCorreo: [], methasys: [],
      carpetas: [{ claveOrigen: 'carpetas:0', codigo: 'FOLDER-1', idSistema: 77,
        permisoSolicitado: 'LECTURA', permisoPreparado: 'LECTURA Y ESCRITURA', decision: 'HABILITAR' }],
    };
    const fixture = crearFixtureCarpeta(progresoEditado);
    await fixture.whenStable();
    fixture.detectChanges();
    expect(fixture.componentInstance.exportarPreparacion().carpetas[0]).toMatchObject({
      permisoSolicitado: 'LECTURA', permisoPreparado: 'LECTURA Y ESCRITURA', decision: 'HABILITAR',
    });
    fixture.destroy();

    const progresoAntiguo = { ...progresoEditado,
      carpetas: [{ claveOrigen: 'carpetas:0', codigo: 'FOLDER-1', idSistema: 77,
        permisoSolicitado: 'LECTURA', decision: 'NO_HABILITAR' } as any],
    };
    const antiguo = crearFixtureCarpeta(progresoAntiguo);
    await antiguo.whenStable();
    expect(antiguo.componentInstance.exportarPreparacion().carpetas[0]).toMatchObject({
      permisoSolicitado: 'LECTURA', permisoPreparado: 'LECTURA', decision: 'NO_HABILITAR',
    });
    antiguo.destroy();
  });

  it('no deja que un progreso viejo reemplace un permiso local aún no guardado', async () => {
    const previo: SolicitudPreparacion = {
      schemaVersion: 1, revision: 5, usuario: {} as SolicitudPreparacion['usuario'],
      accesos: [], intranets: [], plataformas: [], gruposCorreo: [], methasys: [],
      carpetas: [{ claveOrigen: 'carpetas:0', codigo: 'FOLDER-1', idSistema: 77,
        permisoSolicitado: 'LECTURA', permisoPreparado: 'LECTURA', decision: 'HABILITAR' }],
    };
    const fixture = crearFixtureCarpeta(previo);
    await fixture.whenStable();
    fixture.componentInstance.cambiarPermiso('carpetas:0', 'LECTURA Y ESCRITURA');
    fixture.componentRef.setInput('progreso', { ...previo, revision: 4 });
    fixture.detectChanges();
    expect(fixture.componentInstance.exportarPreparacion().carpetas[0].permisoPreparado)
      .toBe('LECTURA Y ESCRITURA');
    fixture.destroy();
  });

  it('agrega sistemas adicionales al desplegar el catálogo global y conserva los solicitados primero', async () => {
    const fixture = crearFixtureConPayload({ accesos: [{ codigo: 'APP-002', recurso: 'DocDigital' }] });
    fixture.componentInstance.alternarCatalogoCompleto();
    await fixture.whenStable();
    fixture.detectChanges();
    const recursos = fixture.componentInstance.gruposPreparacion().flatMap((grupo) => [
      ...grupo.recursos, ...grupo.subgrupos.flatMap((subgrupo) => subgrupo.recursos),
    ]);
    expect(recursos.find((recurso) => recurso.codigo === 'APP-002')?.asignacionDirecta).toBeUndefined();
    expect(recursos.some((recurso) => recurso.codigo === 'APP-001' && recurso.asignacionDirecta)).toBe(true);
    expect(listarCatalogoCompleto).toHaveBeenCalledTimes(1);
    fixture.destroy();
  });

  it('clasifica lo solicitado por el grupo exacto del catálogo y muestra los recursos adicionales de cada grupo sin duplicar', async () => {
    const cantidades = [
      ['Accesos generales', 5, 'GEN'],
      ['Intranet institucional', 2, 'INTRA'],
      ['Plataformas institucionales', 48, 'PLAT'],
      ['Otras plataformas institucionales', 6, 'APP'],
      ['Carpetas compartidas en Drive', 41, 'CAR'],
      ['Methasys', 13, 'METH'],
    ] as const;
    const codigosEjemplo: Record<string, string[]> = {
      'Accesos generales': ['GEN-001', 'GEN-006'],
      'Intranet institucional': ['GEN-004'],
      'Plataformas institucionales': ['OP-005', 'OP-003', 'CM-003'],
      'Otras plataformas institucionales': ['APP-007', 'APP-002', 'APP-001', 'APP-004'],
      'Carpetas compartidas en Drive': ['CAR-002', 'CAR-003'],
    };
    const catalogoCompleto: SistemaCatalogo[] = cantidades.flatMap(([grupo, cantidad, prefijo], grupoIndex) =>
      Array.from({ length: cantidad }, (_, indice) => ({
        idSistema: grupoIndex * 100 + indice + 1,
        codigoCatalogo: codigosEjemplo[grupo]?.[indice]
          ?? `CAT-${prefijo}-${String(indice + 1).padStart(3, '0')}`,
        grupo,
        subgrupo: grupo === 'Plataformas institucionales' || grupo === 'Methasys' ? 'Subgrupo' : null,
        nombre: `${grupo} recurso ${indice + 1}`,
        descripcion: null,
        estadoSistema: 'Activo',
        esCarpetaCompartida: grupo === 'Carpetas compartidas en Drive',
      })));
    const payload = {
      accesos: [
        { grupo: 'Accesos generales', codigo: 'GEN-001', recurso: 'Equipo de escritorio - Dominio ARAUCANIA' },
        { grupo: 'Accesos generales', codigo: 'GEN-006', recurso: 'Huella reloj control' },
        { grupo: 'Intranet institucional', codigo: 'GEN-004', recurso: 'Acceso a Intranet 1' },
        { grupo: 'Plataformas institucionales', codigo: 'OP-005', recurso: 'Perfil Funcionario' },
        { grupo: 'Plataformas institucionales', codigo: 'OP-003', recurso: 'Perfil Consultor (toda la documentación interna y externa)' },
        { grupo: 'Plataformas institucionales', codigo: 'CM-003', recurso: 'Perfil Revisor de Solicitudes CM' },
      ],
      plataformas: [
        { grupo: 'Otras plataformas institucionales', codigo: 'APP-007', recurso: 'FirmaGob', perfil: 'FIRMAGOB' },
        { grupo: 'Otras plataformas institucionales', codigo: 'APP-002', recurso: 'DocDigital', perfil: 'ADMINISTRADOR' },
      ],
    };
    const snapshot = JSON.stringify(payload);
    const codigosSolicitados = new Set([...payload.accesos, ...payload.plataformas].map((item) => item.codigo));
    consultasCatalogo.mockReturnValueOnce(of(catalogoCompleto.filter((sistema) => codigosSolicitados.has(sistema.codigoCatalogo))));
    listarCatalogoCompleto.mockReturnValueOnce(of(catalogoCompleto));

    const fixture = crearFixtureConPayload(payload);
    await fixture.whenStable();
    fixture.detectChanges();
    const agrupados = fixture.componentInstance.gruposPreparacion();
    expect(agrupados.find((grupo) => grupo.nombre === 'Accesos generales')?.recursos.map((item) => item.codigo)).toEqual(['GEN-001', 'GEN-006']);
    expect(agrupados.find((grupo) => grupo.nombre === 'Intranet institucional')?.recursos.map((item) => item.codigo)).toEqual(['GEN-004']);
    expect(agrupados.find((grupo) => grupo.nombre === 'Plataformas institucionales')?.subgrupos[0]?.recursos.map((item) => item.codigo)).toEqual(['OP-005', 'OP-003', 'CM-003']);
    expect(agrupados.find((grupo) => grupo.nombre === 'Otras plataformas institucionales')?.recursos.map((item) => item.codigo)).toEqual(['APP-007', 'APP-002']);
    expect(agrupados.some((grupo) => grupo.nombre === 'Methasys')).toBe(false);

    for (const grupo of ['Accesos generales', 'Intranet institucional', 'Plataformas institucionales', 'Otras plataformas institucionales']) {
      fixture.componentInstance.alternarCatalogoGrupo(grupo);
    }
    await fixture.whenStable();
    fixture.detectChanges();
    const porGrupo = fixture.componentInstance.gruposPreparacion();
    const porCodigo = (grupo: string) => porGrupo.find((item) => item.nombre === grupo)!.recursos
      .concat(...porGrupo.find((item) => item.nombre === grupo)!.subgrupos.map((subgrupo) => subgrupo.recursos));
    expect(porCodigo('Accesos generales')).toHaveLength(5);
    expect(porCodigo('Intranet institucional')).toHaveLength(2);
    expect(porCodigo('Plataformas institucionales')).toHaveLength(48);
    expect(porCodigo('Otras plataformas institucionales')).toHaveLength(6);
    for (const grupo of ['Accesos generales', 'Intranet institucional', 'Plataformas institucionales', 'Otras plataformas institucionales']) {
      const recursos = porCodigo(grupo);
      expect(new Set(recursos.map((item) => item.sistema?.idSistema ?? item.codigo)).size).toBe(recursos.length);
      const cantidadSolicitada: Record<string, number> = {
        'Accesos generales': 2,
        'Intranet institucional': 1,
        'Plataformas institucionales': 3,
        'Otras plataformas institucionales': 2,
      };
      expect(recursos.filter((item) => !item.asignacionDirecta)).toHaveLength(cantidadSolicitada[grupo]);
      expect(recursos.filter((item) => item.asignacionDirecta)).toHaveLength(recursos.length - cantidadSolicitada[grupo]);
    }
    expect(JSON.stringify(payload)).toBe(snapshot);
    expect(porCodigo('Accesos generales').filter((item) => item.asignacionDirecta).every((item) => item.sistema?.estadoSistema === 'Activo')).toBe(true);
    fixture.destroy();
  });

  it('guarda y restaura decisiones de perfiles directos sin alterar AppScript', async () => {
    const payload = { plataformas: [{ codigo: 'APP-002', recurso: 'DocDigital', perfil: 'ADMINISTRADOR' }] };
    const original = JSON.stringify(payload);
    const fixture = crearFixtureConPayload(payload);
    fixture.componentInstance.alternarCatalogoCompleto();
    await fixture.whenStable();
    fixture.componentInstance.cambiarDecision('direct-profile:11:0', 'HABILITAR');
    const directo = fixture.componentInstance.exportarAccesosDirectos();
    expect(directo).toEqual([{ fuente: 'plataformas', codigo: 'APP-001', idSistema: 11,
      perfil: 'Sujeto pasivo', decision: 'HABILITAR' }]);
    expect(JSON.stringify(payload)).toBe(original);
    fixture.destroy();

    const progreso = {
      schemaVersion: 2, revision: 2, usuario: {} as SolicitudPreparacion['usuario'], accesos: [], intranets: [],
      plataformas: [], gruposCorreo: [], carpetas: [], accesosDirectos: directo,
      methasysSeleccion: { idFuncionarioReferencia: null, referencia: null, estadoConsulta: 'SIN_SELECCION',
        perfiles: [], decisionGlobal: null },
    } satisfies SolicitudPreparacion;
    const restaurado = crearFixtureConPayload(payload, progreso);
    restaurado.componentInstance.alternarCatalogoCompleto();
    await restaurado.whenStable();
    expect(restaurado.componentInstance.exportarAccesosDirectos()).toEqual(directo);
    restaurado.destroy();
  });

  it('no bloquea los sistemas si falla la consulta de perfiles y deja reintentarla', async () => {
    listarPerfiles.mockReturnValueOnce(throwError(() => new Error('fallo perfiles'))).mockReturnValueOnce(of(perfiles));
    const fixture = crearFixtureConPayload({ plataformas: [{ codigo: 'APP-002', recurso: 'DocDigital', perfil: 'ADMINISTRADOR' }] });
    await fixture.whenStable();
    fixture.detectChanges();
    expect(fixture.componentInstance.errorPerfiles()).toContain('Los sistemas siguen disponibles');
    expect(fixture.componentInstance.gruposPreparacion().flatMap((grupo) => grupo.recursos)
      .some((recurso) => recurso.codigo === 'APP-002')).toBe(true);
    fixture.componentInstance.reintentarPerfiles();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(fixture.componentInstance.errorPerfiles()).toBe('');
    expect(fixture.componentInstance.gruposPreparacion().flatMap((grupo) => grupo.recursos)
      .find((recurso) => recurso.codigo === 'APP-002')?.perfiles).toHaveLength(1);
    expect(listarPerfiles).toHaveBeenCalledTimes(2);
    fixture.destroy();
  });

  it('resuelve recursos solicitados con el catálogo completo si falla la búsqueda por códigos', async () => {
    consultasCatalogo.mockReturnValueOnce(throwError(() => new Error('falla catálogo por código')));
    const fixture = crearFixtureConPayload({ accesos: [{ codigo: 'APP-002', recurso: 'DocDigital' }] });
    await fixture.whenStable();
    fixture.componentInstance.alternarCatalogoCompleto();
    await fixture.whenStable();
    fixture.detectChanges();
    const solicitado = fixture.componentInstance.gruposPreparacion().flatMap((grupo) => grupo.recursos)
      .find((recurso) => recurso.codigo === 'APP-002');
    expect(solicitado?.sistema?.idSistema).toBe(22);
    expect(solicitado?.asignacionDirecta).toBeUndefined();
    fixture.destroy();
  });

  it('renderiza la categoría exacta de Carpetas y despliega los 41 recursos activos sin ocultar solicitudes', async () => {
    const carpetas = Array.from({ length: 41 }, (_, indice): SistemaCatalogo => ({
      idSistema: 300 + indice,
      codigoCatalogo: `CAR-${String(indice + 2).padStart(3, '0')}`,
      grupo: 'Carpetas compartidas en Drive',
      subgrupo: null,
      nombre: `Carpeta ${indice + 1}`,
      descripcion: null,
      estadoSistema: 'Activo',
      esCarpetaCompartida: true,
    }));
    consultasCatalogo.mockReturnValueOnce(of(carpetas.slice(0, 2)));
    listarCatalogoCompleto.mockReturnValueOnce(of([...carpetas, catalogo[0]]));
    const fixture = TestBed.createComponent(AccesosSolicitudComponent);
    fixture.componentRef.setInput('modo', 'carpetas-preparacion');
    fixture.componentRef.setInput('editarPermisoCarpeta', true);
    const payload = { carpetas: [
      { codigo: 'CAR-002', recurso: 'Comunicaciones', permiso: 'LECTURA' },
      { codigo: 'CAR-003', recurso: 'CORE', permiso: 'LECTURA Y ESCRITURA' },
    ] };
    const original = JSON.stringify(payload);
    fixture.componentRef.setInput('payload', payload);
    fixture.componentRef.setInput('progreso', null);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(fixture.componentInstance.gruposPreparacion().map((grupo) => grupo.nombre)).toEqual(['Carpetas compartidas en Drive']);
    expect(fixture.nativeElement.textContent).toContain('Comunicaciones');
    expect(fixture.nativeElement.textContent).toContain('CORE');
    expect(fixture.nativeElement.textContent).not.toContain('Accesos generales');
    fixture.componentInstance.alternarCatalogoCompleto();
    await fixture.whenStable();
    fixture.detectChanges();
    const recursos = fixture.componentInstance.gruposPreparacion().flatMap((grupo) => [
      ...grupo.recursos, ...grupo.subgrupos.flatMap((subgrupo) => subgrupo.recursos),
    ]);
    expect(recursos).toHaveLength(41);
    expect(recursos.filter((recurso) => recurso.asignacionDirecta)).toHaveLength(39);
    expect(recursos.find((recurso) => recurso.codigo === 'CAR-002')?.asignacionDirecta).toBeUndefined();
    expect(recursos.find((recurso) => recurso.codigo === 'CAR-003')?.asignacionDirecta).toBeUndefined();
    expect(recursos.some((recurso) => recurso.codigo.startsWith('APP-') && recurso.asignacionDirecta)).toBe(false);
    expect(fixture.nativeElement.textContent).toContain('Recursos adicionales del catálogo (asignación directa DTI)');
    const directa = recursos.find((recurso) => recurso.asignacionDirecta)!;
    fixture.componentInstance.cambiarDecision(directa.key, 'HABILITAR');
    fixture.componentInstance.cambiarPermiso(directa.key, 'LECTURA Y ESCRITURA');
    expect(fixture.componentInstance.exportarAccesosDirectos()).toContainEqual(expect.objectContaining({
      fuente: 'carpetas', codigo: directa.codigo, idSistema: directa.sistema?.idSistema,
      decision: 'HABILITAR', permisoPreparado: 'LECTURA Y ESCRITURA',
    }));
    expect(JSON.stringify(payload)).toBe(original);
    fixture.destroy();
  });
});
