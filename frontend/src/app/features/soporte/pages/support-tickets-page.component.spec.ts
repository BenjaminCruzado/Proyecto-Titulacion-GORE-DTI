import { TestBed } from '@angular/core/testing';
import { signal } from '@angular/core';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { SupportTicketApiService } from '../services/support-ticket-api.service';
import { SupportSlaApiService } from '../services/support-sla-api.service';
import { AuthService } from '../../../core/auth/auth.service';
import { SupportTicketsPageComponent } from './support-tickets-page.component';

describe('SupportTicketsPageComponent',()=>{
  const api={list:vi.fn(),resetAvailability:vi.fn(),resetData:vi.fn(),categories:vi.fn(),priorities:vi.fn(),technicians:vi.fn(),ingestionReview:vi.fn(),labelSyncStatus:vi.fn(),decideIngestionReview:vi.fn(),createTicketFromReview:vi.fn(),updateCategory:vi.fn(),updatePriority:vi.fn(),updateCommunicationMode:vi.fn(),assign:vi.fn(),updateState:vi.fn()};
  beforeEach(()=>{api.list.mockReset().mockReturnValue(of({contenido:[],pagina:0,tamano:20,totalElementos:0,totalPaginas:0}));api.resetAvailability.mockReset().mockReturnValue(of({available:false}));api.resetData.mockReset().mockReturnValue(of({ticketsDeleted:0,messagesDeleted:0,conversationsDeleted:0,auditEntriesDeleted:0,alertsDeleted:0,spamEntriesDeleted:0,countersDeleted:0}));api.categories.mockReset().mockReturnValue(of([{id:1,name:'Hardware'}]));api.priorities.mockReset().mockReturnValue(of([{name:'Alta'}]));api.technicians.mockReset().mockReturnValue(of([{id:7,name:'Técnica Uno',email:'tech@gore.cl',role:'PersonalDTI'}]));api.ingestionReview.mockReset().mockReturnValue(of({contenido:[],pagina:0,tamano:20,totalElementos:0,totalPaginas:0}));api.labelSyncStatus.mockReset().mockReturnValue(of({enabled:false,status:{reconciliation:{phase:'NO_INICIADA',cursorTicketId:0,ticketsReviewed:0,eligibleMessages:0,omittedMessages:0,errors:0,lastError:null,startedAt:null,finishedAt:null,totalTickets:0},queueCounts:{},recentErrors:[]}}));api.decideIngestionReview.mockReset().mockReturnValue(of({messageId:1,processingStatus:'PENDIENTE',message:'Decisión registrada'}));api.createTicketFromReview.mockReset().mockReturnValue(of({messageId:1,ticketId:15,ticketCode:'TK261210',processingStatus:'PROCESADO',message:'Creado'}));TestBed.configureTestingModule({imports:[SupportTicketsPageComponent],providers:[provideRouter([]),{provide:SupportTicketApiService,useValue:api},{provide:SupportSlaApiService,useValue:{alerts:vi.fn(()=>of({ticketsConAlertas:0,alertas:[]}))}}]});});
  it('muestra el estado vacío y permite refrescar el listado',()=>{
    const fixture=TestBed.createComponent(SupportTicketsPageComponent);fixture.detectChanges();expect(fixture.nativeElement.textContent).toContain('No hay tickets que mostrar');
    [...fixture.nativeElement.querySelectorAll('button')].find((b:HTMLButtonElement)=>b.textContent.includes('Actualizar')&&!b.textContent.includes('revisión'))!.click();fixture.detectChanges();expect(api.list).toHaveBeenCalledTimes(2);fixture.destroy();
  });
  it('oculta revisión y reinicio y no consulta sus endpoints para Practicante',()=>{
    TestBed.overrideProvider(AuthService,{useValue:{usuario:signal({idFuncionario:8,correoInstitucional:'practicante@gorearaucania.cl',nombre:'Practicante DTI',rol:'Practicante'})}});
    const fixture=TestBed.createComponent(SupportTicketsPageComponent);fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.review-section')).toBeNull();expect(fixture.nativeElement.textContent).not.toContain('Reiniciar datos de Mesa de Soporte');expect(api.ingestionReview).not.toHaveBeenCalled();expect(api.resetAvailability).not.toHaveBeenCalled();expect(fixture.nativeElement.querySelector('.filters')).not.toBeNull();fixture.destroy();
  });
  it('enlaza el listado al dashboard como página principal de Mesa de Soporte',()=>{
    const fixture=TestBed.createComponent(SupportTicketsPageComponent);fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Tickets de soporte');expect(fixture.nativeElement.querySelector('.dashboard-link').getAttribute('href')).toBe('/mesa-soporte');fixture.destroy();
  });
  it('identifica el filtro de alerta con su nombre y permite quitarlo sin borrar los demás filtros',()=>{
    const fixture=TestBed.createComponent(SupportTicketsPageComponent);fixture.detectChanges();const component=fixture.componentInstance;
    component.alertFilter.set('SLA_INCUMPLIDO');component.state.set('Nuevo');component.categoryId.set('1');fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.alert-filter-chip').textContent).toContain('SLA de resolución incumplido');
    const remove=fixture.nativeElement.querySelector('.alert-filter-chip button') as HTMLButtonElement;expect(remove.textContent).toContain('Quitar filtro de alerta');remove.click();fixture.detectChanges();
    expect(component.alertFilter()).toBe('');expect(component.state()).toBe('Nuevo');expect(component.categoryId()).toBe('1');expect(api.list).toHaveBeenLastCalledWith(expect.objectContaining({estado:'Nuevo',categoriaId:1,alerta:''}));fixture.destroy();
  });
  it('refreshes the currently alert-filtered table when the shared alert summary refreshes at 60 seconds',()=>{
    vi.useFakeTimers();const fixture=TestBed.createComponent(SupportTicketsPageComponent);fixture.detectChanges();
    fixture.componentInstance.alertFilter.set('NUEVO_INGRESO');vi.advanceTimersByTime(60_000);fixture.detectChanges();
    expect(api.list).toHaveBeenCalledTimes(2);expect(api.list).toHaveBeenLastCalledWith(expect.objectContaining({alerta:'NUEVO_INGRESO'}));
    fixture.destroy();vi.useRealTimers();
  });
  it('presenta tickets y navega al detalle desde la fila',()=>{
    api.list.mockReturnValue(of({contenido:[{idTicket:9,codigoTicket:'TK261201',emailRemitente:'persona@example.org',asunto:'Equipo sin red',estadoTicket:'Nuevo',fechaEnvioCorreo:'2026-12-08T10:00:00Z',funcionarioSolicitante:{idFuncionario:42,nombreCompleto:'Ana Pérez',rut:'12345678-5',correoInstitucional:'ana@gorearaucania.cl'}}],pagina:0,tamano:20,totalElementos:1,totalPaginas:1}));
    const fixture=TestBed.createComponent(SupportTicketsPageComponent);fixture.detectChanges();expect(fixture.nativeElement.textContent).toContain('TK261201');expect(fixture.nativeElement.querySelector('.detail-link').getAttribute('href')).toContain('/mesa-soporte/tickets/9');expect(fixture.nativeElement.textContent).toContain('Fecha de envío');expect(fixture.nativeElement.textContent).toContain('08-12-2026');fixture.destroy();
  });
  it('muestra el correo original sin un texto sustituto cuando el solicitante no está asociado',()=>{
    api.list.mockReturnValue(of({contenido:[{idTicket:11,codigoTicket:'TK261203',emailRemitente:'externo@example.net',asunto:'Consulta',estadoTicket:'Nuevo',fechaEnvioCorreo:null,funcionarioSolicitante:null}],pagina:0,tamano:20,totalElementos:1,totalPaginas:1}));
    const fixture=TestBed.createComponent(SupportTicketsPageComponent);fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.sender')?.textContent).toContain('externo@example.net');
    expect(fixture.nativeElement.querySelector('.sender')?.textContent).not.toMatch(/Sin asociación|Desconocido/i);fixture.destroy();
  });
  it('envía búsqueda y filtros combinados al backend y limpia todos reiniciando la página',()=>{
    const fixture=TestBed.createComponent(SupportTicketsPageComponent);fixture.detectChanges();const component=fixture.componentInstance;
    component.movePage(0);component.search('ana');component.filterState('Nuevo');component.filterCategory('1');component.filterTechnician('7');component.filterPriority('Alta');component.filterCreatedFrom('2026-12-01');component.filterCreatedTo('2026-12-10');
    const last=api.list.mock.calls.at(-1)![0];expect(last).toMatchObject({q:'ana',estado:'Nuevo',categoriaId:1,tecnicoId:7,prioridad:'Alta',fechaDesde:'2026-12-01',fechaHasta:'2026-12-10',page:0});
    component.clearFilters();expect(api.list.mock.calls.at(-1)![0]).toMatchObject({q:'',estado:'',categoriaId:null,tecnicoId:null,prioridad:'',fechaDesde:'',fechaHasta:'',page:0});fixture.destroy();
  });
  it('indica que la fecha de envío no está disponible en datos históricos sin fecha original',()=>{
    api.list.mockReturnValue(of({contenido:[{idTicket:10,codigoTicket:'TK261202',emailRemitente:'persona@example.org',asunto:'Histórico',estadoTicket:'Nuevo',fechaEnvioCorreo:null}],pagina:0,tamano:20,totalElementos:1,totalPaginas:1}));
    const fixture=TestBed.createComponent(SupportTicketsPageComponent);fixture.detectChanges();expect(fixture.nativeElement.textContent).toContain('No disponible');fixture.destroy();
  });
  it('guarda categoría y prioridad al cambiar el selector de la tabla sin pedir confirmación',()=>{
    api.list.mockReturnValue(of({contenido:[{idTicket:19,codigoTicket:'TK261209',emailRemitente:'persona@example.org',asunto:'Red',estadoTicket:'Nuevo',fechaEnvioCorreo:null,categoria:'Hardware',prioridad:'Alta',idFuncionarioTecnico:null,tecnicoResponsable:null,modoComunicacion:'NORMAL',funcionarioSolicitante:null}],pagina:0,tamano:20,totalElementos:1,totalPaginas:1}));
    api.updateCategory.mockReturnValue(of({ticketId:19,state:'Nuevo',message:'ok'}));api.updatePriority.mockReturnValue(of({ticketId:19,state:'Nuevo',message:'ok'}));
    const fixture=TestBed.createComponent(SupportTicketsPageComponent);fixture.detectChanges();
    const selects=[...fixture.nativeElement.querySelectorAll('.row-select')] as HTMLSelectElement[];
    selects[1].value='';selects[1].dispatchEvent(new Event('change'));expect(api.updateCategory).toHaveBeenCalledWith(19,null,'');
    selects[2].value='Alta';selects[2].dispatchEvent(new Event('change'));expect(api.updatePriority).toHaveBeenCalledWith(19,'Alta','');fixture.destroy();
  });
  it('exige categoría y prioridad antes de seleccionar técnico y confirma la asignación antes de enviar',()=>{
    const row={idTicket:20,codigoTicket:'TK261210',emailRemitente:'persona@example.org',asunto:'Impresora',estadoTicket:'Nuevo' as const,fechaEnvioCorreo:null,categoria:'Hardware',idCategoria:1,prioridad:'Media',idFuncionarioTecnico:null,tecnicoResponsable:null,modoComunicacion:'NORMAL' as const,funcionarioSolicitante:null};
    api.list.mockReturnValue(of({contenido:[row],pagina:0,tamano:20,totalElementos:1,totalPaginas:1}));api.assign.mockReturnValue(of({ticketId:20,state:'En Progreso',message:'ok'}));
    const fixture=TestBed.createComponent(SupportTicketsPageComponent);fixture.detectChanges();
    const technician=fixture.nativeElement.querySelectorAll('.row-select')[3] as HTMLSelectElement;technician.value='7';technician.dispatchEvent(new Event('change'));fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role="alertdialog"]')?.textContent).toContain('¿Asignar técnico?');expect(api.assign).not.toHaveBeenCalled();
    const comment=fixture.nativeElement.querySelector('#assignment-comment') as HTMLTextAreaElement;comment.value='Revisar equipo';comment.dispatchEvent(new Event('input'));fixture.detectChanges();
    (fixture.nativeElement.querySelector('.confirm-assignment-action') as HTMLButtonElement).click();expect(api.assign).toHaveBeenCalledWith(20,7,'Revisar equipo','NORMAL');fixture.destroy();
  });
  it('abre el formulario de solución y resuelve el ticket al confirmar',()=>{
    const row={idTicket:21,codigoTicket:'TK261211',emailRemitente:'persona@example.org',asunto:'Sin conexión',estadoTicket:'En Progreso' as const,fechaEnvioCorreo:null,categoria:'Redes',idCategoria:2,prioridad:'Alta',idFuncionarioTecnico:7,tecnicoResponsable:'Técnica Uno',modoComunicacion:'NORMAL' as const,funcionarioSolicitante:null};
    api.list.mockReturnValue(of({contenido:[row],pagina:0,tamano:20,totalElementos:1,totalPaginas:1}));api.updateState.mockReturnValue(of({ticketId:21,state:'Resuelto',message:'ok'}));
    const fixture=TestBed.createComponent(SupportTicketsPageComponent);fixture.detectChanges();
    (fixture.nativeElement.querySelector('.solution-action') as HTMLButtonElement).click();fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role="dialog"]')?.textContent).toContain('Registrar solución');expect(api.updateState).not.toHaveBeenCalled();
    const solution=fixture.nativeElement.querySelector('#resolution-text') as HTMLTextAreaElement;solution.value='Se reemplazó el cable de red.';solution.dispatchEvent(new Event('input'));fixture.detectChanges();
    (fixture.nativeElement.querySelector('.resolution-dialog .confirm-assignment-action') as HTMLButtonElement).click();
    expect(api.updateState).toHaveBeenCalledWith(21,'Resuelto','','Se reemplazó el cable de red.');fixture.destroy();
  });
  it('muestra un error recuperable',()=>{api.list.mockReturnValue(throwError(()=>new Error('offline')));const fixture=TestBed.createComponent(SupportTicketsPageComponent);fixture.detectChanges();expect(fixture.nativeElement.querySelector('[role="alert"]')).not.toBeNull();fixture.destroy();});
  it('oculta el reinicio cuando el backend indica que el entorno no está habilitado',()=>{const fixture=TestBed.createComponent(SupportTicketsPageComponent);fixture.detectChanges();expect(fixture.nativeElement.textContent).not.toContain('Reiniciar datos de Mesa de Soporte');fixture.destroy();});
  it('exige la frase exacta y al completar reinicia, actualiza el listado y confirma el resultado',()=>{
    api.resetAvailability.mockReturnValue(of({available:true}));
    const fixture=TestBed.createComponent(SupportTicketsPageComponent);fixture.detectChanges();
    const open=[...fixture.nativeElement.querySelectorAll('button')].find((b:HTMLButtonElement)=>b.textContent.includes('Reiniciar datos')) as HTMLButtonElement;
    expect(open).toBeTruthy();open.click();fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('credenciales OAuth cifradas');
    const confirm=fixture.nativeElement.querySelector('.confirm-reset-action') as HTMLButtonElement;expect(confirm.disabled).toBe(true);
    const input=fixture.nativeElement.querySelector('#reset-confirmation') as HTMLInputElement;input.value='reiniciar';input.dispatchEvent(new Event('input'));fixture.detectChanges();expect(confirm.disabled).toBe(true);
    input.value='REINICIAR';input.dispatchEvent(new Event('input'));fixture.detectChanges();expect(confirm.disabled).toBe(false);confirm.click();fixture.detectChanges();
    expect(api.resetData).toHaveBeenCalledWith('REINICIAR');expect(api.list).toHaveBeenCalledTimes(2);
    expect(fixture.nativeElement.textContent).toContain('Reinicio completado: 0 tickets eliminados.');fixture.destroy();
  });
  it('permite cancelar sin enviar la operación',()=>{api.resetAvailability.mockReturnValue(of({available:true}));const fixture=TestBed.createComponent(SupportTicketsPageComponent);fixture.detectChanges();fixture.nativeElement.querySelector('.reset-action').click();fixture.detectChanges();fixture.nativeElement.querySelector('.reset-dialog .secondary-action').click();fixture.detectChanges();expect(api.resetData).not.toHaveBeenCalled();expect(fixture.nativeElement.querySelector('.reset-dialog')).toBeNull();fixture.destroy();});
  it('muestra el contenido de revisión como texto y permite reintentar un mensaje fallido',()=>{
    api.ingestionReview.mockReturnValue(of({contenido:[{id:1,gmailMessageId:'gmail-1',status:'FALLIDO',capturedAt:'2026-12-10T10:00:00Z',sender:'persona@example.org',subject:'Ayuda',body:'<script>alert(1)</script>\nTexto',reason:'Error temporal',attempts:2,ticketId:null,ticketCode:null,conversationStatus:'PENDIENTE',ambiguousTicketCodes:false,requiresAssociation:false}],pagina:0,tamano:20,totalElementos:1,totalPaginas:1}));
    const fixture=TestBed.createComponent(SupportTicketsPageComponent);fixture.detectChanges();expect(fixture.nativeElement.textContent).toContain('Correos por revisar');
    [...fixture.nativeElement.querySelectorAll('button')].find((b:HTMLButtonElement)=>b.textContent.includes('Revisar contenido'))!.click();fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.review-body script')).toBeNull();expect(fixture.nativeElement.querySelector('.review-body').textContent).toContain('<script>');
    [...fixture.nativeElement.querySelectorAll('.review-actions button')].find((b:HTMLButtonElement)=>b.textContent.includes('Reintentar'))!.click();fixture.detectChanges();expect(api.decideIngestionReview).toHaveBeenCalledWith(1,'REINTENTAR','','');fixture.destroy();
  });
  it('exige motivo para ignorar incluso en la interfaz',()=>{
    api.ingestionReview.mockReturnValue(of({contenido:[{id:2,gmailMessageId:'gmail-2',status:'FALLIDO',capturedAt:'2026-12-10T10:00:00Z',sender:null,subject:'Ayuda',body:'Cuerpo',reason:'Fallo',attempts:1,ticketId:null,ticketCode:null,conversationStatus:'PENDIENTE',ambiguousTicketCodes:false,requiresAssociation:false}],pagina:0,tamano:20,totalElementos:1,totalPaginas:1}));
    const fixture=TestBed.createComponent(SupportTicketsPageComponent);fixture.detectChanges();[...fixture.nativeElement.querySelectorAll('button')].find((b:HTMLButtonElement)=>b.textContent.includes('Revisar contenido'))!.click();fixture.detectChanges();
    [...fixture.nativeElement.querySelectorAll('.review-actions button')].find((b:HTMLButtonElement)=>b.textContent.includes('Marcar como descartado'))!.click();fixture.detectChanges();expect(api.decideIngestionReview).not.toHaveBeenCalled();expect(fixture.nativeElement.textContent).toContain('Indica el motivo');fixture.destroy();
  });
  it('prefills and submits manual ticket creation while preserving the original email',()=>{
    vi.spyOn(window,'confirm').mockReturnValue(true);
    api.ingestionReview.mockReturnValue(of({contenido:[{id:3,gmailMessageId:'gmail-3',status:'REVISION_MANUAL',capturedAt:'2026-12-10T10:00:00Z',receivedAt:'2026-12-10T09:55:00Z',sender:'Persona <person@example.org>',subject:'Ayuda',body:'Correo original',reason:'Revisión',attempts:0,ticketId:null,ticketCode:null,conversationStatus:'PENDIENTE',ambiguousTicketCodes:false,requiresAssociation:false}],pagina:0,tamano:20,totalElementos:1,totalPaginas:1}));
    const fixture=TestBed.createComponent(SupportTicketsPageComponent);fixture.detectChanges();
    [...fixture.nativeElement.querySelectorAll('button')].find((b:HTMLButtonElement)=>b.textContent.includes('Revisar contenido'))!.click();fixture.detectChanges();
    [...fixture.nativeElement.querySelectorAll('.review-actions button')].find((b:HTMLButtonElement)=>b.textContent.includes('Crear nuevo ticket'))!.click();fixture.detectChanges();
    expect((fixture.nativeElement.querySelector('.review-create-form input[type="email"]') as HTMLInputElement).value).toBe('person@example.org');expect((fixture.nativeElement.querySelector('.review-create-form input[type="text"]') as HTMLInputElement).value).toBe('Ayuda');expect(fixture.nativeElement.querySelector('.review-body').textContent).toContain('Correo original');
    [...fixture.nativeElement.querySelectorAll('.review-form-actions button')].find((b:HTMLButtonElement)=>b.textContent.includes('Confirmar creación'))!.click();fixture.detectChanges();expect(api.createTicketFromReview).toHaveBeenCalledWith(3,'person@example.org','Ayuda');expect(fixture.nativeElement.textContent).toContain('Ticket TK261210 creado correctamente.');fixture.destroy();
  });
});
