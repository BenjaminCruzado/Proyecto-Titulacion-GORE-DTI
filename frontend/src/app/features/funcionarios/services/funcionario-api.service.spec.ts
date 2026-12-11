import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { FuncionarioApiService } from './funcionario-api.service';

describe('FuncionarioApiService: historial de tickets del solicitante', () => {
  let api: FuncionarioApiService;
  let http: HttpTestingController;
  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    api = TestBed.inject(FuncionarioApiService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('consulta el historial paginado de tickets asociados al funcionario', () => {
    let result: any;
    api.historialTicketsSolicitante(42, 1, 10).subscribe(value => result = value);
    const request = http.expectOne(r => r.url === '/api/support/tickets/requester/42'
      && r.params.get('page') === '1' && r.params.get('size') === '10');
    expect(request.request.method).toBe('GET');
    request.flush({ contenido: [], pagina: 1, tamano: 10, totalElementos: 0, totalPaginas: 0 });
    expect(result.pagina).toBe(1);
  });
});
