import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { SolicitudPreparacion } from '../models/solicitud.model';
import { SolicitudesApiService } from './solicitudes-api.service';

describe('SolicitudesApiService: guardado de preparación', () => {
  let api: SolicitudesApiService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    api = TestBed.inject(SolicitudesApiService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('retorna el estado actualizado en el guardado general', () => {
    const progreso = { schemaVersion: 1, revision: 0 } as SolicitudPreparacion;
    let estado = '';

    api.guardarProgreso(8, progreso).subscribe((respuesta) => estado = respuesta.estadoSolicitud);

    const request = http.expectOne('/api/solicitudes-ficha/8/progreso');
    expect(request.request.method).toBe('PUT');
    request.flush({ idSolicitud: 8, datosJsonPreparacion: progreso, estadoSolicitud: 'Pendiente' });
    expect(estado).toBe('Pendiente');
  });

  it('retorna el estado actualizado en el guardado separado del funcionario', () => {
    const usuario = { rut: '12345678-5' } as SolicitudPreparacion['usuario'];
    let estado = '';

    api.guardarUsuarioPreparacion(8, 0, usuario).subscribe((respuesta) => estado = respuesta.estadoSolicitud);

    const request = http.expectOne('/api/solicitudes-ficha/8/progreso/usuario');
    expect(request.request.method).toBe('PUT');
    request.flush({
      idSolicitud: 8, datosJsonPreparacion: { schemaVersion: 1, revision: 1, usuario },
      estadoSolicitud: 'Pendiente',
    });
    expect(estado).toBe('Pendiente');
  });

  it('consulta la vista previa de deshabilitación desde el endpoint específico', () => {
    api.vistaPreviaDeshabilitacion(9).subscribe();
    const request = http.expectOne('/api/solicitudes-ficha/9/deshabilitacion/vista-previa');
    expect(request.request.method).toBe('GET');
    request.flush({ idSolicitud: 9 });
  });

  it('recupera el checklist persistente de deshabilitación', () => {
    api.checklistDeshabilitacion(9).subscribe();
    const request = http.expectOne('/api/solicitudes-ficha/9/deshabilitacion/checklist/sincronizar');
    expect(request.request.method).toBe('POST');
    request.flush({ idSolicitud: 9, revision: 1, tareas: [] });
  });

  it('persiste una marca con control optimista de versión', () => {
    api.marcarTareaDeshabilitacion(9, 15, 2, true).subscribe();
    const request = http.expectOne('/api/solicitudes-ficha/9/deshabilitacion/checklist/tareas/15');
    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual({ version: 2, completada: true });
    request.flush({ idSolicitud: 9, revision: 3, tareas: [] });
  });

  it('envía la huella de vista previa para ejecutar la deshabilitación', () => {
    api.ejecutarDeshabilitacion(9, 'snapshot', 4, 'checklist-hash').subscribe();
    const request = http.expectOne('/api/solicitudes-ficha/9/deshabilitacion/ejecutar');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ snapshotToken: 'snapshot', revisionChecklist: 4, snapshotChecklist: 'checklist-hash' });
    request.flush({ idSolicitud: 9, estadoSolicitud: 'Procesada' });
  });
});
