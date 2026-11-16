import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { SolicitudesApiService } from '../services/solicitudes-api.service';
import { JsonValue, SolicitudPreparacion } from '../models/solicitud.model';
import { SolicitudDetallePageComponent } from './solicitud-detalle-page.component';
import { SolicitudDetalle } from '../models/solicitud.model';

describe('SolicitudDetallePageComponent: motivos de aprobación', () => {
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
    expect(pagina.puedeAprobar()).toBe(false);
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
    pagina.progreso = signal({ revision: 4 });
    pagina.usuarioPreparacion = { exportarPreparacion: () => preparado.usuario };
    pagina.accesosPreparacion = { exportarPreparacion: () => ({
      accesos: preparado.accesos,
      intranets: preparado.intranets,
      plataformas: preparado.plataformas,
      carpetas: preparado.carpetas,
    }) };
    pagina.carpetasPreparacion = { exportarPreparacion: () => ({ carpetas: preparado.carpetas }) };
    pagina.gruposCorreoPreparacion = { exportarPreparacion: () => preparado.gruposCorreo };
    pagina.methasysPreparacion = { exportarPreparacion: () => preparado.methasys };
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
        estadoSolicitud: 'Procesado',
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
      ],
    }).compileComponents();
  });

  function abrirFicha(datosJsonRecibidos: JsonValue | null = payloadOriginal as JsonValue) {
    const fixture = TestBed.createComponent(SolicitudDetallePageComponent);
    const item = {
      idSolicitud: 16,
      codigoSolicitud: 'PRUEBA-HABILITACION-20261112-002',
      tipoSolicitud: 'Habilitacion',
      estadoSolicitud: 'Procesado',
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
    pagina.detalle = signal({ tipoSolicitud: 'Habilitacion', estadoSolicitud: 'Procesado' });
    expect(pagina.esHabilitacionProcesada()).toBe(true);
    pagina.detalle.set({ tipoSolicitud: 'Habilitacion', estadoSolicitud: 'Pendiente' });
    expect(pagina.esHabilitacionProcesada()).toBe(false);
    pagina.detalle.set({ tipoSolicitud: 'Modificacion', estadoSolicitud: 'Procesado' });
    expect(pagina.esHabilitacionProcesada()).toBe(false);
    pagina.detalle.set({ tipoSolicitud: 'Deshabilitacion', estadoSolicitud: 'Procesado' });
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

  it('abre una vista de solo lectura con el JSON recibido y copia ese mismo JSON', async () => {
    const fixture = abrirFicha();
    fixture.detectChanges();
    const boton = [...fixture.nativeElement.querySelectorAll('button')]
      .find((item: HTMLButtonElement) => item.textContent?.trim() === 'Ver solicitud original') as HTMLButtonElement;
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
    const boton = [...fixture.nativeElement.querySelectorAll('button')]
      .find((item: HTMLButtonElement) => item.textContent?.trim() === 'Ver solicitud original') as HTMLButtonElement;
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
      estadoSolicitud: 'Procesado',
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
      estadoSolicitud: 'Procesado',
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
      estadoSolicitud: 'Procesado',
      fechaRecepcion: '2026-11-12T12:00:00Z',
      datosJsonRecibidos: payloadOriginal as JsonValue,
      resultadoProcesado: version2 as JsonValue,
    }));
    const fixture = TestBed.createComponent(SolicitudDetallePageComponent);
    fixture.detectChanges();

    const seccion = fixture.nativeElement.querySelector('.processed-summary') as HTMLElement;
    expect(fixture.componentInstance.snapshotCompleto()).toBe(true);
    expect(seccion.textContent).toContain('Piso 8');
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
    expect(pagina.ubicacionSnapshot('0')).toBe('Oficina de Partes');
    expect(pagina.ubicacionSnapshot(0)).toBe('Oficina de Partes');
    expect(pagina.ubicacionSnapshot('10')).toBe('Piso 10');
    expect(pagina.ubicacionSnapshot('Piso 10')).toBe('Piso 10');
    expect(pagina.ubicacionSnapshot(null)).toBe('No informado');
  });
});
