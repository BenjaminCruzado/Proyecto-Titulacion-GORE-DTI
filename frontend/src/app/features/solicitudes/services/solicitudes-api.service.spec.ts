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
});
