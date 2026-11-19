import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { LicenciaApiService } from './licencia-api.service';

describe('LicenciaApiService',()=>{
  let service:LicenciaApiService;let http:HttpTestingController;
  beforeEach(()=>{TestBed.configureTestingModule({providers:[provideHttpClient(),provideHttpClientTesting()]});service=TestBed.inject(LicenciaApiService);http=TestBed.inject(HttpTestingController);});
  afterEach(()=>http.verify());
  it('solicita listado con filtros y paginación',()=>{
    service.listar({q:'Microsoft',proveedorId:3,tipo:'Suscripción',estado:'Por Vencer',page:2,size:10}).subscribe();
    const req=http.expectOne(r=>r.url==='/api/licencias');expect(req.request.method).toBe('GET');expect(req.request.params.get('q')).toBe('Microsoft');expect(req.request.params.get('proveedorId')).toBe('3');expect(req.request.params.get('estado')).toBe('Por Vencer');req.flush({contenido:[],pagina:2,tamano:10,totalElementos:0,totalPaginas:0});
  });
  it('envía alta de licencia con proveedor nuevo en una solicitud',()=>{
    const body={nombreSoftware:'Suite',tipoLicencia:'Suscripción',proveedorNuevo:{rut:'12345678-9',razonSocial:'Proveedor'},cantidadTotal:20,fechaInicio:'2026-01-01',fechaVencimiento:'2026-12-31',diasAlertaPrevia:30};
    service.crear(body).subscribe();const req=http.expectOne('/api/licencias');expect(req.request.method).toBe('POST');expect(req.request.body).toEqual(body);req.flush({});
  });
  it('aplica el cambio masivo por PUT y emite actualización de alertas',()=>{
    let updated=false;service.alertasActualizadas.subscribe(()=>updated=true);service.cambiarDiasMasivo(60).subscribe();
    const req=http.expectOne('/api/licencias/alertas/dias');expect(req.request.method).toBe('PUT');expect(req.request.body).toEqual({diasAlertaPrevia:60});req.flush({diasAlertaPrevia:60,licenciasActualizadas:4});expect(updated).toBe(true);
  });
  it('consulta historial y proveedores por sus rutas',()=>{
    service.historial(5,1,10).subscribe();http.expectOne(r=>r.url==='/api/licencias/5/historial'&&r.params.get('page')==='1').flush({contenido:[],pagina:1,tamano:10,totalElementos:0,totalPaginas:0});
    service.proveedores('prove').subscribe();http.expectOne(r=>r.url==='/api/proveedores'&&r.params.get('q')==='prove').flush([]);
  });
});
