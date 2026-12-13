import { CommonModule, DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, HostListener, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AuthService } from '../../../core/auth/auth.service';
import { SupportAlertsPanelComponent } from '../components/support-alerts-panel.component';
import { supportAlertLabel } from '../models/support-sla.model';
import { SupportTicketApiService } from '../services/support-ticket-api.service';
import { PreventLinkSelectionNavigationDirective } from '../../../shared/directives/prevent-link-selection-navigation.directive';
import { Page, SupportCategory, SupportPriority, SupportTechnician, SupportTicketHistoricalEvent, SupportTicketReviewMessage, SupportTicketLabelSyncStatus, SupportTicketSummary } from '../models/support-ticket.model';

type RowDropdownField='mode'|'priority'|'technician';
type RowDropdownState={ticket:SupportTicketSummary;field:RowDropdownField;top:number;left:number;width:number;placement:'above'|'below'};

@Component({selector:'app-support-tickets-page',standalone:true,imports:[CommonModule,DatePipe,RouterLink,SupportAlertsPanelComponent,PreventLinkSelectionNavigationDirective],templateUrl:'./support-tickets-page.component.html',styleUrls:['./support-tickets-page.component.scss','./support-ticket-row-controls.component.scss']})
export class SupportTicketsPageComponent implements OnInit {
  private readonly api=inject(SupportTicketApiService);
  private readonly auth=inject(AuthService,{optional:true});private readonly route=inject(ActivatedRoute);private readonly router=inject(Router);private readonly destroyRef=inject(DestroyRef);
  readonly results=signal<Page<SupportTicketSummary>|null>(null);readonly loading=signal(false);readonly error=signal('');
  readonly resetAvailable=signal(false);readonly resetDialogOpen=signal(false);readonly resetConfirmation=signal('');
  readonly resetting=signal(false);readonly resetError=signal('');readonly resetNotice=signal('');
  readonly q=signal('');readonly state=signal('Pendientes');readonly page=signal(0);readonly pageSize=20;
  readonly alertFilter=signal('');
  readonly categoryId=signal('');readonly technicianId=signal('');readonly priority=signal('');readonly createdFrom=signal('');readonly createdTo=signal('');
  readonly categories=signal<SupportCategory[]>([]);readonly priorities=signal<SupportPriority[]>([]);readonly technicians=signal<SupportTechnician[]>([]);readonly catalogWarning=signal('');
  readonly ticketCandidates=signal<SupportTicketSummary[]>([]);
  readonly reviewResults=signal<Page<SupportTicketReviewMessage>|null>(null);readonly labelSync=signal<SupportTicketLabelSyncStatus|null>(null);
  readonly reviewModalOpen=signal(false);
  readonly reviewLoading=signal(false);readonly reviewError=signal('');readonly reviewNotice=signal('');readonly reviewActionId=signal<number|null>(null);
  readonly expandedReviewId=signal<number|null>(null);readonly reviewReason=signal('');readonly reviewTicketCode=signal('');readonly reviewPage=signal(0);
  readonly creatingReviewTicketId=signal<number|null>(null);readonly reviewRequesterEmail=signal('');readonly reviewSubject=signal('');
  readonly rowSaving=signal<number|null>(null);readonly rowNotice=signal('');readonly rowError=signal('');
  readonly rowDropdown=signal<RowDropdownState|null>(null);
  readonly assignmentTicket=signal<SupportTicketSummary|null>(null);readonly assignmentTechnicianId=signal('');readonly assignmentCategoryId=signal('');readonly assignmentComment=signal('');
  readonly resolutionTicket=signal<SupportTicketSummary|null>(null);readonly resolutionText=signal('');
  readonly rowHistoricalEvents=signal<SupportTicketHistoricalEvent[]>([]);readonly selectedRowHistoricalEventIds=signal<number[]>([]);readonly rowHistoryLoading=signal(false);readonly rowHistoryError=signal('');
  ngOnInit():void{this.alertFilter.set(this.route.snapshot.queryParamMap.get('alerta')??'');this.route.queryParamMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(params=>{const value=params.get('alerta')??'';if(value!==this.alertFilter()){this.alertFilter.set(value);this.page.set(0);this.load();}});this.load();this.loadCatalogs();if(this.canManage()){this.loadResetAvailability();this.loadIngestionReview();this.loadLabelSyncStatus();}}
  canManage():boolean{const role=this.auth?.usuario()?.rol;return !role||role==='PersonalDTI'||role==='JefeDTI';}
  private loadCatalogs():void{
    this.api.categories().subscribe({next:value=>{this.categories.set(value);const ticket=this.assignmentTicket();if(ticket&&ticket.idCategoria==null&&ticket.categoria&&!this.assignmentCategoryId())this.assignmentCategoryId.set(this.categoryIdFor(ticket,value));},error:()=>this.catalogWarning.set('No se pudieron cargar las categorías disponibles.')});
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
  clearFilters():void{this.q.set('');this.state.set('Pendientes');this.categoryId.set('');this.technicianId.set('');this.priority.set('');this.createdFrom.set('');this.createdTo.set('');this.alertFilter.set('');this.page.set(0);void this.router.navigate([],{relativeTo:this.route,queryParams:{alerta:null},queryParamsHandling:'merge',replaceUrl:true});this.load();}
  clearAlertFilter():void{this.alertFilter.set('');this.page.set(0);void this.router.navigate([],{relativeTo:this.route,queryParams:{alerta:null},queryParamsHandling:'merge',replaceUrl:true});this.load();}
  alertFilterLabel():string{return supportAlertLabel(this.alertFilter());}
  hasFilters():boolean{return !!(this.q()||this.categoryId()||this.technicianId()||this.priority()||this.createdFrom()||this.createdTo()||this.alertFilter());}
  movePage(delta:number):void{const next=this.page()+delta;if(next<0||next>=(this.results()?.totalPaginas??0))return;this.page.set(next);this.load();}
  canAssign(ticket:SupportTicketSummary):boolean{return this.canManage()&&!!ticket.prioridad&&['Nuevo','En Progreso'].includes(ticket.estadoTicket);}
  isClosed(ticket:SupportTicketSummary):boolean{return ticket.estadoTicket==='Resuelto'||ticket.estadoTicket==='Descartado';}
  canResolve(ticket:SupportTicketSummary):boolean{return this.canManage()&&ticket.estadoTicket==='En Progreso'&&ticket.idFuncionarioTecnico!=null;}
  priorityTone(priority:string|null):string{switch((priority??'').trim().toLocaleLowerCase('es')){case'baja':return'low';case'media':return'medium';case'alta':return'high';case'critica':case'crítica':return'critical';default:return'none';}}
  categoryName(ticket:SupportTicketSummary):string{return this.categories().find(category=>category.id===ticket.idCategoria)?.name??ticket.categoria??'Sin categoría';}
  rowDropdownOpen(ticket:SupportTicketSummary,field:RowDropdownField):boolean{return this.rowDropdown()?.ticket.idTicket===ticket.idTicket&&this.rowDropdown()?.field===field;}
  toggleRowDropdown(ticket:SupportTicketSummary,field:RowDropdownField,event:MouseEvent):void{
    if(this.rowSaving()!==null||(field==='technician'&&!this.canAssign(ticket)))return;
    if(this.rowDropdownOpen(ticket,field)){this.rowDropdown.set(null);return;}
    const rect=(event.currentTarget as HTMLElement).getBoundingClientRect();
    const width=rect.width;
    const itemCount=field==='mode'?2:field==='priority'?Math.max(this.priorities().length,1):Math.max(this.technicians().length,1);
    const belowHeight=Math.min(300,itemCount*40+16);const aboveHeight=Math.min(300,itemCount*40+8);let top=rect.bottom-1;let placement:'above'|'below'='below';
    if(top+belowHeight>window.innerHeight-8){top=Math.max(8,rect.top-aboveHeight+1);placement='above';}
    this.rowDropdown.set({ticket,field,top,left:Math.max(8,Math.min(rect.left,window.innerWidth-width-8)),width:Math.min(width,window.innerWidth-16),placement});
    if(placement==='above')requestAnimationFrame(()=>{
      const current=this.rowDropdown();if(current?.ticket.idTicket!==ticket.idTicket||current.field!==field)return;
      const menu=document.querySelector<HTMLElement>('.row-options-menu');if(!menu)return;
      const actualTop=Math.max(8,rect.top-menu.getBoundingClientRect().height+1);
      if(Math.abs(current.top-actualTop)>0.5)this.rowDropdown.set({...current,top:actualTop});
    });
  }
  selectRowDropdown(value:string):void{
    const state=this.rowDropdown();if(!state)return;this.rowDropdown.set(null);
    if(state.field==='mode')this.saveRowMode(state.ticket,value as 'NORMAL'|'INTERNO');
    else if(state.field==='priority')this.saveRowPriority(state.ticket,value);
    else this.chooseRowTechnician(state.ticket,value);
  }
  closeRowDropdown():void{this.rowDropdown.set(null);}
  @HostListener('document:click',['$event']) closeDropdownOnOutsideClick(event:MouseEvent):void{
    const target=event.target;if(!(target instanceof Element)||!target.closest('.row-dropdown-trigger,.row-options-menu'))this.rowDropdown.set(null);
  }
  @HostListener('document:keydown.escape') closeDropdownOnEscape():void{this.rowDropdown.set(null);}
  technicianName(id:string):string{return this.technicians().find(technician=>technician.id===Number(id))?.name??'Técnico seleccionado';}
  assignmentCategoryName():string{return this.categories().find(category=>category.id===Number(this.assignmentCategoryId()))?.name??'Sin seleccionar';}
  isAssignmentCategorySelected(id:number):boolean{return id===Number(this.assignmentCategoryId());}
  hasAssignmentCategory(ticket:SupportTicketSummary):boolean{return ticket.idCategoria!=null||!!ticket.categoria?.trim();}
  private categoryIdFor(ticket:SupportTicketSummary,categories=this.categories()):string{return ticket.idCategoria!=null?String(ticket.idCategoria):String(categories.find(category=>category.name.trim().toLocaleLowerCase('es')===(ticket.categoria??'').trim().toLocaleLowerCase('es'))?.id??'');}
  technicianShortName(name:string):string{const parts=name.trim().split(/\s+/).filter(Boolean);if(parts.length<2)return name;return `${parts[0]} ${parts[parts.length>=3?parts.length-2:1]}`;}
  openTicketFromRow(ticket:SupportTicketSummary,event:MouseEvent):void{
    if(event.button!==0)return;
    const target=event.target;if(!(target instanceof Element)||target.closest('a,button,input,select,textarea,[role="option"],.row-options-menu'))return;
    if(window.getSelection()?.toString().trim())return;
    void this.router.navigate(['/mesa-soporte/tickets',ticket.idTicket]);
  }
  openTicketFromRowKeyboard(ticket:SupportTicketSummary,event:Event):void{
    if(event.target!==event.currentTarget)return;event.preventDefault();void this.router.navigate(['/mesa-soporte/tickets',ticket.idTicket]);
  }
  openRequesterFromCell(requesterId:number,event:Event):void{
    event.preventDefault();event.stopPropagation();
    if(event instanceof MouseEvent&&event.button!==0)return;
    if(window.getSelection()?.toString().trim())return;
    void this.router.navigate(['/funcionarios',requesterId]);
  }
  private loadActionHistory(ticket:SupportTicketSummary):void{
    this.rowHistoricalEvents.set([]);this.selectedRowHistoricalEventIds.set([]);this.rowHistoryError.set('');
    if((ticket.modoComunicacion??'NORMAL')!=='NORMAL'){this.rowHistoryLoading.set(false);return;}
    this.rowHistoryLoading.set(true);
    this.api.historicalEvents(ticket.idTicket).subscribe({next:events=>{if(this.assignmentTicket()?.idTicket!==ticket.idTicket&&this.resolutionTicket()?.idTicket!==ticket.idTicket)return;this.rowHistoricalEvents.set(events.filter(event=>event.eventStatus==='PENDIENTE'&&event.notificationId===null));this.rowHistoryLoading.set(false);},error:()=>{this.rowHistoryError.set('No se pudieron cargar los acontecimientos pendientes. Actualiza e inténtalo nuevamente.');this.rowHistoryLoading.set(false);}});
  }
  historyEventLabel(event:SupportTicketHistoricalEvent):string{switch(event.event){case'Asignacion_Tecnico':return'Asignación inicial';case'Reasignacion_Tecnico':return'Cambio de responsable';case'Resolucion':return'Resolución';}}
  historyEventSummary(event:SupportTicketHistoricalEvent):string{switch(event.event){case'Asignacion_Tecnico':return`Asignación a ${event.newValue||'responsable no disponible'}`;case'Reasignacion_Tecnico':return`Cambio de ${event.oldValue||'responsable no disponible'} a ${event.newValue||'responsable no disponible'}`;case'Resolucion':return`Solución registrada${event.technicalOwner?` por ${event.technicalOwner}`:''}: ${event.publicDetail||'No disponible'}`;}}
  toggleRowHistoricalEvent(id:number,checked:boolean):void{this.selectedRowHistoricalEventIds.update(values=>checked?[...new Set([...values,id])]:values.filter(value=>value!==id));}
  openResolution(ticket:SupportTicketSummary):void{if(!this.canManage()||ticket.estadoTicket!=='En Progreso'||!ticket.idFuncionarioTecnico)return;this.resolutionTicket.set(ticket);this.resolutionText.set('');this.rowError.set('');this.loadActionHistory(ticket);}
  cancelResolution():void{if(this.rowSaving()===null){this.resolutionTicket.set(null);this.resolutionText.set('');this.rowHistoricalEvents.set([]);this.selectedRowHistoricalEventIds.set([]);this.rowHistoryError.set('');this.rowHistoryLoading.set(false);}}
  confirmResolution():void{
    const ticket=this.resolutionTicket(),solution=this.resolutionText().trim();if(!ticket||ticket.estadoTicket!=='En Progreso'||!ticket.idFuncionarioTecnico||solution.length<1||solution.length>10000||this.rowSaving()!==null||this.rowHistoryLoading()||this.rowHistoryError())return;
    this.rowSaving.set(ticket.idTicket);this.rowError.set('');this.rowNotice.set('');
    const snapshot=this.rowHistoricalEvents().map(event=>event.id);const selected=this.selectedRowHistoricalEventIds();
    this.api.updateState(ticket.idTicket,'Resuelto','',solution,snapshot,selected).subscribe({next:()=>{this.rowSaving.set(null);this.resolutionTicket.set(null);this.resolutionText.set('');this.rowHistoricalEvents.set([]);this.selectedRowHistoricalEventIds.set([]);this.rowNotice.set(`El ticket ${ticket.codigoTicket} se resolvió y su solución quedó registrada.`);this.load();},error:e=>{this.rowSaving.set(null);this.rowError.set(this.errorMessage(e,'No se pudo guardar la solución ni resolver el ticket.'));this.loadActionHistory(ticket);}});
  }
  saveRowCategory(ticket:SupportTicketSummary,value:string):void{
    if(!this.canManage()||this.rowSaving()!==null)return;this.rowSaving.set(ticket.idTicket);this.rowError.set('');this.rowNotice.set('');
    this.api.updateCategory(ticket.idTicket,value?Number(value):null,'').subscribe({next:()=>{this.rowSaving.set(null);this.rowNotice.set(`Categoría del ticket ${ticket.codigoTicket} actualizada y registrada en el historial.`);this.load();},error:e=>{this.rowSaving.set(null);this.rowError.set(this.errorMessage(e,'No se pudo actualizar la categoría.'));this.load();}});
  }
  saveRowPriority(ticket:SupportTicketSummary,value:string):void{
    if(!this.canManage()||!value||this.rowSaving()!==null)return;this.rowSaving.set(ticket.idTicket);this.rowError.set('');this.rowNotice.set('');
    this.api.updatePriority(ticket.idTicket,value,'').subscribe({next:()=>{this.rowSaving.set(null);this.rowNotice.set(`Prioridad del ticket ${ticket.codigoTicket} actualizada y registrada en el historial.`);this.load();},error:e=>{this.rowSaving.set(null);this.rowError.set(this.errorMessage(e,'No se pudo actualizar la prioridad.'));this.load();}});
  }
  saveRowMode(ticket:SupportTicketSummary,value:'NORMAL'|'INTERNO'):void{
    if(!this.canManage()||this.rowSaving()!==null)return;this.rowSaving.set(ticket.idTicket);this.rowError.set('');this.rowNotice.set('');
    this.api.updateCommunicationMode(ticket.idTicket,value).subscribe({next:()=>{this.rowSaving.set(null);this.rowNotice.set(`El ticket ${ticket.codigoTicket} ahora usa modo ${value==='NORMAL'?'Normal':'Interno'}.`);this.load();},error:e=>{this.rowSaving.set(null);this.rowError.set(this.errorMessage(e,'No se pudo cambiar el modo de comunicación.'));this.load();}});
  }
  chooseRowTechnician(ticket:SupportTicketSummary,value:string):void{
    if(!value||Number(value)===ticket.idFuncionarioTecnico)return;if(!this.canAssign(ticket)){this.rowError.set('Selecciona primero una prioridad para asignar un técnico.');this.load();return;}
    this.assignmentTicket.set(ticket);this.assignmentTechnicianId.set(value);this.assignmentCategoryId.set(this.categoryIdFor(ticket));this.assignmentComment.set('');this.rowError.set('');this.loadActionHistory(ticket);
  }
  cancelRowAssignment():void{if(this.rowSaving()===null){this.assignmentTicket.set(null);this.assignmentTechnicianId.set('');this.assignmentCategoryId.set('');this.assignmentComment.set('');this.rowHistoricalEvents.set([]);this.selectedRowHistoricalEventIds.set([]);this.rowHistoryError.set('');this.rowHistoryLoading.set(false);this.load();}}
  confirmRowAssignment():void{
    const ticket=this.assignmentTicket(),techId=Number(this.assignmentTechnicianId()),categoryId=Number(this.assignmentCategoryId()),comment=this.assignmentComment().trim();if(!ticket||!techId||!categoryId||!comment||!this.canAssign(ticket)||this.rowSaving()!==null||this.rowHistoryLoading()||this.rowHistoryError())return;
    this.rowSaving.set(ticket.idTicket);this.rowError.set('');this.rowNotice.set('');
    const snapshot=this.rowHistoricalEvents().map(event=>event.id);const selected=this.selectedRowHistoricalEventIds();
    this.api.assign(ticket.idTicket,techId,comment,ticket.modoComunicacion??'NORMAL',categoryId,snapshot,selected).subscribe({next:()=>{this.rowSaving.set(null);this.assignmentTicket.set(null);this.assignmentTechnicianId.set('');this.assignmentCategoryId.set('');this.assignmentComment.set('');this.rowHistoricalEvents.set([]);this.selectedRowHistoricalEventIds.set([]);this.rowNotice.set(`${ticket.idFuncionarioTecnico?'Técnico reasignado':'Técnico asignado'} al ticket ${ticket.codigoTicket}. Las notificaciones se procesarán según el modo ${ticket.modoComunicacion==='INTERNO'?'Interno':'Normal'}.`);this.load();},error:e=>{this.rowSaving.set(null);this.rowError.set(this.errorMessage(e,'No se pudo asignar el técnico.'));this.loadActionHistory(ticket);this.load();}});
  }
  retry():void{this.load();}
  loadIngestionReview():void{
    this.reviewLoading.set(true);this.reviewError.set('');
    this.api.ingestionReview(this.reviewPage(),20).subscribe({next:value=>{this.reviewResults.set(value);this.reviewLoading.set(false);if(this.reviewModalOpen()&&value.totalElementos===0)this.reviewModalOpen.set(false);},error:(e:unknown)=>{this.reviewError.set(this.errorMessage(e,'No fue posible consultar los correos por revisar.'));this.reviewLoading.set(false);}});
  }
  openReviewModal():void{if(!this.canManage()||(this.reviewResults()?.totalElementos??0)===0)return;this.reviewModalOpen.set(true);this.loadIngestionReview();this.loadLabelSyncStatus();}
  closeReviewModal():void{this.reviewModalOpen.set(false);}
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
