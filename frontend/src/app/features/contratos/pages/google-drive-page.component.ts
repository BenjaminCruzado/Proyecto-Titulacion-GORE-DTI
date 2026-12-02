import { DatePipe } from '@angular/common';
import { Component, OnDestroy, OnInit, signal } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { GoogleDriveApiService, DriveBreadcrumb, DriveFolder, DriveItem, ProcessingJobStatus, ProcessedDocument, PersistedExtraction, AnalysisResult, TrackedExpediente, AnalysisHistory, IdentifiedProcess, AnalysisError } from '../services/google-drive-api.service';
import { Subscription, forkJoin, interval } from 'rxjs';
import { startWith, switchMap, takeWhile } from 'rxjs/operators';

@Component({
  selector: 'app-google-drive-page',
  standalone: true,
  imports: [DatePipe],
  templateUrl: './google-drive-page.component.html',
  styleUrls: ['./google-drive-page.component.scss', './google-drive-extraction-results.scss'],
})
export class GoogleDrivePageComponent implements OnInit, OnDestroy {
  readonly connected = signal(false);
  readonly email = signal<string | null>(null);
  readonly items = signal<DriveItem[]>([]);
  readonly breadcrumbs = signal<DriveBreadcrumb[]>([]);
  readonly currentFolderId = signal<string | null>(null);
  readonly selected = signal<DriveFolder | null>(null);
  readonly loading = signal(true);
  readonly loadingContent = signal(false);
  readonly loadingMore = signal(false);
  readonly nextPageToken = signal<string | null>(null);
  readonly incompleteSearch = signal(false);
  readonly busy = signal(false);
  readonly error = signal('');
  readonly notice = signal('');
  readonly processing = signal(false);
  readonly processingJob = signal<ProcessingJobStatus | null>(null);
  readonly processingDocuments = signal<ProcessedDocument[]>([]);
  readonly processingPage = signal(0);
  readonly processingTotal = signal(0);
  readonly selectedProcessedDocumentId = signal<string | null>(null);
  readonly persistedExtraction = signal<PersistedExtraction | null>(null);
  readonly extractionLoading = signal(false);
  readonly extractionError = signal('');
  readonly analysis = signal<AnalysisResult | null>(null);
  readonly clockNow = signal(Date.now());
  readonly analysisBusy = signal(false);
  readonly trackedExpedientes = signal<TrackedExpediente[]>([]);
  readonly trackedHistory = signal<AnalysisHistory[]>([]);
  readonly selectedTrackedId = signal<number|null>(null);
  readonly selectedHistoricalRun = signal<AnalysisHistory|null>(null);
  readonly processChoices = signal<IdentifiedProcess[]>([]);
  readonly analysisDocuments = signal<any[]>([]);
  readonly analysisCatalogManifest = signal<import('../services/google-drive-api.service').AnalysisCatalogManifest|null>(null);
  readonly analysisCatalogLoading = signal(false);
  readonly analysisCatalogError = signal('');
  analysisCatalogSummary(){const m=this.analysisCatalogManifest();if(!m?.disponible||!m.totales)return null;return{found:m.totales['considerados']??0,usable:m.totales['extraccionUtilizable']??0,sent:m.totales['enviados']??0,classified:m.totales['clasificados']??0,selected:m.totales['seleccionado']??0,postponed:m.totales['pospuesto']??0,unknown:m.totales['relevancia_desconocida']??0,notSent:m.totales['noEnviados']??0,selectionErrors:m.totales['erroresSeleccion']??0,selectionPending:m.totales['pendientesClasificacion']??0};}
  readonly analysisErrorHistory = signal<Record<string,AnalysisError[]>>({});
  readonly analysisErrorHistoryLoaded = signal<Record<string,boolean>>({});
  readonly analysisErrorHistoryLoading = signal<Record<string,boolean>>({});
  readonly expandedAnalysisErrors = signal<Record<string,boolean>>({});
  readonly testDataResetAvailable = signal(false);
  readonly resetDialogStep = signal<0|1|2>(0);
  readonly resetConfirmationText = signal('');
  readonly resettingTestData = signal(false);
  private processingPoll?: Subscription;
  private analysisPoll?: Subscription;
  private readonly clockPoll=interval(1000).subscribe(()=>this.clockNow.set(Date.now()));
  private selectedCatalogAnalysisId: string | null = null;
  private analysisCatalogRequestGeneration = 0;

  constructor(private readonly api: GoogleDriveApiService, private readonly route: ActivatedRoute, private readonly router:Router) {}

  ngOnDestroy(): void { this.processingPoll?.unsubscribe(); this.analysisPoll?.unsubscribe();this.clockPoll.unsubscribe(); }

  ngOnInit(): void {
    const result = this.route.snapshot.queryParamMap.get('drive');
    if (result === 'connected') this.notice.set('Google Drive quedó conectado.');
    if (result === 'cancelled') this.notice.set('Se canceló la autorización. No se modificó la conexión existente.');
    if (result === 'account-rejected') this.error.set('Conecta una cuenta institucional @gorearaucania.cl con acceso a LICITACION.');
    if (result === 'configuration-error') this.error.set('Google Drive no está configurado correctamente. Contacta a soporte.');
    if (result === 'error') this.error.set('No se pudo completar la autorización. Vuelve a intentarlo.');
    this.loadTestDataResetAvailability();
    this.loadStatus();
  }

  loadStatus(): void {
    this.loading.set(true);
    this.api.status().subscribe({
      next: status => { this.connected.set(status.conectado); this.email.set(status.correoGoogle); this.loading.set(false); if (status.conectado) { this.loadContent(null); this.loadTrackedExpedientes(); } },
      error: e => { this.loading.set(false); this.error.set(this.message(e, 'No se pudo consultar el estado de Google Drive.')); },
    });
  }

  private loadTestDataResetAvailability():void{this.api.testDataResetAvailable().subscribe({next:value=>this.testDataResetAvailable.set(value.habilitado),error:()=>this.testDataResetAvailable.set(false)});}
  openTestDataReset():void{if(this.testDataResetAvailable())this.resetDialogStep.set(1);}
  continueTestDataReset():void{if(this.resetDialogStep()===1){this.resetConfirmationText.set('');this.resetDialogStep.set(2);}}
  cancelTestDataReset():void{if(this.resettingTestData())return;this.resetDialogStep.set(0);this.resetConfirmationText.set('');}
  confirmTestDataReset():void{
    if(this.resetDialogStep()!==2||this.resetConfirmationText().trim()!=='RESTABLECER'||this.resettingTestData())return;
    this.resettingTestData.set(true);this.error.set('');
    this.api.resetTestData().subscribe({next:result=>{
      this.processingPoll?.unsubscribe();this.analysisPoll?.unsubscribe();this.processingJob.set(null);this.processingDocuments.set([]);this.processingTotal.set(0);this.clearPersistedExtraction();this.analysis.set(null);this.analysisDocuments.set([]);this.selectedHistoricalRun.set(null);this.selectedTrackedId.set(null);this.trackedHistory.set([]);this.processChoices.set([]);this.analysisErrorHistory.set({});this.analysisErrorHistoryLoaded.set({});this.expandedAnalysisErrors.set({});this.trackedExpedientes.set([]);this.selected.set(null);this.processing.set(false);this.analysisBusy.set(false);
      this.resetDialogStep.set(0);this.resetConfirmationText.set('');this.resettingTestData.set(false);
      this.notice.set(`Restablecimiento completado: ${result.expedientesEliminados} expediente(s) de prueba eliminados, ${result.documentosEliminados} documento(s) y ${result.analisisEliminados} análisis. Se conservaron ${result.expedientesConRegistrosOficialesConservados} expediente(s) que mantienen referencias oficiales, junto con sus licitaciones y contratos.`);
      this.loadTrackedExpedientes();
    },error:e=>{this.resettingTestData.set(false);this.error.set(this.message(e,'No se pudieron restablecer los datos de prueba. No se completó la operación.'));}});
  }

  loadTrackedExpedientes():void{this.api.trackedExpedientes().subscribe({next:rows=>{this.trackedExpedientes.set(rows);const folderId=this.processingJob()?.carpetaId;const match=rows.find(row=>row.driveFolderId===folderId);if(match){this.selectedTrackedId.set(match.id);this.loadProcessChoices(match.id);}},error:()=>{}});}
  reopenTracked(item:TrackedExpediente):void{this.selectedTrackedId.set(item.id);this.trackedHistory.set([]);this.api.analysisHistory(item.id).subscribe({next:rows=>this.trackedHistory.set(rows),error:e=>this.error.set(this.message(e,'No se pudo recuperar el historial del expediente.'))});this.select({id:item.driveFolderId,nombre:item.nombre});}
  reviewTracked(item:TrackedExpediente):void{void this.router.navigate(['/contratos-licitaciones/expedientes',item.id,'revisar']);}
  reviewExpedienteId():number|null{const selected=this.selectedTrackedId();if(selected)return selected;const folderId=this.processingJob()?.carpetaId??this.selected()?.id;return this.trackedExpedientes().find(item=>item.driveFolderId===folderId)?.id??null;}
  openReviewCurrentFolder():void{const id=this.reviewExpedienteId();if(id)void this.router.navigate(['/contratos-licitaciones/expedientes',id,'revisar']);}
  viewHistoricalRun(run:AnalysisHistory):void{this.selectedCatalogAnalysisId=run.id;this.analysisCatalogRequestGeneration++;this.selectedHistoricalRun.set(run);this.analysisDocuments.set([]);this.analysisCatalogManifest.set(null);this.analysisCatalogLoading.set(true);this.analysisCatalogError.set('');this.analysis.set({analysisId:run.id,estado:run.estado,documentosProcesados:run.nuevos+run.modificados+run.sinCambios,documentosNuevos:run.nuevos,documentosModificados:run.modificados,documentosSinCambios:run.sinCambios,documentosEliminados:run.eliminados,documentosConError:run.errores??0});this.api.analysisStatus(run.id).subscribe({next:status=>this.analysis.set(status),error:()=>{}});this.loadAnalysisErrorHistory(run.id);this.loadAnalysisDocuments(run.id);this.loadAnalysisCatalog(run.id);}
  retryHistoricalRun(run:AnalysisHistory):void{if(this.analysisBusy())return;this.selectedCatalogAnalysisId=run.id;this.analysisCatalogRequestGeneration++;this.analysisCatalogManifest.set(null);this.analysisCatalogLoading.set(true);this.analysisCatalogError.set('');this.selectedHistoricalRun.set(run);this.analysisErrorHistoryLoaded.update(current=>({...current,[run.id]:false}));this.analysisBusy.set(true);this.api.retryAnalysis(run.id).subscribe({next:started=>{this.analysis.set(started);this.watchAnalysis(started.analysisId);},error:e=>{this.analysisBusy.set(false);this.analysisCatalogLoading.set(false);this.error.set(this.message(e,'No se pudo reintentar el análisis guardado.'));}});}
  quotaSecondsRemaining():number|null{const run=this.analysis();if(!run?.cuotaEsperaHasta||run.cuotaEsperaDesconocida)return null;return Math.max(0,Math.ceil((Date.parse(run.cuotaEsperaHasta)-this.clockNow())/1000));}
  quotaWaitActive():boolean{const seconds=this.quotaSecondsRemaining();return seconds!==null&&seconds>0;}

  connect(): void { this.api.connect(); }
  loadContent(folderId: string | null = this.currentFolderId(), pageToken: string | null = null, append = false): void {
    this.loadingContent.set(!append); this.loadingMore.set(append); this.error.set('');
    this.api.content(folderId, pageToken).subscribe({
      next: page => {
        this.currentFolderId.set(page.carpetaActual.id);
        this.breadcrumbs.set(page.ruta);
        this.items.set(append ? [...this.items(), ...page.elementos] : page.elementos);
        this.nextPageToken.set(page.nextPageToken);
        this.incompleteSearch.set(page.busquedaIncompleta);
        this.loadingContent.set(false); this.loadingMore.set(false);
      },
      error: e => { this.loadingContent.set(false); this.loadingMore.set(false); this.error.set(this.message(e, 'No se pudo consultar el contenido de Google Drive.')); },
    });
  }

  openFolder(item: DriveItem): void {
    if (!item.carpeta || item.accesoDirecto) return;
    this.loadContent(item.id);
  }

  selectItem(item: DriveItem): void {
    if (item.carpeta && !item.accesoDirecto) this.select({ id: item.id, nombre: item.nombre });
  }

  openBreadcrumb(index: number): void {
    const breadcrumb = this.breadcrumbs()[index];
    if (!breadcrumb) return;
    this.loadContent(index === 0 ? null : breadcrumb.id);
  }

  loadNextPage(): void {
    const token = this.nextPageToken();
    if (token && !this.loadingMore()) this.loadContent(this.currentFolderId(), token, true);
  }

  reload(): void { this.loadContent(this.currentFolderId()); }

  selectCurrentFolder(): void {
    const current = this.breadcrumbs().at(-1);
    if (current) this.select({ id: current.id, nombre: current.nombre });
  }

  processSelectedFolder(): void {
    const folder = this.selected();
    if (!folder || this.processing()) return;
    this.processing.set(true); this.error.set(''); this.processingJob.set(null); this.processingDocuments.set([]);
    this.processingTotal.set(0); this.processingPage.set(0); this.clearPersistedExtraction();
    this.api.startProcessing(folder.id).subscribe({
      next: job => { this.processingJob.set(job); this.watchProcessingJob(job.jobId); },
      error: e => { this.processing.set(false); this.error.set(this.message(e, 'No se pudo procesar el contenido de la carpeta.')); },
    });
  }

  resumeProcessing(): void {
    const job = this.processingJob();
    if (!job || this.processing()) return;
    this.processing.set(true);
    this.api.resumeProcessing(job.jobId).subscribe({
      next: resumed => { this.processingJob.set(resumed); this.watchProcessingJob(resumed.jobId); },
      error: e => { this.processing.set(false); this.error.set(this.message(e, 'No se pudo reanudar el procesamiento.')); },
    });
  }

  cancelProcessing(): void {
    const job = this.processingJob();
    if (!job) return;
    this.api.cancelProcessing(job.jobId).subscribe({
      next: cancelled => { this.processingJob.set(cancelled); this.processing.set(false); this.processingPoll?.unsubscribe(); this.loadProcessingDocuments(); },
      error: e => this.error.set(this.message(e, 'No se pudo cancelar el procesamiento.')),
    });
  }

  changeProcessingPage(page: number): void {
    const maxPage = Math.max(0, this.processingPageCount() - 1);
    if (page < 0 || page > maxPage) return;
    this.processingPage.set(page);
    this.clearPersistedExtraction();
    this.loadProcessingDocuments();
  }

  selectProcessedDocument(id: string): void {
    this.selectedProcessedDocumentId.set(id);
    this.persistedExtraction.set(null);
    this.extractionError.set('');
    this.loadPersistedExtraction(0, 0);
  }
  changeExtractionPage(direction: -1 | 1): void {
    const extraction=this.persistedExtraction();if(!extraction||this.extractionLoading())return;
    if(extraction.tipoPaginacion==='PAGINAS'){
      const next=extraction.pagina+direction;if(next<0||next*extraction.tamanoPagina>=extraction.totalPaginas)return;
      this.loadPersistedExtraction(next,0);
    }else{
      const next=extraction.offsetCaracteres+direction*extraction.limiteCaracteres;
      if(next<0||next>=extraction.totalCaracteres)return;
      this.loadPersistedExtraction(0,next);
    }
  }
  private loadPersistedExtraction(pagina:number,offsetCaracteres:number):void{
    const fileId=this.selectedProcessedDocumentId();
    const folderId=this.processingJob()?.carpetaId??this.selected()?.id;
    if(!fileId||!folderId)return;
    this.extractionLoading.set(true);this.extractionError.set('');
    this.api.extraction(folderId,fileId,pagina,5,offsetCaracteres,20000).subscribe({
      next:value=>{this.persistedExtraction.set(value);this.extractionLoading.set(false);},
      error:()=>{this.persistedExtraction.set(null);this.extractionLoading.set(false);this.extractionError.set('No se pudo recuperar la extracción persistida. Actualiza el trabajo y vuelve a intentarlo.');},
    });
  }
  private clearPersistedExtraction():void{this.selectedProcessedDocumentId.set(null);this.persistedExtraction.set(null);this.extractionLoading.set(false);this.extractionError.set('');}
  analyzeWithAi(): void {
    const job=this.processingJob(); if(!job||this.analysisBusy())return;
    const tracked=this.trackedExpedientes().find(row=>row.driveFolderId===job.carpetaId);if(tracked){this.selectedTrackedId.set(tracked.id);this.loadProcessChoices(tracked.id);}
    this.analysisBusy.set(true);this.error.set('');
    this.api.analyze(job.jobId).subscribe({next: result=>{this.selectedCatalogAnalysisId=result.analysisId;this.analysisCatalogRequestGeneration++;this.analysisCatalogManifest.set(null);this.analysisCatalogLoading.set(false);this.analysisCatalogError.set('');this.analysis.set(result);this.loadTrackedExpedientes();this.watchAnalysis(result.analysisId);},error:e=>{this.analysisBusy.set(false);this.error.set(this.message(e,'No se pudo iniciar el análisis.'));}});
  }
  private watchAnalysis(id:string):void{
    this.analysisPoll?.unsubscribe();
    this.analysisPoll=interval(1500).pipe(startWith(0),switchMap(()=>this.api.analysisStatus(id)),takeWhile(result=>result.estado==='EN_PROCESO',true)).subscribe({
      next:result=>{this.analysis.set(result);if(result.estado==='EN_PROCESO')return;this.loadAnalysisErrorHistory(id);this.loadAnalysisDocuments(id);this.loadAnalysisCatalog(id);const expediente=this.selectedTrackedId();if(expediente){this.api.analysisHistory(expediente).subscribe({next:rows=>{this.trackedHistory.set(rows);const selected=this.selectedHistoricalRun();const refreshed=selected&&rows.find(row=>row.id===selected.id);if(refreshed)this.selectedHistoricalRun.set(refreshed);this.loadProcessChoices(expediente);},error:()=>{}});}this.analysisBusy.set(false);},
      error:e=>{this.analysisBusy.set(false);this.error.set(this.message(e,'No se pudo consultar el avance del análisis.'));},
    });
  }
  private loadProcessChoices(expedienteId:number):void{this.api.processes(expedienteId).subscribe({next:items=>this.processChoices.set(items.filter(item=>item.estado==='IDENTIFICADO')),error:()=>this.processChoices.set([])});}
  private loadAnalysisDocuments(runId:string):void{this.api.analysisDocuments(runId).subscribe({next:rows=>this.analysisDocuments.set(rows),error:e=>this.error.set(this.message(e,'No se pudo cargar el estado de todos los documentos.'))});}
  private loadAnalysisCatalog(runId:string):void{
    if(this.selectedCatalogAnalysisId!==runId)return;
    const generation=++this.analysisCatalogRequestGeneration;
    this.analysisCatalogManifest.set(null);this.analysisCatalogLoading.set(true);this.analysisCatalogError.set('');
    const isCurrent=()=>generation===this.analysisCatalogRequestGeneration&&this.selectedCatalogAnalysisId===runId;
    this.api.analysisCatalog(runId).subscribe({
      next:manifest=>{if(!isCurrent())return;if(manifest.analysisId!==runId){this.analysisCatalogError.set('El manifiesto recibido corresponde a otra ejecución. No se mostrará junto con este análisis.');this.analysisCatalogLoading.set(false);return;}this.analysisCatalogManifest.set(manifest);this.analysisCatalogLoading.set(false);},
      error:e=>{if(!isCurrent())return;this.analysisCatalogLoading.set(false);this.analysisCatalogError.set(this.message(e,'No se pudo cargar el manifiesto del catálogo.'));},
    });
  }
  toggleAnalysisErrors(runId:string):void{this.expandedAnalysisErrors.update(current=>({...current,[runId]:!current[runId]}));if(!this.analysisErrorHistoryLoaded()[runId])this.loadAnalysisErrorHistory(runId);}
  private loadAnalysisErrorHistory(runId:string):void{if(this.analysisErrorHistoryLoading()[runId]||this.analysisErrorHistoryLoaded()[runId])return;this.analysisErrorHistoryLoading.update(current=>({...current,[runId]:true}));this.api.analysisErrors(runId).subscribe({next:rows=>{this.analysisErrorHistory.update(current=>({...current,[runId]:rows}));this.analysisErrorHistoryLoaded.update(current=>({...current,[runId]:true}));this.analysisErrorHistoryLoading.update(current=>({...current,[runId]:false}));},error:e=>{this.analysisErrorHistoryLoading.update(current=>({...current,[runId]:false}));this.error.set(this.message(e,'No se pudo recuperar el historial técnico de errores.'));}});}
  associateAnalysisDocument(fileId:string,event:Event):void{const expediente=this.selectedTrackedId();const processId=Number((event.target as HTMLSelectElement).value);if(!expediente||!processId)return;this.api.associateDocument(expediente,fileId,processId).subscribe({next:()=>this.notice.set('Asociación guardada. Ejecuta nuevamente el análisis para incorporar el documento sin volver a enviarlo a IA si no cambió.'),error:e=>this.error.set(this.message(e,'No se pudo guardar la asociación manual.'))});}
  processingPageCount(): number { return Math.max(1, Math.ceil(this.processingTotal() / 20)); }
  extractionBlockCount(total:number,size:number):number{return Math.max(1,Math.ceil(total/size));}
  selectedProcessedDocument(): ProcessedDocument | null {
    const id = this.selectedProcessedDocumentId();
    return id ? this.processingDocuments().find(document => document.id === id) ?? null : null;
  }

  refreshProcessing(): void {
    const job = this.processingJob();
    if (job) this.watchProcessingJob(job.jobId);
  }

  private watchProcessingJob(jobId: string): void {
    this.processingPoll?.unsubscribe();
    this.processingPoll = interval(1500).pipe(
      startWith(0),
      switchMap(() => forkJoin({
        status: this.api.processingStatus(jobId),
        documents: this.api.processingDocuments(jobId, this.processingPage(), 20),
      })),
      takeWhile(({ status }) => status.estado === 'EN_COLA' || status.estado === 'EN_PROCESO', true),
    ).subscribe({
      next: ({ status, documents }) => {
        this.processingJob.set(status);
        this.processingDocuments.set(documents.documentos);
        this.processingTotal.set(documents.total);
        this.processing.set(status.estado === 'EN_COLA' || status.estado === 'EN_PROCESO');
      },
      error: e => { this.processing.set(false); this.error.set(this.message(e, 'No se pudo consultar el avance del procesamiento.')); },
    });
  }

  private loadProcessingDocuments(): void {
    const job = this.processingJob();
    if (!job) return;
    this.api.processingDocuments(job.jobId, this.processingPage(), 20).subscribe({
      next: page => { this.processingDocuments.set(page.documentos); this.processingTotal.set(page.total); },
      error: e => this.error.set(this.message(e, 'No se pudieron consultar los documentos procesados.')),
    });
  }

  icon(item: DriveItem): string {
    if (item.carpeta) return 'folder';
    if (item.accesoDirecto) return 'shortcut';
    const type = item.tipoMime ?? '';
    if (type === 'application/pdf' || this.extension(item.nombre) === 'pdf') return 'picture_as_pdf';
    if (type.startsWith('image/')) return 'image';
    if (type.includes('spreadsheet') || type.includes('excel') || ['xls', 'xlsx'].includes(this.extension(item.nombre))) return 'table_chart';
    if (type.includes('presentation') || type.includes('powerpoint') || this.extension(item.nombre) === 'pptx') return 'slideshow';
    if (type.startsWith('text/') || ['md', 'txt'].includes(this.extension(item.nombre))) return 'description';
    if (type.includes('document') || type.includes('word') || this.extension(item.nombre) === 'docx') return 'article';
    return 'draft';
  }

  typeLabel(item: DriveItem): string {
    if (item.carpeta) return 'Carpeta';
    if (item.accesoDirecto) return 'Acceso directo';
    const type = item.tipoMime ?? '';
    const known: Record<string, string> = {
      'application/pdf': 'PDF', 'application/vnd.openxmlformats-officedocument.wordprocessingml.document': 'DOCX',
      'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet': 'XLSX', 'application/vnd.ms-excel': 'XLS',
      'application/vnd.openxmlformats-officedocument.presentationml.presentation': 'PPTX', 'text/markdown': 'MD',
      'text/plain': 'TXT', 'image/png': 'PNG', 'image/jpeg': 'JPG',
      'application/vnd.google-apps.document': 'Documento Google', 'application/vnd.google-apps.spreadsheet': 'Hoja Google',
      'application/vnd.google-apps.presentation': 'Presentación Google', 'application/vnd.google-apps.drawing': 'Dibujo Google',
      'application/vnd.google-apps.form': 'Formulario Google',
    };
    return known[type] ?? (this.extension(item.nombre) ? this.extension(item.nombre).toUpperCase() : (type || 'Archivo'));
  }

  formatSize(value: string | null): string {
    if (value === null || value === '') return '—';
    const bytes = Number(value);
    if (!Number.isFinite(bytes) || bytes < 0) return `${value} bytes`;
    if (bytes < 1024) return `${bytes} B`;
    const units = ['KB', 'MB', 'GB', 'TB'];
    let size = bytes / 1024; let unit = 0;
    while (size >= 1024 && unit < units.length - 1) { size /= 1024; unit++; }
    return `${size.toFixed(size >= 10 ? 0 : 1)} ${units[unit]}`;
  }

  select(folder: DriveFolder): void {
    this.selectedHistoricalRun.set(null);
    this.clearPersistedExtraction();
    this.busy.set(true); this.error.set('');
    this.api.validateSelection(folder.id).subscribe({
      next: valid => { this.selected.set({ id: valid.id, nombre: valid.nombre }); this.processingJob.set(null); this.processingDocuments.set([]); this.processingTotal.set(0); this.busy.set(false); },
      error: e => { this.selected.set(null); this.busy.set(false); this.error.set(this.message(e, 'La carpeta ya no está disponible o no pertenece a LICITACION.')); },
    });
  }

  disconnect(): void {
    this.busy.set(true); this.error.set('');
    this.api.disconnect().subscribe({
      next: () => { this.connected.set(false); this.email.set(null); this.items.set([]); this.breadcrumbs.set([]); this.currentFolderId.set(null); this.nextPageToken.set(null); this.selected.set(null); this.clearPersistedExtraction(); this.busy.set(false); this.notice.set('La cuenta Google Drive se desconectó.'); },
      error: e => { this.busy.set(false); this.error.set(this.message(e, 'No se pudo desconectar Google Drive.')); },
    });
  }

  private message(error: unknown, fallback: string): string {
    if (error instanceof HttpErrorResponse && error.status === 403) return 'Tu cuenta institucional no tiene acceso a la carpeta LICITACION.';
    if (error instanceof HttpErrorResponse && error.status === 409) return 'La autorización de Google Drive requiere reconexión.';
    if (error instanceof HttpErrorResponse && error.status === 401) return 'La sesión expiró. Inicia sesión nuevamente.';
    if (error instanceof HttpErrorResponse && error.status === 429) return 'Google Drive está recibiendo muchas consultas. Espera un momento y vuelve a intentarlo.';
    if (error instanceof HttpErrorResponse && error.status === 400) return 'La página de resultados ya no es válida. Actualiza el contenido de esta carpeta.';
    if (error instanceof HttpErrorResponse && error.status === 413) return 'El documento supera el límite configurado para procesamiento.';
    return fallback;
  }

  private extension(name: string): string { return name.includes('.') ? name.split('.').pop()?.toLowerCase() ?? '' : ''; }
}
