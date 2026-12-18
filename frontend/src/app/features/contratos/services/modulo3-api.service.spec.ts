import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Modulo3ApiService } from './modulo3-api.service';

describe('Modulo3ApiService',()=>{
  let api:Modulo3ApiService;let http:HttpTestingController;
  beforeEach(()=>{TestBed.configureTestingModule({providers:[Modulo3ApiService,provideHttpClient(),provideHttpClientTesting()]});api=TestBed.inject(Modulo3ApiService);http=TestBed.inject(HttpTestingController);});
  afterEach(()=>http.verify());
  it('consulta licitaciones con filtros y paginación',()=>{
    api.licitaciones({q:'1234',estado:2,conContrato:false,page:1,size:20}).subscribe();
    const req=http.expectOne(r=>r.url==='/api/licitaciones'&&r.params.get('q')==='1234'&&r.params.get('estado')==='2'&&r.params.get('conContrato')==='false'&&r.params.get('page')==='1');
    expect(req.request.method).toBe('GET');req.flush({contenido:[],pagina:1,tamano:20,totalElementos:0,totalPaginas:0});
  });
  it('crea contrato por el endpoint persistente del módulo',()=>{
    const payload={numeroContrato:'C-26',nombreContrato:'Servicio',idTipoContrato:1,idProveedor:3,montoTotal:null,fechaInicio:'2026-01-01',fechaTermino:'2026-12-31',idLicitacion:null,idContratoOrigen:null,permiteRenovacion:false,diasAlertaContrato:60,estadoContrato:'En Ejecucion'};
    api.crearContrato(payload).subscribe();const req=http.expectOne('/api/contratos');expect(req.request.method).toBe('POST');expect(req.request.body).toEqual(payload);req.flush({});
  });
  it('crea licitación por POST a /api/licitaciones',()=>{
    const payload={numeroLicitacionId:'ID-2026-1',nombreLicitacion:'Servicio',idEstadoLicitacion:1,urlExpedienteDigital:null,fechaPublicacion:null,fechaCierre:null,fechaAdjudicacion:null,fechaResolucionAdjudicacion:null,numeroResolucionAdjudicacion:null,presupuestoEstimado:null,montoAdjudicado:null};
    api.crearLicitacion(payload as any).subscribe();const req=http.expectOne('/api/licitaciones');expect(req.request.method).toBe('POST');expect(req.request.body).toEqual(payload);req.flush({});
  });
  it('administra garantías bajo el contrato correspondiente',()=>{
    api.garantias(8).subscribe();const req=http.expectOne(r=>r.url==='/api/contratos/8/garantias'&&r.params.get('habilitada')==='true');expect(req.request.method).toBe('GET');req.flush([]);
  });
  it('actualiza configuración de alertas con el umbral elegido',()=>{
    api.actualizarConfiguracion(14,45,60).subscribe();const req=http.expectOne('/api/alertas/configuracion');expect(req.request.method).toBe('PUT');expect(req.request.body).toEqual({diasAnticipacionCierreLicitacion:14,diasAnticipacionContrato:45,diasAnticipacionGarantia:60});req.flush({diasAnticipacionCierreLicitacion:14,diasAnticipacionContrato:45,diasAnticipacionGarantia:60,actualizadoEn:'2026-01-01T00:00:00Z'});
  });
});
