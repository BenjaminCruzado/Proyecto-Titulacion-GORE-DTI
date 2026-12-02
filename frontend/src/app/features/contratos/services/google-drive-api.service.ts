import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { switchMap } from 'rxjs';

export interface DriveStatus { conectado: boolean; correoGoogle: string | null; estado: string; }
export interface DriveFolder { id: string; nombre: string; }
export interface DriveFolders { raizNombre: string; carpetas: DriveFolder[]; nextPageToken: string | null; }
export interface DriveSelection { id: string; nombre: string; valida: boolean; }
export interface DriveBreadcrumb { id: string; nombre: string; }
export interface DriveItem {
  id: string; nombre: string; tipoMime: string | null; fechaModificacion: string | null; tamanoBytes: string | null;
  carpeta: boolean; accesoDirecto: boolean; tipoDestinoAccesoDirecto: string | null;
}
export interface DriveContentPage {
  carpetaActual: DriveBreadcrumb; ruta: DriveBreadcrumb[]; elementos: DriveItem[];
  nextPageToken: string | null; busquedaIncompleta: boolean;
}
export interface ExtractedPage { pagina: number; texto: string | null; origen?: string; estado?: string; mensajeError?: string | null; faseError?: string | null; duracionMillis?: number | null; }
export interface ProcessingJobStatus {
  jobId: string; estado: string; carpetaId: string; carpetaNombre: string | null;
  documentosDescubiertos: number; documentosCompletados: number; documentosPendientes: number;
  porcentaje: number; descubrimientoCompleto: boolean; limiteDocumentosAlcanzado: boolean;
  limiteTiempoAlcanzado: boolean; busquedaIncompleta: boolean; mensaje: string; actualizado: string;
}
export interface ProcessedDocument {
  id: string; nombre: string | null; tipoMime: string | null; tamanoBytes: string | null; estado: string;
  texto: string | null; cantidadPaginas: number | null; paginas: (ExtractedPage & { origen: string; estado: string; mensajeError: string | null; faseError: string | null; duracionMillis: number | null })[];
  textoTruncado: boolean; mensajeError: string | null; paginaSiguiente: number | null; faseError: string | null;
  huellaContenido: string | null; duracionMillis: number | null;
}
export interface ProcessingDocumentsPage {
  jobId: string; pagina: number; tamano: number; total: number; documentos: ProcessedDocument[];
}
export interface PersistedExtraction {
  driveFileId: string; nombre: string; tipoMime: string | null; estadoDocumento: string; estadoVersion: string | null; estadoExtraccion: string;
  disponible: boolean; textoTruncado: boolean; versionId: number | null; sha256: string | null; fechaExtraccion: string | null;
  totalPaginas: number; pagina: number; tamanoPagina: number; totalCaracteres: number; offsetCaracteres: number;
  limiteCaracteres: number; texto: string | null; paginas: ExtractedPage[]; tipoPaginacion: 'PAGINAS' | 'CARACTERES';
  hayMas: boolean; mensaje: string;
}
export interface AnalysisProgressPart { driveFileId:string; nombre:string; parte:number; offsetInicio:number; offsetFin:number; paginas:string; }
export interface AnalysisResult { analysisId: string; estado: string; documentosProcesados: number; documentosCompletados?:number; documentoActual?:string|null; documentosNuevos: number; documentosModificados: number; documentosSinCambios: number; documentosEliminados: number; documentosConError: number; etapaActual?:string|null; documentoDriveActual?:string|null; documentosDisponibles?:number; documentosSeleccionados?:number; documentosPospuestos?:number; documentosRelevanciaDesconocida?:number; documentosAnalizados?:number; cobertura?:'COMPLETA'|'PARCIAL'|string; checkpointActualizadoEn?:string|null; fragmentosCheckpoint?:number; ultimaInteraccionSecuencia?:number|null; ultimaInteraccionEstado?:string|null; ultimaInteraccionEn?:string|null; grupoActual?:AnalysisProgressPart[]; cuotaEsperaHasta?:string|null; cuotaDimension?:string|null; cuotaEsperaDesconocida?:boolean; }
export interface AnalysisError { id:number; analysisId:string; stage:string; code:string; userMessage:string; suggestedAction:string; exceptionType:string; rootCauseType?:string|null; technicalDetail:string; httpStatus?:number|null; analysisAttempt:number; providerAttempt?:number|null; interactionSequence?:number|null; occurredAt:string; documentId?:number|null; driveFileId?:string|null; documentName?:string|null; }
export interface AnalysisProposal { id: string; tipo: 'LICITACION'|'CONTRATO'; estadoRevision: string; datos: any; }
export interface IdentifiedProcess { id:number; clave:string; tipo:string; nombre:string; estado:string; }
export interface TrackedExpediente { id: number; driveFolderId: string; url: string; nombre: string; estado: string; primeraDeteccion: string; ultimoAnalisis?: string; ultimaSincronizacion?: string; estadoExtraccion:string; estadoAnalisis:string; estadoRegistroOficial:string; documentosPresentes:number; licitacionesOficiales:number; contratosOficiales:number; }
export interface FolderEditLock {driveFolderId:string;bloqueada:boolean;propia:boolean;funcionario:string|null;venceEn:string|null;token:string|null;generacion:number}
export interface FolderRecords {expedienteId:number;driveFolderId:string;licitaciones:any[];contratos:any[];bloqueo:FolderEditLock}
export interface AnalysisHistory { id: string; estado: string; proveedor: string; modelo: string; iniciado: string; finalizado?: string; nuevos: number; modificados: number; sinCambios: number; eliminados: number; errores?:number; }
export interface AnalysisCatalogManifest { analysisId:string; disponible:boolean; mensaje?:string; generadoEn?:string; totales?:Record<string,number>; lotes?:Array<{id:string;idPadre:string|null;numero:number;documentosDriveIds:string[];estado:string;intentos:number;codigoError:string|null;detalleError:string|null;fechaInicio:string|null;fechaFin:string|null}>; documentos:Array<{driveFileId:string;nombre:string;estadoExtraccion:string|null;versionExtraccion:number|null;sha256Extraccion:string|null;enviadoAGroq:boolean;estadoCatalogo:string;clasificacion:string|null;motivoClasificacion:string|null;motivoExclusion:string|null;detalleExclusion:string|null;codigoErrorSeleccion:string|null;detalleErrorSeleccion:string|null;fechaCatalogo?:string}>; }
export interface TestDataResetResult { expedientesEliminados:number; expedientesConRegistrosOficialesConservados:number; expedientesReiniciados:number; documentosEliminados:number; versionesExtraccionEliminadas:number; intentosExtraccionEliminados:number; analisisEliminados:number; resultadosIaEliminados:number; propuestasEliminadas:number; relacionesProcesoDocumentoEliminadas:number; asociacionesManualesEliminadas:number; cambiosRevisionEliminados:number; erroresEliminados:number; interaccionesEliminadas:number; contextosEliminados:number; relacionesAnalisisDocumentoEliminadas:number; snapshotsGuardadoEliminados:number; bloqueosEliminados:number; referenciasVersionActivaAnuladas:number; }

@Injectable({ providedIn: 'root' })
export class GoogleDriveApiService {
  private readonly base = '/api/integraciones/google-drive';
  constructor(private readonly http: HttpClient) {}
  status(): Observable<DriveStatus> { return this.http.get<DriveStatus>(`${this.base}/estado`); }
  folders(pageToken: string | null = null, pageSize = 100): Observable<DriveFolders> {
    let params = new HttpParams().set('pageSize', pageSize);
    if (pageToken) params = params.set('pageToken', pageToken);
    return this.http.get<DriveFolders>(`${this.base}/carpetas`, { params });
  }
  content(folderId: string | null = null, pageToken: string | null = null, pageSize = 100): Observable<DriveContentPage> {
    const endpoint = folderId ? `${this.base}/contenido/${encodeURIComponent(folderId)}` : `${this.base}/contenido`;
    let params = new HttpParams().set('pageSize', pageSize);
    if (pageToken) params = params.set('pageToken', pageToken);
    return this.http.get<DriveContentPage>(endpoint, { params });
  }
  validateSelection(id: string): Observable<DriveSelection> { return this.http.post<DriveSelection>(`${this.base}/seleccion`, { id }); }
  startProcessing(folderId: string): Observable<ProcessingJobStatus> {
    return this.http.post<ProcessingJobStatus>(`${this.base}/procesamientos`, { folderId });
  }
  processingStatus(jobId: string): Observable<ProcessingJobStatus> {
    return this.http.get<ProcessingJobStatus>(`${this.base}/procesamientos/${encodeURIComponent(jobId)}`);
  }
  processingDocuments(jobId: string, page = 0, size = 20): Observable<ProcessingDocumentsPage> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<ProcessingDocumentsPage>(`${this.base}/procesamientos/${encodeURIComponent(jobId)}/documentos`, { params });
  }
  extraction(folderId: string, driveFileId: string, pagina = 0, tamanoPagina = 5,
      offsetCaracteres = 0, limiteCaracteres = 20000): Observable<PersistedExtraction> {
    const params = new HttpParams().set('pagina', pagina).set('tamanoPagina', tamanoPagina)
      .set('offsetCaracteres', offsetCaracteres).set('limiteCaracteres', limiteCaracteres);
    return this.http.get<PersistedExtraction>(`${this.base}/expedientes/${encodeURIComponent(folderId)}/documentos/${encodeURIComponent(driveFileId)}/extraccion`, { params });
  }
  resumeProcessing(jobId: string): Observable<ProcessingJobStatus> {
    return this.http.post<ProcessingJobStatus>(`${this.base}/procesamientos/${encodeURIComponent(jobId)}/reanudar`, {});
  }
  cancelProcessing(jobId: string): Observable<ProcessingJobStatus> {
    return this.http.post<ProcessingJobStatus>(`${this.base}/procesamientos/${encodeURIComponent(jobId)}/cancelar`, {});
  }
  analyze(jobId: string): Observable<AnalysisResult> { return this.http.post<AnalysisResult>('/api/expedientes/analisis', { jobId }); }
  analysisStatus(runId: string): Observable<AnalysisResult> { return this.http.get<AnalysisResult>(`/api/expedientes/analisis/${encodeURIComponent(runId)}`); }
  analysisErrors(runId:string):Observable<AnalysisError[]>{return this.http.get<AnalysisError[]>(`/api/expedientes/analisis/${encodeURIComponent(runId)}/errores`);}
  retryAnalysis(runId:string):Observable<AnalysisResult>{return this.http.post<AnalysisResult>(`/api/expedientes/analisis/${encodeURIComponent(runId)}/reintentar`,{});}
  proposals(runId: string): Observable<AnalysisProposal[]> { return this.http.get<AnalysisProposal[]>(`/api/expedientes/analisis/${encodeURIComponent(runId)}/propuestas`); }
  analysisDocuments(runId:string):Observable<any[]>{return this.http.get<any[]>(`/api/expedientes/analisis/${encodeURIComponent(runId)}/documentos`);}
  analysisCatalog(runId:string):Observable<AnalysisCatalogManifest>{return this.http.get<AnalysisCatalogManifest>(`/api/expedientes/analisis/${encodeURIComponent(runId)}/catalogo`);}
  trackedExpedientes(): Observable<TrackedExpediente[]> { return this.http.get<TrackedExpediente[]>('/api/expedientes'); }
  testDataResetAvailable():Observable<{habilitado:boolean}>{return this.http.get<{habilitado:boolean}>('/api/expedientes/restablecimiento-pruebas/disponible');}
  resetTestData():Observable<TestDataResetResult>{return this.http.post<TestDataResetResult>('/api/expedientes/restablecimiento-pruebas',{confirmacion:'RESTABLECER'});}
  analysisHistory(expedienteId:number): Observable<AnalysisHistory[]> { return this.http.get<AnalysisHistory[]>(`/api/expedientes/${expedienteId}/historial`); }
  folderRecords(expedienteId:number):Observable<FolderRecords>{return this.http.get<FolderRecords>(`/api/expedientes/${expedienteId}/registros`);}
  folderLock(expedienteId:number):Observable<FolderEditLock>{return this.http.get<FolderEditLock>(`/api/expedientes/${expedienteId}/bloqueo`);}
  acquireFolderLock(expedienteId:number):Observable<FolderEditLock>{return this.http.post<FolderEditLock>(`/api/expedientes/${expedienteId}/bloqueo`,{});}
  renewFolderLock(expedienteId:number,lock:FolderEditLock):Observable<FolderEditLock>{return this.http.put<FolderEditLock>(`/api/expedientes/${expedienteId}/bloqueo`,{token:lock.token,generacion:lock.generacion});}
  releaseFolderLock(expedienteId:number,lock:FolderEditLock):Observable<void>{return this.http.post<void>(`/api/expedientes/${expedienteId}/bloqueo/liberar`,{token:lock.token,generacion:lock.generacion});}
  saveFolderRecords(expedienteId:number,request:unknown):Observable<any>{return this.http.post<any>(`/api/expedientes/${expedienteId}/registros/guardar`,request);}
  aiResult(runId:string):Observable<any>{return this.http.get<any>(`/api/expedientes/analisis/${encodeURIComponent(runId)}/resultado-ia`);}
  compareAnalyses(previous:string,current:string):Observable<any>{const params=new HttpParams().set('anterior',previous).set('actual',current);return this.http.get<any>('/api/expedientes/analisis/comparacion/versiones',{params});}
  processes(expedienteId:number):Observable<IdentifiedProcess[]>{return this.http.get<IdentifiedProcess[]>(`/api/expedientes/${expedienteId}/procesos`);}
  associateDocument(expedienteId:number,fileId:string,processId:number):Observable<void>{return this.http.post<void>(`/api/expedientes/${expedienteId}/documentos/${encodeURIComponent(fileId)}/asociar`,{processId});}
  disconnect(): Observable<void> {
    return this.http.get('/api/auth/csrf').pipe(switchMap(() => this.http.delete<void>(`${this.base}/conexion`)));
  }
  connect(): void { window.location.assign(`${this.base}/conectar`); }
}
