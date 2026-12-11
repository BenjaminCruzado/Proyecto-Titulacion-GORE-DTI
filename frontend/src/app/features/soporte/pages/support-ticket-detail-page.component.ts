import { CommonModule, DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { AuthService } from '../../../core/auth/auth.service';
import { Observable } from 'rxjs';
import { SupportTicketApiService } from '../services/support-ticket-api.service';
import { Page, SupportCategory, SupportPriority, SupportTechnician, SupportTicketAudit, SupportTicketCommunicationChannel, SupportTicketDetail, SupportTicketGmailChannelMessage, SupportTicketHistoricalEvent, SupportTicketNotification, SupportTicketTimelineItem } from '../models/support-ticket.model';

@Component({selector:'app-support-ticket-detail-page',standalone:true,imports:[CommonModule,DatePipe,FormsModule,RouterLink],templateUrl:'./support-ticket-detail-page.component.html',styleUrl:'./support-ticket-detail-page.component.scss'})
export class SupportTicketDetailPageComponent implements OnInit {
  private readonly api=inject(SupportTicketApiService);
  private readonly route=inject(ActivatedRoute);
  private readonly auth=inject(AuthService,{optional:true});
  canManage():boolean{const role=this.auth?.usuario()?.rol;return !role||role==='PersonalDTI'||role==='JefeDTI';}
  readonly ticket=signal<SupportTicketDetail|null>(null);
  readonly channels=signal<SupportTicketCommunicationChannel[]>([]);
  readonly normalMessages=signal<Page<SupportTicketGmailChannelMessage>|null>(null);
  readonly internalMessages=signal<Page<SupportTicketGmailChannelMessage>|null>(null);
  readonly timeline=signal<Page<SupportTicketTimelineItem>|null>(null);
  readonly categories=signal<SupportCategory[]>([]);
  readonly priorities=signal<SupportPriority[]>([]);
  readonly technicians=signal<SupportTechnician[]>([]);
  readonly audit=signal<SupportTicketAudit[]>([]);
  readonly notifications=signal<SupportTicketNotification[]>([]);
  readonly historicalEvents=signal<SupportTicketHistoricalEvent[]>([]);
  readonly selectedHistoryIds=signal<number[]>([]);
  readonly historicalConfirmation=signal<SupportTicketHistoricalEvent[]|null>(null);
  readonly loading=signal(true);
  readonly error=signal('');
  readonly ticketId=signal(0);
  readonly selectedCategory=signal('');
  readonly selectedPriority=signal('');
  readonly selectedTechnician=signal('');
  readonly assignmentComment=signal('');
  readonly communicationMode=signal<'NORMAL'|'INTERNO'>('NORMAL');
  readonly pendingCommunicationMode=signal<'NORMAL'|'INTERNO'|null>(null);
  readonly transitionTarget=signal('');
  readonly transitionComment=signal('');
  readonly solution=signal('');
  readonly internalComment=signal('');
  readonly showHistoryPanel=signal(false);
  readonly showHistoryReview=signal(false);
  readonly busy=signal(false);
  readonly notice=signal('');
  readonly actionError=signal('');
  readonly catalogWarning=signal('');

  ngOnInit():void {
    const id=Number(this.route.snapshot.paramMap.get('id'));
    if(!Number.isInteger(id)||id<1){this.error.set('El identificador del ticket no es válido.');this.loading.set(false);return;}
    this.ticketId.set(id);this.load();
  }
  load():void {
    this.error.set('');
    this.loading.set(true);this.api.detail(this.ticketId()).subscribe({next:ticket=>{
      this.ticket.set(ticket);this.selectedCategory.set(ticket.idCategoria==null?'':String(ticket.idCategoria));
      this.selectedPriority.set(String(ticket.prioridad??''));this.selectedTechnician.set(ticket.idFuncionarioTecnico==null?'':String(ticket.idFuncionarioTecnico));
      this.communicationMode.set(ticket.modoComunicacion??'NORMAL');
      this.solution.set(ticket.solucion??'');this.loading.set(false);this.loadManagement();
    },error:(error:unknown)=>{this.loading.set(false);this.error.set(error instanceof HttpErrorResponse&&error.status===404?'El ticket solicitado no existe o ya no está disponible.':'No fue posible cargar el detalle del ticket. Comprueba tu sesión y que la API esté disponible.');}});
  }
  private loadManagement():void {
    this.api.categories().subscribe({next:v=>this.categories.set(v),error:()=>this.catalogWarning.set('No se pudieron cargar las categorías.')});
    this.api.priorities().subscribe({next:v=>this.priorities.set(v),error:()=>this.catalogWarning.set('No se pudo cargar el catálogo de prioridades.')});
    this.api.technicians().subscribe({next:v=>this.technicians.set(v),error:()=>this.actionError.set('No se pudo cargar la lista de técnicos elegibles.')});
    this.api.audit(this.ticketId()).subscribe({next:v=>this.audit.set(v),error:()=>this.actionError.set('No se pudo cargar la bitácora.')});
    this.api.notifications(this.ticketId()).subscribe({next:v=>this.notifications.set(v),error:()=>this.actionError.set('No se pudo consultar el estado de las notificaciones.')});
    this.api.historicalEvents(this.ticketId()).subscribe({next:v=>this.historicalEvents.set(v),error:()=>this.actionError.set('No se pudo consultar el historial pendiente de informar.')});
    this.loadTimeline(0);
    this.api.communicationChannels(this.ticketId()).subscribe({next:channels=>{
      this.channels.set(channels);
      for(const channel of channels)this.loadChannelMessages(channel.channel,0);
    },error:()=>this.actionError.set('No se pudo consultar el estado de los canales de comunicación.')});
  }
  private loadTimeline(page:number):void {this.api.timeline(this.ticketId(),page,20).subscribe({next:value=>this.timeline.set(value),error:()=>this.actionError.set('No se pudo cargar la cronología del ticket.')});}
  private loadChannelMessages(channel:'NORMAL'|'INTERNO',page:number):void {
    this.api.channelMessages(this.ticketId(),channel,page,20).subscribe({next:value=>channel==='NORMAL'?this.normalMessages.set(value):this.internalMessages.set(value),error:()=>this.actionError.set(`No se pudieron cargar los mensajes del canal ${channel}.`)});
  }
  changeTimelinePage(delta:number):void {const value=this.timeline();if(!value)return;const next=value.pagina+delta;if(next>=0&&next<value.totalPaginas)this.loadTimeline(next);}
  changeChannelPage(channel:'NORMAL'|'INTERNO',delta:number):void {
    const value=channel==='NORMAL'?this.normalMessages():this.internalMessages();if(!value)return;
    const next=value.pagina+delta;if(next>=0&&next<value.totalPaginas)this.loadChannelMessages(channel,next);
  }
  retry():void{this.load();}
  saveCategory():void{const id=this.ticketId(),value=this.selectedCategory();this.run(this.api.updateCategory(id,value?Number(value):null,''),'Categoría actualizada.');}
  savePriority():void{const value=this.selectedPriority();if(!value)return;this.run(this.api.updatePriority(this.ticketId(),value,''),'Prioridad actualizada.');}
  assign():void{if(!this.selectedTechnician())return;this.run(this.api.assign(this.ticketId(),Number(this.selectedTechnician()),this.assignmentComment(),this.communicationMode()),'Asignación guardada.');}
  beginCommunicationModeChange():void {const current=this.ticket()?.modoComunicacion;if(current)this.pendingCommunicationMode.set(current==='NORMAL'?'INTERNO':'NORMAL');}
  cancelCommunicationModeChange():void {this.pendingCommunicationMode.set(null);}
  confirmCommunicationModeChange():void {
    const mode=this.pendingCommunicationMode();if(!mode)return;
    this.run(this.api.updateCommunicationMode(this.ticketId(),mode),`Modo cambiado a ${mode==='NORMAL'?'Normal':'Interno'}.`,()=>this.pendingCommunicationMode.set(null));
  }
  openHistoryPanel():void {this.showHistoryPanel.set(true);this.showHistoryReview.set(false);this.selectedHistoryIds.set([]);}
  closeHistoryPanel():void {this.showHistoryPanel.set(false);this.showHistoryReview.set(false);this.selectedHistoryIds.set([]);}
  toggleHistoryEvent(event:SupportTicketHistoricalEvent,checked:boolean):void {
    if(!this.canSelectHistoryEvent(event))return;
    this.selectedHistoryIds.update(ids=>checked?[...new Set([...ids,event.id])]:ids.filter(id=>id!==event.id));
  }
  canSelectHistoryEvent(event:SupportTicketHistoricalEvent):boolean {
    return (!event.eventStatus||event.eventStatus==='PENDIENTE')&&event.notificationId===null&&(event.event!=='Resolucion'||!!event.publicDetail?.trim());
  }
  hasInformableHistory():boolean {return this.historicalEvents().some(event=>this.canSelectHistoryEvent(event));}
  hasExistingHistoricalNotification():boolean {return this.historicalEvents().some(event=>event.notificationId!==null||event.eventStatus==='SUPERADO');}
  prepareHistoryReview():void {if(this.selectedHistoryIds().length>0)this.showHistoryReview.set(true);}
  cancelHistoryReview():void {this.showHistoryReview.set(false);}
  sendHistoricalInformation():void {
    const eventIds=this.selectedHistoryIds();if(!eventIds.length)return;
    this.submitHistoricalInformation(eventIds);
  }
  private submitHistoricalInformation(eventIds:number[],includeEarlier?:boolean):void {
    if(this.busy())return;this.busy.set(true);this.actionError.set('');
    const request=includeEarlier===undefined?this.api.informHistoricalEvents(this.ticketId(),eventIds):this.api.informHistoricalEvents(this.ticketId(),eventIds,includeEarlier);
    request.subscribe({next:result=>{
      this.busy.set(false);
      if(result.confirmationRequired){this.historicalConfirmation.set(result.earlierEvents);return;}
      this.historicalConfirmation.set(null);this.showHistoryPanel.set(false);this.showHistoryReview.set(false);this.selectedHistoryIds.set([]);
      this.notice.set(result.message);this.load();
    },error:(error:unknown)=>{this.busy.set(false);this.actionError.set(this.errorMessage(error));}});
  }
  resolveManualHistoryDecision(includeEarlier:boolean):void {const ids=this.selectedHistoryIds();if(ids.length)this.submitHistoricalInformation(ids,includeEarlier);}
  cancelManualHistoryDecision():void {this.historicalConfirmation.set(null);}
  canIncludeManualHistory(events:SupportTicketHistoricalEvent[]):boolean{return !events.some(event=>event.event==='Resolucion'&&!event.publicDetail?.trim());}
  decideAutomaticHistory(notification:SupportTicketNotification,includeEarlier:boolean):void {
    if(notification.status!=='ESPERA_DECISION'||this.busy())return;
    this.run(this.api.decideAutomaticHistoricalNotification(this.ticketId(),notification.id,includeEarlier),includeEarlier?'Acontecimientos anteriores incluidos; notificación en cola.':'Acontecimientos anteriores superados; notificación en cola.');
  }
  reservedEvents(notificationId:number):SupportTicketHistoricalEvent[]{return this.historicalEvents().filter(event=>event.notificationId===notificationId&&event.eventStatus==='RESERVADO');}
  canIncludeReservedEvents(notificationId:number):boolean{return this.reservedEvents(notificationId).every(event=>event.event!=='Resolucion'||!!event.publicDetail?.trim());}
  canRetryHistoryEvent(event:SupportTicketHistoricalEvent):boolean {
    return event.notificationStatus==='FALLIDA'&&event.notificationId!==null&&
      !this.historicalEvents().some(other=>other.id<event.id&&other.notificationId===event.notificationId&&other.eventStatus!=='SUPERADO');
  }
  retryHistoricalInformation(event:SupportTicketHistoricalEvent):void {
    if(!this.canRetryHistoryEvent(event)||event.notificationId===null)return;
    this.run(this.api.retryHistoricalNotification(this.ticketId(),event.notificationId),'Reintento seguro encolado.');
  }
  channelFor(channel:'NORMAL'|'INTERNO'):SupportTicketCommunicationChannel|undefined{return this.channels().find(item=>item.channel===channel);}
  canReconcileNotification(notification:SupportTicketNotification):boolean{return notification.status==='FALLIDA'||notification.status==='RESULTADO_INCIERTO';}
  reconcileNotification(notification:SupportTicketNotification):void {
    if(!this.canReconcileNotification(notification)||!window.confirm('Se consultará Gmail mediante el Message-ID estable. Si Gmail confirma que el mensaje no existe, se podrá reintentar el mismo envío. ¿Continuar con la conciliación?'))return;
    this.run(this.api.reconcileNotification(this.ticketId(),notification.id,true),'Se completó la conciliación del envío.');
  }
  historyEventLabel(event:SupportTicketHistoricalEvent):string {
    switch(event.event){case 'Asignacion_Tecnico':return 'Asignación inicial';case 'Reasignacion_Tecnico':return 'Cambio de responsable';case 'Resolucion':return 'Resolución';}
  }
  historyEventSummary(event:SupportTicketHistoricalEvent):string {
    switch(event.event){
      case 'Asignacion_Tecnico':return `Asignación a ${event.newValue||'responsable no disponible'}`;
      case 'Reasignacion_Tecnico':return `Cambio de ${event.oldValue||'responsable no disponible'} a ${event.newValue||'responsable no disponible'}`;
      case 'Resolucion':return `Solución registrada${event.technicalOwner?` por ${event.technicalOwner}`:''}: ${event.publicDetail||'No disponible'}`;
    }
  }
  historyStatus(event:SupportTicketHistoricalEvent):string {
    if(event.eventStatus==='SUPERADO')return 'Superado · no se enviará';
    if(event.eventStatus==='RESERVADO')return 'Esperando decisión';
    if(!event.notificationStatus)return event.event==='Resolucion'&&!event.publicDetail?.trim()?'No informable: solución histórica no disponible':'Pendiente de informar';
    if(event.notificationStatus==='FALLIDA')return 'Fallida · reintento programado';
    return event.notificationStatus==='PENDIENTE'?'Pendiente de envío':event.notificationStatus==='PROCESANDO'?'En proceso':'Enviada';
  }
  beginTransition(state:string):void{this.transitionTarget.set(state);this.transitionComment.set('');if(state!=='Resuelto')this.solution.set('');this.actionError.set('');}
  cancelTransition():void{this.transitionTarget.set('');this.transitionComment.set('');}
  transition():void{const target=this.transitionTarget();if(!target)return;this.run(this.api.updateState(this.ticketId(),target,this.transitionComment(),this.solution()),'Estado actualizado.');this.cancelTransition();}
  addComment():void{const comment=this.internalComment().trim();if(!comment)return;this.run(this.api.addInternalComment(this.ticketId(),comment),'Comentario interno registrado.',()=>this.internalComment.set(''));}
  canTransition(target:string):boolean {const state=this.ticket()?.estadoTicket;return (state==='Nuevo'&&['En Progreso','Descartado'].includes(target))||(state==='En Progreso'&&target==='Resuelto')||(state==='Resuelto'&&target==='En Progreso')||(state==='Descartado'&&target==='Nuevo');}
  private run(request:Observable<unknown>,success:string,after?:()=>void):void{
    if(this.busy())return;this.busy.set(true);this.actionError.set('');this.notice.set('');
    request.subscribe({next:()=>{this.busy.set(false);this.notice.set(success);after?.();this.load();},error:(error:unknown)=>{this.busy.set(false);this.actionError.set(this.errorMessage(error));}});
  }
  private errorMessage(error:unknown):string {
    if(error instanceof HttpErrorResponse){const detail=error.error?.detail??error.error?.message;if(typeof detail==='string')return detail;}
    return 'No se pudo guardar el cambio. Comprueba los datos y vuelve a intentar.';
  }
}
