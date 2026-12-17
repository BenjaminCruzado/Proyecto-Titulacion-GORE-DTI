import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { Page, SupportCategory, SupportPriority, SupportRequesterTicketSummary, SupportTechnician, SupportTicketAudit, SupportTicketCommunicationChannel, SupportTicketDetail, SupportTicketGmailChannelMessage, SupportTicketHistoricalEvent, SupportTicketHistoricalNotificationResult, SupportTicketLabelSyncStatus, SupportTicketNotification, SupportTicketReviewMessage, SupportTicketSummary, SupportTicketTimelineItem } from '../models/support-ticket.model';

@Injectable({ providedIn: 'root' })
export class SupportTicketApiService {
  private readonly http=inject(HttpClient);
  private readonly base='/api/support/tickets';
  list(filters:{q:string;estado:string;categoriaId:number|null;tecnicoId:number|null;prioridad:string;fechaDesde:string;fechaHasta:string;page:number;size:number;alerta?:string}):Observable<Page<SupportTicketSummary>> {
    let params=new HttpParams().set('page',filters.page).set('size',filters.size);
    if(filters.q.trim())params=params.set('q',filters.q.trim());if(filters.estado)params=params.set('estado',filters.estado);
    if(filters.categoriaId!==null)params=params.set('categoriaId',filters.categoriaId);if(filters.tecnicoId!==null)params=params.set('tecnicoId',filters.tecnicoId);
    if(filters.prioridad)params=params.set('prioridad',filters.prioridad);if(filters.fechaDesde)params=params.set('fechaDesde',filters.fechaDesde);if(filters.fechaHasta)params=params.set('fechaHasta',filters.fechaHasta);
    if(filters.alerta)params=params.set('alerta',filters.alerta);
    return this.http.get<Page<SupportTicketSummary>>(this.base,{params});
  }
  requesterAssociationSummary():Observable<{ticketsInstitucionales:number;coincidenciaUnica:number;sinCoincidencia:number;coincidenciasAmbiguas:number;yaAsociados:number}>{return this.http.get<{ticketsInstitucionales:number;coincidenciaUnica:number;sinCoincidencia:number;coincidenciasAmbiguas:number;yaAsociados:number}>(`${this.base}/requester-association/summary`);}
  requesterTickets(requesterId:number,page=0,size=20):Observable<Page<SupportRequesterTicketSummary>> {
    return this.http.get<Page<SupportRequesterTicketSummary>>(`${this.base}/requester/${requesterId}`,{params:new HttpParams().set('page',page).set('size',size)});
  }
  detail(id:number):Observable<SupportTicketDetail>{return this.http.get<SupportTicketDetail>(`${this.base}/${id}`);}
  communicationChannels(id:number):Observable<SupportTicketCommunicationChannel[]>{return this.http.get<SupportTicketCommunicationChannel[]>(`${this.base}/${id}/channels`);}
  originalMessage(id:number):Observable<SupportTicketGmailChannelMessage|null>{return this.http.get<SupportTicketGmailChannelMessage|null>(`${this.base}/${id}/original-message`);}
  timeline(id:number,page=0,size=20):Observable<Page<SupportTicketTimelineItem>> {
    return this.http.get<Page<SupportTicketTimelineItem>>(`${this.base}/${id}/timeline`,{params:new HttpParams().set('page',page).set('size',size)});
  }
  channelMessages(id:number,channel:'NORMAL'|'INTERNO',page=0,size=20):Observable<Page<SupportTicketGmailChannelMessage>> {
    return this.http.get<Page<SupportTicketGmailChannelMessage>>(`${this.base}/${id}/channels/${channel}/messages`,{params:new HttpParams().set('page',page).set('size',size)});
  }
  reconcileNotification(id:number,notificationId:number,confirmNotFound:boolean):Observable<{status:string;message:string}>{return this.http.post<{status:string;message:string}>(`${this.base}/${id}/notifications/${notificationId}/reconcile`,{confirmNotFound});}
  resetAvailability():Observable<{available:boolean}>{return this.http.get<{available:boolean}>(`${this.base}/reset/availability`);}
  resetData(confirmation:'REINICIAR'):Observable<SupportTicketResetResult>{return this.http.post<SupportTicketResetResult>(`${this.base}/reset`,{confirmation});}
  categories():Observable<SupportCategory[]>{return this.http.get<SupportCategory[]>(`${this.base}/management/categories`);}
  priorities():Observable<SupportPriority[]>{return this.http.get<SupportPriority[]>(`${this.base}/management/priorities`);}
  technicians():Observable<SupportTechnician[]>{return this.http.get<SupportTechnician[]>(`${this.base}/management/technicians`);}
  audit(id:number):Observable<SupportTicketAudit[]>{return this.http.get<SupportTicketAudit[]>(`${this.base}/${id}/audit`);}
  notifications(id:number):Observable<SupportTicketNotification[]>{return this.http.get<SupportTicketNotification[]>(`${this.base}/${id}/notifications`);}
  historicalEvents(id:number):Observable<SupportTicketHistoricalEvent[]>{return this.http.get<SupportTicketHistoricalEvent[]>(`${this.base}/${id}/historical-events`);}
  updateCategory(id:number,categoryId:number|null,comment:string){return this.http.patch(`${this.base}/${id}/category`,{categoryId,comment});}
  updatePriority(id:number,priority:string,comment:string){return this.http.patch(`${this.base}/${id}/priority`,{priority,comment});}
  assign(id:number,technicianId:number,comment:string,communicationMode:'NORMAL'|'INTERNO',categoryId:number,historicalEventIds?:number[],includedHistoricalEventIds?:number[]){return this.http.patch(`${this.base}/${id}/assignment`,{technicianId,comment,communicationMode,categoryId,...(historicalEventIds?{historicalEventIds}:{}),...(includedHistoricalEventIds?{includedHistoricalEventIds}:{})});}
  updateCommunicationMode(id:number,mode:'NORMAL'|'INTERNO'){return this.http.patch(`${this.base}/${id}/communication-mode`,{mode});}
  informHistoricalEvents(id:number,eventIds:number[],includeEarlierEvents?:boolean):Observable<SupportTicketHistoricalNotificationResult>{return this.http.post<SupportTicketHistoricalNotificationResult>(`${this.base}/${id}/historical-notifications`,{eventIds,includeEarlierEvents:includeEarlierEvents??null});}
  decideAutomaticHistoricalNotification(id:number,notificationId:number,decision:boolean|number[]):Observable<SupportTicketHistoricalNotificationResult>{const body=typeof decision==='boolean'?{includeEarlierEvents:decision}:{includedEventIds:decision};return this.http.post<SupportTicketHistoricalNotificationResult>(`${this.base}/${id}/historical-notifications/${notificationId}/decision`,body);}
  retryHistoricalNotification(id:number,notificationId:number):Observable<SupportTicketHistoricalNotificationResult>{return this.http.post<SupportTicketHistoricalNotificationResult>(`${this.base}/${id}/historical-notifications/${notificationId}/retry`,{});}
  updateState(id:number,state:string,comment:string,solution:string,historicalEventIds?:number[],includedHistoricalEventIds?:number[]){return this.http.patch(`${this.base}/${id}/state`,{state,comment,solution,...(historicalEventIds?{historicalEventIds}:{}),...(includedHistoricalEventIds?{includedHistoricalEventIds}:{})});}
  addInternalComment(id:number,comment:string){return this.http.post(`${this.base}/${id}/comments`,{comment});}
  ingestionReview(page=0,size=20):Observable<Page<SupportTicketReviewMessage>>{return this.http.get<Page<SupportTicketReviewMessage>>(`${this.base}/ingestion/review`,{params:new HttpParams().set('page',page).set('size',size)});}
  labelSyncStatus():Observable<SupportTicketLabelSyncStatus>{return this.http.get<SupportTicketLabelSyncStatus>(`${this.base}/ingestion/label-sync`);}
  decideIngestionReview(messageId:number,action:'REINTENTAR'|'ASOCIAR_TICKET'|'CREAR_TICKET'|'DESCARTAR'|'IGNORAR'|'OMITIR_LEGACY',reason:string,ticketCode:string){return this.http.post<{messageId:number;processingStatus:string;message:string;ticketId?:number;ticketCode?:string}>(`${this.base}/ingestion/review/${messageId}/decision`,{action,reason,ticketCode});}
  createTicketFromReview(messageId:number,requesterEmail:string,subject:string){return this.http.post<{messageId:number;ticketId:number;ticketCode:string;processingStatus:string;message:string}>(`${this.base}/ingestion/review/${messageId}/ticket`,{requesterEmail,subject});}
}

export interface SupportTicketResetResult {
  ticketsDeleted:number;messagesDeleted:number;conversationsDeleted:number;auditEntriesDeleted:number;
  alertsDeleted:number;spamEntriesDeleted:number;countersDeleted:number;
}
