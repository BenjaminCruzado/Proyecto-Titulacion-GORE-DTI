import { TestBed } from '@angular/core/testing';
import { signal } from '@angular/core';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { AccesosFuncionario, FuncionarioDetalle, SistemaAcceso } from '../models/funcionario.model';
import { FuncionarioApiService } from '../services/funcionario-api.service';
import { FuncionarioDetailPageComponent } from './funcionario-detail-page.component';
import { AuthService } from '../../../core/auth/auth.service';

describe('FuncionarioDetailPageComponent: lectura de accesos', () => {
  it('conserva todos los grupos, subgrupos, perfiles, permisos y estados recibidos', async () => {
    const funcionario: FuncionarioDetalle = {
      id: 42, rut: '12345678-5', primerNombre: 'Ana', segundoNombre: null, primerApellido: 'Pérez',
      segundoApellido: null, codigoMethasys: null, telefonoPersonal: null, correoPersonal: null,
      correoInstitucional: 'ana@example.cl', cargo: 'Analista', rolSistema: null, vinculoInstitucional: 'Planta',
      estadoOperativo: 'Activo', pisoUbicacion: null, fechaIngreso: '2020-01-01',
      unidad: { idUnidad: 1, nombre: 'División', tipoNivel: 'División', sigla: null, idUnidadPadre: null },
      dependenciaJerarquica: null, siglaDependenciaJerarquica: null, jefeDirecto: null,
    };
    const sistema = (idSistema: number, nombre: string, estadoAcceso: SistemaAcceso['estadoAcceso'],
      perfilesHabilitados: string[] = [], permisoCarpeta: SistemaAcceso['permisoCarpeta'] = null,
      esCarpetaCompartida = false): SistemaAcceso => ({
      idSistema, codigoCatalogo: `SYS-${idSistema}`, nombre, descripcion: null, estadoSistema: 'Activo',
      estadoAcceso, perfilesHabilitados, permisoCarpeta, esCarpetaCompartida,
    });
    const accesos: AccesosFuncionario = {
      funcionarioId: 42,
      grupos: [
        { nombre: 'Accesos generales', sistemas: [sistema(1, 'Portal general', 'Habilitado')], subgrupos: [] },
        { nombre: 'Methasys', sistemas: [], subgrupos: [
          { nombre: 'Gestión para Funcionamiento e Inversiones', sistemas: [sistema(2, 'Módulo de gestión', 'Habilitado', ['Analista', 'Perfil Lectura'])] },
          { nombre: 'Módulo Seguimiento de Estados de Pago', sistemas: [sistema(3, 'Seguimiento', 'Habilitado', ['Revisor'])] },
        ] },
        { nombre: 'Categoría personalizada', sistemas: [sistema(4, 'Sistema deshabilitado', 'Deshabilitado')], subgrupos: [] },
        { nombre: 'Plataformas institucionales', sistemas: [], subgrupos: [
          { nombre: 'Módulo CVLC 8%', sistemas: [sistema(6, 'CVLC', 'Habilitado', ['Encargado otorgante'])] },
          { nombre: 'Módulo de Recursos Humanos (Sólo Gestión de Personas)', sistemas: [sistema(7, 'Recursos Humanos', 'Habilitado', ['Revisor'])] },
        ] },
        { nombre: 'Otras plataformas institucionales', sistemas: [
          sistema(8, 'SISREC', 'Habilitado', ['Sujeto pasivo']),
          sistema(9, 'DocDigital', 'Habilitado', ['Oficina de Partes']),
        ], subgrupos: [] },
        { nombre: 'Carpetas compartidas en Drive', sistemas: [sistema(5, 'Carpeta CORE', 'Habilitado', [], 'LECTURA Y ESCRITURA', true)], subgrupos: [] },
      ],
    };

    await TestBed.configureTestingModule({
      imports: [FuncionarioDetailPageComponent],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: { usuario: signal({ rol: 'Practicante' }) } },
        { provide: ActivatedRoute, useValue: {
          paramMap: of(convertToParamMap({ id: '42' })),
          snapshot: { queryParamMap: convertToParamMap({}) },
        } },
        { provide: FuncionarioApiService, useValue: {
          obtenerFuncionario: () => of(funcionario),
          obtenerAccesos: () => of(accesos),
        } },
      ],
    }).compileComponents();

    const fixture = TestBed.createComponent(FuncionarioDetailPageComponent);
    fixture.detectChanges();
    const initialRoot = fixture.nativeElement as HTMLElement;
    expect(initialRoot.querySelector('h1')?.textContent?.trim()).toBe('Ana Pérez');
    expect(initialRoot.textContent).toContain('12.345.678-5');
    expect(initialRoot.textContent).toContain('Analista');
    fixture.componentInstance.seleccionarPestana('accesos');
    fixture.detectChanges();
    const root = fixture.nativeElement as HTMLElement;
    const texto = root.textContent ?? '';

    expect(root.querySelectorAll('.read-group-card')).toHaveLength(5);
    expect(root.textContent).toContain('Accesos generales');
    expect(root.textContent).toContain('Carpetas compartidas en Drive');
    const tarjetas = Array.from(root.querySelectorAll('.read-group-card'));
    expect(tarjetas.find((card) => card.querySelector('h3')?.textContent?.includes('Methasys'))?.classList.contains('methasys-card')).toBe(false);
    expect(root.querySelector('.other-platforms-card')).not.toBeNull();
    expect(root.textContent).toContain('Gestión para Funcionamiento e Inversiones');
    expect(root.textContent).toContain('Módulo Seguimiento de Estados de Pago');
    expect(root.textContent).toContain('Módulo CVLC 8%');
    expect(root.textContent).toContain('Módulo de Recursos Humanos (Sólo Gestión de Personas)');
    expect(root.querySelectorAll('.read-subgroup-title')).toHaveLength(4);
    expect(root.querySelectorAll('.profile-chip')).toHaveLength(7);
    expect(root.textContent).toContain('Analista');
    expect(root.textContent).toContain('Perfil Lectura');
    expect(root.textContent).toContain('Sujeto pasivo');
    expect(root.textContent).toContain('Oficina de Partes');
    expect(root.textContent).not.toContain('Perfil:');
    expect(root.textContent).toContain('Carpeta CORE');
    expect(root.textContent).toContain('LECTURA Y ESCRITURA');
    expect(root.textContent).not.toContain('Permiso:');
    expect(texto).not.toContain('Habilitado');
    fixture.destroy();
  });
});

describe('FuncionarioDetailPageComponent: presentación de ubicación', () => {
  it('muestra Oficina de Partes y evita duplicar el prefijo en datos históricos', () => {
    const componente = Object.create(FuncionarioDetailPageComponent.prototype) as FuncionarioDetailPageComponent;
    expect(componente.ubicacionVisible('0')).toBe('OP');
    expect(componente.ubicacionVisible('10')).toBe('10');
    expect(componente.ubicacionVisible('Piso 10')).toBe('10');
    expect(componente.ubicacionVisible(null)).toBe('—');
  });

  it('permite a PersonalDTI y JefeDTI gestionar accesos e historiales', () => {
    const componente = Object.create(FuncionarioDetailPageComponent.prototype) as any;
    componente.auth = { usuario: signal({ rol: 'Practicante' }) };
    expect(componente.puedeGestionar()).toBe(false);
    componente.auth.usuario.set({ rol: 'PersonalDTI' });
    expect(componente.puedeGestionar()).toBe(true);
    componente.auth.usuario.set({ rol: 'JefeDTI' });
    expect(componente.puedeGestionar()).toBe(true);
  });
});

describe('FuncionarioDetailPageComponent: historial de tickets', () => {
  it('carga metadatos paginados y permite navegar al detalle sin reemplazar las otras pestañas', async () => {
    const funcionario: FuncionarioDetalle = {
      id: 42, rut: '12345678-5', primerNombre: 'Ana', segundoNombre: null, primerApellido: 'Pérez', segundoApellido: null,
      codigoMethasys: null, telefonoPersonal: null, correoPersonal: null, correoInstitucional: 'ana@gorearaucania.cl',
      cargo: 'Analista', rolSistema: null, vinculoInstitucional: 'Planta', estadoOperativo: 'Activo', pisoUbicacion: null,
      fechaIngreso: '2020-01-01', unidad: { idUnidad: 1, nombre: 'Unidad', tipoNivel: 'Departamento', sigla: null, idUnidadPadre: null }, dependenciaJerarquica: null, siglaDependenciaJerarquica: null, jefeDirecto: null,
    };
    const historial = { contenido: [{ idTicket: 19, codigoTicket: 'TK261219', asunto: 'Acceso a red', estadoTicket: 'Resuelto',
      categoria: 'Redes', prioridad: 'Media', fechaCreacion: '2026-12-01T12:00:00Z', idFuncionarioTecnico: 5, tecnicoResponsable: 'Luis Técnico' }],
      pagina: 0, tamano: 20, totalElementos: 1, totalPaginas: 1 };
    const api = { obtenerFuncionario: () => of(funcionario), obtenerAccesos: () => of({ funcionarioId: 42, grupos: [] }),
      historialTicketsSolicitante: vi.fn(() => of(historial)) };
    await TestBed.configureTestingModule({ imports: [FuncionarioDetailPageComponent], providers: [
      provideRouter([]), { provide: AuthService, useValue: { usuario: signal({ rol: 'JefeDTI' }) } },
      { provide: ActivatedRoute, useValue: { paramMap: of(convertToParamMap({ id: '42' })), snapshot: { queryParamMap: convertToParamMap({}) } } },
      { provide: FuncionarioApiService, useValue: api },
    ] }).compileComponents();
    const fixture = TestBed.createComponent(FuncionarioDetailPageComponent); fixture.detectChanges();
    const tab = [...fixture.nativeElement.querySelectorAll('button')].find((button: HTMLButtonElement) => button.textContent.includes('Historial de tickets')) as HTMLButtonElement;
    expect(tab).toBeTruthy(); tab.click(); fixture.detectChanges();
    expect(api.historialTicketsSolicitante).toHaveBeenCalledWith(42, 0);
    expect(fixture.nativeElement.textContent).toContain('TK261219'); expect(fixture.nativeElement.textContent).toContain('Acceso a red');
    expect(fixture.nativeElement.textContent).toContain('Luis Técnico');
    expect(fixture.nativeElement.querySelector('a[href="/mesa-soporte/tickets/19"]')).not.toBeNull();
    expect(fixture.nativeElement.textContent).not.toContain('contenido del correo');
    expect([...fixture.nativeElement.querySelectorAll('button')].some((button: HTMLButtonElement) => button.textContent.includes('Equipamiento asignado'))).toBe(true);
    fixture.destroy();
  });

  it('muestra estado vacío y oculta la pestaña para roles sin acceso a tickets', async () => {
    const funcionario = { id: 42, rut: 'R42', primerNombre: 'Ana', segundoNombre: null, primerApellido: 'Pérez', segundoApellido: null,
      codigoMethasys: null, telefonoPersonal: null, correoPersonal: null, correoInstitucional: 'ana@gorearaucania.cl', cargo: 'Analista',
      rolSistema: null, vinculoInstitucional: 'Planta', estadoOperativo: 'Activo', pisoUbicacion: null, fechaIngreso: '2020-01-01',
      unidad: null, dependenciaJerarquica: null, siglaDependenciaJerarquica: null, jefeDirecto: null };
    const api = { obtenerFuncionario: () => of(funcionario), historialTicketsSolicitante: vi.fn(() => of({ contenido: [], pagina: 0, tamano: 20, totalElementos: 0, totalPaginas: 0 })) };
    await TestBed.configureTestingModule({ imports: [FuncionarioDetailPageComponent], providers: [provideRouter([]),
      { provide: AuthService, useValue: { usuario: signal({ rol: 'PersonalDTI' }) } },
      { provide: ActivatedRoute, useValue: { paramMap: of(convertToParamMap({ id: '42' })), snapshot: { queryParamMap: convertToParamMap({}) } } },
      { provide: FuncionarioApiService, useValue: api },
    ] }).compileComponents();
    const fixture = TestBed.createComponent(FuncionarioDetailPageComponent); fixture.detectChanges();
    const tab = [...fixture.nativeElement.querySelectorAll('button')].find((button: HTMLButtonElement) => button.textContent.includes('Historial de tickets')) as HTMLButtonElement;
    tab.click(); fixture.detectChanges(); expect(fixture.nativeElement.textContent).toContain('Este funcionario aún no tiene tickets asociados como solicitante.'); fixture.destroy();
    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({ imports: [FuncionarioDetailPageComponent], providers: [provideRouter([]),
      { provide: AuthService, useValue: { usuario: signal({ rol: 'Practicante' }) } },
      { provide: ActivatedRoute, useValue: { paramMap: of(convertToParamMap({ id: '42' })), snapshot: { queryParamMap: convertToParamMap({}) } } },
      { provide: FuncionarioApiService, useValue: api },
    ] }).compileComponents();
    const restricted = TestBed.createComponent(FuncionarioDetailPageComponent); restricted.detectChanges();
    expect(restricted.nativeElement.textContent).not.toContain('Historial de tickets'); expect(api.historialTicketsSolicitante).toHaveBeenCalledTimes(1); restricted.destroy();
  });
});

describe('FuncionarioDetailPageComponent: edición de permisos de carpeta', () => {
  function componenteParaConfirmacion(hayCambios: boolean, validaciones: string[] = []) {
    const componente = Object.create(FuncionarioDetailPageComponent.prototype) as any;
    componente.errorAccesos = signal('');
    componente.confirmacion = signal(null);
    componente.guardando = signal(false);
    componente.validacionesEstadoPerfiles = () => validaciones;
    componente.hayCambiosPendientes = () => hayCambios;
    return componente;
  }

  it('solicita confirmación si existen cambios válidos', () => {
    const componente = componenteParaConfirmacion(true);
    const funcionario = { id: 42, nombreCompleto: 'Ana Pérez' };
    componente.abrirConfirmacion(funcionario);
    expect(componente.confirmacion()).toBe(funcionario);
    expect(componente.errorAccesos()).toBe('');
  });

  it('no abre confirmación cuando no hay cambios pendientes', () => {
    const componente = componenteParaConfirmacion(false);
    componente.abrirConfirmacion({ id: 42 });
    expect(componente.confirmacion()).toBeNull();
  });

  it('bloquea la confirmación cuando hay validaciones pendientes', () => {
    const componente = componenteParaConfirmacion(true, ['Selecciona un permiso válido.']);
    componente.abrirConfirmacion({ id: 42 });
    expect(componente.confirmacion()).toBeNull();
    expect(componente.errorAccesos()).toBe('Selecciona un permiso válido.');
  });

  it('permite cancelar la confirmación antes de guardar', () => {
    const componente = componenteParaConfirmacion(true);
    componente.confirmacion.set({ id: 42 });
    componente.cerrarConfirmacion();
    expect(componente.confirmacion()).toBeNull();
  });

  it('mantiene abierta la confirmación mientras se está guardando', () => {
    const componente = componenteParaConfirmacion(true);
    const funcionario = { id: 42 };
    componente.confirmacion.set(funcionario);
    componente.guardando.set(true);
    componente.cerrarConfirmacion();
    expect(componente.confirmacion()).toBe(funcionario);
  });

  function componenteConCatalogo(sistemas: SistemaAcceso[]): FuncionarioDetailPageComponent {
    const componente = Object.create(FuncionarioDetailPageComponent.prototype) as any;
    componente.catalogo = signal({ funcionarioId: 42, grupos: [{ nombre: 'Recursos', sistemas, subgrupos: [] }] } as AccesosFuncionario);
    componente.permisosCarpetaOriginales = signal((componente as any).permisosCarpetaDe(componente.catalogo()));
    const permisos = new Map(componente.permisosCarpetaOriginales());
    for (const sistema of sistemas) {
      if (sistema.esCarpetaCompartida && sistema.estadoAcceso === 'Deshabilitado') {
        permisos.set(sistema.idSistema, 'LECTURA');
      }
    }
    componente.permisosCarpetaBorrador = signal(permisos);
    componente.original = signal(new Map(sistemas.map((sistema) => [sistema.idSistema, sistema.estadoAcceso])));
    componente.borrador = signal(new Map(componente.original()));
    componente.perfilesOriginales = signal(new Map());
    componente.perfilesBorrador = signal(new Map());
    componente.catalogoPerfiles = {};
    componente.errorAccesos = signal('');
    return componente;
  }

  it('identifica carpetas por el DTO y mantiene borradores asociados al idSistema', () => {
    const componente = componenteConCatalogo([
      { idAcceso: 701, idSistema: 1, codigoCatalogo: 'RES-X', nombre: 'Comunicaciones', descripcion: null,
        estadoSistema: 'Activo', estadoAcceso: 'Habilitado', perfilesHabilitados: [], permisoCarpeta: 'LECTURA' },
      { idAcceso: 702, idSistema: 2, codigoCatalogo: 'RES-Y', nombre: 'Comunicaciones', descripcion: null,
        estadoSistema: 'Activo', estadoAcceso: 'Habilitado', perfilesHabilitados: [], permisoCarpeta: null },
      { idAcceso: 703, idSistema: 3, codigoCatalogo: 'RES-Z', nombre: 'Finanzas', descripcion: null,
        estadoSistema: 'Inactivo', estadoAcceso: 'Deshabilitado', perfilesHabilitados: [], permisoCarpeta: 'LECTURA Y ESCRITURA' },
    ]);
    expect(componente.permisosCarpetaBorrador().has(1)).toBe(true);
    expect(componente.permisosCarpetaBorrador().has(2)).toBe(false);
    expect(componente.permisosCarpetaBorrador().has(3)).toBe(true);
    const sistemasCatalogo = componente.catalogo()!.grupos[0].sistemas;
    expect(componente.esCarpetaEditable(sistemasCatalogo[0])).toBe(true);
    expect(componente.esCarpetaEditable(sistemasCatalogo[1])).toBe(false);
  });

  it('registra únicamente el permiso que cambia y permite volver a su valor original', () => {
    const sistemas: SistemaAcceso[] = [{ idAcceso: 801, idSistema: 4, codigoCatalogo: 'RESOURCE-4', nombre: 'Carpeta Uno',
      descripcion: null, estadoSistema: 'Activo', estadoAcceso: 'Habilitado', perfilesHabilitados: [], permisoCarpeta: 'LECTURA' },
    { idAcceso: 802, idSistema: 5, codigoCatalogo: 'RESOURCE-5', nombre: 'Carpeta Dos',
      descripcion: null, estadoSistema: 'Activo', estadoAcceso: 'Habilitado', perfilesHabilitados: [], permisoCarpeta: 'LECTURA Y ESCRITURA' }];
    const componente = componenteConCatalogo(sistemas);
    componente.cambiarPermisoCarpeta(sistemas[0], 'LECTURA Y ESCRITURA');
    expect(componente.permisoCarpetaBorrador(sistemas[0])).toBe('LECTURA Y ESCRITURA');
    expect(componente.cambiosPermisosCarpetaPendientes()).toEqual([{
      idAcceso: 801, idSistema: 4, nombreSistema: 'Carpeta Uno',
      permisoAnterior: 'LECTURA', permisoNuevo: 'LECTURA Y ESCRITURA',
    }]);
    expect(componente.cambiosPermisosCarpetaPendientes()).toHaveLength(1);
    componente.cambiarPermisoCarpeta(sistemas[0], 'LECTURA');
    expect(componente.cambiosPermisosCarpetaPendientes()).toEqual([]);
  });

  it('habilitar carpeta deshabilitada muestra selector con LECTURA y permite escoger lectura y escritura', () => {
    const carpeta: SistemaAcceso = { idAcceso: 811, idSistema: 8, codigoCatalogo: 'FOLDER-8', nombre: 'Archivo',
      descripcion: null, estadoSistema: 'Activo', estadoAcceso: 'Deshabilitado', perfilesHabilitados: [],
      permisoCarpeta: null, esCarpetaCompartida: true };
    const componente = componenteConCatalogo([carpeta]);
    expect(componente.mostrarSelectorPermiso(carpeta)).toBe(false);
    expect(componente.permisoCarpetaBorrador(carpeta)).toBe('');

    componente.cambiarEstado(carpeta, { target: { checked: true } } as unknown as Event);

    expect(componente.mostrarSelectorPermiso(carpeta)).toBe(true);
    expect(componente.permisoCarpetaBorrador(carpeta)).toBe('LECTURA');
    componente.cambiarPermisoCarpeta(carpeta, 'LECTURA Y ESCRITURA');
    expect(componente.permisoCarpetaBorrador(carpeta)).toBe('LECTURA Y ESCRITURA');
  });

  it('muestra selector y permite escoger permiso para una carpeta del DTO sin idAcceso', () => {
    const carpeta: SistemaAcceso = { idAcceso: null, idSistema: 45, codigoCatalogo: 'RESOURCE-X', nombre: 'Comunicaciones',
      descripcion: null, estadoSistema: 'Activo', estadoAcceso: 'Deshabilitado', perfilesHabilitados: [],
      permisoCarpeta: null, esCarpetaCompartida: true };
    const componente = componenteConCatalogo([carpeta]);

    expect(componente.esCarpetaEditable(carpeta)).toBe(true);
    expect(componente.permisoCarpetaBorrador(carpeta)).toBe('');
    componente.cambiarEstado(carpeta, { target: { checked: true } } as unknown as Event);

    expect(componente.mostrarSelectorPermiso(carpeta)).toBe(true);
    expect(componente.permisoCarpetaBorrador(carpeta)).toBe('LECTURA');
    componente.cambiarPermisoCarpeta(carpeta, 'LECTURA Y ESCRITURA');
    expect(componente.permisoCarpetaBorrador(carpeta)).toBe('LECTURA Y ESCRITURA');
    expect(componente.cambiosPendientes()).toEqual([{
      idSistema: 45, nombreSistema: 'Comunicaciones', estadoAnterior: 'Deshabilitado', estadoNuevo: 'Habilitado',
    }]);
  });

  it('oculta el selector y no conserva un permiso pendiente al volver a deshabilitar antes de guardar', () => {
    const carpeta: SistemaAcceso = { idAcceso: 812, idSistema: 9, codigoCatalogo: 'FOLDER-9', nombre: 'Archivo',
      descripcion: null, estadoSistema: 'Activo', estadoAcceso: 'Deshabilitado', perfilesHabilitados: [],
      permisoCarpeta: null, esCarpetaCompartida: true };
    const componente = componenteConCatalogo([carpeta]);
    const toggle = (checked: boolean) => componente.cambiarEstado(carpeta, { target: { checked } } as unknown as Event);
    toggle(true);
    componente.cambiarPermisoCarpeta(carpeta, 'LECTURA Y ESCRITURA');
    toggle(false);
    expect(componente.mostrarSelectorPermiso(carpeta)).toBe(false);
    expect(componente.cambiosPendientes()).toEqual([]);
    expect(componente.cambiosPermisosCarpetaPendientes()).toEqual([]);
  });

  it('al revertir el estado original habilitado conserva el permiso existente', () => {
    const carpeta: SistemaAcceso = { idAcceso: 815, idSistema: 12, codigoCatalogo: 'FOLDER-12', nombre: 'Archivo',
      descripcion: null, estadoSistema: 'Activo', estadoAcceso: 'Habilitado', perfilesHabilitados: [],
      permisoCarpeta: 'LECTURA Y ESCRITURA', esCarpetaCompartida: true };
    const componente = componenteConCatalogo([carpeta]);
    componente.cambiarEstado(carpeta, { target: { checked: false } } as unknown as Event);
    componente.cambiarEstado(carpeta, { target: { checked: true } } as unknown as Event);
    expect(componente.permisoCarpetaBorrador(carpeta)).toBe('LECTURA');
    expect(componente.cambiosPendientes()).toEqual([]);
    expect(componente.cambiosPermisosCarpetaPendientes()).toEqual([{
      idAcceso: 815, idSistema: 12, nombreSistema: 'Archivo',
      permisoAnterior: 'LECTURA Y ESCRITURA', permisoNuevo: 'LECTURA',
    }]);
  });

  it('bloquea permiso inválido y en lectura muestra solamente carpetas habilitadas', () => {
    const habilitada: SistemaAcceso = { idAcceso: 813, idSistema: 10, codigoCatalogo: 'FOLDER-10', nombre: 'Comunicaciones',
      descripcion: null, estadoSistema: 'Activo', estadoAcceso: 'Habilitado', perfilesHabilitados: [],
      permisoCarpeta: 'LECTURA', esCarpetaCompartida: true };
    const deshabilitada: SistemaAcceso = { idAcceso: 814, idSistema: 11, codigoCatalogo: 'FOLDER-11', nombre: 'Finanzas',
      descripcion: null, estadoSistema: 'Activo', estadoAcceso: 'Deshabilitado', perfilesHabilitados: [],
      permisoCarpeta: null, esCarpetaCompartida: true };
    const componente = componenteConCatalogo([habilitada, deshabilitada]);
    componente.permisosCarpetaBorrador.set(new Map([[10, '' as any]]));
    expect(componente.validacionesEstadoPerfiles()).toContain(
      'Para habilitar Comunicaciones, selecciona LECTURA o LECTURA Y ESCRITURA.');
    componente.permisosCarpetaBorrador.set(new Map([[10, 'LECTURA']]));
    const accesos = componente.catalogo()!;
    expect(componente.carpetasCompartidasHabilitadas(accesos).map((sistema: SistemaAcceso) => sistema.nombre))
      .toEqual(['Comunicaciones']);
    expect(accesos.grupos[0].sistemas.map((sistema: SistemaAcceso) => sistema.nombre)).toEqual(['Comunicaciones', 'Finanzas']);
    expect(componente.grupoTieneRecursosVisibles(accesos.grupos[0])).toBe(false);
  });
});
