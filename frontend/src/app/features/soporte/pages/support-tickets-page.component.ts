import { CommonModule, DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AuthService } from '../../../core/auth/auth.service';
import { SupportAlertsPanelComponent } from '../components/support-alerts-panel.component';
import { supportAlertLabel } from '../models/support-sla.model';
import { SupportTicketApiService } from '../services/support-ticket-api.service';
import { Page, SupportCategory, SupportPriority, SupportTechnician, SupportTicketReviewMessage, SupportTicketLabelSyncStatus, SupportTicketSummary } from '../models/support-ticket.model';

@Component({selector:'app-support-tickets-page',standalone:true,imports:[CommonModule,DatePipe,RouterLink,SupportAlertsPanelComponent],templateUrl:'./support-tickets-page.component.html',styleUrl:'./support-tickets-page.component.scss'})
export class SupportTicketsPageComponent implements OnInit {
  private readonly api=inject(SupportTicketApiService);
  private readonly auth=inject(AuthService,{optional:true});private readonly route=inject(ActivatedRoute);private readonly router=inject(Router);private readonly destroyRef=inject(DestroyRef);
  readonly results=signal<Page<SupportTicketSummary>|null>(null);readonly loading=signal(false);readonly error=signal('');
  readonly resetAvailable=signal(false);readonly resetDialogOpen=signal(false);readonly resetConfirmation=signal('');
  readonly resetting=signal(false);readonly resetError=signal('');readonly resetNotice=signal('');
  readonly q=signal('');readonly state=signal('');readonly page=signal(0);readonly pageSize=20;
  readonly alertFilter=signal('');
  readonly categoryId=signal('');readonly technicianId=signal('');readonly priority=signal('');readonly createdFrom=signal('');readonly createdTo=signal('');
  readonly categories=signal<SupportCategory[]>([]);readonly priorities=signal<SupportPriority[]>([]);readonly technicians=signal<SupportTechnician[]>([]);readonly catalogWarning=signal('');
  readonly ticketCandidates=signal<SupportTicketSummary[]>([]);
  readonly reviewResults=signal<Page<SupportTicketReviewMessage>|null>(null);readonly labelSync=signal<SupportTicketLabelSyncStatus|null>(null);
  readonly reviewLoading=signal(false);readonly reviewError=signal('');readonly reviewNotice=signal('');readonly reviewActionId=signal<number|null>(null);
  readonly expandedReviewId=signal<number|null>(null);readonly reviewReason=signal('');readonly reviewTicketCode=signal('');readonly reviewPage=signal(0);
  readonly creatingReviewTicketId=signal<number|null>(null);readonly reviewRequesterEmail=signal('');readonly reviewSubject=signal('');
  ngOnInit():void{this.alertFilter.set(this.route.snapshot.queryParamMap.get('alerta')??'');this.route.queryParamMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(params=>{const value=params.get('alerta')??'';if(value!==this.alertFilter()){this.alertFilter.set(value);this.page.set(0);this.load();}});this.load();this.loadCatalogs();if(this.canManage()){this.loadResetAvailability();this.loadIngestionReview();this.loadLabelSyncStatus();}}
  canManage():boolean{const role=this.auth?.usuario()?.rol;return !role||role==='PersonalDTI'||role==='JefeDTI';}
  private loadCatalogs():void{
    this.api.categories().subscribe({next:value=>this.categories.set(value),error:()=>this.catalogWarning.set('No se pudieron cargar las categorías disponibles.')});
    this.api.priorities().subscribe({next:value=>this.priorities.set(value),error:()=>this.catalogWarning.set('No se pudieron cargar las prioridades disponibles.')});
    this.api.technicians().subscribe({next:value=>this.technicians.set(value),error:()=>this.catalogWarning.set('No se pudieron cargar los técnicos disponibles.')});
  }
  loadResetAvailability():void{this.api.resetAvailability().subscribe({next:value=>this.resetAvailable.set(value.available),error:()=>this.resetAvailable.set(false)});}
  load():void {
    this.loading.set(true);this.error.set('');
    this.api.list({q:this.q(),estado:this.state(),categoriaId:this.categoryId()?Number(this.categoryId()):null,tecnicoId:this.technicianId()?Number(this.technicianId()):null,prioridad:this.priority(),fechaDesde:this.createdFrom(),fechaHasta:this.createdTo(),page:this.page(),size:this.pageSize,alerta:this.alertFilter()}).subscribe({
      next:value=>{this.results.set(value);this.loading.set(false);},
      error:(error:unknown)=>{const detail=(error as {error?:{detail?:unknown}})?.error?.detail;this.error.set(typeof detail==='string'?detail:'No fue posible cargar los tickets. Comprueba tu sesión y que la API esté disponible.');this.loading.set(false);},
    });
  }
  refreshAlertFilteredResults():void{if(this.alertFilter())this.load();}
  reloadIfSelectedAlertIsAlreadyActive(type:string):void{if(this.alertFilter()===type){this.page.set(0);this.load();}}
  search(value:string):void{this.q.set(value);this.page.set(0);this.load();}
  filterState(value:string):void{this.state.set(value);this.page.set(0);this.load();}
  filterCategory(value:string):void{this.categoryId.set(value);this.page.set(0);this.load();}
  filterTechnician(value:string):void{this.technicianId.set(value);this.page.set(0);this.load();}
  filterPriority(value:string):void{this.priority.set(value);this.page.set(0);this.load();}
  filterCreatedFrom(value:string):void{this.createdFrom.set(value);this.page.set(0);this.load();}
  filterCreatedTo(value:string):void{this.createdTo.set(value);this.page.set(0);this.load();}
  clearFilters():void{this.q.set('');this.state.set('');this.categoryId.set('');this.technicianId.set('');this.priority.set('');this.createdFrom.set('');this.createdTo.set('');this.alertFilter.set('');this.page.set(0);void this.router.navigate([],{relativeTo:this.route,queryParams:{alerta:null},queryParamsHandling:'merge',replaceUrl:true});this.load();}
  clearAlertFilter():void{this.alertFilter.set('');this.page.set(0);void this.router.navigate([],{relativeTo:this.route,queryParams:{alerta:null},queryParamsHandling:'merge',replaceUrl:true});this.load();}
  alertFilterLabel():string{return supportAlertLabel(this.alertFilter());}
  hasFilters():boolean{return !!(this.q()||this.state()||this.categoryId()||this.technicianId()||this.priority()||this.createdFrom()||this.createdTo()||this.alertFilter());}
  movePage(delta:number):void{const next=this.page()+delta;if(next<0||next>=(this.results()?.totalPaginas??0))return;this.page.set(next);this.load();}
  retry():void{this.load();}
  loadIngestionReview():void{
    this.reviewLoading.set(true);this.reviewError.set('');
    this.api.ingestionReview(this.reviewPage(),20).subscribe({next:value=>{this.reviewResults.set(value);this.reviewLoading.set(false);},error:(e:unknown)=>{this.reviewError.set(this.errorMessage(e,'No fue posible consultar los correos por revisar.'));this.reviewLoading.set(false);}});
  }
  moveReviewPage(delta:number):void{const next=this.reviewPage()+delta;if(next<0||next>=(this.reviewResults()?.totalPaginas??0))return;this.reviewPage.set(next);this.loadIngestionReview();}
  loadLabelSyncStatus():void{this.api.labelSyncStatus().subscribe({next:value=>this.labelSync.set(value),error:()=>this.labelSync.set(null)});}
  toggleReviewBody(id:number):void{this.expandedReviewId.set(this.expandedReviewId()===id?null:id);this.creatingReviewTicketId.set(null);this.reviewReason.set('');this.reviewTicketCode.set('');this.reviewError.set('');}
  openCreateTicket(row:SupportTicketReviewMessage):void{
    if(row.ticketId!==null||row.conversationStatus==='LEGACY_SUPPRESSED')return;
    this.creatingReviewTicketId.set(row.id);this.reviewSubject.set(row.subject||'');
    this.reviewRequesterEmail.set(row.sender?.match(/<?([^<>\s,;]+@[^<>\s,;]+)>?/)?.[1]??'');this.reviewError.set('');
  }
  cancelCreateTicket():void{this.creatingReviewTicketId.set(null);this.reviewError.set('');}
  createTicketFromReview(row:SupportTicketReviewMessage):void{
    if(this.reviewActionId()!==null||this.creatingReviewTicketId()!==row.id)return;
    const email=this.reviewRequesterEmail().trim(),subject=this.reviewSubject().trim();
    if(!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)){this.reviewError.set('Indica una dirección de correo válida para el solicitante.');return;}
    if(!subject||subject.length>1000){this.reviewError.set('El asunto debe tener entre 1 y 1.000 caracteres.');return;}
    if(!window.confirm('Se creará un ticket con este correo como mensaje original. ¿Continuar?'))return;
    this.reviewActionId.set(row.id);this.reviewError.set('');this.reviewNotice.set('');
    this.api.createTicketFromReview(row.id,email,subject).subscribe({
      next:result=>{this.reviewActionId.set(null);this.creatingReviewTicketId.set(null);this.reviewNotice.set(`Ticket ${result.ticketCode} creado correctamente.`);this.loadIngestionReview();this.loadLabelSyncStatus();this.load();},
      error:(e:unknown)=>{this.reviewActionId.set(null);this.reviewError.set(this.errorMessage(e,'No se pudo crear el ticket desde el correo.'));},
    });
  }
  searchReviewTickets(value:string):void{
    this.reviewTicketCode.set(value);if(value.trim().length<2){this.ticketCandidates.set([]);return;}
    this.api.list({q:value.trim(),estado:'',categoriaId:null,tecnicoId:null,prioridad:'',fechaDesde:'',fechaHasta:'',page:0,size:10})
      .subscribe({next:page=>this.ticketCandidates.set(page.contenido),error:()=>this.ticketCandidates.set([])});
  }
  decideReview(row:SupportTicketReviewMessage,action:'REINTENTAR'|'ASOCIAR_TICKET'|'CREAR_TICKET'|'DESCARTAR'|'IGNORAR'|'OMITIR_LEGACY'):void{
    if(!this.canManage())return;
    if(this.reviewActionId()!==null)return;
    const reason=this.reviewReason().trim();
    if(['DESCARTAR','IGNORAR','OMITIR_LEGACY'].includes(action)&&!reason){this.reviewError.set('Indica el motivo antes de continuar.');return;}
    if(action==='ASOCIAR_TICKET'&&!this.reviewTicketCode().trim()){this.reviewError.set('Indica el código del ticket existente.');return;}
    if(['DESCARTAR','IGNORAR'].includes(action)&&!window.confirm('El correo se marcará como descartado, se retirará Pendiente y se aplicará MesaSoporte/Descartado. ¿Continuar?'))return;
    if(action==='OMITIR_LEGACY'&&!window.confirm('Se registrará que Apps Script ya gestionó este correo. No se creará un ticket. ¿Continuar?'))return;
    if(action==='CREAR_TICKET'&&!window.confirm('Se creará un ticket nuevo mediante el procesamiento normal. ¿Continuar?'))return;
    this.reviewActionId.set(row.id);this.reviewError.set('');this.reviewNotice.set('');
    this.api.decideIngestionReview(row.id,action,reason,this.reviewTicketCode().trim()).subscribe({
      next:result=>{this.reviewActionId.set(null);this.reviewNotice.set(result.message);this.loadIngestionReview();this.loadLabelSyncStatus();this.load();},
      error:(e:unknown)=>{this.reviewActionId.set(null);this.reviewError.set(this.errorMessage(e,'No se pudo registrar la decisión.'));},
    });
  }
  private errorMessage(error:unknown,fallback:string):string{
    if(error instanceof HttpErrorResponse){const detail=error.error?.detail??error.error?.message;if(typeof detail==='string'&&detail.trim())return detail;}
    return fallback;
  }
  openReset():void{if(!this.canManage()||!this.resetAvailable()||this.resetting())return;this.resetError.set('');this.resetConfirmation.set('');this.resetDialogOpen.set(true);}
  cancelReset():void{if(this.resetting())return;this.resetDialogOpen.set(false);this.resetConfirmation.set('');this.resetError.set('');}
  confirmReset():void{
    if(this.resetConfirmation()!=='REINICIAR'||this.resetting()||!this.resetAvailable())return;
    this.resetting.set(true);this.resetError.set('');this.resetNotice.set('');
    this.api.resetData('REINICIAR').subscribe({
      next:result=>{this.resetting.set(false);this.resetDialogOpen.set(false);this.resetConfirmation.set('');
        this.resetNotice.set(`Reinicio completado: ${result.ticketsDeleted} tickets eliminados.`);this.load();this.loadResetAvailability();},
      error:(error:unknown)=>{this.resetting.set(false);this.resetError.set(this.resetErrorMessage(error));},
    });
  }
  private resetErrorMessage(error:unknown):string{
    if(error instanceof HttpErrorResponse){const detail=error.error?.detail??error.error?.message;if(typeof detail==='string'&&detail.trim())return detail;
      if(error.status===409)return 'No se pudo reiniciar porque existe una operación activa o una solicitud vinculada a un ticket.';}
    return 'No fue posible reiniciar los datos de Mesa de Soporte. No se confirmó la operación.';
  }
}
