import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { SolicitudCatalogoApiService } from './solicitud-catalogo-api.service';

describe('SolicitudCatalogoApiService', () => {
  let service: SolicitudCatalogoApiService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(SolicitudCatalogoApiService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('consume el catálogo completo agrupado y clasificado por el servicio de accesos', () => {
    let recibido: ReturnType<SolicitudCatalogoApiService['listarSistemas']> extends import('rxjs').Observable<infer T> ? T : never;
    service.listarSistemas().subscribe((items) => recibido = items);
    const req = http.expectOne('/api/sistemas-institucionales/catalogo-completo');
    req.flush([
      { idSistema: 7, codigoCatalogo: 'GEN-007', grupo: 'Accesos generales', subgrupo: 'Administración',
        nombre: 'Sistema general', descripcion: null, estadoSistema: 'Activo', esCarpetaCompartida: false },
      { idSistema: 8, codigoCatalogo: 'FOL-008', grupo: 'Carpetas compartidas en Drive', subgrupo: null,
        nombre: 'Carpeta', descripcion: null, estadoSistema: 'Activo', esCarpetaCompartida: true },
    ]);
    expect(recibido!).toEqual([
      { idSistema: 7, codigoCatalogo: 'GEN-007', grupo: 'Accesos generales', subgrupo: 'Administración',
        nombre: 'Sistema general', descripcion: null, estadoSistema: 'Activo', esCarpetaCompartida: false },
      { idSistema: 8, codigoCatalogo: 'FOL-008', grupo: 'Carpetas compartidas en Drive', subgrupo: null,
        nombre: 'Carpeta', descripcion: null, estadoSistema: 'Activo', esCarpetaCompartida: true },
    ]);
  });

  it('consulta todos los grupos de correo mediante el endpoint de catálogo completo', () => {
    let recibido: unknown;
    service.listarGruposCorreo().subscribe((items) => recibido = items);
    const req = http.expectOne('/api/grupos-correo/catalogo-completo');
    req.flush([{ idGrupoCorreo: 1, nombre: 'gore', correo: 'gore@gore.cl' }]);
    expect(recibido).toEqual([{ idGrupoCorreo: 1, nombre: 'gore', correo: 'gore@gore.cl' }]);
  });
});
