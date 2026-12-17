import { CommonModule, DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { AuthService } from '../../../core/auth/auth.service';
import { Observable } from 'rxjs';
import { SupportTicketApiService } from '../services/support-ticket-api.service';
import { SupportCategory, SupportPriority, SupportTechnician, SupportTicketAudit, SupportTicketDetail, SupportTicketGmailChannelMessage, SupportTicketHistoricalEvent, SupportTicketNotification } from '../models/support-ticket.model';

@Component({selector:'app-support-ticket-detail-page',standalone:true,imports:[CommonModule,DatePipe,FormsModule,RouterLink],templateUrl:'./support-ticket-detail-page.component.html',styleUrl:'./support-ticket-detail-page.component.scss'})
export class SupportTicketDetailPageComponent implements OnInit {
  private readonly api=inject(SupportTicketApiService);
  private readonly route=inject(ActivatedRoute);
  private readonly auth=inject(AuthService,{optional:true});
  canManage():boolean{const role=this.auth?.usuario()?.rol;return !role||role==='PersonalDTI'||role==='JefeDTI';}
  readonly ticket=signal<SupportTicketDetail|null>(null);
  readonly originalEmail=signal<SupportTicketGmailChannelMessage|null>(null);
  readonly originalEmailThreadId=signal<string|null>(null);
  readonly internalEmailThreadId=signal<string|null>(null);
  readonly originalEmailLoading=signal(false);
  readonly originalEmailError=signal('');
  readonly categories=signal<SupportCategory[]>([]);
  readonly priorities=signal<SupportPriority[]>([]);
  readonly technicians=signal<SupportTechnician[]>([]);
  readonly audit=signal<SupportTicketAudit[]>([]);
  readonly changeHistory=computed(()=>this.audit().filter(event=>event.event!=='Nota_Interna').slice().sort((a,b)=>Date.parse(b.createdAt)-Date.parse(a.createdAt)||b.id-a.id));
  readonly pendingActionHistory=computed(()=>this.historicalEvents().filter(event=>event.eventStatus==='PENDIENTE'&&event.notificationId===null));
  readonly internalComments=computed(()=>{
    const audit=this.audit();const notes=audit.filter(event=>event.event==='Nota_Interna');
    const solutions=audit.flatMap(event=>{
      if(event.event!=='Resolucion'||!event.comment)return[];
      const comment=event.comment.replace(/^Solución:\s*/,'').split(/\nComentario:/,1)[0].trim();if(!comment)return[];
      if(notes.some(note=>note.actor===event.actor&&note.comment===comment&&note.createdAt===event.createdAt))return[];
      return[{...event,event:'Nota_Interna',comment}];
    });
    return [...notes,...solutions].sort((a,b)=>Date.parse(b.createdAt)-Date.parse(a.createdAt)||b.id-a.id);
  });
  readonly latestInternalComment=computed(()=>this.internalComments()[0]??null);
  readonly showAddCommentModal=signal(false);
  readonly showCommentsModal=signal(false);
  readonly automaticHistorySelections=signal<Record<number,number[]>>({});
  readonly selectedActionHistoryEventIds=signal<number[]>([]);
  readonly actionHistoryLoading=signal(false);
  readonly actionHistoryError=signal('');
  readonly showResolutionNotificationModal=signal(false);
  readonly showSolutionForm=signal(false);
  readonly showReopenModal=signal(false);
  readonly notifications=signal<SupportTicketNotification[]>([]);
  readonly orderedNotifications=computed(()=>this.notifications().slice().sort((a,b)=>Date.parse(b.createdAt)-Date.parse(a.createdAt)||b.id-a.id));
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
    this.showSolutionForm.set(false);
    this.error.set('');
    this.loading.set(true);this.api.detail(this.ticketId()).subscribe({next:ticket=>{
      this.ticket.set(ticket);this.selectedCategory.set(ticket.idCategoria==null?'':String(ticket.idCategoria));
      this.selectedPriority.set(String(ticket.prioridad??''));this.selectedTechnician.set(ticket.idFuncionarioTecnico==null?'':String(ticket.idFuncionarioTecnico));
      this.communicationMode.set(ticket.modoComunicacion??'NORMAL');
      this.solution.set(ticket.estadoTicket==='En Progreso'?'':ticket.solucion??'');this.loading.set(false);this.loadOriginalEmail(ticket);this.loadManagement();
    },error:(error:unknown)=>{this.loading.set(false);this.error.set(error instanceof HttpErrorResponse&&error.status===404?'El ticket solicitado no existe o ya no está disponible.':'No fue posible cargar el detalle del ticket. Comprueba tu sesión y que la API esté disponible.');}});
  }
  private loadOriginalEmail(ticket:SupportTicketDetail):void {
    this.originalEmail.set(null);this.originalEmailError.set('');this.originalEmailLoading.set(true);
    const fallbackThread=ticket.conversaciones.find(conversation=>!!conversation.gmailThreadId)?.gmailThreadId??null;
    this.api.communicationChannels(ticket.idTicket).subscribe({next:channels=>{
      const normal=channels.find(channel=>channel.channel==='NORMAL');
      const internal=channels.find(channel=>channel.channel==='INTERNO');
      this.originalEmailThreadId.set(normal?.gmailThreadId??fallbackThread);
      this.internalEmailThreadId.set(internal?.gmailThreadId??null);
    },error:()=>this.originalEmailThreadId.set(fallbackThread)});
    this.api.originalMessage(ticket.idTicket).subscribe({next:message=>{
      this.originalEmail.set(message);this.originalEmailLoading.set(false);
    },error:()=>{this.originalEmailError.set('No se pudo cargar el correo original.');this.originalEmailLoading.set(false);}});
  }
  originalEmailGmailUrl():string|null {
    const threadId=this.originalEmailThreadId();
    return threadId?`https://mail.google.com/mail/u/0/#all/${encodeURIComponent(threadId)}`:null;
  }
  originalEmailBody():string {
    const body=this.originalEmail()?.body??'';
    const signatureStart=body.search(/^[ \t]*--[ \t]*$/m);
    const visible=signatureStart<0?body:body.slice(0,signatureStart);
    const paragraphs=visible.replace(/\r\n?/g,'\n').split(/\n[ \t]*\n+/);
    const flowed=paragraphs.map(paragraph=>paragraph.replace(/[ \t]*\n[ \t]*/g,' ').replace(/[ \t]{2,}/g,' ').trim()).filter(Boolean).join('\n\n');
    return flowed||'El correo no contiene texto disponible.';
  }
  internalEmailGmailUrl():string|null {
    const threadId=this.internalEmailThreadId();
    return threadId?`https://mail.google.com/mail/u/0/#all/${encodeURIComponent(threadId)}`:null;
  }
  private loadManagement():void {
    this.api.categories().subscribe({next:v=>this.categories.set(v),error:()=>this.catalogWarning.set('No se pudieron cargar las categorías.')});
    this.api.priorities().subscribe({next:v=>this.priorities.set(v),error:()=>this.catalogWarning.set('No se pudo cargar el catálogo de prioridades.')});
    this.api.technicians().subscribe({next:v=>this.technicians.set(v),error:()=>this.actionError.set('No se pudo cargar la lista de técnicos elegibles.')});
    this.api.audit(this.ticketId()).subscribe({next:v=>this.audit.set(v),error:()=>this.actionError.set('No se pudo cargar la bitácora.')});
    this.api.notifications(this.ticketId()).subscribe({next:v=>this.notifications.set(v),error:()=>this.actionError.set('No se pudo consultar el estado de las notificaciones.')});
    this.api.historicalEvents(this.ticketId()).subscribe({next:v=>this.historicalEvents.set(v),error:()=>this.actionError.set('No se pudo consultar el historial pendiente de informar.')});
  }
  retry():void{this.load();}
  openSolutionForm():void{if(this.ticket()?.estadoTicket==='En Progreso'&&!this.busy()){this.solution.set('');this.showSolutionForm.set(true);}}
  cancelSolutionForm():void{if(!this.busy()){this.solution.set('');this.showSolutionForm.set(false);}}
  isCategorySelected(id:number):boolean{return id===Number(this.selectedCategory());}
  saveCategory(value:string):void{
    const ticket=this.ticket();if(!ticket||this.busy())return;const next=value?Number(value):null;
    if(next===ticket.idCategoria){this.selectedCategory.set(value);return;}
    this.selectedCategory.set(value);this.busy.set(true);this.actionError.set('');this.notice.set('');
    this.api.updateCategory(this.ticketId(),next,'').subscribe({next:()=>{
      const category=this.categories().find(item=>item.id===next);
      this.ticket.update(current=>current?{...current,idCategoria:next,categoria:category?.name??null}:current);
      this.busy.set(false);this.notice.set('Categoría actualizada.');
      this.api.audit(this.ticketId()).subscribe({next:events=>this.audit.set(events)});
    },error:(error:unknown)=>{this.busy.set(false);this.selectedCategory.set(ticket.idCategoria==null?'':String(ticket.idCategoria));this.actionError.set(this.errorMessage(error));}});
  }
  savePriority():void{const value=this.selectedPriority();if(!value)return;this.run(this.api.updatePriority(this.ticketId(),value,''),'Prioridad actualizada.');}
  assign():void{if(!this.selectedTechnician()||!this.selectedCategory())return;this.run(this.api.assign(this.ticketId(),Number(this.selectedTechnician()),this.assignmentComment(),this.communicationMode(),Number(this.selectedCategory())),'Asignación guardada.');}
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
    const ids=includeEarlier?this.reservedEvents(notification.id).map(event=>event.id):[];
    this.submitAutomaticHistoryDecision(notification,ids);
  }
  decideAutomaticHistorySelection(notification:SupportTicketNotification):void {
    const reservedIds=new Set(this.reservedEvents(notification.id).map(event=>event.id));
    const ids=this.selectedAutomaticHistoryIds(notification.id).filter(id=>reservedIds.has(id));
    if(!ids.length)return;
    this.submitAutomaticHistoryDecision(notification,ids);
  }
  selectedAutomaticHistoryIds(notificationId:number):number[]{return this.automaticHistorySelections()[notificationId]??[];}
  toggleAutomaticHistoryEvent(notificationId:number,eventId:number,checked:boolean):void{
    this.automaticHistorySelections.update(selections=>{
      const current=selections[notificationId]??[];
      return {...selections,[notificationId]:checked?[...new Set([...current,eventId])]:current.filter(id=>id!==eventId)};
    });
  }
  canIncludeSelectedHistoryEvents(notificationId:number):boolean{
    const ids=this.selectedAutomaticHistoryIds(notificationId);if(!ids.length)return false;
    const events=this.reservedEvents(notificationId).filter(event=>ids.includes(event.id));
    return events.length===ids.length&&events.every(event=>event.event!=='Resolucion'||!!event.publicDetail?.trim());
  }
  private submitAutomaticHistoryDecision(notification:SupportTicketNotification,ids:number[]):void{
    if(notification.status!=='ESPERA_DECISION'||this.busy())return;
    this.run(this.api.decideAutomaticHistoricalNotification(this.ticketId(),notification.id,ids),ids.length?'Acontecimientos seleccionados incluidos; notificación en cola.':'El correo se enviará sin acontecimientos anteriores.',()=>this.automaticHistorySelections.update(selections=>{const {[notification.id]:_removed,...remaining}=selections;return remaining;}));
  }
  reservedEvents(notificationId:number):SupportTicketHistoricalEvent[]{return this.historicalEvents().filter(event=>event.notificationId===notificationId&&event.eventStatus==='RESERVADO');}
  canRetryHistoryEvent(event:SupportTicketHistoricalEvent):boolean {
    return event.notificationStatus==='FALLIDA'&&event.notificationId!==null&&
      !this.historicalEvents().some(other=>other.id<event.id&&other.notificationId===event.notificationId&&other.eventStatus!=='SUPERADO');
  }
  retryHistoricalInformation(event:SupportTicketHistoricalEvent):void {
    if(!this.canRetryHistoryEvent(event)||event.notificationId===null)return;
    this.run(this.api.retryHistoricalNotification(this.ticketId(),event.notificationId),'Reintento seguro encolado.');
  }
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
  private loadPendingActionHistory():void{
    this.actionHistoryLoading.set(true);this.actionHistoryError.set('');this.selectedActionHistoryEventIds.set([]);
    this.api.historicalEvents(this.ticketId()).subscribe({next:events=>{this.historicalEvents.set(events);this.actionHistoryLoading.set(false);},error:()=>{this.actionHistoryLoading.set(false);this.actionHistoryError.set('No se pudieron cargar los acontecimientos pendientes. Actualiza e inténtalo nuevamente.');}});
  }
  toggleActionHistoryEvent(id:number,checked:boolean):void{this.selectedActionHistoryEventIds.update(ids=>checked?[...new Set([...ids,id])]:ids.filter(value=>value!==id));}
  private actionHistorySnapshot():number[]{return this.pendingActionHistory().map(event=>event.id);}
  private clearActionHistory():void{this.selectedActionHistoryEventIds.set([]);this.actionHistoryError.set('');this.actionHistoryLoading.set(false);}
  beginResolution():void{
    const item=this.ticket();if(!item||item.estadoTicket!=='En Progreso'||!this.solution().trim())return;
    if((item.modoComunicacion??'NORMAL')==='NORMAL'){this.actionError.set('');this.showResolutionNotificationModal.set(true);this.loadPendingActionHistory();return;}
    this.resolveTicket();
  }
  cancelResolutionNotification():void{if(!this.busy()){this.showResolutionNotificationModal.set(false);this.clearActionHistory();}}
  beginTransition(state:string):void{
    this.transitionTarget.set(state);this.transitionComment.set('');if(state!=='Resuelto')this.solution.set('');this.actionError.set('');
    const item=this.ticket();const sendsRequesterNotice=state==='En Progreso'&&!!item&&(item.modoComunicacion??'NORMAL')==='NORMAL'&&(item.estadoTicket==='Resuelto'||item.estadoTicket==='Nuevo'&&item.idFuncionarioTecnico!==null);
    const needsTransitionModal=state==='En Progreso'&&item?.estadoTicket==='Resuelto'||sendsRequesterNotice;
    if(needsTransitionModal){this.showReopenModal.set(true);if(sendsRequesterNotice)this.loadPendingActionHistory();else this.clearActionHistory();}
  }
  cancelTransition():void{this.transitionTarget.set('');this.transitionComment.set('');this.showReopenModal.set(false);this.clearActionHistory();}
  transition():void{
    const target=this.transitionTarget();if(!target)return;
    const item=this.ticket(),isHistoryAwareTransition=target==='En Progreso'&&this.showReopenModal();
    if(!isHistoryAwareTransition){this.run(this.api.updateState(this.ticketId(),target,this.transitionComment(),this.solution()),'Estado actualizado.');this.cancelTransition();return;}
    const comment=this.transitionComment().trim();if(!comment||this.busy()||this.actionHistoryLoading()||this.actionHistoryError())return;
    const isNormal=(item?.modoComunicacion??'NORMAL')==='NORMAL';const snapshot=isNormal?this.actionHistorySnapshot():[];const included=isNormal?this.selectedActionHistoryEventIds().filter(id=>snapshot.includes(id)):[];
    const message=item?.estadoTicket==='Resuelto'?'Ticket reabierto y notificación en cola.':'Atención iniciada y notificación en cola.';
    this.run(this.api.updateState(this.ticketId(),target,comment,this.solution(),snapshot,included),message,()=>this.cancelTransition(),()=>this.loadPendingActionHistory());
  }
  resolveTicket():void{
    const solution=this.solution().trim();if(!this.canManage()||this.busy()||!solution)return;
    const item=this.ticket();if((item?.modoComunicacion??'NORMAL')==='NORMAL'&&!this.showResolutionNotificationModal()){this.beginResolution();return;}
    if(this.actionHistoryLoading()||this.actionHistoryError())return;
    const isNormal=(item?.modoComunicacion??'NORMAL')==='NORMAL';const snapshot=isNormal?this.actionHistorySnapshot():[];const included=isNormal?this.selectedActionHistoryEventIds().filter(id=>snapshot.includes(id)):[];
    this.run(this.api.updateState(this.ticketId(),'Resuelto',solution,solution,snapshot,included),'Ticket resuelto y notificación en cola.',()=>{this.showResolutionNotificationModal.set(false);this.clearActionHistory();},()=>this.loadPendingActionHistory());
  }
  addComment():void{const comment=this.internalComment().trim();if(!comment)return;this.run(this.api.addInternalComment(this.ticketId(),comment),'Comentario interno registrado.',()=>{this.internalComment.set('');this.showAddCommentModal.set(false);});}
  canTransition(target:string):boolean {const state=this.ticket()?.estadoTicket;return (state==='Nuevo'&&['En Progreso','Descartado'].includes(target))||(state==='En Progreso'&&target==='Resuelto')||(state==='Resuelto'&&target==='En Progreso')||(state==='Descartado'&&target==='Nuevo');}
  private run(request:Observable<unknown>,success:string,after?:()=>void,onError?:()=>void):void{
    if(this.busy())return;this.busy.set(true);this.actionError.set('');this.notice.set('');
    request.subscribe({next:()=>{this.busy.set(false);this.notice.set(success);after?.();this.load();},error:(error:unknown)=>{this.busy.set(false);this.actionError.set(this.errorMessage(error));onError?.();}});
  }
  private errorMessage(error:unknown):string {
    if(error instanceof HttpErrorResponse){const detail=error.error?.detail??error.error?.message;if(typeof detail==='string')return detail;}
    return 'No se pudo guardar el cambio. Comprueba los datos y vuelve a intentar.';
  }
}
