import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { FuncionarioApiService } from '../../funcionarios/services/funcionario-api.service';
import { SistemaCatalogo } from '../../funcionarios/models/funcionario.model';
import { SolicitudPreparacion } from '../models/solicitud.model';
import { AccesosSolicitudComponent } from './accesos-solicitud.component';

describe('AccesosSolicitudComponent: perfiles de plataformas', () => {
  let consultasCatalogo: ReturnType<typeof vi.fn>;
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
    grupo: 'Carpetas compartidas',
    subgrupo: null,
    nombre: 'Carpeta de prueba',
    descripcion: null,
    estadoSistema: 'Activo',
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
    consultasCatalogo = vi.fn(() => of(catalogo));
    TestBed.configureTestingModule({
      imports: [AccesosSolicitudComponent],
      providers: [{ provide: FuncionarioApiService, useValue: {
        buscarCatalogoSistemas: consultasCatalogo,
        listarPerfilesPlataformas: vi.fn(() => of(perfiles)),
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
    return fixture.nativeElement.querySelector(`[data-request-key="${claveOrigen}"]`)?.value;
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
    expect(fixture.nativeElement.querySelector('[aria-label="Decisión DTI para FirmaGob"]')?.value).toBe('HABILITAR');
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
    expect(fixture.nativeElement.textContent).toContain('Permiso original solicitado por Janis: LECTURA');
    const selector = [...fixture.nativeElement.querySelectorAll('select')]
      .find((elemento: HTMLSelectElement) => elemento.getAttribute('aria-label')?.includes('Permiso final para carpeta')) as HTMLSelectElement;
    expect(selector.value).toBe('LECTURA');

    fixture.componentInstance.cambiarPermiso('carpetas:0', 'LECTURA Y ESCRITURA');
    const sinDecision = fixture.componentInstance.exportarPreparacion().carpetas[0];
    expect(sinDecision).toMatchObject({ permisoSolicitado: 'LECTURA', permisoPreparado: 'LECTURA Y ESCRITURA', decision: 'PENDIENTE' });
    fixture.componentInstance.cambiarDecision('carpetas:0', 'NO_HABILITAR');
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Sin permiso');
    expect([...fixture.nativeElement.querySelectorAll('select')]
      .some((elemento: HTMLSelectElement) => elemento.getAttribute('aria-label')?.includes('Permiso final para carpeta'))).toBe(false);
    expect(fixture.componentInstance.exportarPreparacion().carpetas[0].permisoPreparado).toBe('LECTURA Y ESCRITURA');
    fixture.componentInstance.cambiarDecision('carpetas:0', 'HABILITAR');
    await fixture.whenStable();
    fixture.detectChanges();
    const selectorRestaurado = [...fixture.nativeElement.querySelectorAll('select')]
      .find((elemento: HTMLSelectElement) => elemento.getAttribute('aria-label')?.includes('Permiso final para carpeta')) as HTMLSelectElement;
    expect(selectorRestaurado?.value).toBe('LECTURA Y ESCRITURA');
    fixture.componentInstance.cambiarDecision('carpetas:0', 'HABILITAR');
    expect(fixture.componentInstance.exportarPreparacion().carpetas[0].decision).toBe('HABILITAR');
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
});
