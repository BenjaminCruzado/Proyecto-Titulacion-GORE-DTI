import { signal } from '@angular/core';
import { AccesosFuncionario, SistemaAcceso } from '../models/funcionario.model';
import { FuncionarioDetailPageComponent } from './funcionario-detail-page.component';

describe('FuncionarioDetailPageComponent: presentación de ubicación', () => {
  it('muestra Oficina de Partes y evita duplicar el prefijo en datos históricos', () => {
    const componente = Object.create(FuncionarioDetailPageComponent.prototype) as FuncionarioDetailPageComponent;
    expect(componente.ubicacionVisible('0')).toBe('Oficina de Partes');
    expect(componente.ubicacionVisible('10')).toBe('Piso 10');
    expect(componente.ubicacionVisible('Piso 10')).toBe('Piso 10');
    expect(componente.ubicacionVisible(null)).toBe('—');
  });

  it('permite gestionar accesos e historiales únicamente a PersonalDTI', () => {
    const componente = Object.create(FuncionarioDetailPageComponent.prototype) as any;
    componente.auth = { usuario: signal({ rol: 'Practicante' }) };
    expect(componente.puedeGestionar()).toBe(false);
    componente.auth.usuario.set({ rol: 'PersonalDTI' });
    expect(componente.puedeGestionar()).toBe(true);
  });
});

describe('FuncionarioDetailPageComponent: edición de permisos de carpeta', () => {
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
    const evento = (value: string) => ({ target: { value } }) as unknown as Event;

    componente.cambiarPermisoCarpeta(sistemas[0], evento('LECTURA Y ESCRITURA'));
    expect(componente.permisoCarpetaBorrador(sistemas[0])).toBe('LECTURA Y ESCRITURA');
    expect(componente.cambiosPermisosCarpetaPendientes()).toEqual([{
      idAcceso: 801, idSistema: 4, nombreSistema: 'Carpeta Uno',
      permisoAnterior: 'LECTURA', permisoNuevo: 'LECTURA Y ESCRITURA',
    }]);
    expect(componente.cambiosPermisosCarpetaPendientes()).toHaveLength(1);
    componente.cambiarPermisoCarpeta(sistemas[0], evento('LECTURA'));
    expect(componente.cambiosPermisosCarpetaPendientes()).toEqual([]);
  });

  it('habilitar carpeta deshabilitada muestra selector con LECTURA y permite escoger lectura y escritura', () => {
    const carpeta: SistemaAcceso = { idAcceso: 811, idSistema: 8, codigoCatalogo: 'FOLDER-8', nombre: 'Archivo',
      descripcion: null, estadoSistema: 'Activo', estadoAcceso: 'Deshabilitado', perfilesHabilitados: [],
      permisoCarpeta: null, esCarpetaCompartida: true };
    const componente = componenteConCatalogo([carpeta]);
    expect(componente.mostrarSelectorPermiso(carpeta)).toBe(false);
    expect(componente.permisoCarpetaBorrador(carpeta)).toBe('LECTURA');

    componente.cambiarEstado(carpeta, { target: { checked: true } } as unknown as Event);

    expect(componente.mostrarSelectorPermiso(carpeta)).toBe(true);
    expect(componente.permisoCarpetaBorrador(carpeta)).toBe('LECTURA');
    componente.cambiarPermisoCarpeta(carpeta, { target: { value: 'LECTURA Y ESCRITURA' } } as unknown as Event);
    expect(componente.permisoCarpetaBorrador(carpeta)).toBe('LECTURA Y ESCRITURA');
  });

  it('muestra selector y permite escoger permiso para una carpeta del DTO sin idAcceso', () => {
    const carpeta: SistemaAcceso = { idAcceso: null, idSistema: 45, codigoCatalogo: 'RESOURCE-X', nombre: 'Comunicaciones',
      descripcion: null, estadoSistema: 'Activo', estadoAcceso: 'Deshabilitado', perfilesHabilitados: [],
      permisoCarpeta: null, esCarpetaCompartida: true };
    const componente = componenteConCatalogo([carpeta]);

    expect(componente.esCarpetaEditable(carpeta)).toBe(true);
    expect(componente.permisoCarpetaBorrador(carpeta)).toBe('LECTURA');
    componente.cambiarEstado(carpeta, { target: { checked: true } } as unknown as Event);

    expect(componente.mostrarSelectorPermiso(carpeta)).toBe(true);
    expect(componente.permisoCarpetaBorrador(carpeta)).toBe('LECTURA');
    componente.cambiarPermisoCarpeta(carpeta, { target: { value: 'LECTURA Y ESCRITURA' } } as unknown as Event);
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
    componente.cambiarPermisoCarpeta(carpeta, { target: { value: 'LECTURA Y ESCRITURA' } } as unknown as Event);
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
    expect(componente.permisoCarpetaBorrador(carpeta)).toBe('LECTURA Y ESCRITURA');
    expect(componente.cambiosPendientes()).toEqual([]);
    expect(componente.cambiosPermisosCarpetaPendientes()).toEqual([]);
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
