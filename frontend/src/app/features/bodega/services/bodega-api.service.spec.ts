import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { BodegaApiService } from './bodega-api.service';

describe('BodegaApiService', () => {
  let service: BodegaApiService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(BodegaApiService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('envía filtros de ubicación, categoría, estado y búsqueda al listado', () => {
    service.listar({ q: 'Dell', ubicacionId: 1, categoria: 'Principal', tipoEquipo: 'Notebook', estado: 'En Bodega', page: 0, size: 20 }).subscribe();
    const request = http.expectOne((req) => req.url === '/api/bodega/activos');
    expect(request.request.params.get('ubicacionId')).toBe('1');
    expect(request.request.params.get('categoria')).toBe('Principal');
    expect(request.request.params.get('tipoEquipo')).toBe('Notebook');
    expect(request.request.params.get('estado')).toBe('En Bodega');
    expect(request.request.params.get('q')).toBe('Dell');
    request.flush({ contenido: [], pagina: 0, tamano: 20, totalElementos: 0, totalPaginas: 0 });
  });

  it('envía la baja como JSON sin carga documental', () => {
    const payload = { motivoFormal: 'Obsolescencia', numeroResolucion: 'RES-1', fechaResolucion: '2026-11-02', destino: 'Reciclaje', observacion: 'Sin repuestos' };
    service.operar('baja', 7, payload).subscribe();
    const request = http.expectOne('/api/bodega/activos/7/baja');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual(payload);
    expect(request.request.body instanceof FormData).toBe(false);
    request.flush({ idActivo: 7, estadoOperativo: 'Dado de Baja', etiquetaEstado: 'Dado de Baja', idBodega: null, ubicacionBodega: null });
  });

  it('usa el endpoint dedicado para la salida explícita a stock', () => {
    service.operar('salida-stock', 4, { observacion: 'Revisado' }).subscribe();
    const request = http.expectOne('/api/bodega/activos/4/salida-stock');
    expect(request.request.body).toEqual({ observacion: 'Revisado' });
    request.flush({ idActivo: 4, estadoOperativo: 'Disponible', etiquetaEstado: 'Operativo', idBodega: null, ubicacionBodega: null });
  });
});
