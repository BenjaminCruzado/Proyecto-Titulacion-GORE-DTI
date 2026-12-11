import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { signal } from '@angular/core';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { SupportTicketApiService } from '../services/support-ticket-api.service';
import { AuthService } from '../../../core/auth/auth.service';
import { SupportTicketDetailPageComponent } from './support-ticket-detail-page.component';

describe('SupportTicketDetailPageComponent',()=>{
  const api={detail:vi.fn(),messages:vi.fn(),communicationChannels:vi.fn(),channelMessages:vi.fn(),timeline:vi.fn(),reconcileNotification:vi.fn(),categories:vi.fn(),priorities:vi.fn(),technicians:vi.fn(),audit:vi.fn(),notifications:vi.fn(),historicalEvents:vi.fn(),updateCategory:vi.fn(),updatePriority:vi.fn(),assign:vi.fn(),updateCommunicationMode:vi.fn(),informHistoricalEvents:vi.fn(),decideAutomaticHistoricalNotification:vi.fn(),retryHistoricalNotification:vi.fn(),updateState:vi.fn(),addInternalComment:vi.fn()};
  beforeEach(()=>{
    api.detail.mockReset().mockReturnValue(of({idTicket:9,codigoTicket:'TK261201',emailRemitente:'persona@example.org',asunto:'Equipo sin red',estadoTicket:'Nuevo',fechaEnvioCorreo:'2026-12-08T10:00:00Z',fechaCreacionTicket:'2026-12-09T10:00:00Z',modoComunicacion:'NORMAL',conversaciones:[{idConversacion:1,gmailThreadId:'thread-1',fechaCreacion:'2026-12-09T10:00:00Z'}]}));
    api.messages.mockReset().mockReturnValue(of({contenido:[{idMensaje:1,gmailMessageId:'msg1',remitenteExterior:'soporte@gorearaucania.cl',remitenteOriginal:'persona@example.org',asunto:'Equipo sin red',cuerpo:'Texto completo\nFirma',fechaEnvioOriginal:'2026-12-08T10:00:00Z',direccion:'ENTRANTE'}],pagina:0,tamano:50,totalElementos:1,totalPaginas:1}));
    api.communicationChannels.mockReset().mockReturnValue(of([{idCanal:7,channel:'NORMAL',gmailThreadId:'thread-1',status:'ACTIVO',lastError:null,updatedAt:'2026-12-09T10:00:00Z'}]));
    api.channelMessages.mockReset().mockReturnValue(of({contenido:[{idMensaje:1,gmailMessageId:'msg1',sender:'persona@example.org',recipientsTo:'soporte@gore.cl',recipientsCc:null,subject:'Equipo sin red',body:'Texto completo\nFirma',sentAt:'2026-12-08T10:00:00Z',direction:'ENTRANTE'}],pagina:0,tamano:20,totalElementos:1,totalPaginas:1}));
    api.timeline.mockReset().mockReturnValue(of({contenido:[{id:'M:1',occurredAt:'2026-12-08T10:00:00Z',kind:'MENSAJE',actor:'persona@example.org',description:'Equipo sin red\nTexto completo',channel:'NORMAL',direction:'ENTRANTE',notificationStatus:null}],pagina:0,tamano:20,totalElementos:1,totalPaginas:1}));api.reconcileNotification.mockReset().mockReturnValue(of({status:'ACTIVO',message:'ok'}));
    api.categories.mockReset().mockReturnValue(of([{id:1,name:'Redes'}]));api.priorities.mockReset().mockReturnValue(of([{name:'Media'}]));api.technicians.mockReset().mockReturnValue(of([{id:2,name:'Técnico DTI',email:'tecnico@gore.cl',role:'PersonalDTI'}]));api.audit.mockReset().mockReturnValue(of([]));api.notifications.mockReset().mockReturnValue(of([]));api.historicalEvents.mockReset().mockReturnValue(of([]));api.updateCommunicationMode.mockReset().mockReturnValue(of({}));api.informHistoricalEvents.mockReset().mockReturnValue(of({notificationId:41,status:'PENDIENTE',eventCount:1,message:'queued',confirmationRequired:false,earlierEvents:[]}));api.decideAutomaticHistoricalNotification.mockReset().mockReturnValue(of({notificationId:41,status:'PENDIENTE',eventCount:1,message:'queued',confirmationRequired:false,earlierEvents:[]}));api.retryHistoricalNotification.mockReset().mockReturnValue(of({notificationId:41,status:'PENDIENTE',eventCount:1,message:'retry',confirmationRequired:false,earlierEvents:[]}));
    TestBed.configureTestingModule({imports:[SupportTicketDetailPageComponent],providers:[provideRouter([]),{provide:ActivatedRoute,useValue:{snapshot:{paramMap:convertToParamMap({id:'9'})}}},{provide:SupportTicketApiService,useValue:api}]});
  });
  it('muestra asunto, remitente, cuerpo y diferencia envío original de creación del ticket',()=>{
    const fixture=TestBed.createComponent(SupportTicketDetailPageComponent);fixture.detectChanges();const text=fixture.nativeElement.textContent;
    expect(text).toContain('TK261201');expect(text).toContain('Equipo sin red');expect(text).toContain('Solicitante');expect(text).toContain('persona@example.org');
    expect(text).toContain('Fecha de envío');expect(text).toContain('Fecha de creación');expect(text).toContain('08-12-2026');expect(text).toContain('09-12-2026');expect(fixture.nativeElement.querySelector('.back-link').getAttribute('href')).toBe('/mesa-soporte/tickets');
    expect(fixture.nativeElement.querySelector('pre').textContent).toContain('Texto completo');expect(api.channelMessages).toHaveBeenCalledWith(9,'NORMAL',0,20);expect(api.timeline).toHaveBeenCalledWith(9,0,20);expect(text).toContain('Conversación externa — NORMAL');expect(text).toContain('Cronología del ticket');fixture.destroy();
  });
  it('permite al Practicante leer detalle e historial pero oculta las mutaciones',()=>{
    TestBed.overrideProvider(AuthService,{useValue:{usuario:signal({idFuncionario:8,correoInstitucional:'practicante@gorearaucania.cl',nombre:'Practicante DTI',rol:'Practicante'})}});
    const fixture=TestBed.createComponent(SupportTicketDetailPageComponent);fixture.detectChanges();const text=fixture.nativeElement.textContent;
    expect(text).toContain('TK261201');expect(text).toContain('Cronología del ticket');expect(text).toContain('Conversación externa — NORMAL');
    expect(fixture.nativeElement.textContent).not.toContain('Guardar categoría');expect(fixture.nativeElement.textContent).not.toContain('Resolver ticket');expect(fixture.nativeElement.textContent).not.toContain('Agregar comentario interno');fixture.destroy();
  });
  it('indica fecha original no disponible y presenta HTML como texto inerte',()=>{
    api.detail.mockReturnValue(of({idTicket:9,codigoTicket:'TK261201',emailRemitente:'persona@example.org',asunto:'Equipo sin red',estadoTicket:'Nuevo',fechaEnvioCorreo:null,fechaCreacionTicket:'2026-12-09T10:00:00Z',conversaciones:[]}));
    api.channelMessages.mockReturnValue(of({contenido:[{idMensaje:1,gmailMessageId:'msg1',sender:'persona@example.org',recipientsTo:'soporte@gore.cl',recipientsCc:null,subject:'HTML',body:'<img src=x onerror=alert(1)>',sentAt:null,direction:'ENTRANTE'}],pagina:0,tamano:20,totalElementos:1,totalPaginas:1}));
    api.timeline.mockReturnValue(of({contenido:[{id:'M:1',occurredAt:null,kind:'MENSAJE',actor:'persona@example.org',description:'<img src=x onerror=alert(1)>',channel:'NORMAL',direction:'ENTRANTE',notificationStatus:null}],pagina:0,tamano:20,totalElementos:1,totalPaginas:1}));
    const fixture=TestBed.createComponent(SupportTicketDetailPageComponent);fixture.detectChanges();const text=fixture.nativeElement.textContent;
    expect(text).toContain('No disponible');expect(text).toContain('Fecha no disponible');expect(fixture.nativeElement.querySelector('img')).toBeNull();
    expect(fixture.nativeElement.querySelector('pre').textContent).toContain('<img src=x onerror=alert(1)>');fixture.destroy();
  });
  it('informa claramente cuando el ticket no existe',()=>{
    api.detail.mockReturnValue(throwError(()=>new HttpErrorResponse({status:404})));const fixture=TestBed.createComponent(SupportTicketDetailPageComponent);fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('El ticket solicitado no existe');fixture.destroy();
  });
  it('confirma el cambio de modo y actualiza mediante el endpoint',()=>{
    const fixture=TestBed.createComponent(SupportTicketDetailPageComponent);fixture.detectChanges();
    const button=[...fixture.nativeElement.querySelectorAll('button')].find((item:HTMLButtonElement)=>item.textContent.includes('Cambiar a Interno')) as HTMLButtonElement;button.click();fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Confirmar cambio de modo');
    const confirm=[...fixture.nativeElement.querySelectorAll('button')].find((item:HTMLButtonElement)=>item.textContent.includes('Confirmar cambio de modo')) as HTMLButtonElement;confirm.click();
    expect(api.updateCommunicationMode).toHaveBeenCalledWith(9,'INTERNO');fixture.destroy();
  });
  it('permite revisar y confirmar el envío de acontecimientos históricos seleccionados',()=>{
    api.historicalEvents.mockReturnValue(of([{id:44,event:'Reasignacion_Tecnico',actor:'Jefa DTI',oldValue:'Técnico anterior',newValue:'Técnico DTI',occurredAt:'2026-12-08T11:00:00Z',publicDetail:null,notificationId:null,notificationStatus:null,attempts:0,nextAttemptAt:null,lastError:null,sentAt:null}]));
    const fixture=TestBed.createComponent(SupportTicketDetailPageComponent);fixture.detectChanges();
    const open=[...fixture.nativeElement.querySelectorAll('button')].find((item:HTMLButtonElement)=>item.textContent.includes('Informar al solicitante')) as HTMLButtonElement;open.click();fixture.detectChanges();
    const checkbox=fixture.nativeElement.querySelector('input[type="checkbox"]') as HTMLInputElement;checkbox.click();fixture.detectChanges();
    const review=[...fixture.nativeElement.querySelectorAll('button')].find((item:HTMLButtonElement)=>item.textContent.includes('Revisar correo')) as HTMLButtonElement;review.click();fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Técnico anterior');expect(fixture.nativeElement.textContent).toContain('Técnico DTI');
    const send=[...fixture.nativeElement.querySelectorAll('button')].find((item:HTMLButtonElement)=>item.textContent.includes('Confirmar envío')) as HTMLButtonElement;send.click();
    expect(api.informHistoricalEvents).toHaveBeenCalledWith(9,[44]);fixture.destroy();
  });
  it('solicita una decisión cronológica y vuelve a enviar la selección incluyendo los anteriores',()=>{
    const older={id:40,event:'Asignacion_Tecnico',actor:'Jefa DTI',oldValue:null,newValue:'Técnico anterior',occurredAt:'2026-12-07T09:00:00Z',publicDetail:null,technicalOwner:null,notificationId:null,notificationStatus:null,attempts:0,nextAttemptAt:null,lastError:null,sentAt:null,eventStatus:'PENDIENTE'};
    api.historicalEvents.mockReturnValue(of([older,{id:44,event:'Reasignacion_Tecnico',actor:'Jefa DTI',oldValue:'Técnico anterior',newValue:'Técnico DTI',occurredAt:'2026-12-08T11:00:00Z',publicDetail:null,technicalOwner:null,notificationId:null,notificationStatus:null,attempts:0,nextAttemptAt:null,lastError:null,sentAt:null,eventStatus:'PENDIENTE'}]));
    api.informHistoricalEvents.mockReturnValueOnce(of({notificationId:0,status:'CONFIRMACION_REQUERIDA',eventCount:0,message:'decision',confirmationRequired:true,earlierEvents:[older]}));
    const fixture=TestBed.createComponent(SupportTicketDetailPageComponent);fixture.detectChanges();
    [...fixture.nativeElement.querySelectorAll('button')].find((b:HTMLButtonElement)=>b.textContent.includes('Informar al solicitante')).click();fixture.detectChanges();
    const checkbox=fixture.nativeElement.querySelectorAll('input[type="checkbox"]')[1] as HTMLInputElement;checkbox.click();fixture.detectChanges();
    [...fixture.nativeElement.querySelectorAll('button')].find((b:HTMLButtonElement)=>b.textContent.includes('Revisar correo')).click();fixture.detectChanges();
    [...fixture.nativeElement.querySelectorAll('button')].find((b:HTMLButtonElement)=>b.textContent.includes('Confirmar envío')).click();fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Hay acontecimientos anteriores pendientes');expect(api.informHistoricalEvents).toHaveBeenNthCalledWith(1,9,[44]);
    [...fixture.nativeElement.querySelectorAll('button')].find((b:HTMLButtonElement)=>b.textContent.includes('Incluir acontecimientos anteriores')).click();
    expect(api.informHistoricalEvents).toHaveBeenNthCalledWith(2,9,[44],true);fixture.destroy();
  });
  it('permite resolver una decisión automática persistida después de recargar el detalle',()=>{
    const reserved={id:43,event:'Reasignacion_Tecnico',actor:'Jefa DTI',oldValue:'Anterior',newValue:'Actual',occurredAt:'2026-12-08T11:00:00Z',publicDetail:null,technicalOwner:null,notificationId:51,notificationStatus:'ESPERA_DECISION',attempts:0,nextAttemptAt:null,lastError:null,sentAt:null,eventStatus:'RESERVADO'};
    api.notifications.mockReturnValue(of([{id:51,event:'RESOLUCION',recipient:'persona@example.org',cc:'tecnico@gore.cl',channel:'NORMAL',status:'ESPERA_DECISION',attempts:0,lastError:null,createdAt:'2026-12-09T11:00:00Z',sentAt:null}]));api.historicalEvents.mockReturnValue(of([reserved]));
    const fixture=TestBed.createComponent(SupportTicketDetailPageComponent);fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('La acción del ticket ya se guardó');
    [...fixture.nativeElement.querySelectorAll('button')].find((b:HTMLButtonElement)=>b.textContent.includes('Continuar sin incluirlos')).click();
    expect(api.decideAutomaticHistoricalNotification).toHaveBeenCalledWith(9,51,false);fixture.destroy();
  });
  it('permite seleccionar y enviar eventos internos mientras la modalidad actual es INTERNO',()=>{
    api.detail.mockReturnValue(of({idTicket:9,codigoTicket:'TK261201',emailRemitente:'persona@example.org',asunto:'Equipo sin red',estadoTicket:'En Progreso',fechaEnvioCorreo:'2026-12-08T10:00:00Z',fechaCreacionTicket:'2026-12-09T10:00:00Z',modoComunicacion:'INTERNO',conversaciones:[]}));
    api.historicalEvents.mockReturnValue(of([{id:46,event:'Reasignacion_Tecnico',actor:'Jefa DTI',oldValue:'Técnico anterior',newValue:'Técnico DTI',occurredAt:'2026-12-08T11:00:00Z',publicDetail:null,notificationId:null,notificationStatus:null,attempts:0,nextAttemptAt:null,lastError:null,sentAt:null}]));
    const fixture=TestBed.createComponent(SupportTicketDetailPageComponent);fixture.detectChanges();
    const open=[...fixture.nativeElement.querySelectorAll('button')].find((item:HTMLButtonElement)=>item.textContent.includes('Informar al solicitante')) as HTMLButtonElement;
    expect(open).toBeTruthy();open.click();fixture.detectChanges();
    const checkbox=fixture.nativeElement.querySelector('input[type="checkbox"]') as HTMLInputElement;checkbox.click();fixture.detectChanges();
    const review=[...fixture.nativeElement.querySelectorAll('button')].find((item:HTMLButtonElement)=>item.textContent.includes('Revisar correo')) as HTMLButtonElement;review.click();fixture.detectChanges();
    const send=[...fixture.nativeElement.querySelectorAll('button')].find((item:HTMLButtonElement)=>item.textContent.includes('Confirmar envío')) as HTMLButtonElement;send.click();
    expect(api.informHistoricalEvents).toHaveBeenCalledWith(9,[46]);fixture.destroy();
  });
  it('muestra fallos del outbox y ofrece reintento sin crear otra notificación',()=>{
    api.detail.mockReturnValue(of({idTicket:9,codigoTicket:'TK261201',emailRemitente:'persona@example.org',asunto:'Equipo sin red',estadoTicket:'En Progreso',fechaEnvioCorreo:'2026-12-08T10:00:00Z',fechaCreacionTicket:'2026-12-09T10:00:00Z',modoComunicacion:'INTERNO',conversaciones:[]}));
    api.historicalEvents.mockReturnValue(of([{id:45,event:'Asignacion_Tecnico',actor:'Jefa DTI',oldValue:null,newValue:'Técnico DTI',occurredAt:'2026-12-08T11:00:00Z',publicDetail:null,notificationId:41,notificationStatus:'FALLIDA',attempts:2,nextAttemptAt:'2026-12-08T12:00:00Z',lastError:'Gmail temporal',sentAt:null}]));
    const fixture=TestBed.createComponent(SupportTicketDetailPageComponent);fixture.detectChanges();
    const open=[...fixture.nativeElement.querySelectorAll('button')].find((item:HTMLButtonElement)=>item.textContent.includes('Ver estado de información histórica')) as HTMLButtonElement;open.click();fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Fallida · reintento programado');
    const retry=[...fixture.nativeElement.querySelectorAll('button')].find((item:HTMLButtonElement)=>item.textContent.includes('Reintentar envío')) as HTMLButtonElement;retry.click();
    expect(api.retryHistoricalNotification).toHaveBeenCalledWith(9,41);expect(api.informHistoricalEvents).not.toHaveBeenCalled();fixture.destroy();
  });
  it('indica cuando no hay acontecimientos históricos pendientes',()=>{
    api.detail.mockReturnValue(of({idTicket:9,codigoTicket:'TK261201',emailRemitente:'persona@example.org',asunto:'Equipo sin red',estadoTicket:'Resuelto',fechaEnvioCorreo:null,fechaCreacionTicket:'2026-12-09T10:00:00Z',modoComunicacion:'NORMAL',conversaciones:[]}));
    const fixture=TestBed.createComponent(SupportTicketDetailPageComponent);fixture.detectChanges();
    const open=[...fixture.nativeElement.querySelectorAll('button')].find((item:HTMLButtonElement)=>item.textContent.includes('Informar al solicitante')) as HTMLButtonElement;
    expect(open).toBeUndefined();fixture.destroy();
  });
  it('no muestra el botón sin eventos pendientes aunque el ticket esté en estado Nuevo o modo INTERNO',()=>{
    api.detail.mockReturnValue(of({idTicket:9,codigoTicket:'TK261201',emailRemitente:'persona@example.org',asunto:'Equipo sin red',estadoTicket:'Nuevo',fechaEnvioCorreo:null,fechaCreacionTicket:'2026-12-09T10:00:00Z',modoComunicacion:'INTERNO',conversaciones:[]}));
    const fixture=TestBed.createComponent(SupportTicketDetailPageComponent);fixture.detectChanges();
    expect([...fixture.nativeElement.querySelectorAll('button')].some((item:HTMLButtonElement)=>item.textContent.includes('Informar al solicitante'))).toBe(false);
    fixture.destroy();
  });
  it('presenta errores de carga de mensajes del canal',()=>{api.channelMessages.mockReturnValue(throwError(()=>new Error('offline')));const fixture=TestBed.createComponent(SupportTicketDetailPageComponent);fixture.detectChanges();expect(fixture.nativeElement.querySelector('[role="alert"]')).not.toBeNull();fixture.destroy();});
  it('recorre cronología y canales en páginas de 20 sin mezclar los estados NORMAL e INTERNO',()=>{
    api.communicationChannels.mockReturnValue(of([{idCanal:7,channel:'NORMAL',gmailThreadId:'normal',status:'ACTIVO',lastError:null,updatedAt:'2026-12-09T10:00:00Z'},{idCanal:8,channel:'INTERNO',gmailThreadId:null,status:'ACTIVO',lastError:null,updatedAt:'2026-12-09T10:00:00Z'}]));
    api.timeline.mockReturnValue(of({contenido:Array.from({length:20},(_,index)=>({id:`A:${index}`,occurredAt:`2026-12-08T10:${String(index).padStart(2,'0')}:00Z`,kind:'AUDITORIA' as const,actor:'Personal DTI',description:`Evento ${index}`,channel:'INTERNO' as const,direction:null,notificationStatus:null})),pagina:0,tamano:20,totalElementos:41,totalPaginas:3}));
    api.channelMessages.mockReturnValue(of({contenido:[],pagina:0,tamano:20,totalElementos:25,totalPaginas:2}));
    const fixture=TestBed.createComponent(SupportTicketDetailPageComponent);fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Página 1 de 3');expect(fixture.nativeElement.textContent).toContain('Página 1 de 2');
    const next=[...fixture.nativeElement.querySelectorAll('button')].find((button:HTMLButtonElement)=>button.textContent.trim()==='Siguiente') as HTMLButtonElement;next.click();
    expect(api.timeline).toHaveBeenCalledWith(9,1,20);expect(api.channelMessages).toHaveBeenCalledWith(9,'INTERNO',0,20);
    const internalNext=fixture.nativeElement.querySelector('nav[aria-label="Paginación de mensajes INTERNO"] button:last-child') as HTMLButtonElement;internalNext.click();
    expect(api.channelMessages).toHaveBeenCalledWith(9,'INTERNO',1,20);
    fixture.destroy();
  });
});
