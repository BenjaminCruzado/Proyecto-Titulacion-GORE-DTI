import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { InduccionApiService } from './induccion-api.service';

describe('InduccionApiService', () => {
  let api: InduccionApiService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    api = TestBed.inject(InduccionApiService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('uses one category or the unclassified filter and does not combine them', () => {
    api.fichas({ categoriaId: 7, page: 0, size: 24 }).subscribe();
    const byCategory = http.expectOne(request => request.url === '/api/induccion/fichas' && request.params.get('categoriaId') === '7');
    expect(byCategory.request.params.has('sinCategoria')).toBe(false);
    byCategory.flush({ contenido: [], pagina: 0, tamano: 24, totalElementos: 0, totalPaginas: 0 });

    api.fichas({ sinCategoria: true }).subscribe();
    const without = http.expectOne(request => request.url === '/api/induccion/fichas' && request.params.get('sinCategoria') === 'true');
    expect(without.request.params.has('categoriaId')).toBe(false);
    without.flush({ contenido: [], pagina: 0, tamano: 24, totalElementos: 0, totalPaginas: 0 });
  });

  it('sends the category deletion preview revision as an If-Match precondition', () => {
    api.eliminarCategoria(3, 'revision-abc').subscribe();
    const request = http.expectOne('/api/induccion/categorias/3');
    expect(request.request.method).toBe('DELETE');
    expect(request.request.headers.get('If-Match')).toBe('"revision-abc"');
    request.flush({ idCategoriaInduccion: 3, nombreCategoria: 'Correo', asociacionesEliminadas: 2 });
  });
});
