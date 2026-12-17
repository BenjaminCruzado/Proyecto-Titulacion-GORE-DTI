import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { SupportTicketApiService } from './support-ticket-api.service';

describe('SupportTicketApiService',()=>{
  let api:SupportTicketApiService;let http:HttpTestingController;
  beforeEach(()=>{TestBed.configureTestingModule({providers:[provideHttpClient(),provideHttpClientTesting()]});api=TestBed.inject(SupportTicketApiService);http=TestBed.inject(HttpTestingController);});
  afterEach(()=>http.verify());
  it('envía filtros de listado y conserva la respuesta paginada',()=>{
    let result:any;api.list({q:' TK260701 ',estado:'Nuevo',categoriaId:3,tecnicoId:42,prioridad:'Alta',fechaDesde:'2026-12-01',fechaHasta:'2026-12-09',page:1,size:20}).subscribe(v=>result=v);
    const request=http.expectOne(r=>r.url==='/api/support/tickets'&&r.params.get('q')==='TK260701'&&r.params.get('estado')==='Nuevo'&&r.params.get('categoriaId')==='3'&&r.params.get('tecnicoId')==='42'&&r.params.get('prioridad')==='Alta'&&r.params.get('fechaDesde')==='2026-12-01'&&r.params.get('fechaHasta')==='2026-12-09'&&r.params.get('page')==='1');
    expect(request.request.method).toBe('GET');request.flush({contenido:[],pagina:1,tamano:20,totalElementos:0,totalPaginas:0});expect(result.pagina).toBe(1);
  });
  it('consulta el historial paginado del funcionario con un endpoint separado',()=>{
    api.requesterTickets(42,2,10).subscribe();
    const request=http.expectOne(r=>r.url==='/api/support/tickets/requester/42'&&r.params.get('page')==='2'&&r.params.get('size')==='10');
    expect(request.request.method).toBe('GET');request.flush({contenido:[],pagina:2,tamano:10,totalElementos:0,totalPaginas:0});
  });
  it('consulta el detalle del ticket',()=>{
    api.detail(42).subscribe();http.expectOne('/api/support/tickets/42').flush({});
  });
  it('consulta únicamente el correo original asociado al ticket',()=>{
    api.originalMessage(42).subscribe();const request=http.expectOne('/api/support/tickets/42/original-message');
    expect(request.request.method).toBe('GET');request.flush({idMensaje:1,body:'Solicitud original',direction:'ENTRANTE'});
  });
  it('consulta canales y mensajes por canal sin mezclar las conversaciones',()=>{
    api.communicationChannels(42).subscribe();http.expectOne('/api/support/tickets/42/channels').flush([{channel:'NORMAL'},{channel:'INTERNO'}]);
    api.channelMessages(42,'INTERNO').subscribe();const request=http.expectOne(r=>r.url==='/api/support/tickets/42/channels/INTERNO/messages'&&r.params.get('size')==='20');expect(request.request.method).toBe('GET');request.flush({contenido:[],pagina:0,tamano:20,totalElementos:0,totalPaginas:0});
    api.timeline(42,2).subscribe();const timeline=http.expectOne(r=>r.url==='/api/support/tickets/42/timeline'&&r.params.get('page')==='2'&&r.params.get('size')==='20');expect(timeline.request.method).toBe('GET');timeline.flush({contenido:[],pagina:2,tamano:20,totalElementos:45,totalPaginas:3});
    api.reconcileNotification(42,5,true).subscribe();const recovery=http.expectOne('/api/support/tickets/42/notifications/5/reconcile');expect(recovery.request.method).toBe('POST');expect(recovery.request.body).toEqual({confirmNotFound:true});recovery.flush({status:'ACTIVO',message:'ok'});
  });
  it('consulta si la herramienta destructiva está habilitada en este entorno',()=>{
    let available=false;api.resetAvailability().subscribe(result=>available=result.available);
    const request=http.expectOne('/api/support/tickets/reset/availability');expect(request.request.method).toBe('GET');
    request.flush({available:true});expect(available).toBe(true);
  });
  it('envía la confirmación literal mediante POST',()=>{
    api.resetData('REINICIAR').subscribe();const request=http.expectOne('/api/support/tickets/reset');
    expect(request.request.method).toBe('POST');expect(request.request.body).toEqual({confirmation:'REINICIAR'});
    request.flush({ticketsDeleted:2,messagesDeleted:3,conversationsDeleted:2,auditEntriesDeleted:2,alertsDeleted:0,spamEntriesDeleted:0,countersDeleted:1});
  });
  it('usa los endpoints de gestión y transmite los cambios con PATCH',()=>{
    api.categories().subscribe();http.expectOne('/api/support/tickets/management/categories').flush([]);
    api.priorities().subscribe();http.expectOne('/api/support/tickets/management/priorities').flush([]);
    api.technicians().subscribe();http.expectOne('/api/support/tickets/management/technicians').flush([]);
    api.audit(42).subscribe();http.expectOne('/api/support/tickets/42/audit').flush([]);
    api.notifications(42).subscribe();http.expectOne('/api/support/tickets/42/notifications').flush([]);
    api.historicalEvents(42).subscribe();http.expectOne('/api/support/tickets/42/historical-events').flush([]);
    api.assign(42,9,'Asignación inicial','INTERNO',3).subscribe();const assign=http.expectOne('/api/support/tickets/42/assignment');expect(assign.request.method).toBe('PATCH');expect(assign.request.body).toEqual({technicianId:9,comment:'Asignación inicial',communicationMode:'INTERNO',categoryId:3});assign.flush({});
    api.updateCommunicationMode(42,'NORMAL').subscribe();const mode=http.expectOne('/api/support/tickets/42/communication-mode');expect(mode.request.method).toBe('PATCH');expect(mode.request.body).toEqual({mode:'NORMAL'});mode.flush({});
    api.informHistoricalEvents(42,[1,2]).subscribe();const historical=http.expectOne('/api/support/tickets/42/historical-notifications');expect(historical.request.method).toBe('POST');expect(historical.request.body).toEqual({eventIds:[1,2],includeEarlierEvents:null});historical.flush({notificationId:5,status:'PENDIENTE',eventCount:2,message:'queued'});
    api.decideAutomaticHistoricalNotification(42,6,true).subscribe();const decision=http.expectOne('/api/support/tickets/42/historical-notifications/6/decision');expect(decision.request.method).toBe('POST');expect(decision.request.body).toEqual({includeEarlierEvents:true});decision.flush({notificationId:6,status:'PENDIENTE',eventCount:2,message:'queued'});
    api.retryHistoricalNotification(42,5).subscribe();const retry=http.expectOne('/api/support/tickets/42/historical-notifications/5/retry');expect(retry.request.method).toBe('POST');retry.flush({notificationId:5,status:'PENDIENTE',eventCount:2,message:'retry'});
    api.updatePriority(42,'Alta','ajuste').subscribe();const priority=http.expectOne('/api/support/tickets/42/priority');expect(priority.request.method).toBe('PATCH');expect(priority.request.body).toEqual({priority:'Alta',comment:'ajuste'});priority.flush({});
    api.updateState(42,'Resuelto','', 'Solución').subscribe();const state=http.expectOne('/api/support/tickets/42/state');expect(state.request.method).toBe('PATCH');state.flush({});
  });
});
