import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { SolicitudesApiService } from '../services/solicitudes-api.service';
import { JsonValue, SolicitudPreparacion } from '../models/solicitud.model';
import { SolicitudDetallePageComponent } from './solicitud-detalle-page.component';
import { SolicitudDetalle } from '../models/solicitud.model';
import { AccesosSolicitudComponent } from '../components/accesos-solicitud.component';
import { GruposCorreoSolicitudComponent } from '../components/grupos-correo-solicitud.component';
import { MethasysPreparacionComponent } from '../components/methasys-preparacion.component';
import { UsuarioPreparacionComponent } from '../components/usuario-preparacion.component';
import { AuthService } from '../../../core/auth/auth.service';

describe('SolicitudDetallePageComponent: motivos de aprobación', () => {
  it('incluye perfiles directos en datos_json_preparacion sin reemplazar los perfiles AppScript', () => {
    const solicitado = { claveOrigen: 'plataformas:0', codigo: 'APP-001', idSistema: 11,
      perfil: 'Sujeto activo', decision: 'HABILITAR' };
    const directo = { fuente: 'plataformas', codigo: 'APP-001', idSistema: 11,
      perfil: 'Sujeto pasivo', decision: 'NO_HABILITAR' };
    const pagina = Object.create(SolicitudDetallePageComponent.prototype) as any;
    pagina.progreso = signal({ schemaVersion: 1, revision: 4 });
    pagina.usuarioPreparacion = { exportarPreparacion: () => ({ rut: '12345678-5' }) };
    pagina.accesosPreparacion = {
      exportarPreparacion: () => ({ accesos: [], intranets: [], plataformas: [solicitado], carpetas: [] }),
      exportarAccesosDirectos: () => [directo],
    };
    pagina.carpetasPreparacion = { exportarPreparacion: () => ({ carpetas: [] }) };
    pagina.gruposCorreoPreparacion = { exportarPreparacion: () => [] };
    pagina.methasysPreparacion = {
      exportarPreparacion: () => [],
      exportarSeleccion: () => ({ perfiles: [] }),
    };

    const preparacion = pagina.construirPreparacion() as SolicitudPreparacion;

    expect(preparacion.plataformas).toEqual([solicitado]);
    expect(preparacion.accesosDirectos).toEqual([directo]);
  });

  it('permite guardar desde Recibida y refleja el estado devuelto al completar el guardado', () => {
    const pagina = Object.create(SolicitudDetallePageComponent.prototype) as any;
    pagina.detalle = signal({ idSolicitud: 9, estadoSolicitud: 'Recibida' });
    pagina.usuarioPreparacion = {};
    pagina.accesosPreparacion = {};
    pagina.carpetasPreparacion = {};
    pagina.gruposCorreoPreparacion = {};
    pagina.methasysPreparacion = {};
    pagina.preparacionLista = () => true;
    pagina.construirPreparacion = () => ({ schemaVersion: 1, revision: 0 });
    pagina.firmaPreparacion = () => 'guardado';
    pagina.progreso = signal(null);
    pagina.guardandoProgreso = signal(false);
    pagina.mensajeProgreso = signal('');
    pagina.errorGuardarProgreso = signal('');
    pagina.api = { guardarProgreso: () => of({
      datosJsonPreparacion: { schemaVersion: 1, revision: 1 }, estadoSolicitud: 'Pendiente',
    }) };

    pagina.guardarProgreso();

    expect(pagina.detalle().estadoSolicitud).toBe('Pendiente');
    expect(pagina.guardandoProgreso()).toBe(false);
  });

  it('conserva los requisitos si el guardado del progreso falla', () => {
    const pagina = Object.create(SolicitudDetallePageComponent.prototype) as any;
    const pendientes = ['Completa el primer nombre (máximo 50 caracteres).', 'Selecciona una unidad organizacional del catálogo.'];
    pagina.detalle = signal({ idSolicitud: 9, estadoSolicitud: 'Pendiente' });
    pagina.usuarioPreparacion = {};
    pagina.accesosPreparacion = {};
    pagina.carpetasPreparacion = {};
    pagina.gruposCorreoPreparacion = {};
    pagina.methasysPreparacion = {};
    pagina.preparacionLista = () => true;
    pagina.construirPreparacion = () => ({ schemaVersion: 1, revision: 1 });
    pagina.guardandoProgreso = signal(false);
    pagina.mensajeProgreso = signal('');
    pagina.errorGuardarProgreso = signal('');
    pagina.mensajeErrorGuardar = () => 'No se pudo guardar.';
    pagina.motivosAprobacion = () => pendientes;
    pagina.motivosFormulario = () => pendientes;
    pagina.destinoMotivo = () => 'requisito-preparacion-general';
    pagina.api = { guardarProgreso: () => throwError(() => new Error('fallo de red')) };

    const antes = pagina.requisitosVisibles().map((item: { mensaje: string }) => item.mensaje);
    pagina.guardarProgreso();

    expect(pagina.errorGuardarProgreso()).toBe('No se pudo guardar.');
    expect(pagina.requisitosVisibles().map((item: { mensaje: string }) => item.mensaje)).toEqual(antes);
  });

  it('expone el motivo concreto que mantiene bloqueada la aprobación', () => {
    const pagina = Object.create(SolicitudDetallePageComponent.prototype) as any;
    pagina.detalle = signal({
      idSolicitud: 1,
      tipoSolicitud: 'Habilitacion',
      estadoSolicitud: 'Pendiente',
    } as SolicitudDetalle);
    pagina.cambiosSinGuardar = () => false;
    pagina.preparacionLista = () => true;
    pagina.hayDecisionesContradictorias = () => false;
    pagina.usuarioPreparacion = { motivosValidacionAprobacion: () => [] };
    pagina.accesosPreparacion = { motivosValidacionAprobacion: () => [
      'APP-002 (DocDigital): falta decidir el perfil «Administrador».',
    ] };
    pagina.carpetasPreparacion = { motivosValidacionAprobacion: () => [] };
    pagina.gruposCorreoPreparacion = { motivosValidacionAprobacion: () => [] };
    pagina.methasysPreparacion = { motivosValidacionAprobacion: () => [] };

    expect(pagina.motivosAprobacion()).toEqual([
      'APP-002 (DocDigital): falta decidir el perfil «Administrador».',
    ]);
    expect(pagina.puedeAprobar()).toBe(true);
  });

  it('muestra solo dos requisitos específicos y repone el siguiente al resolver uno', () => {
    const pagina = Object.create(SolicitudDetallePageComponent.prototype) as any;
    let pendientes = ['RUT inválido', 'Correo pendiente', 'Unidad sin seleccionar'];
    pagina.motivosAprobacion = () => pendientes;
    pagina.motivosFormulario = () => pendientes;
    pagina.destinoMotivo = (mensaje: string) => `destino-${mensaje}`;

    expect(pagina.requisitosPendientes()).toHaveLength(3);
    expect(pagina.requisitosVisibles().map((item: { mensaje: string }) => item.mensaje))
      .toEqual(['RUT inválido', 'Correo pendiente']);

    pendientes = pendientes.slice(1);
    expect(pagina.requisitosVisibles().map((item: { mensaje: string }) => item.mensaje))
      .toEqual(['Correo pendiente', 'Unidad sin seleccionar']);
    pendientes = [];
    expect(pagina.requisitosVisibles()).toEqual([]);
  });

  it('enruta el pendiente de un perfil de acceso a la decisión del perfil exacto', () => {
    const accesos = Object.create(AccesosSolicitudComponent.prototype) as any;
    const perfil = { key: 'plataformas:0:perfil:0', perfil: 'Administrador' };
    accesos.modo = 'preparacion';
    accesos.cargandoCatalogo = signal(false);
    accesos.errorCatalogo = signal('');
    accesos.gruposPreparacion = signal([{ nombre: 'Sistemas', recursos: [{
      key: 'plataformas:0', nombre: 'DocDigital', codigo: 'APP-002', perfiles: [perfil],
    }], subgrupos: [] }]);

    const destino = accesos.destinoMotivoAprobacion(
      'DocDigital (APP-002): falta decidir el perfil «Administrador».',
    );

    expect(destino).toBe(accesos.targetDecisionId(perfil.key));
  });

  it('enruta un dato del funcionario al control individual correspondiente', () => {
    const funcionario = Object.create(UsuarioPreparacionComponent.prototype) as any;
    expect(funcionario.destinoMotivoAprobacion('Completa una fecha de ingreso válida.'))
      .toBe('requisito-funcionario-fecha-ingreso');
  });

  it('enruta la decisión de un grupo de correo al registro específico', () => {
    const grupos = Object.create(GruposCorreoSolicitudComponent.prototype) as any;
    const correo = 'equipo@example.gov';
    grupos.cargando = signal(false);
    grupos.error = signal('');
    grupos.preparacion = signal([{ key: correo, correoSolicitado: correo, catalogo: { nombre: 'Equipo' }, referencias: [], decision: 'PENDIENTE' }]);

    expect(grupos.destinoMotivoAprobacion(`Falta decidir el grupo de correo ${correo}.`))
      .toBe(grupos.targetDecisionId(correo));
  });

  it('enruta un perfil Methasys al control del sistema identificado', () => {
    const methasys = Object.create(MethasysPreparacionComponent.prototype) as any;
    methasys.cargando = signal(false);
    methasys.error = signal('');
    methasys.grupos = signal([{ subgrupos: [{ nombre: 'Tesorería', perfiles: [{
      sistema: { idSistema: 71, codigoCatalogo: 'METH-71' }, decision: 'PENDIENTE',
    }] }] }]);

    expect(methasys.destinoMotivoAprobacion('Falta decidir el perfil Methasys METH-71 (Tesorería).'))
      .toBe(methasys.targetDecisionId(71));
  });

  it('desplaza y enfoca el control destino dentro de un acordeón', () => {
    const pagina = Object.create(SolicitudDetallePageComponent.prototype) as any;
    const acordeon = document.createElement('details');
    const resumen = document.createElement('summary');
    const boton = document.createElement('button');
    boton.id = 'requisito-prueba';
    (boton as any).scrollIntoView = vi.fn();
    acordeon.append(resumen, boton);
    document.body.appendChild(acordeon);

    pagina.navegarARequisito({ mensaje: 'pendiente', destino: boton.id });

    expect(acordeon.open).toBe(true);
    expect((boton as any).scrollIntoView).toHaveBeenCalled();
    expect(document.activeElement).toBe(boton);
    acordeon.remove();
  });

  it('no marca como pendientes cambios ya guardados cuando JSONB devuelve otro orden de claves', () => {
    const preparado: SolicitudPreparacion = {
      schemaVersion: 1,
      revision: 4,
      usuario: { rut: '12345678-5' } as SolicitudPreparacion['usuario'],
      accesos: [],
      intranets: [],
      plataformas: [{ claveOrigen: 'plataformas:0', codigo: 'APP-002', idSistema: 22,
        perfil: 'ADMINISTRADOR', decision: 'HABILITAR' }],
      gruposCorreo: [],
      carpetas: [],
      methasys: [],
    };
    const pagina = Object.create(SolicitudDetallePageComponent.prototype) as any;
    pagina.progreso = signal({ revision: 4, schemaVersion: 1 });
    pagina.usuarioPreparacion = { exportarPreparacion: () => preparado.usuario };
    pagina.accesosPreparacion = { exportarPreparacion: () => ({
      accesos: preparado.accesos,
      intranets: preparado.intranets,
      plataformas: preparado.plataformas,
      carpetas: preparado.carpetas,
    }) };
    pagina.carpetasPreparacion = { exportarPreparacion: () => ({ carpetas: preparado.carpetas }) };
    pagina.gruposCorreoPreparacion = { exportarPreparacion: () => preparado.gruposCorreo };
    pagina.methasysPreparacion = { exportarPreparacion: () => preparado.methasys, exportarSeleccion: () => ({
      idFuncionarioReferencia: null, habilitacionDirecta: false, deshabilitadoPorDti: false, referenciaEditada: false,
    }) };
    // PostgreSQL JSONB puede reordenar las propiedades del mismo objeto.
    pagina.firmaProgresoGuardado = pagina.firmaPreparacion({
      methasys: [], carpetas: [], gruposCorreo: [], plataformas: preparado.plataformas,
      intranets: [], accesos: [], usuario: preparado.usuario, revision: 4, schemaVersion: 1,
    });

    expect(pagina.cambiosSinGuardar()).toBe(false);
  });
});

describe('SolicitudDetallePageComponent: vista de Habilitación procesada', () => {
  const payloadOriginal = {
    tipoSolicitud: 'Habilitacion',
    usuario: { primerNombre: 'Nombre Janis', primerApellido: 'Apellido Janis' },
    plataformas: [{ codigo: 'APP-002', perfil: 'ADMINISTRADOR' }],
  };
  const snapshot = {
    snapshotVersion: 1,
    funcionario: {
      rut: '12345678-5', primerNombre: 'Ana', segundoNombre: '   ',
      primerApellido: 'Pérez', segundoApellido: null,
      unidad: { nombre: 'Unidad de prueba', tipoNivel: 'Unidad' },
    },
    accesos: [{ codigoCatalogo: 'APP-002', observaciones: ' No INFORMADO ', permisoCarpeta: 'no informado', otro: 'No informado' }],
    gruposCorreo: [],
  };
  let api: { obtener: ReturnType<typeof vi.fn>; obtenerProgreso: ReturnType<typeof vi.fn> };

  beforeEach(async () => {
    api = {
      obtener: vi.fn(() => of({
        idSolicitud: 16,
        codigoSolicitud: 'PRUEBA-HABILITACION-20261112-002',
        tipoSolicitud: 'Habilitacion',
        estadoSolicitud: 'Procesada',
        fechaRecepcion: '2026-11-12T12:00:00Z',
        datosJsonRecibidos: payloadOriginal as JsonValue,
        resultadoProcesado: snapshot as JsonValue,
      })),
      obtenerProgreso: vi.fn(() => of({
        idSolicitud: 16,
        datosJsonPreparacion: { schemaVersion: 1, usuario: { primerNombre: 'NO USAR PREPARACION' } },
      })),
    };
    await TestBed.configureTestingModule({
      imports: [SolicitudDetallePageComponent],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: {
          queryParamMap: { get: () => null },
          paramMap: { get: () => '16' },
        } } },
        { provide: SolicitudesApiService, useValue: api },
        { provide: AuthService, useValue: { usuario: signal({
          idFuncionario: 31, correoInstitucional: 'responsable@gore.cl', nombre: 'Responsable DTI Prueba', rol: 'PersonalDTI',
        }) } },
      ],
    }).compileComponents();
  });

  function abrirFicha(datosJsonRecibidos: JsonValue | null = payloadOriginal as JsonValue) {
    const fixture = TestBed.createComponent(SolicitudDetallePageComponent);
    const item = {
      idSolicitud: 16,
      codigoSolicitud: 'PRUEBA-HABILITACION-20261112-002',
      tipoSolicitud: 'Habilitacion',
      estadoSolicitud: 'Procesada',
      fechaRecepcion: '2026-11-12T12:00:00Z',
      datosJsonRecibidos,
      resultadoProcesado: snapshot as JsonValue,
    };
    api.obtener.mockReturnValue(of(item));
    fixture.detectChanges();
    return fixture;
  }

  it('muestra el botón solo para Habilitación procesada y arma el nombre final en un campo', () => {
    const pagina = Object.create(SolicitudDetallePageComponent.prototype) as any;
    pagina.detalle = signal({ tipoSolicitud: 'Habilitacion', estadoSolicitud: 'Procesada' });
    expect(pagina.esHabilitacionProcesada()).toBe(true);
    pagina.detalle.set({ tipoSolicitud: 'Habilitacion', estadoSolicitud: 'Pendiente' });
    expect(pagina.esHabilitacionProcesada()).toBe(false);
    pagina.detalle.set({ tipoSolicitud: 'Modificacion', estadoSolicitud: 'Procesada' });
    expect(pagina.esHabilitacionProcesada()).toBe(false);
    pagina.detalle.set({ tipoSolicitud: 'Deshabilitacion', estadoSolicitud: 'Procesada' });
    expect(pagina.esHabilitacionProcesada()).toBe(false);

    pagina.detalle.set({ resultadoProcesado: { funcionario: {
      primerNombre: '  Ana ', segundoNombre: null, primerApellido: 'Pérez', segundoApellido: '   Soto  ',
      unidad: { nombre: 'Unidad de prueba', tipoNivel: 'Unidad' },
    } } });
    expect(pagina.nombreCompletoSnapshot()).toBe('Ana Pérez Soto');
    expect(pagina.camposSnapshotFuncionario().find((campo: { key: string }) => campo.key === 'Nombre completo').value)
      .toBe('Ana Pérez Soto');
    expect(pagina.camposSnapshotFuncionario().some((campo: { key: string }) => campo.key === 'Primer nombre')).toBe(false);
    expect(pagina.camposSnapshotFuncionario().find((campo: { key: string }) => campo.key === 'Unidad').value)
      .toBe('Unidad de prueba');
  });

  it('muestra el responsable autenticado en la confirmación y los metadatos de auditoría en la solicitud procesada', () => {
    const fixture = abrirFicha();
    fixture.componentInstance.detalle.update((actual) => actual ? {
      ...actual,
      aprobacion: {
        idFuncionarioResponsable: 31,
        nombreResponsable: 'Responsable DTI Histórico',
        fechaProcesamiento: '2026-12-03T13:07:00Z',
      },
    } : actual);
    fixture.detectChanges();

    const detalle = [...fixture.nativeElement.querySelectorAll('.approval-metadata')]
      .find((elemento: HTMLElement) => elemento.textContent?.includes('Aprobó')) as HTMLElement;
    expect(detalle.textContent).toContain('Responsable DTI Histórico');
    expect(detalle.textContent).toContain('03-12-2026');

    fixture.componentInstance.confirmacionHabilitacionVisible.set(true);
    fixture.detectChanges();
    const modal = fixture.nativeElement.querySelector('.habilitacion-confirm-modal') as HTMLElement;
    expect(modal.textContent).toContain('Responsable DTI:');
    expect(modal.textContent).toContain('Responsable DTI Prueba');
    fixture.destroy();
  });

  it('abre una vista de solo lectura con el JSON recibido y copia ese mismo JSON', async () => {
    const fixture = abrirFicha();
    fixture.detectChanges();
    const boton = fixture.nativeElement.querySelector('button[aria-label="Visualizar JSON original"]') as HTMLButtonElement;
    expect(boton).toBeDefined();
    boton.click();
    fixture.detectChanges();

    const modal = fixture.nativeElement.querySelector('[role="dialog"]') as HTMLElement;
    const pre = modal.querySelector('pre') as HTMLElement;
    expect(modal.textContent).toContain(JSON.stringify(payloadOriginal, null, 2));
    expect(modal.textContent).not.toContain('NO USAR PREPARACION');
    expect(modal.textContent).not.toContain('12345678-5');
    expect(pre.textContent).toBe(JSON.stringify(payloadOriginal, null, 2));
    expect(modal.querySelector('textarea, input, [contenteditable="true"]')).toBeNull();

    const writeText = vi.fn().mockResolvedValue(undefined);
    const descriptor = Object.getOwnPropertyDescriptor(navigator, 'clipboard');
    Object.defineProperty(navigator, 'clipboard', { configurable: true, value: { writeText } });
    try {
      const copiar = [...modal.querySelectorAll('button')]
        .find((item: HTMLButtonElement) => item.textContent?.trim() === 'Copiar JSON') as HTMLButtonElement;
      copiar.click();
      await fixture.whenStable();
      expect(writeText).toHaveBeenCalledWith(JSON.stringify(payloadOriginal, null, 2));
      expect(modal.textContent).toContain('JSON original copiado.');
    } finally {
      if (descriptor) Object.defineProperty(navigator, 'clipboard', descriptor);
      else Reflect.deleteProperty(navigator, 'clipboard');
      fixture.destroy();
    }
  });

  it('avisa claramente si no hay JSON original disponible', () => {
    const fixture = abrirFicha(null);
    fixture.detectChanges();
    const boton = fixture.nativeElement.querySelector('button[aria-label="Visualizar JSON original"]') as HTMLButtonElement;
    expect(boton).toBeDefined();
    boton.click();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role="dialog"]')?.textContent)
      .toContain('No hay información original disponible para esta solicitud.');
    fixture.destroy();
  });

  it('oculta únicamente Observaciones y Permisos carpeta cuando dicen No informado', () => {
    const fixture = abrirFicha();
    fixture.detectChanges();
    const seccion = [...fixture.nativeElement.querySelectorAll('section.processed-summary')][0] as HTMLElement;
    expect(seccion.textContent).not.toContain('Observaciones');
    expect(seccion.textContent).not.toContain('Permisos carpeta');
    expect(seccion.textContent).toContain('Otro');
    expect(seccion.textContent).toContain('No informado');
    expect(fixture.componentInstance.ocultarCampoSnapshotSinInformacion('observaciones', ' No INFORMADO ')).toBe(true);
    expect(fixture.componentInstance.ocultarCampoSnapshotSinInformacion('permisoCarpeta', 'No informado')).toBe(true);
    expect(fixture.componentInstance.ocultarCampoSnapshotSinInformacion('observaciones', null)).toBe(true);
    expect(fixture.componentInstance.ocultarCampoSnapshotSinInformacion('permisoCarpeta', undefined)).toBe(true);
    expect(fixture.componentInstance.ocultarCampoSnapshotSinInformacion('observaciones', '')).toBe(true);
    expect(fixture.componentInstance.ocultarCampoSnapshotSinInformacion('otro', 'No informado')).toBe(false);
    expect(fixture.componentInstance.ocultarCampoSnapshotSinInformacion('observaciones', 'Ninguna')).toBe(false);
    fixture.destroy();
  });

  it('oculta filas nulas, vacías y No informado en los 37 accesos y conserva información real', () => {
    const accesos = Array.from({ length: 37 }, (_, indice) => ({
      codigoCatalogo: `APP-${String(indice + 1).padStart(3, '0')}`,
      nombreSistema: `Sistema ${indice + 1}`,
      observaciones: indice === 36 ? 'Perfiles habilitados: Administrador'
        : indice < 12 ? null : indice < 24 ? '' : ' No INFORMADO ',
      permisoCarpeta: indice === 36 ? 'Lectura y escritura'
        : indice < 12 ? null : indice < 24 ? '' : ' NO INFORMADO  ',
    }));
    const resultado = { ...snapshot, accesos };
    api.obtener.mockReturnValue(of({
      idSolicitud: 16,
      codigoSolicitud: 'PRUEBA-HABILITACION-20261112-002',
      tipoSolicitud: 'Habilitacion',
      estadoSolicitud: 'Procesada',
      fechaRecepcion: '2026-11-12T12:00:00Z',
      datosJsonRecibidos: payloadOriginal as JsonValue,
      resultadoProcesado: resultado as JsonValue,
    }));
    const fixture = TestBed.createComponent(SolicitudDetallePageComponent);
    fixture.detectChanges();

    const tituloAccesos = [...fixture.nativeElement.querySelectorAll('h3')]
      .find((elemento: HTMLHeadingElement) => elemento.textContent?.trim() === 'Accesos aplicados') as HTMLHeadingElement;
    const accesosAplicados = tituloAccesos.nextElementSibling as HTMLElement;
    const etiquetas = [...accesosAplicados.querySelectorAll('dt')].map((elemento) => elemento.textContent?.trim());
    expect(etiquetas.filter((etiqueta) => etiqueta === 'Observaciones')).toHaveLength(1);
    expect(etiquetas.filter((etiqueta) => etiqueta === 'Permisos carpeta')).toHaveLength(1);
    expect(etiquetas.filter((etiqueta) => etiqueta === 'Nombre Sistema')).toHaveLength(37);
    expect(etiquetas.filter((etiqueta) => etiqueta === 'Codigo Catalogo')).toHaveLength(37);
    expect(accesosAplicados.textContent).toContain('Perfiles habilitados: Administrador');
    expect(accesosAplicados.textContent).toContain('Lectura y escritura');
    expect(accesosAplicados.textContent).not.toContain('No informado');
    expect(accesosAplicados.querySelectorAll('ol.array-list > li')).toHaveLength(37);
    fixture.destroy();
  });

  it('mantiene jsonValue sin filtro en vistas ajenas a Accesos aplicados', () => {
    api.obtener.mockReturnValue(of({
      idSolicitud: 20,
      codigoSolicitud: 'MOD-TEST',
      tipoSolicitud: 'Modificacion',
      estadoSolicitud: 'Procesada',
      fechaRecepcion: '2026-11-12T12:00:00Z',
      datosJsonRecibidos: { detalleExtra: { observaciones: null, permisoCarpeta: null } },
      resultadoProcesado: null,
    }));
    const fixture = TestBed.createComponent(SolicitudDetallePageComponent);
    fixture.detectChanges();

    const original = fixture.nativeElement.querySelector('.original-column') as HTMLElement;
    expect(original.textContent).toContain('Observaciones');
    expect(original.textContent).toContain('Permiso Carpeta');
    expect(original.textContent).toContain('No informado');
    expect(fixture.nativeElement.querySelector('.processed-summary')).toBeNull();
    fixture.destroy();
  });

  it('muestra los campos del funcionario y permisos de carpeta de snapshots versión 2', () => {
    const version2 = {
      ...snapshot,
      snapshotVersion: 2,
      funcionario: { ...snapshot.funcionario, pisoUbicacion: '8', codigoMethasys: 12345 },
      accesos: [{ codigoCatalogo: 'FOLDER-1', nombreSistema: 'Carpeta 1', permisoCarpeta: 'LECTURA Y ESCRITURA' }],
      carpetasEvaluadas: [
        { claveOrigen: 'carpetas:0', codigoCatalogo: 'FOLDER-1', nombreSistema: 'Carpeta 1',
          permisoOriginal: 'LECTURA', permisoSeleccionado: 'LECTURA Y ESCRITURA',
          decision: 'HABILITAR', permisoAplicado: 'LECTURA Y ESCRITURA', permisoModificado: true },
        { claveOrigen: 'carpetas:1', codigoCatalogo: 'FOLDER-2', nombreSistema: 'Carpeta 2',
          permisoOriginal: 'LECTURA', permisoSeleccionado: 'LECTURA',
          decision: 'NO_HABILITAR', permisoAplicado: null, permisoModificado: false },
      ],
    };
    api.obtener.mockReturnValue(of({
      idSolicitud: 16,
      codigoSolicitud: 'PRUEBA-HABILITACION-20261112-002',
      tipoSolicitud: 'Habilitacion',
      estadoSolicitud: 'Procesada',
      fechaRecepcion: '2026-11-12T12:00:00Z',
      datosJsonRecibidos: payloadOriginal as JsonValue,
      resultadoProcesado: version2 as JsonValue,
    }));
    const fixture = TestBed.createComponent(SolicitudDetallePageComponent);
    fixture.detectChanges();

    const seccion = fixture.nativeElement.querySelector('.processed-summary') as HTMLElement;
    expect(fixture.componentInstance.snapshotCompleto()).toBe(true);
    expect(seccion.textContent).toContain('Piso/ubicación 8');
    expect(seccion.textContent).toContain('12345');
    expect(seccion.textContent).toContain('Permiso original: LECTURA');
    expect(seccion.textContent).toContain('Permiso aplicado: LECTURA Y ESCRITURA');
    expect(seccion.textContent).toContain('Permiso modificado por DTI');
    expect(seccion.textContent).toContain('No habilitar');
    const noModificada = fixture.componentInstance.carpetasEvaluadasSnapshot()[1];
    expect(fixture.componentInstance.permisoCarpetaModificado(noModificada)).toBe(false);
    fixture.destroy();
  });

  it('formatea cero como Oficina de Partes y no duplica el prefijo en snapshots antiguos', () => {
    const pagina = Object.create(SolicitudDetallePageComponent.prototype) as SolicitudDetallePageComponent;
    expect(pagina.ubicacionSnapshot('0')).toBe('OP');
    expect(pagina.ubicacionSnapshot(0)).toBe('OP');
    expect(pagina.ubicacionSnapshot('10')).toBe('10');
    expect(pagina.ubicacionSnapshot('Piso 10')).toBe('10');
    expect(pagina.ubicacionSnapshot(null)).toBe('—');
  });
});
