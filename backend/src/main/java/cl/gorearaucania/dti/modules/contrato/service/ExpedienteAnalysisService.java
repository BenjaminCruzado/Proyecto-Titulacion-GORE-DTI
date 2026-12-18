package cl.gorearaucania.dti.modules.contrato.service;

import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ResultadoDocumento;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import cl.gorearaucania.dti.modules.contrato.repository.JpaNativeQueryExecutor;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import cl.gorearaucania.dti.modules.contrato.dto.Modulo3Dtos.LicitacionRequest;
import cl.gorearaucania.dti.modules.contrato.dto.Modulo3Dtos.ContratoRequest;
import cl.gorearaucania.dti.modules.contrato.service.Modulo3Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Persists incremental document versions and explicit human-review proposals. */
@Service
public class ExpedienteAnalysisService {
    private static final Logger log=LoggerFactory.getLogger(ExpedienteAnalysisService.class);
    private final JpaNativeQueryExecutor jpa;
    private final GoogleDriveProcessingJobService jobs;
    private final ExpedienteDocumentStore documentStore;
    private final DocumentAiProvider ai;
    private final ObjectMapper mapper;
    private final Modulo3Service modulo3;
    private final TransactionTemplate transactions;
    private final ExpedienteAnalysisErrorStore analysisErrors;
    private final ExpedienteMaintenanceGate maintenanceGate;
    private final GroqQuotaCoordinator quotaCoordinator;
    @Value("${ai.groq.context-window-tokens:131072}") private int contextWindowTokens=131072;
    @Value("${ai.groq.max-completion-tokens:700}") private int maxCompletionTokens=700;
    @Value("${ai.groq.selection-batch-size:5}") private int selectionBatchSize=5;
    @Value("${ai.groq.context-safety-tokens:12000}") private int contextSafetyTokens=12000;
    @Value("${ai.groq.fragment-overlap-chars:400}") private int fragmentOverlapChars=400;
    @Value("${ai.groq.max-new-content-tokens:8000}") private int maxNewContentTokens=8000;
    @Value("${ai.groq.max-request-input-tokens:5500}") private int maxRequestInputTokens=5500;
    @Value("${ai.groq.max-accumulated-source-chars:250000}") private int maxAccumulatedSourceChars=250000;
    @Value("${ai.groq.max-accumulated-result-chars:1000000}") private int maxAccumulatedResultChars=1000000;
    private final ThreadPoolExecutor analysisExecutor = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(8), task -> { Thread t=new Thread(task,"rf-con-01-analysis");t.setDaemon(true);return t; },
            new ThreadPoolExecutor.AbortPolicy());

    @Autowired
    public ExpedienteAnalysisService(JpaNativeQueryExecutor jpa, GoogleDriveProcessingJobService jobs, ExpedienteDocumentStore documentStore,
            DocumentAiProvider ai, ObjectMapper mapper, Modulo3Service modulo3, TransactionTemplate transactions,
            ExpedienteAnalysisErrorStore analysisErrors, ExpedienteMaintenanceGate maintenanceGate,GroqQuotaCoordinator quotaCoordinator) {
        this.jpa = jpa; this.jobs = jobs; this.documentStore=documentStore; this.ai = ai; this.mapper = mapper; this.modulo3=modulo3; this.transactions=transactions;this.analysisErrors=analysisErrors;
        this.maintenanceGate=maintenanceGate;this.quotaCoordinator=quotaCoordinator;
    }
    public ExpedienteAnalysisService(JpaNativeQueryExecutor jpa,GoogleDriveProcessingJobService jobs,ExpedienteDocumentStore documentStore,DocumentAiProvider ai,ObjectMapper mapper,Modulo3Service modulo3,TransactionTemplate transactions,ExpedienteAnalysisErrorStore analysisErrors,ExpedienteMaintenanceGate maintenanceGate){
        this(jpa,jobs,documentStore,ai,mapper,modulo3,transactions,analysisErrors,maintenanceGate,GroqQuotaCoordinator.noop());
    }

    public ExpedienteAnalysisService(JpaNativeQueryExecutor jpa, GoogleDriveProcessingJobService jobs, ExpedienteDocumentStore documentStore,
            DocumentAiProvider ai, ObjectMapper mapper, Modulo3Service modulo3, TransactionTemplate transactions,
            ExpedienteAnalysisErrorStore analysisErrors) {
        this(jpa,jobs,documentStore,ai,mapper,modulo3,transactions,analysisErrors,new ExpedienteMaintenanceGate(),GroqQuotaCoordinator.noop());
    }

    /** A process restart cannot resume a synchronous provider call; release its active-run lock safely. */
    @PostConstruct
    void markInterruptedAnalyses() {
        jpa.update("UPDATE expediente_analisis SET estado='ERROR',fecha_fin=NOW(),mensaje_error='El backend se reinició durante el análisis. Vuelve a ejecutar el expediente.' WHERE estado='EN_PROCESO'");
        jpa.update("UPDATE expediente_licitacion SET id_analisis_bloqueado=NULL WHERE id_analisis_bloqueado NOT IN (SELECT id_analisis FROM expediente_analisis WHERE estado='EN_PROCESO')");
    }

    @PreDestroy void stopAnalysisExecutor() { analysisExecutor.shutdownNow(); }

    public AnalysisStarted analyze(Integer employeeId, String jobId) {
      try(var write=maintenanceGate.enterWrite()) {
        var job = jobs.status(employeeId, jobId);
        List<ResultadoDocumento> extracted = jobs.analysisDocuments(employeeId, jobId);
        UUID syncId;try{syncId=UUID.fromString(jobId);}catch(IllegalArgumentException e){throw new ResponseStatusException(HttpStatus.CONFLICT,"El snapshot de extracción no es válido; vuelve a procesar la carpeta.");}
        String url = "https://drive.google.com/drive/folders/" + job.carpetaId();
        Long folderPk = jpa.queryForObject("""
                INSERT INTO expediente_licitacion(drive_folder_id,url_expediente,nombre,id_funcionario_registro,ultima_sincronizacion)
                VALUES (?,?,?,?,NOW()) ON CONFLICT (drive_folder_id,id_funcionario_registro) DO UPDATE
                  SET url_expediente=EXCLUDED.url_expediente,nombre=EXCLUDED.nombre,estado='ACTIVO',ultima_sincronizacion=NOW()
                RETURNING id_expediente
                """, Long.class, job.carpetaId(), url, job.carpetaNombre(), employeeId);
        if(!documentStore.isCurrentSync(employeeId,job.carpetaId(),syncId))throw new ResponseStatusException(HttpStatus.CONFLICT,"La sincronización ya no es la vigente o su recorrido fue incompleto. Procesa nuevamente la carpeta.");
        UUID runId = UUID.randomUUID();
        try {
            jpa.update("INSERT INTO expediente_analisis(id_analisis,id_expediente,id_funcionario,proveedor_ia,modelo_ia,estado) VALUES (?,?,?, ?,?,'EN_PROCESO')",
                    runId, folderPk, employeeId, ai.providerId(), ai.modelId());
        } catch (org.springframework.dao.DuplicateKeyException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya existe un análisis activo para este expediente.");
        }
        if(!documentStore.claimAnalysis(employeeId,job.carpetaId(),syncId,runId)){
            jpa.update("UPDATE expediente_analisis SET estado='ERROR',fecha_fin=NOW(),mensaje_error='La sincronización cambió antes de iniciar el análisis.' WHERE id_analisis=?",runId);
            recordError(runId,AnalysisErrorCatalog.Stage.VALIDACION_DOCUMENTO,new IllegalStateException("La sincronización dejó de estar vigente antes del análisis."),1,null,null,null,null,null);
            throw new ResponseStatusException(HttpStatus.CONFLICT,"La sincronización cambió o ya hay un análisis para este expediente.");
        }
        jpa.update("UPDATE expediente_analisis SET documentos_totales=?,intentos=1 WHERE id_analisis=?",extracted.size(),runId);
        try {
            analysisExecutor.execute(() -> processAnalysis(employeeId, job, new AnalysisSources(List.of(),extracted), folderPk, runId,syncId,1));
        } catch (java.util.concurrent.RejectedExecutionException e) {
            var failure=recordError(runId,AnalysisErrorCatalog.Stage.FINALIZACION,e,1,null,null,null,null,null);
            jpa.update("UPDATE expediente_analisis SET estado='ERROR',fecha_fin=NOW(),mensaje_error=? WHERE id_analisis=?",failure.userMessage(),runId);
            documentStore.releaseAnalysis(runId);
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"La cola de análisis está ocupada. Intenta nuevamente.");
        }
        return new AnalysisStarted(runId,"EN_PROCESO",extracted.size(),0,0,0,0,0);
      }
    }

    public AnalysisStarted retry(Integer employeeId, UUID runId) {
      try(var write=maintenanceGate.enterWrite()) {
        var run=jpa.query("SELECT a.id_expediente,e.drive_folder_id,e.id_sincronizacion_actual,a.intentos,a.estado,c.cuota_espera_hasta,c.cuota_espera_desconocida FROM expediente_analisis a JOIN expediente_licitacion e USING(id_expediente) LEFT JOIN expediente_analisis_contexto c USING(id_analisis) WHERE a.id_analisis=? AND e.id_funcionario_registro=? AND a.estado IN ('ERROR','PAUSADO_CUOTA') AND a.intentos<5",
                rs->rs.next()?new Object[]{rs.getLong(1),rs.getString(2),rs.getObject(3,UUID.class),rs.getInt(4),rs.getString(5),rs.getInstant(6)==null?null:rs.getInstant(6),rs.getBoolean(7)}:null,runId,employeeId);
        if(run==null)throw new ResponseStatusException(HttpStatus.CONFLICT,"El análisis no está disponible para reintento o alcanzó el máximo de intentos.");
        Long folderPk=(Long)run[0];String folderId=(String)run[1];UUID syncId=(UUID)run[2];int analysisAttempt=((Integer)run[3])+1;
        if("PAUSADO_CUOTA".equals(run[4])&&run[5]!=null&&((Instant)run[5]).isAfter(Instant.now()))throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"El proveedor aún informa una espera de cuota vigente; los checkpoints se conservan.");
        quotaCoordinator.clearUnknownProviderBlocks(ai.modelId());
        if(syncId==null||!documentStore.isCurrentSync(employeeId,folderId,syncId))throw new ResponseStatusException(HttpStatus.CONFLICT,"No existe una sincronización completa y vigente; procesa nuevamente la carpeta antes de reintentar.");
        List<ResultadoDocumento> selectedForSequential=documentStore.loadSelectedForRetry(folderPk,runId);
        List<ResultadoDocumento> pendingSelectionBatchDocuments=documentStore.loadPendingSelectionForRetry(folderPk,runId);
        if(selectedForSequential.isEmpty()&&pendingSelectionBatchDocuments.isEmpty())
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Esta ejecución no tiene documentos seleccionados ni tandas de selección incompletas que se puedan reanudar; inicia un análisis nuevo para clasificar el catálogo.");
        Set<String> selectedIds=selectedForSequential.stream().map(ResultadoDocumento::id).collect(java.util.stream.Collectors.toSet());
        if(pendingSelectionBatchDocuments.stream().anyMatch(doc->selectedIds.contains(doc.id())))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Un documento seleccionado aparece también en una tanda incompleta; se detiene la reanudación para evitar una clasificación duplicada.");
        AnalysisSources sources=new AnalysisSources(selectedForSequential,pendingSelectionBatchDocuments);
        if(!documentStore.claimAnalysis(employeeId,folderId,syncId,runId))throw new ResponseStatusException(HttpStatus.CONFLICT,"La sincronización cambió o ya hay un análisis para este expediente.");
        int claimed=jpa.update("UPDATE expediente_analisis SET estado='EN_PROCESO',fecha_fin=NULL,mensaje_error=NULL,intentos=intentos+1,documentos_completados=(SELECT COUNT(*) FROM expediente_analisis_seleccion_documento WHERE id_analisis=? AND estado_analisis='COMPLETADO'),documento_actual=NULL WHERE id_analisis=? AND estado IN ('ERROR','PAUSADO_CUOTA') AND intentos<5",runId,runId);
        if(claimed!=1){documentStore.releaseAnalysis(runId);throw new ResponseStatusException(HttpStatus.CONFLICT,"Otro intento ya está en curso.");}
        jpa.update("UPDATE expediente_analisis_contexto SET estado='EN_PROCESO',etapa_actual='RECUPERACION_DOCUMENTOS',cuota_espera_hasta=NULL,cuota_dimension=NULL,cuota_espera_desconocida=FALSE,actualizado_en=NOW() WHERE id_analisis=?",runId);
        int sourceCount=sources.selectedForSequential().size()+sources.pendingSelectionBatchDocuments().size();
        var job=new cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.EstadoTrabajo("retry-"+runId,"COMPLETADO",folderId,"Expediente recuperado",sourceCount,sourceCount,0,100,false,false,false,true,"Reanudando únicamente documentos seleccionados y tandas de selección incompletas desde el snapshot persistido.",Instant.now().toString());
        try{analysisExecutor.execute(()->processAnalysis(employeeId,job,sources,folderPk,runId,syncId,analysisAttempt));}
        catch(java.util.concurrent.RejectedExecutionException e){var failure=recordError(runId,AnalysisErrorCatalog.Stage.FINALIZACION,e,analysisAttempt,null,null,null,null,null);jpa.update("UPDATE expediente_analisis SET estado='ERROR',fecha_fin=NOW(),mensaje_error=? WHERE id_analisis=?",failure.userMessage(),runId);documentStore.releaseAnalysis(runId);throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"La cola de análisis está ocupada. Intenta nuevamente.");}
        return new AnalysisStarted(runId,"EN_PROCESO",sourceCount,0,0,0,0,0);
      }
    }

    private void processAnalysis(Integer employeeId,
            cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.EstadoTrabajo job,
            AnalysisSources sources, Long folderPk, UUID runId,UUID syncId,int analysisAttempt) {
        int changed=0, unchanged=0, failed=0, added=0, modified=0;
        Map<String,String> reusableFiles=new java.util.HashMap<>();
        List<PendingDocument> pending=new ArrayList<>();
        Map<String,PendingDocument> candidates=new java.util.LinkedHashMap<>();
        Map<String,ResultadoDocumento> validSources=new java.util.LinkedHashMap<>();
        AtomicReference<AnalysisErrorCatalog.Stage> currentStage=new AtomicReference<>(AnalysisErrorCatalog.Stage.RECUPERACION_DOCUMENTOS);
        AtomicReference<String> currentDriveFileId=new AtomicReference<>();
        AtomicReference<String> currentDocumentName=new AtomicReference<>();
        AtomicReference<Long> currentDocumentPk=new AtomicReference<>();
        AtomicInteger currentProviderAttempt=new AtomicInteger();
        AtomicInteger currentInteractionSequence=new AtomicInteger();
        AtomicBoolean currentProviderFailureHandled=new AtomicBoolean();
        AtomicBoolean selectionPartial=new AtomicBoolean();
        try {
            boolean manifestEnabled=analysisAttempt==1&&!selectionRowsExist(runId);
            // These two source lists have separate provenance: saved selections are resumable sequential work;
            // pending-batch documents exist only to complete their original initial-selection batch.
            List<ResultadoDocumento> selectionInputs=new ArrayList<>(sources.selectedForSequential());
            selectionInputs.addAll(sources.pendingSelectionBatchDocuments());
            for (ResultadoDocumento doc : selectionInputs) {
                currentStage.set(AnalysisErrorCatalog.Stage.VALIDACION_DOCUMENTO);
                currentDriveFileId.set(doc.id());currentDocumentName.set(safe(doc.nombre()));currentDocumentPk.set(null);
                jpa.update("UPDATE expediente_analisis SET documento_actual=? WHERE id_analisis=?",safe(doc.nombre()),runId);
                currentStage.set(AnalysisErrorCatalog.Stage.LECTURA_EXTRACCION);
                String text = documentText(doc);
                String hash = sha256(text == null ? "" : text);
                Long documentPk = jpa.query("SELECT id_documento FROM expediente_documento WHERE id_expediente=? AND drive_file_id=? AND id_sincronizacion_actual=? AND eliminado=FALSE AND estado_sincronizacion<>'NO_PRESENTE'",
                        rs -> rs.next()?rs.getLong(1):null,folderPk,doc.id(),syncId);
                if(manifestEnabled)upsertCatalogManifest(runId,doc,documentPk,documentPk==null?"NO_ENVIADO":"CONSIDERADO",null,documentPk==null?"DOCUMENTO_NO_ENCONTRADO":null,documentPk==null?"No existe un documento vigente asociado a este ID en la sincronización.":null,false,null);
                if(documentPk==null){failed++;continue;}
                currentDocumentPk.set(documentPk);
                jpa.update("INSERT INTO expediente_analisis_documento(id_analisis,id_documento,estado) VALUES (?,?,?) ON CONFLICT DO NOTHING",
                        runId, documentPk, doc.estado());
                boolean hasText = AnalysisContextPlanner.hasUsefulText(text) && !doc.textoTruncado() && !doc.estado().startsWith("ERROR");
                String previousHash = jpa.query("SELECT sha256_analizado FROM expediente_documento WHERE id_documento=? AND id_sincronizacion_actual=? AND estado_sincronizacion='PRESENTE' AND eliminado=FALSE",
                        rs -> rs.next()?rs.getString(1):null,documentPk,syncId);
                Boolean previouslyAnalyzed = jpa.query("SELECT sha256_analizado IS NOT NULL FROM expediente_documento WHERE id_documento=? AND id_sincronizacion_actual=? AND estado_sincronizacion='PRESENTE' AND eliminado=FALSE",
                        rs -> rs.next()?rs.getBoolean(1):false,documentPk,syncId);
                boolean needsAi = IncrementalDocumentPolicy.requiresAnalysis(hash, previousHash,
                        Boolean.TRUE.equals(previouslyAnalyzed), text, doc.textoTruncado(), doc.estado());
                if (!hasText) { failed++;String reason=doc.mensajeError()!=null?doc.mensajeError():"La extracción persistida no está completa, vigente o no contiene texto alfanumérico útil.";
                    String code=doc.textoTruncado()?"TEXTO_TRUNCADO":doc.estado().startsWith("ERROR")?"ERROR_EXTRACCION":text==null||text.isBlank()?"EXTRACCION_NO_VIGENTE_O_VACIA":"TEXTO_SIN_CONTENIDO_UTIL";
                    String safeManifestDetail=switch(code){case "TEXTO_TRUNCADO"->"La extracción vigente está truncada.";case "ERROR_EXTRACCION"->"La extracción terminó con error.";case "EXTRACCION_NO_VIGENTE_O_VACIA"->"No hay texto extraído vigente utilizable.";default->"No se encontró texto alfanumérico utilizable.";};
                    jpa.update("UPDATE expediente_analisis_documento SET motivo_exclusion=?,detalle_exclusion=? WHERE id_analisis=? AND id_documento=?",code,reason,runId,documentPk);
                    if(manifestEnabled)upsertCatalogManifest(runId,doc,documentPk,"NO_ENVIADO",null,code,safeManifestDetail,false,null);
                    jpa.update("UPDATE expediente_documento SET estado=?,mensaje_error=? WHERE id_documento=?", doc.estado(), reason, documentPk); continue; }
                if(!jobs.matchesCurrentDriveEntry(employeeId,job.carpetaId(),syncId,doc.id())){failed++;String detail="No se pudo confirmar la pertenencia del documento a la sincronización vigente.";jpa.update("UPDATE expediente_analisis_documento SET motivo_exclusion='DOCUMENTO_NO_VIGENTE',detalle_exclusion=? WHERE id_analisis=? AND id_documento=?",detail,runId,documentPk);if(manifestEnabled)upsertCatalogManifest(runId,doc,documentPk,"NO_ENVIADO",null,"DOCUMENTO_NO_VIGENTE",detail,false,null);continue;}
                if(!documentStore.isCurrentForAnalysis(employeeId,folderPk,syncId,runId,doc,hash)){failed++;String detail="El texto extraído no coincide con la versión o metadatos vigentes en PostgreSQL.";jpa.update("UPDATE expediente_analisis_documento SET motivo_exclusion='EXTRACCION_NO_VIGENTE',detalle_exclusion=? WHERE id_analisis=? AND id_documento=?",detail,runId,documentPk);if(manifestEnabled)upsertCatalogManifest(runId,doc,documentPk,"NO_ENVIADO",null,"EXTRACCION_NO_VIGENTE",detail,false,null);continue;}
                jpa.update("UPDATE expediente_analisis_documento SET motivo_exclusion=NULL,detalle_exclusion=NULL WHERE id_analisis=? AND id_documento=?",runId,documentPk);
                validSources.put(doc.id(),doc);
                candidates.put(doc.id(),new PendingDocument(doc,documentPk,hash,text));
                if (!needsAi) { unchanged++; reusableFiles.put(doc.id(),hash); jpa.update("UPDATE expediente_analisis SET documentos_completados=documentos_completados+1 WHERE id_analisis=?",runId); continue; }
                if(previousHash==null)added++;else modified++;
                changed++;
                pending.add(new PendingDocument(doc,documentPk,hash,text));
            }
            currentStage.set(AnalysisErrorCatalog.Stage.SELECCION_INICIAL);
            persistAnalysisStage(runId,"SELECCION_INICIAL",null);
            // The last iterated source document is not necessarily the selected row that fails validation.
            currentDriveFileId.set(null);currentDocumentName.set(null);currentDocumentPk.set(null);
            currentProviderAttempt.set(0);currentInteractionSequence.set(0);currentProviderFailureHandled.set(false);
            Map<String,SelectionDecision> selection=loadOrCreateSelection(runId,candidates,()->documentStore.isCurrentSync(employeeId,job.carpetaId(),syncId),manifestEnabled,
                    attemptObserver(runId,analysisAttempt,currentStage,currentProviderAttempt,currentInteractionSequence,currentDocumentPk,currentDriveFileId,currentDocumentName,currentProviderFailureHandled),
                    currentDocumentPk,currentDriveFileId,currentDocumentName);
            selectionPartial.set(selection.values().stream().anyMatch(decision->!"SELECCIONADO".equals(decision.classification())));
            validSources.keySet().retainAll(selection.entrySet().stream().filter(e->"SELECCIONADO".equals(e.getValue().classification())).map(Map.Entry::getKey).collect(java.util.stream.Collectors.toSet()));
            pending.removeIf(item->!validSources.containsKey(item.doc().id()));
            reusableFiles.keySet().retainAll(validSources.keySet());
            for(var entry:selection.entrySet()){
                if(!"SELECCIONADO".equals(entry.getValue().classification()))continue;
                if(!pending.stream().anyMatch(item->item.doc().id().equals(entry.getKey())))
                    updateSelectionStatus(runId,entry.getKey(),"COMPLETADO",null);
            }
            currentStage.set(AnalysisErrorCatalog.Stage.PERSISTENCIA);
            reuseUnchangedSources(folderPk,runId,reusableFiles,syncId);
            if(!pending.isEmpty()){
                ConversationCheckpoint saved=loadConversationCheckpoint(runId);
                if(saved.documents().entrySet().stream().anyMatch(e->{int marker=e.getKey().lastIndexOf('#');String file=marker<0?e.getKey():e.getKey().substring(0,marker);return !validSources.containsKey(file)&&!candidates.containsKey(file);}))
                    saved=new ConversationCheckpoint(null,Map.of(),saved.sequence(),saved.complementaryRounds());
                JsonNode context=saved.state()==null?emptyAnalysisState():saved.state();
                for(PendingDocument item:pending){
                    currentStage.set(AnalysisErrorCatalog.Stage.CONSTRUCCION_CONTEXTO);
                    currentDriveFileId.set(item.doc().id());currentDocumentName.set(safe(item.doc().nombre()));currentDocumentPk.set(item.documentPk());
                    jpa.update("UPDATE expediente_analisis SET documento_actual=? WHERE id_analisis=?",safe(item.doc().nombre()),runId);
                    persistAnalysisStage(runId,"ANALISIS_SECUENCIAL",item.doc().id());
                    updateSelectionStatus(runId,item.doc().id(),"EN_PROCESO",null);
                    FolderAnalysisConversation conversation=new FolderAnalysisConversation(mapper,contextWindowTokens,maxCompletionTokens,contextSafetyTokens,1,fragmentOverlapChars,maxNewContentTokens,
                            maxRequestInputTokens,maxAccumulatedSourceChars,maxAccumulatedResultChars,
                            attemptObserver(runId,analysisAttempt,currentStage,currentProviderAttempt,currentInteractionSequence,currentDocumentPk,currentDriveFileId,currentDocumentName,currentProviderFailureHandled),currentStage::set);
                    FolderAnalysisConversation.Result result=conversation.analyze(List.of(item.doc()),validSources,Map.of(item.doc().id(),item.hash()),context,saved.documents(),saved.sequence(),0,ai,
                            checkpoint->saveConversationCheckpoint(runId,checkpoint),()->documentStore.isCurrentSync(employeeId,job.carpetaId(),syncId)
                                    &&jobs.matchesCurrentDriveEntry(employeeId,job.carpetaId(),syncId,item.doc().id())
                                    &&documentStore.isCurrentForAnalysis(employeeId,folderPk,syncId,runId,item.doc(),item.hash()));
                    if(!result.failedDocuments().isEmpty()){
                        failed++;Throwable docError=result.failedDocuments().get(item.doc().id());var failure=AnalysisErrorCatalog.documentFailure(docError);
                        updateSelectionStatus(runId,item.doc().id(),"ERROR",failure.userMessage());
                        appendErrorSafely(new ExpedienteAnalysisErrorStore.ErrorEvent(runId,item.documentPk(),item.doc().id(),safe(item.doc().nombre()),failure,analysisAttempt,null,null,Instant.now()));
                        continue;
                    }
                    if(!documentStore.isCurrentSync(employeeId,job.carpetaId(),syncId))throw new ResponseStatusException(HttpStatus.CONFLICT,"La sincronización dejó de estar vigente durante el análisis.");
                    currentStage.set(AnalysisErrorCatalog.Stage.VALIDACION_RESPUESTA);
                    JsonNode validated=result.response();
                    currentStage.set(AnalysisErrorCatalog.Stage.PERSISTENCIA);
                    jpa.update("DELETE FROM expediente_propuesta WHERE id_analisis=? AND datos->>'sourceFileId'=? AND estado_revision='PENDIENTE'",runId,item.doc().id());
                    JsonNode license=forSource(validated.path("licitacion"),item.doc().id());
                    if(license!=null)validateAndStore(runId,item.documentPk(),item.doc(),license,"LICITACION");
                    for(JsonNode contract:validated.path("contratos")){JsonNode local=forSource(contract,item.doc().id());if(local!=null)validateAndStore(runId,item.documentPk(),item.doc(),local,"CONTRATO");}
                    int marked=jpa.update("UPDATE expediente_documento SET fecha_analisis_ia=NOW(),sha256_analizado=? WHERE id_documento=? AND id_sincronizacion_actual=? AND estado_sincronizacion='PRESENTE' AND eliminado=FALSE",item.hash(),item.documentPk(),syncId);
                    if(marked!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"La extracción dejó de estar vigente.");
                    jpa.update("UPDATE expediente_analisis SET documentos_completados=documentos_completados+1 WHERE id_analisis=?",runId);
                    updateSelectionStatus(runId,item.doc().id(),"COMPLETADO",null);
                    context=validated;saved=loadConversationCheckpoint(runId);
                }
                jpa.update("UPDATE expediente_analisis_contexto SET estado='VALIDADO',contexto=CAST(? AS jsonb),etapa_actual='CONSOLIDACION',documento_drive_actual=NULL,actualizado_en=NOW() WHERE id_analisis=?",write(context),runId);
            }
            int removed=0;
            // Successful current documents still contribute evidence; partial coverage never creates AUSENTE conclusions.
            currentStage.set(AnalysisErrorCatalog.Stage.CONSOLIDACION);
            currentDriveFileId.set(null);currentDocumentName.set(null);currentDocumentPk.set(null);
            persistAnalysisStage(runId,"CONSOLIDACION",null);
            consolidateRun(folderPk,runId,syncId,failed==0&&!selectionPartial.get(),
                    attemptObserver(runId,analysisAttempt,currentStage,currentProviderAttempt,currentInteractionSequence,currentDocumentPk,currentDriveFileId,currentDocumentName,currentProviderFailureHandled),
                    ()->documentStore.isCurrentSync(employeeId,job.carpetaId(),syncId));
            jpa.update("INSERT INTO expediente_analisis_contexto(id_analisis,estado,etapa_actual,consolidacion_ia_completada) VALUES (?,'VALIDADO','CONSOLIDACION',TRUE) ON CONFLICT(id_analisis) DO UPDATE SET estado='VALIDADO',etapa_actual='CONSOLIDACION',consolidacion_ia_completada=TRUE,actualizado_en=NOW()",runId);
            currentStage.set(AnalysisErrorCatalog.Stage.PERSISTENCIA);
            saveAiResultSnapshot(runId);
            String finalState=failed>0?"COMPLETADO_CON_ERRORES":changed==0?"SIN_CAMBIOS":"COMPLETADO";
            jpa.update("UPDATE expediente_analisis SET estado=?,fecha_fin=NOW(),documento_actual=NULL,documentos_nuevos=?,documentos_modificados=?,documentos_sin_cambios=?,documentos_eliminados=?,documentos_con_error=? WHERE id_analisis=?",
                    finalState,added,modified,unchanged,removed,failed,runId);
            jpa.update("UPDATE expediente_analisis_contexto SET etapa_actual='COMPLETADO',documento_drive_actual=NULL,actualizado_en=NOW() WHERE id_analisis=?",runId);
            currentStage.set(AnalysisErrorCatalog.Stage.FINALIZACION);
            jpa.update("UPDATE expediente_licitacion SET ultimo_analisis=NOW() WHERE id_expediente=?", folderPk);
        } catch (RuntimeException e) {
            boolean quotaPaused=e instanceof QuotaDeferredException;
            var failure=AnalysisErrorCatalog.classify(currentStage.get(),e);
            if(!quotaPaused&&currentInteractionSequence.get()>0){
                try {
                    jpa.update("UPDATE expediente_analisis_interaccion SET estado='ERROR',metadatos_entrada=metadatos_entrada || jsonb_build_object('validacionError',?,'etapa',?),fecha_fin=COALESCE(fecha_fin,NOW()) WHERE id_analisis=? AND secuencia=? AND estado='RECIBIDA'",
                            failure.code(),String.valueOf(failure.stage()),runId,currentInteractionSequence.get());
                } catch (RuntimeException interactionPersistenceError) {
                    logPersistenceFailure("could not persist interaction validation failure",runId,failure,analysisAttempt,currentProviderAttempt.get(),currentInteractionSequence.get(),interactionPersistenceError);
                }
            }
            if(!quotaPaused)jpa.update("UPDATE expediente_analisis_catalogo_documento SET estado_catalogo='ERROR',codigo_error_seleccion=?,detalle_error_seleccion=? WHERE id_analisis=? AND estado_catalogo='ENVIADO'",failure.code(),failure.userMessage(),runId);
            String failedFile=currentDriveFileId.get();
            if(failedFile!=null&&quotaPaused)jpa.update("UPDATE expediente_analisis_seleccion_documento SET estado_analisis='PENDIENTE',error_usuario=NULL,fecha_fin_analisis=NULL WHERE id_analisis=? AND drive_file_id=? AND estado_analisis='EN_PROCESO'",runId,failedFile);
            else if(failedFile!=null)jpa.update("UPDATE expediente_analisis_seleccion_documento SET estado_analisis='ERROR',error_usuario=?,fecha_fin_analisis=NOW() WHERE id_analisis=? AND drive_file_id=? AND estado_analisis='EN_PROCESO'",failure.userMessage(),runId,failedFile);
            if(shouldAppendCatchError(currentStage.get(),currentProviderAttempt.get(),currentProviderFailureHandled.get()))
                appendErrorSafely(new ExpedienteAnalysisErrorStore.ErrorEvent(runId,currentDocumentPk.get(),currentDriveFileId.get(),currentDocumentName.get(),failure,
                    analysisAttempt,currentProviderAttempt.get()==0?null:currentProviderAttempt.get(),
                    currentInteractionSequence.get()==0?null:currentInteractionSequence.get(),Instant.now()));
            try {
                if(quotaPaused){QuotaDeferredException deferred=(QuotaDeferredException)e;
                    jpa.update("UPDATE expediente_analisis SET estado='PAUSADO_CUOTA',fecha_fin=NOW(),mensaje_error=? WHERE id_analisis=?",failure.userMessage(),runId);
                    jpa.update("UPDATE expediente_analisis_contexto SET estado='PAUSADO_CUOTA',etapa_actual='ESPERA_CUOTA',documento_drive_actual=?,cuota_espera_hasta=?,cuota_dimension=?,cuota_espera_desconocida=?,actualizado_en=NOW() WHERE id_analisis=?",currentDriveFileId.get(),deferred.resumeAt()==null?null:deferred.resumeAt(),deferred.dimension(),!deferred.waitKnown(),runId);
                }else{
                    jpa.update("UPDATE expediente_analisis SET estado='ERROR',fecha_fin=NOW(),mensaje_error=? WHERE id_analisis=?",failure.userMessage(),runId);
                    jpa.update("UPDATE expediente_analisis_contexto SET estado='ERROR',actualizado_en=NOW() WHERE id_analisis=?",runId);
                    jpa.update("UPDATE expediente_analisis_contexto SET etapa_actual='ERROR',documento_drive_actual=NULL,actualizado_en=NOW() WHERE id_analisis=?",runId);
                }
            } catch (RuntimeException persistenceError) {
                log.error("RF-CON-01 could not persist terminal error state; analysisId={}, stage={}, errorCode={}, exceptionType={}",
                        runId,failure.stage(),failure.code(),persistenceError.getClass().getSimpleName());
            }
        } finally {
            documentStore.releaseAnalysis(runId);
        }
    }

    private record PendingDocument(ResultadoDocumento doc,long documentPk,String hash,String text){}
    private record AnalysisSources(List<ResultadoDocumento> selectedForSequential,List<ResultadoDocumento> pendingSelectionBatchDocuments){}
    private record SelectionDecision(String classification,String reason,String analysisStatus,int sequence,String hash,String documentName){}
    private record SelectionBatch(UUID id,UUID parentId,int number,List<String> fileIds,String state,int attempts){}
    private ResponseStatusException selectionIntegrityConflict(String driveFileId,String name,String reason){
        String label=safe(name).replaceAll("[\\p{Cntrl}]"," ").trim();
        return new ResponseStatusException(HttpStatus.CONFLICT,"No se puede reanudar el análisis. "+reason+" Documento: "+label+" (Drive ID: "+driveFileId+"). Inicia un análisis nuevo para clasificar un catálogo actualizado.");
    }

    private Map<String,SelectionDecision> loadOrCreateSelection(UUID runId,Map<String,PendingDocument> candidates,
            java.util.function.BooleanSupplier current,boolean manifestEnabled,DocumentAiProvider.AttemptObserver observer,
            AtomicReference<Long> currentDocumentPk,AtomicReference<String> currentDriveFileId,AtomicReference<String> currentDocumentName){
        Map<String,SelectionDecision> saved=jpa.query("SELECT drive_file_id,clasificacion,motivo,estado_analisis,COALESCE(secuencia,0),sha256_extraccion,nombre_documento FROM expediente_analisis_seleccion_documento WHERE id_analisis=? ORDER BY COALESCE(secuencia,2147483647),drive_file_id",
                rs->{Map<String,SelectionDecision> rows=new java.util.LinkedHashMap<>();while(rs.next())rows.put(rs.getString(1),new SelectionDecision(rs.getString(2),rs.getString(3),rs.getString(4),rs.getInt(5),rs.getString(6),rs.getString(7)));return rows;},runId);
        for(var entry:saved.entrySet())if("SELECCIONADO".equals(entry.getValue().classification())){
            currentDriveFileId.set(entry.getKey());currentDocumentName.set(safe(entry.getValue().documentName()));
            PendingDocument candidate=candidates.get(entry.getKey());
            currentDocumentPk.set(candidate==null?null:candidate.documentPk());
            if(candidate==null)
                throw selectionIntegrityConflict(entry.getKey(),entry.getValue().documentName(),"El documento seleccionado no existe entre los candidatos vigentes; pudo desaparecer o dejar de tener una extracción válida.");
            if(!entry.getValue().hash().equals(candidate.hash()))
                throw selectionIntegrityConflict(entry.getKey(),entry.getValue().documentName(),"El hash de extracción del documento seleccionado cambió desde la selección inicial.");
        }
        currentDocumentPk.set(null);currentDriveFileId.set(null);currentDocumentName.set(null);
        if(candidates.isEmpty())return saved;

        // Build the complete metadata-only catalog once, then slice that immutable in-memory snapshot into batches.
        Map<String,JsonNode> catalogItems=new java.util.LinkedHashMap<>();
        for(PendingDocument candidate:candidates.values()){
            ResultadoDocumento d=candidate.doc();var item=mapper.createObjectNode();item.put("driveFileId",d.id());item.put("nombre",safe(d.nombre()));item.put("tipoMime",d.tipoMime());
            item.put("extension",extension(d.nombre()));Long size=parseLong(d.tamanoBytes());if(size==null)item.put("tamanoBytes",d.tamanoBytes());else item.put("tamanoBytes",size);
            if(d.fechaModificacionDrive()!=null)item.put("fechaModificacionDrive",d.fechaModificacionDrive());
            if(d.revisionDrive()!=null)item.put("revisionDrive",d.revisionDrive());if(d.md5Drive()!=null)item.put("md5Drive",d.md5Drive());
            if(d.cantidadPaginas()!=null)item.put("cantidadPaginas",d.cantidadPaginas());
            String parentFolder=jpa.queryForObject("SELECT drive_parent_folder_actual FROM expediente_documento WHERE id_documento=?",String.class,candidate.documentPk());
            if(parentFolder!=null)item.put("carpetaPadreDriveId",parentFolder);
            catalogItems.put(d.id(),item);
        }
        if(!current.getAsBoolean())throw new ResponseStatusException(HttpStatus.CONFLICT,"La sincronización dejó de estar vigente antes de seleccionar documentos.");
        if(manifestEnabled)for(PendingDocument candidate:candidates.values())upsertCatalogManifest(runId,candidate.doc(),candidate.documentPk(),"ENVIADO",null,null,null,true,null);

        Set<String> missingIds=new LinkedHashSet<>(candidates.keySet());missingIds.removeAll(saved.keySet());
        List<SelectionBatch> batches=loadOrCreateSelectionBatches(runId,missingIds);
        ArrayDeque<SelectionBatch> queue=new ArrayDeque<>(batches);
        while(!queue.isEmpty()){
            SelectionBatch batch=queue.removeFirst();
            if(!current.getAsBoolean())throw new ResponseStatusException(HttpStatus.CONFLICT,"La sincronización dejó de estar vigente antes de completar la selección inicial.");
            Map<String,PendingDocument> batchCandidates=new java.util.LinkedHashMap<>();var catalog=mapper.createArrayNode();
            for(String id:batch.fileIds()){
                PendingDocument candidate=candidates.get(id);JsonNode item=catalogItems.get(id);
                if(candidate==null||item==null)throw new ResponseStatusException(HttpStatus.CONFLICT,"El lote de selección contiene un documento fuera del catálogo original.");
                batchCandidates.put(id,candidate);catalog.add(item);
            }
            markSelectionBatchStarted(runId,batch);
            try{
                List<DocumentAiProvider.ConversationMessage> messages=List.of(new DocumentAiProvider.ConversationMessage("user",
                        "Catálogo de documentos extraídos (solo metadatos; no contiene texto documental). Clasifica exactamente los documentos de este lote y mantén los motivos breves:\n"+write(catalog)));
                JsonNode response=ai.analyzeStructured(GroqDocumentAiProvider.SELECTION_SYSTEM,messages,DocumentAiProvider.StructuredOutputContract.SELECTION_CATALOG,observer);
                if(!current.getAsBoolean())throw new ResponseStatusException(HttpStatus.CONFLICT,"La sincronización cambió durante la selección inicial.");
                Map<String,SelectionDecision> decisions=validateSelectionResponse(response,batchCandidates,observer);
                persistCompletedSelectionBatch(runId,batch,decisions,batchCandidates,response);
                saved.putAll(decisions);
                var validated=mapper.createObjectNode();validated.put("documentosClasificados",decisions.size());validated.put("seleccionados",decisions.values().stream().filter(d->"SELECCIONADO".equals(d.classification())).count());validated.put("pospuestos",decisions.values().stream().filter(d->"POSPUESTO".equals(d.classification())).count());validated.put("relevanciaDesconocida",decisions.values().stream().filter(d->"RELEVANCIA_DESCONOCIDA".equals(d.classification())).count());observer.validationOutcome(validated);
                markLatestProviderInteractionValidated(runId);
            }catch(AnalysisErrorCatalog.ResponseTruncatedException truncated){
                if(batch.fileIds().size()==1){markSelectionBatchFailed(runId,batch,truncated);throw truncated;}
                splitSelectionBatch(runId,batch,queue);
            }catch(RuntimeException failure){
                markSelectionBatchFailed(runId,batch,failure);throw failure;
            }
        }
        if(!saved.keySet().containsAll(candidates.keySet()))throw new IllegalStateException("La selección inicial no clasificó todos los documentos del catálogo persistido.");
        return saved;
    }

    private List<SelectionBatch> loadOrCreateSelectionBatches(UUID runId,Set<String> missingIds){
        List<SelectionBatch> existing=jpa.query("SELECT id_lote,id_lote_padre,numero_lote,documentos_drive_ids::text,estado,intentos FROM expediente_analisis_seleccion_lote WHERE id_analisis=? AND estado IN ('PENDIENTE','ERROR','EN_PROCESO') ORDER BY numero_lote",
                (rs,n)->new SelectionBatch(rs.getObject(1,UUID.class),rs.getObject(2,UUID.class),rs.getInt(3),readStringArray(rs.getString(4)),rs.getString(5),rs.getInt(6)),runId);
        List<SelectionBatch> completed=jpa.query("SELECT id_lote,id_lote_padre,numero_lote,documentos_drive_ids::text,estado,intentos FROM expediente_analisis_seleccion_lote WHERE id_analisis=? AND estado='COMPLETADO' ORDER BY numero_lote",
                (rs,n)->new SelectionBatch(rs.getObject(1,UUID.class),rs.getObject(2,UUID.class),rs.getInt(3),readStringArray(rs.getString(4)),rs.getString(5),rs.getInt(6)),runId);
        if(existing.isEmpty()&&completed.isEmpty()&&!missingIds.isEmpty()){
            List<String> ids=new ArrayList<>(missingIds);int size=Math.max(1,Math.min(50,selectionBatchSize));List<SelectionBatch> created=new ArrayList<>();
            for(int start=0;start<ids.size();start+=size)created.add(createSelectionBatch(runId,null,ids.subList(start,Math.min(start+size,ids.size()))));
            existing=created;
        }
        Set<String> persisted=new LinkedHashSet<>();for(SelectionBatch batch:existing)persisted.addAll(batch.fileIds());for(SelectionBatch batch:completed)persisted.addAll(batch.fileIds());
        if(!persisted.containsAll(missingIds))throw new ResponseStatusException(HttpStatus.CONFLICT,"El catálogo del análisis cambió respecto de los lotes persistidos; inicia un análisis nuevo.");
        return existing;
    }

    private List<String> readStringArray(String json){try{List<String> result=new ArrayList<>();JsonNode node=mapper.readTree(json);if(!node.isArray())throw new IllegalStateException("El manifiesto de lote no es un arreglo.");for(JsonNode value:node){if(!value.isTextual())throw new IllegalStateException("El manifiesto de lote contiene un ID inválido.");result.add(value.asText());}return List.copyOf(result);}catch(tools.jackson.core.JacksonException e){throw new IllegalStateException("No se pudo leer el manifiesto persistido del lote.",e);}}

    private SelectionBatch createSelectionBatch(UUID runId,UUID parentId,List<String> fileIds){
        Integer number=jpa.queryForObject("SELECT COALESCE(MAX(numero_lote),0)+1 FROM expediente_analisis_seleccion_lote WHERE id_analisis=?",Integer.class,runId);
        UUID id=UUID.randomUUID();jpa.update("INSERT INTO expediente_analisis_seleccion_lote(id_lote,id_analisis,id_lote_padre,numero_lote,documentos_drive_ids,estado) VALUES (?,?,?, ?,CAST(? AS jsonb),'PENDIENTE')",
                id,runId,parentId,number,write(mapper.valueToTree(fileIds)));
        return new SelectionBatch(id,parentId,number,List.copyOf(fileIds),"PENDIENTE",0);
    }

    private void markSelectionBatchStarted(UUID runId,SelectionBatch batch){
        jpa.update("UPDATE expediente_analisis_seleccion_lote SET estado='EN_PROCESO',intentos=intentos+1,fecha_inicio=NOW(),fecha_fin=NULL,codigo_error=NULL,detalle_error=NULL,actualizado_en=NOW() WHERE id_lote=?",batch.id());
        for(String id:batch.fileIds())jpa.update("UPDATE expediente_analisis_catalogo_documento SET estado_catalogo='ENVIADO',codigo_error_seleccion=NULL,detalle_error_seleccion=NULL WHERE id_analisis=? AND drive_file_id=? AND enviado_a_groq=TRUE AND estado_catalogo<>'CLASIFICADO'",runId,id);
    }

    private void splitSelectionBatch(UUID runId,SelectionBatch batch,ArrayDeque<SelectionBatch> queue){
        jpa.update("UPDATE expediente_analisis_seleccion_lote SET estado='DIVIDIDO',codigo_error='AI_RESPONSE_TRUNCATED',detalle_error='Respuesta truncada; se subdividió el lote sin incorporar resultados parciales.',fecha_fin=NOW(),actualizado_en=NOW() WHERE id_lote=?",batch.id());
        int middle=(batch.fileIds().size()+1)/2;
        SelectionBatch left=createSelectionBatch(runId,batch.id(),batch.fileIds().subList(0,middle));
        SelectionBatch right=createSelectionBatch(runId,batch.id(),batch.fileIds().subList(middle,batch.fileIds().size()));
        queue.addFirst(right);queue.addFirst(left);
    }

    private Map<String,SelectionDecision> validateSelectionResponse(JsonNode response,Map<String,PendingDocument> candidates,DocumentAiProvider.AttemptObserver observer){
        if(response==null||!response.isObject()||!response.has("documentos"))throw selectionInvalid(observer,"$","objeto con documentos requerido");
        for(var property:response.properties())if(!"documentos".equals(property.getKey()))throw selectionInvalid(observer,"$","propiedad no permitida");
        JsonNode rows=response.path("documentos");
        if(!rows.isArray()||rows.size()!=candidates.size())throw selectionInvalid(observer,"documentos","la cantidad no coincide con el lote enviado");
        Map<String,SelectionDecision> decisions=new java.util.LinkedHashMap<>();
        for(JsonNode row:rows){
            if(!row.isObject()||row.size()!=3||!row.has("driveFileId")||!row.has("clasificacion")||!row.has("motivo")
                    ||!row.path("driveFileId").isTextual()||!row.path("clasificacion").isTextual()||!row.path("motivo").isTextual())
                throw selectionInvalid(observer,"documentos[]","se esperaba driveFileId, clasificacion y motivo de tipo texto");
            for(var property:row.properties())if(!List.of("driveFileId","clasificacion","motivo").contains(property.getKey()))throw selectionInvalid(observer,"documentos[].propiedad_no_permitida","propiedad no permitida");
            String id=row.path("driveFileId").asText(null),classification=row.path("clasificacion").asText(null),reason=row.path("motivo").asText("").trim();
            PendingDocument candidate=candidates.get(id);
            if(candidate==null||decisions.containsKey(id)||classification==null||!List.of("SELECCIONADO","POSPUESTO","RELEVANCIA_DESCONOCIDA").contains(classification)||reason.isBlank())
                throw selectionInvalid(observer,"documentos[]","clasificación, ID o motivo inválido");
            decisions.put(id,new SelectionDecision(classification,reason.substring(0,Math.min(reason.length(),1000)),"SELECCIONADO".equals(classification)?"PENDIENTE":"NO_SELECCIONADO",0,candidate.hash(),candidate.doc().nombre()));
        }
        if(decisions.size()!=candidates.size())throw selectionInvalid(observer,"documentos[]","faltan documentos del lote enviado");
        return decisions;
    }

    private void persistCompletedSelectionBatch(UUID runId,SelectionBatch batch,Map<String,SelectionDecision> decisions,
            Map<String,PendingDocument> candidates,JsonNode response){
        transactions.executeWithoutResult(status->{Integer max=jpa.queryForObject("SELECT COALESCE(MAX(secuencia),0) FROM expediente_analisis_seleccion_documento WHERE id_analisis=?",Integer.class,runId);int[] sequence={max==null?0:max};
            for(String id:batch.fileIds()){
                PendingDocument candidate=candidates.get(id);SelectionDecision decision=decisions.get(id);int order="SELECCIONADO".equals(decision.classification())?++sequence[0]:0;
                jpa.update("INSERT INTO expediente_analisis_seleccion_documento(id_analisis,id_documento,drive_file_id,nombre_documento,sha256_extraccion,clasificacion,motivo,secuencia,estado_analisis) VALUES (?,?,?,?,?,?,?,?,?)",
                        runId,candidate.documentPk(),id,safe(candidate.doc().nombre()),candidate.hash(),decision.classification(),decision.reason(),order==0?null:order,decision.analysisStatus());
                int updated=jpa.update("UPDATE expediente_analisis_catalogo_documento SET estado_catalogo='CLASIFICADO',clasificacion=?,motivo_clasificacion=?,motivo_exclusion=NULL,detalle_exclusion=NULL,codigo_error_seleccion=NULL,detalle_error_seleccion=NULL,enviado_a_groq=TRUE WHERE id_analisis=? AND drive_file_id=? AND enviado_a_groq=TRUE",decision.classification(),decision.reason(),runId,id);
                if(updated!=1)throw new IllegalStateException("La clasificación no corresponde a un documento enviado del manifiesto original.");
                decisions.put(id,new SelectionDecision(decision.classification(),decision.reason(),decision.analysisStatus(),order,decision.hash(),decision.documentName()));
            }
            jpa.update("UPDATE expediente_analisis_seleccion_lote SET estado='COMPLETADO',resultado_validado=CAST(? AS jsonb),codigo_error=NULL,detalle_error=NULL,fecha_fin=NOW(),actualizado_en=NOW() WHERE id_lote=?",write(response),batch.id());
        });
    }

    private void markSelectionBatchFailed(UUID runId,SelectionBatch batch,RuntimeException error){
        var failure=AnalysisErrorCatalog.classify(AnalysisErrorCatalog.Stage.SELECCION_INICIAL,error);
        jpa.update("UPDATE expediente_analisis_seleccion_lote SET estado='ERROR',codigo_error=?,detalle_error=?,fecha_fin=NOW(),actualizado_en=NOW() WHERE id_lote=?",failure.code(),failure.userMessage(),batch.id());
        for(String id:batch.fileIds())jpa.update("UPDATE expediente_analisis_catalogo_documento SET estado_catalogo='ERROR',codigo_error_seleccion=?,detalle_error_seleccion=? WHERE id_analisis=? AND drive_file_id=? AND enviado_a_groq=TRUE AND estado_catalogo<>'CLASIFICADO'",failure.code(),failure.userMessage(),runId,id);
    }

    private RuntimeException selectionInvalid(DocumentAiProvider.AttemptObserver observer,String path,String reason){
        var error=new GroqAnalysisResponseValidator.ResponseValidationException("AI_RESPONSE_INVALID",path,reason);observer.validationFailed(error);return error;
    }

    private void markLatestProviderInteractionValidated(UUID runId){
        jpa.update("UPDATE expediente_analisis_interaccion SET estado='VALIDADA',fecha_fin=COALESCE(fecha_fin,NOW()) WHERE id_analisis=? AND secuencia=(SELECT MAX(secuencia) FROM expediente_analisis_interaccion WHERE id_analisis=?) AND estado='RECIBIDA'",runId,runId);
    }

    private boolean selectionRowsExist(UUID runId){
        Boolean found=jpa.queryForObject("SELECT EXISTS(SELECT 1 FROM expediente_analisis_seleccion_documento WHERE id_analisis=?)",Boolean.class,runId);
        return Boolean.TRUE.equals(found);
    }

    private void upsertCatalogManifest(UUID runId,ResultadoDocumento doc,Long documentPk,String state,String classification,
            String exclusion,String detail,Boolean sent,String classificationReason){
        Integer version=documentPk==null?null:jpa.query("SELECT id_version_activa FROM expediente_documento WHERE id_documento=?",rs->rs.next()?rs.getInt(1):null,documentPk);
        String hash=doc.huellaContenido();if(hash==null&&doc.texto()!=null)hash=sha256(doc.texto());
        jpa.update("""
                INSERT INTO expediente_analisis_catalogo_documento(id_analisis,drive_file_id,id_documento,nombre_documento,estado_extraccion,version_extraccion,sha256_extraccion,enviado_a_groq,estado_catalogo,clasificacion,motivo_clasificacion,motivo_exclusion,detalle_exclusion)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)
                ON CONFLICT(id_analisis,drive_file_id) DO UPDATE SET
                  id_documento=COALESCE(EXCLUDED.id_documento,expediente_analisis_catalogo_documento.id_documento),
                  nombre_documento=EXCLUDED.nombre_documento,estado_extraccion=EXCLUDED.estado_extraccion,
                  version_extraccion=COALESCE(EXCLUDED.version_extraccion,expediente_analisis_catalogo_documento.version_extraccion),
                  sha256_extraccion=COALESCE(EXCLUDED.sha256_extraccion,expediente_analisis_catalogo_documento.sha256_extraccion),
                  enviado_a_groq=expediente_analisis_catalogo_documento.enviado_a_groq OR EXCLUDED.enviado_a_groq,
                  estado_catalogo=EXCLUDED.estado_catalogo,clasificacion=COALESCE(EXCLUDED.clasificacion,expediente_analisis_catalogo_documento.clasificacion),
                  motivo_clasificacion=COALESCE(EXCLUDED.motivo_clasificacion,expediente_analisis_catalogo_documento.motivo_clasificacion),
                  motivo_exclusion=EXCLUDED.motivo_exclusion,detalle_exclusion=EXCLUDED.detalle_exclusion
                """,runId,doc.id(),documentPk,safe(doc.nombre()),doc.estado(),version,hash,Boolean.TRUE.equals(sent),state,classification,classificationReason,exclusion,detail);
    }

    public JsonNode catalogManifest(Integer employeeId,UUID runId){
        requireRunOwner(employeeId,runId);
        List<JsonNode> rows=jpa.query("SELECT drive_file_id,nombre_documento,estado_extraccion,version_extraccion,sha256_extraccion,enviado_a_groq,estado_catalogo,clasificacion,motivo_clasificacion,motivo_exclusion,detalle_exclusion,fecha_catalogo,codigo_error_seleccion,detalle_error_seleccion FROM expediente_analisis_catalogo_documento WHERE id_analisis=? ORDER BY nombre_documento,drive_file_id",
                (rs,n)->{var o=mapper.createObjectNode();o.put("driveFileId",rs.getString(1));o.put("nombre",rs.getString(2));putNullable(o,"estadoExtraccion",rs.getString(3));Object version=rs.getObject(4);if(version==null)o.putNull("versionExtraccion");else o.put("versionExtraccion",((Number)version).intValue());putNullable(o,"sha256Extraccion",rs.getString(5));o.put("enviadoAGroq",rs.getBoolean(6));o.put("estadoCatalogo",rs.getString(7));putNullable(o,"clasificacion",rs.getString(8));putNullable(o,"motivoClasificacion",rs.getString(9));putNullable(o,"motivoExclusion",rs.getString(10));putNullable(o,"detalleExclusion",rs.getString(11));var timestamp=rs.getInstant(12);if(timestamp!=null)o.put("fechaCatalogo",timestamp.toString());putNullable(o,"codigoErrorSeleccion",rs.getString(13));putNullable(o,"detalleErrorSeleccion",rs.getString(14));return (JsonNode)o;},runId);
        var result=mapper.createObjectNode();result.put("analysisId",runId.toString());result.put("disponible",!rows.isEmpty());
        List<JsonNode> batchRows=jpa.query("SELECT id_lote,id_lote_padre,numero_lote,documentos_drive_ids::text,estado,intentos,codigo_error,detalle_error,fecha_inicio,fecha_fin FROM expediente_analisis_seleccion_lote WHERE id_analisis=? ORDER BY numero_lote",
                (rs,n)->{var o=mapper.createObjectNode();o.put("id",rs.getObject(1,UUID.class).toString());putNullable(o,"idPadre",rs.getObject(2)==null?null:rs.getObject(2).toString());o.put("numero",rs.getInt(3));o.set("documentosDriveIds",readJson(rs.getString(4)));o.put("estado",rs.getString(5));o.put("intentos",rs.getInt(6));putNullable(o,"codigoError",rs.getString(7));putNullable(o,"detalleError",rs.getString(8));var start=rs.getInstant(9);var end=rs.getInstant(10);if(start==null)o.putNull("fechaInicio");else o.put("fechaInicio",start.toString());if(end==null)o.putNull("fechaFin");else o.put("fechaFin",end.toString());return (JsonNode)o;},runId);
        result.set("lotes",mapper.valueToTree(batchRows));
        if(rows.isEmpty()){result.put("mensaje","Esta ejecución histórica no tiene un manifiesto del catálogo; no es posible inferir por qué faltan documentos.");result.putArray("documentos");return result;}
        result.put("generadoEn",rows.getFirst().path("fechaCatalogo").asText());var counts=result.putObject("totales");counts.put("considerados",rows.size());counts.put("enviados",rows.stream().filter(r->r.path("enviadoAGroq").asBoolean()).count());counts.put("clasificados",rows.stream().filter(r->"CLASIFICADO".equals(r.path("estadoCatalogo").asText())).count());
         counts.put("extraccionUtilizable",rows.stream().filter(r->List.of("EXTRAIDO","OCR_EXTRAIDO","SIN_CAMBIOS").contains(r.path("estadoExtraccion").asText())&&r.path("motivoExclusion").isNull()).count());
        for(String c:List.of("SELECCIONADO","POSPUESTO","RELEVANCIA_DESCONOCIDA"))counts.put(c.toLowerCase(java.util.Locale.ROOT),rows.stream().filter(r->c.equals(r.path("clasificacion").asText())).count());
        counts.put("noEnviados",rows.stream().filter(r->!r.path("enviadoAGroq").asBoolean()).count());
        counts.put("erroresSeleccion",rows.stream().filter(r->"ERROR".equals(r.path("estadoCatalogo").asText())&&r.path("enviadoAGroq").asBoolean()).count());
        counts.put("pendientesClasificacion",rows.stream().filter(r->"ENVIADO".equals(r.path("estadoCatalogo").asText())&&r.path("enviadoAGroq").asBoolean()).count());
        result.set("documentos",mapper.valueToTree(rows));return result;
    }

    private void putNullable(tools.jackson.databind.node.ObjectNode node,String key,String value){if(value==null)node.putNull(key);else node.put(key,value);}

    private void persistAnalysisStage(UUID runId,String stage,String currentFileId){
        jpa.update("INSERT INTO expediente_analisis_contexto(id_analisis,estado,etapa_actual,documento_drive_actual) VALUES (?,'EN_PROCESO',?,?) ON CONFLICT(id_analisis) DO UPDATE SET estado='EN_PROCESO',etapa_actual=EXCLUDED.etapa_actual,documento_drive_actual=EXCLUDED.documento_drive_actual,actualizado_en=NOW()",runId,stage,currentFileId);
    }
    private static boolean hasConsolidatableState(JsonNode state){
        if(state==null||!state.isObject())return false;
        if(state.has("licitacion")&&state.path("licitacion").isObject())return true;
        if(state.path("contratos").isArray()&&!state.path("contratos").isEmpty())return true;
        return state.path("propuestasPrevias").isArray()&&!state.path("propuestasPrevias").isEmpty();
    }
    private void updateSelectionStatus(UUID runId,String fileId,String status,String error){
        jpa.update("UPDATE expediente_analisis_seleccion_documento SET estado_analisis=?,error_usuario=?,fecha_inicio_analisis=CASE WHEN ?='EN_PROCESO' THEN COALESCE(fecha_inicio_analisis,NOW()) ELSE fecha_inicio_analisis END,fecha_fin_analisis=CASE WHEN ? IN ('COMPLETADO','ERROR') THEN NOW() ELSE fecha_fin_analisis END WHERE id_analisis=? AND drive_file_id=?",
                status,error,status,status,runId,fileId);
    }
    private static String extension(String name){if(name==null)return "";int dot=name.lastIndexOf('.');return dot<0?"":name.substring(dot+1).toLowerCase(java.util.Locale.ROOT);}

    private JsonNode loadCachedContext(UUID runId){
        List<String> values=jpa.query("SELECT datos::text FROM expediente_propuesta WHERE id_analisis=? AND es_consolidada=FALSE ORDER BY tipo,id_propuesta",(rs,n)->rs.getString(1),runId);
        var context=mapper.createObjectNode();context.putArray("propuestasPrevias").addAll(values.stream().map(this::readJson).toList());return context;
    }

    private ConversationCheckpoint loadConversationCheckpoint(UUID runId){
        List<Object[]> rows=jpa.query("SELECT contexto::text,hashes_documentos_procesados::text,interacciones,rondas_complementarias FROM expediente_analisis_contexto WHERE id_analisis=?",(rs,n)->new Object[]{rs.getString(1),rs.getString(2),rs.getInt(3),rs.getInt(4)},runId);
        if(rows.isEmpty())return new ConversationCheckpoint(null,Map.of());
        JsonNode docs=readJson((String)rows.getFirst()[1]);Map<String,String> hashes=new java.util.LinkedHashMap<>();docs.properties().forEach(p->{if(p.getValue().isTextual())hashes.put(p.getKey(),p.getValue().asText());});
        return new ConversationCheckpoint(readJson((String)rows.getFirst()[0]),Map.copyOf(hashes),(Integer)rows.getFirst()[2],(Integer)rows.getFirst()[3]);
    }

    private void saveConversationCheckpoint(UUID runId,FolderAnalysisConversation.Checkpoint checkpoint){
        String context=write(checkpoint.state()),processed=write(mapper.valueToTree(checkpoint.processed()));
        jpa.update("INSERT INTO expediente_analisis_contexto(id_analisis,estado,contexto,hashes_documentos_procesados,interacciones,rondas_complementarias,documentos_procesados,actualizado_en,checkpoint_actualizado_en,grupo_actual,cuota_espera_hasta,cuota_dimension,cuota_espera_desconocida) VALUES (?,'EN_PROCESO',CAST(? AS jsonb),CAST(? AS jsonb),1,?,?,NOW(),NOW(),'[]'::jsonb,NULL,NULL,FALSE) ON CONFLICT(id_analisis) DO UPDATE SET estado='EN_PROCESO',contexto=EXCLUDED.contexto,hashes_documentos_procesados=EXCLUDED.hashes_documentos_procesados,interacciones=expediente_analisis_contexto.interacciones+1,rondas_complementarias=EXCLUDED.rondas_complementarias,documentos_procesados=GREATEST(expediente_analisis_contexto.documentos_procesados,EXCLUDED.documentos_procesados),actualizado_en=NOW(),checkpoint_actualizado_en=NOW(),grupo_actual='[]'::jsonb,cuota_espera_hasta=NULL,cuota_dimension=NULL,cuota_espera_desconocida=FALSE",runId,context,processed,checkpoint.complementaryRounds(),checkpoint.processed().size());
        jpa.update("UPDATE expediente_analisis_interaccion SET estado='VALIDADA',fecha_fin=COALESCE(fecha_fin,NOW()) WHERE id_analisis=? AND estado='RECIBIDA'",runId);
    }

    private DocumentAiProvider.AttemptObserver attemptObserver(UUID runId,int analysisAttempt,
            AtomicReference<AnalysisErrorCatalog.Stage> stage,AtomicInteger currentProviderAttempt,
            AtomicInteger currentInteractionSequence,AtomicReference<Long> documentPk,
            AtomicReference<String> driveFileId,AtomicReference<String> documentName,AtomicBoolean providerFailureHandled){
        AtomicReference<AnalysisErrorCatalog.Stage> logicalRequestStage=new AtomicReference<>(AnalysisErrorCatalog.Stage.SOLICITUD_PROVEEDOR);
        return new DocumentAiProvider.AttemptObserver(){
            public UUID analysisId(){return runId;}
            public void quotaWaitStarted(String dimension,Instant resumeAt,boolean waitKnown,List<DocumentAiProvider.ConversationMessage> messages){
                if(!providerFailureHandled.get()){currentProviderAttempt.set(0);currentInteractionSequence.set(0);}
                stage.set(AnalysisErrorCatalog.Stage.SOLICITUD_PROVEEDOR);
                var group=mapper.createArrayNode();String combined=messages.stream().map(DocumentAiProvider.ConversationMessage::content).reduce("",(a,b)->a+"\\n"+b);
                var matcher=java.util.regex.Pattern.compile("\\[DOCUMENTO driveFileId=([^ ]+) nombre=(.*?) mime=([^ ]+) parte=(\\d+) offsets=(\\d+)-(\\d+) paginas=(\\[[^]]*\\])\\]").matcher(combined);
                while(matcher.find()){var part=group.addObject();part.put("driveFileId",matcher.group(1));part.put("nombre",matcher.group(2));part.put("parte",Integer.parseInt(matcher.group(4)));part.put("offsetInicio",Integer.parseInt(matcher.group(5)));part.put("offsetFin",Integer.parseInt(matcher.group(6)));part.put("paginas",matcher.group(7));}
                jpa.update("UPDATE expediente_analisis_contexto SET cuota_espera_hasta=?,cuota_dimension=?,cuota_espera_desconocida=?,grupo_actual=CAST(? AS jsonb),actualizado_en=NOW() WHERE id_analisis=?",resumeAt==null?null:resumeAt,dimension,!waitKnown,write(group),runId);
            }
            public void quotaWaitEnded(){jpa.update("UPDATE expediente_analisis_contexto SET etapa_actual='SOLICITUD_PROVEEDOR',cuota_espera_hasta=NULL,cuota_dimension=NULL,cuota_espera_desconocida=FALSE,actualizado_en=NOW() WHERE id_analisis=?",runId);}
            public long started(int attempt,List<DocumentAiProvider.ConversationMessage> messages){
                currentProviderAttempt.set(attempt);providerFailureHandled.set(false);logicalRequestStage.set(stage.get());stage.set(AnalysisErrorCatalog.Stage.REGISTRO_INTERACCION);
                Integer sequence=jpa.queryForObject("SELECT COALESCE(MAX(secuencia),0)+1 FROM expediente_analisis_interaccion WHERE id_analisis=?",Integer.class,runId);
                String input=messages.stream().map(DocumentAiProvider.ConversationMessage::content).reduce("",(a,b)->a+"\\n"+b);
                var metadata=mapper.createObjectNode();metadata.put("intento",attempt);metadata.put("mensajes",messages.size());metadata.put("solicitudTokensEstimados",AnalysisContextPlanner.estimateTokens(input));metadata.put("maxCompletionTokensSolicitados",maxCompletionTokens);
                var parts=metadata.putArray("partes");var pattern=java.util.regex.Pattern.compile("\\[DOCUMENTO driveFileId=([^ ]+) nombre=(.*?) mime=([^ ]+) parte=(\\d+) offsets=(\\d+)-(\\d+) paginas=(\\[[^]]*\\])\\]");
                var matcher=pattern.matcher(input);while(matcher.find()){var part=parts.addObject();part.put("driveFileId",matcher.group(1));part.put("nombre",matcher.group(2));part.put("mime",matcher.group(3));part.put("parte",Integer.parseInt(matcher.group(4)));part.put("offsetInicio",Integer.parseInt(matcher.group(5)));part.put("offsetFin",Integer.parseInt(matcher.group(6)));part.put("paginas",matcher.group(7));}
                jpa.update("INSERT INTO expediente_analisis_interaccion(id_analisis,secuencia,estado,metadatos_entrada,tokens_entrada_estimados,hash_entrada) VALUES (?,?,'PREPARADA',CAST(? AS jsonb),?,?)",
                        runId,sequence,write(metadata),AnalysisContextPlanner.estimateTokens(input),sha256(input));
                jpa.update("UPDATE expediente_analisis_contexto SET grupo_actual=CAST(? AS jsonb),cuota_espera_hasta=NULL,cuota_dimension=NULL,cuota_espera_desconocida=FALSE WHERE id_analisis=?",write(metadata.path("partes")),runId);
                currentInteractionSequence.set(sequence);stage.set(AnalysisErrorCatalog.Stage.SOLICITUD_PROVEEDOR);return sequence;
            }
            public void completed(long sequence,JsonNode response){
                currentInteractionSequence.set(Math.toIntExact(sequence));stage.set(AnalysisErrorCatalog.Stage.VALIDACION_RESPUESTA);
                jpa.update("UPDATE expediente_analisis_interaccion SET estado='RECIBIDA',respuesta=CAST(? AS jsonb),fecha_fin=NOW() WHERE id_analisis=? AND secuencia=?",write(response),runId,sequence);
            }
            public void completedWithMetadata(long sequence,JsonNode response,JsonNode safeProviderMetadata){
                completed(sequence,response);
                jpa.update("UPDATE expediente_analisis_interaccion SET metadatos_entrada=metadatos_entrada || CAST(? AS jsonb) WHERE id_analisis=? AND secuencia=?",write(safeProviderMetadata),runId,sequence);
            }
            public void validationOutcome(JsonNode safeValidationMetadata){
                Integer sequence=currentInteractionSequence.get();if(sequence<=0)return;
                stage.set(AnalysisErrorCatalog.Stage.PERSISTENCIA);
                jpa.update("UPDATE expediente_analisis_interaccion SET metadatos_entrada=metadatos_entrada || CAST(? AS jsonb) WHERE id_analisis=? AND secuencia=?",write(safeValidationMetadata),runId,sequence);
                stage.set(AnalysisErrorCatalog.Stage.VALIDACION_RESPUESTA);
            }
            public void validationFailed(RuntimeException error){
                Integer sequence=currentInteractionSequence.get();if(sequence<=0)return;
                stage.set(AnalysisErrorCatalog.Stage.PERSISTENCIA);
                var validation=mapper.createObjectNode();var failure=AnalysisErrorCatalog.classify(AnalysisErrorCatalog.Stage.VALIDACION_RESPUESTA,error);
                validation.put("validationErrorCode",failure.code());validation.put("validationDetail",failure.technicalDetail());
                jpa.update("UPDATE expediente_analisis_interaccion SET estado='ERROR',metadatos_entrada=metadatos_entrada || CAST(? AS jsonb),fecha_fin=NOW() WHERE id_analisis=? AND secuencia=? AND estado='RECIBIDA'",write(validation),runId,sequence);
                stage.set(AnalysisErrorCatalog.Stage.VALIDACION_RESPUESTA);
            }
            public void failed(long sequence,RuntimeException error,boolean willRetry){
                persistProviderFailure(sequence,error,willRetry,null);
            }
            public void failedWithMetadata(long sequence,RuntimeException error,boolean willRetry,JsonNode safeRetryMetadata){
                persistProviderFailure(sequence,error,willRetry,safeRetryMetadata);
            }
            private void persistProviderFailure(long sequence,RuntimeException error,boolean willRetry,JsonNode safeRetryMetadata){
                currentInteractionSequence.set(Math.toIntExact(sequence));
                AnalysisErrorCatalog.Stage failureStage=logicalRequestStage.get()==AnalysisErrorCatalog.Stage.SELECCION_INICIAL
                        ? AnalysisErrorCatalog.Stage.SELECCION_INICIAL : AnalysisErrorCatalog.Stage.SOLICITUD_PROVEEDOR;
                stage.set(failureStage);
                var failure=AnalysisErrorCatalog.classify(failureStage,error);
                var metadata=mapper.createObjectNode();metadata.put("tipoError",error.getClass().getSimpleName());metadata.put("causa",error.getCause()==null?error.getClass().getSimpleName():error.getCause().getClass().getSimpleName());metadata.put("reintentable",willRetry);
                if(safeRetryMetadata!=null&&safeRetryMetadata.isObject())metadata.setAll((tools.jackson.databind.node.ObjectNode)safeRetryMetadata);
                if(error instanceof org.springframework.web.client.RestClientResponseException response){metadata.put("codigoHttp",response.getStatusCode().value());var headers=response.getResponseHeaders();if(headers!=null){for(String header:List.of("Retry-After","x-ratelimit-limit-tokens","x-ratelimit-remaining-tokens","x-ratelimit-reset-tokens")){String value=headers.getFirst(header);if(value!=null&&value.length()<80)metadata.put(header,value);}}
                    String body=response.getResponseBodyAsString();var limit=java.util.regex.Pattern.compile("(?i)limit\\s+(\\d+)").matcher(body);var requested=java.util.regex.Pattern.compile("(?i)requested\\s+(\\d+)").matcher(body);var used=java.util.regex.Pattern.compile("(?i)used\\s+(\\d+)").matcher(body);if(body.toLowerCase(java.util.Locale.ROOT).contains("output tokens per minute")){if(limit.find())metadata.put("otpmLimit",Integer.parseInt(limit.group(1)));if(requested.find())metadata.put("otpmRequested",Integer.parseInt(requested.group(1)));if(used.find())metadata.put("otpmUsed",Integer.parseInt(used.group(1)));}}
                try {jpa.update("UPDATE expediente_analisis_interaccion SET estado='ERROR',metadatos_entrada=metadatos_entrada || CAST(? AS jsonb),fecha_fin=NOW() WHERE id_analisis=? AND secuencia=?",write(metadata),runId,sequence);}
                catch(RuntimeException persistenceError){logPersistenceFailure("could not update provider interaction",runId,failure,analysisAttempt,currentProviderAttempt.get(),Math.toIntExact(sequence),persistenceError);}
                log.error("RF-CON-01 provider request failed; analysisId={}, correlationId={}, stage={}, errorCode={}, httpStatus={}, exceptionType={}, rootCauseType={}, analysisAttempt={}, providerAttempt={}, interactionSequence={}, retryScheduled={}, detail={}",
                        runId,runId,failure.stage(),failure.code(),failure.httpStatus(),failure.exceptionType(),failure.rootCauseType(),analysisAttempt,
                        currentProviderAttempt.get(),sequence,willRetry,failure.technicalDetail());
                // This records that this real provider attempt has already been handled, even if the append fails.
                // The outer catch must not create a duplicate event for the same attempt.
                providerFailureHandled.set(true);
                appendErrorSafely(new ExpedienteAnalysisErrorStore.ErrorEvent(runId,null,null,null,failure,
                        analysisAttempt,currentProviderAttempt.get(),Math.toIntExact(sequence),Instant.now()));
            }
        };
    }

    private AnalysisErrorCatalog.Failure recordError(UUID runId,AnalysisErrorCatalog.Stage stage,Throwable error,
            int analysisAttempt,Integer providerAttempt,Integer interactionSequence,Long documentPk,String driveFileId,String documentName){
        var failure=AnalysisErrorCatalog.classify(stage,error);
        appendErrorSafely(new ExpedienteAnalysisErrorStore.ErrorEvent(runId,documentPk,driveFileId,documentName,failure,
                analysisAttempt,providerAttempt,interactionSequence,Instant.now()));
        return failure;
    }

    boolean appendErrorSafely(ExpedienteAnalysisErrorStore.ErrorEvent event){
        try {analysisErrors.append(event);return true;}
        catch(RuntimeException persistenceError){
            logPersistenceFailure("could not persist error event",event.analysisId(),event.failure(),event.analysisAttempt(),event.providerAttempt(),event.interactionSequence(),persistenceError);
            return false;
        }
    }

    static boolean shouldAppendCatchError(AnalysisErrorCatalog.Stage stage,int providerAttempt,boolean providerFailureHandled){
        return stage!=AnalysisErrorCatalog.Stage.SOLICITUD_PROVEEDOR||providerAttempt<=0||!providerFailureHandled;
    }

    private static void logPersistenceFailure(String operation,UUID analysisId,AnalysisErrorCatalog.Failure original,
            int analysisAttempt,Integer providerAttempt,Integer sequence,RuntimeException persistenceError){
        var sql=findSqlException(persistenceError);var root=rootCause(persistenceError);
        log.error("RF-CON-01 {}; analysisId={}, correlationId={}, stage={}, originalErrorCode={}, originalHttpStatus={}, originalExceptionType={}, analysisAttempt={}, providerAttempt={}, interactionSequence={}, persistenceExceptionType={}, persistenceRootCauseType={}, sqlState={}, vendorCode={}, persistenceDetail={}",
                operation,analysisId,analysisId,original.stage(),original.code(),original.httpStatus(),original.exceptionType(),analysisAttempt,providerAttempt,sequence,
                persistenceError.getClass().getSimpleName(),root==null?null:root.getClass().getSimpleName(),sql==null?null:sql.sqlState(),sql==null?null:sql.errorCode(),
                AnalysisErrorCatalog.sanitizedDiagnostic(root));
    }

    private record SqlDiagnostic(String sqlState,int errorCode) {}
    private static SqlDiagnostic findSqlException(Throwable error){
        for(Throwable current=error;current!=null;current=current.getCause()){
            if(current instanceof org.hibernate.JDBCException jdbc)return new SqlDiagnostic(jdbc.getSQLState(),jdbc.getErrorCode());
            if(current instanceof org.hibernate.exception.ConstraintViolationException constraint)return new SqlDiagnostic(constraint.getSQLState(),constraint.getErrorCode());
        }
        return null;
    }

    private static Throwable rootCause(Throwable error){
        Throwable current=error;java.util.Set<Throwable> seen=java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        while(current!=null&&current.getCause()!=null&&seen.add(current))current=current.getCause();
        return current;
    }

    public List<ExpedienteAnalysisErrorStore.ErrorView> errors(Integer employeeId,UUID runId){
        requireRunOwner(employeeId,runId);
        return analysisErrors.list(employeeId,runId);
    }

    private record ConversationCheckpoint(JsonNode state,Map<String,String> documents,int sequence,int complementaryRounds){
        ConversationCheckpoint(JsonNode state,Map<String,String> documents){this(state,documents,0,0);}
    }

    private JsonNode forSource(JsonNode entity,String fileId){
        if(entity==null||!entity.path("campos").isObject())return null;var local=mapper.createObjectNode();var fields=local.putObject("campos");boolean evidenceFound=false;
        entity.path("campos").properties().forEach(property->{var field=mapper.createObjectNode();var alternatives=field.putArray("alternativas");for(JsonNode alternative:property.getValue().path("alternativas")){var kept=mapper.createObjectNode();kept.set("valor",alternative.path("valor").deepCopy());var evidence=kept.putArray("evidencias");for(JsonNode item:alternative.path("evidencias"))if(fileId.equals(item.path("driveFileId").asText()))evidence.add(item.deepCopy());if(!evidence.isEmpty())alternatives.add(kept);}field.put("estado",alternatives.isEmpty()?"AUSENTE":alternatives.size()==1?"IDENTIFICADO":"CONTRADICTORIO");fields.set(property.getKey(),field);});
        for(JsonNode field:fields)for(JsonNode alternative:field.path("alternativas"))if(!alternative.path("evidencias").isEmpty())evidenceFound=true;
        return evidenceFound?local:null;
    }

    /** Reuse the latest validated per-document extraction; unchanged text is never resent to the provider. */
    private void reuseUnchangedSources(Long folderPk, UUID runId, Map<String,String> fileHashes,UUID syncId) {
        for(var reusable:fileHashes.entrySet()){
            String fileId=reusable.getKey(),hash=reusable.getValue();
            Boolean present=jpa.queryForObject("SELECT EXISTS(SELECT 1 FROM expediente_propuesta WHERE id_analisis=? AND datos->>'sourceFileId'=?)",Boolean.class,runId,fileId);
            if(Boolean.TRUE.equals(present))continue;
            List<Object[]> rows=jpa.query("""
                    SELECT p.tipo,p.datos::text,p.tipo_registro_existente,p.id_registro_existente
                    FROM expediente_propuesta p JOIN expediente_analisis a USING(id_analisis)
                    JOIN expediente_documento d ON d.id_expediente=a.id_expediente AND d.drive_file_id=p.datos->>'sourceFileId'
                    WHERE a.id_expediente=? AND a.id_analisis<>? AND p.es_consolidada=FALSE AND p.datos->>'sourceFileId'=?
                      AND p.datos->>'sourceTextHash'=? AND d.sha256_contenido=? AND d.id_version_activa IS NOT NULL
                      AND d.estado_sincronizacion='PRESENTE' AND d.eliminado=FALSE AND d.id_sincronizacion_actual=?
                      AND d.tamano_drive_extraido IS NOT DISTINCT FROM d.tamano_drive_actual
                      AND d.modified_time_drive_extraido IS NOT DISTINCT FROM d.modified_time_drive_actual
                      AND a.id_analisis=(SELECT a2.id_analisis FROM expediente_analisis a2 JOIN expediente_propuesta p2 USING(id_analisis)
                        WHERE a2.id_expediente=a.id_expediente AND p2.es_consolidada=FALSE AND p2.datos->>'sourceFileId'=?
                          AND p2.datos->>'sourceTextHash'=? ORDER BY a2.fecha_inicio DESC LIMIT 1)
                    ORDER BY p.id_propuesta
                    """,(rs,n)->new Object[]{rs.getString(1),rs.getString(2),rs.getString(3),(Integer)rs.getObject(4)},folderPk,runId,fileId,hash,hash,syncId,fileId,hash);
            for(Object[] row:rows)jpa.update("INSERT INTO expediente_propuesta(id_propuesta,id_analisis,tipo,datos,estado_revision,tipo_registro_existente,id_registro_existente) VALUES (?,?,?,CAST(? AS jsonb),'PENDIENTE',?,?)",
                    UUID.randomUUID(),runId,row[0],row[1],row[2],row[3]);
        }
    }

    /** Persist one reviewable proposal per identified process and record every file-to-process association. */
    private void consolidateRun(Long folderPk, UUID runId,UUID syncId,boolean completeCoverage,
            DocumentAiProvider.AttemptObserver observer,java.util.function.BooleanSupplier current) {
        jpa.update("DELETE FROM expediente_propuesta WHERE id_analisis=? AND es_consolidada=TRUE",runId);
        jpa.update("UPDATE expediente_analisis_contexto SET documento_drive_actual=NULL,etapa_actual='CONSOLIDACION',actualizado_en=NOW() WHERE id_analisis=?",runId);
        List<ProcessConsolidator.Source> sources=jpa.query("""
                SELECT p.id_propuesta::text,p.tipo,p.datos->>'sourceFileId',p.datos->>'sourceFileName',p.datos::text
                FROM expediente_propuesta p JOIN expediente_analisis a USING(id_analisis)
                JOIN expediente_documento d ON d.id_expediente=a.id_expediente AND d.drive_file_id=p.datos->>'sourceFileId'
                JOIN expediente_documento_extraccion_version v ON v.id_version=d.id_version_activa AND v.id_documento=d.id_documento
                JOIN expediente_licitacion e ON e.id_expediente=a.id_expediente
                WHERE p.id_analisis=? AND p.es_consolidada=FALSE AND e.id_sincronizacion_actual=?
                  AND d.id_sincronizacion_actual=? AND d.estado_sincronizacion='PRESENTE' AND d.eliminado=FALSE
                  AND d.texto_truncado=FALSE AND d.estado_ultima_extraccion IN ('EXTRAIDO','OCR_EXTRAIDO')
                  AND d.sha256_contenido=p.datos->>'sourceTextHash' AND v.sha256_contenido=d.sha256_contenido
                  AND d.tamano_drive_extraido IS NOT DISTINCT FROM d.tamano_drive_actual
                  AND d.modified_time_drive_extraido IS NOT DISTINCT FROM d.modified_time_drive_actual
                ORDER BY p.id_propuesta
                """,(rs,n)->new ProcessConsolidator.Source(rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4),readJson(rs.getString(5))),runId,syncId,syncId);
        Map<String,String> manualKeys=new java.util.HashMap<>();
        jpa.query("SELECT m.drive_file_id,p.clave_proceso FROM expediente_asociacion_manual m JOIN expediente_proceso p ON p.id_proceso=m.id_proceso_destino WHERE m.id_expediente=?",
                (rs,n)->{manualKeys.put(rs.getString(1),rs.getString(2));return null;},folderPk);
        ProcessConsolidator consolidator=new ProcessConsolidator(mapper);
        java.util.Set<String> linkedFiles=new java.util.HashSet<>();
        for(ProcessConsolidator.Group group:consolidator.groups(sources,manualKeys)){
            if(!current.getAsBoolean())throw new IllegalStateException("La sincronización dejó de estar vigente antes de consolidar los hallazgos.");
            ObjectNode input=mapper.createObjectNode();input.put("tipo",group.type());input.put("coberturaCompleta",completeCoverage);
            var candidates=input.putArray("hallazgosFuente");
            for(ProcessConsolidator.Source source:group.sources()){
                var candidate=candidates.addObject();candidate.put("driveFileId",source.fileId());candidate.put("nombreDocumento",source.fileName());candidate.set("datos",source.data().deepCopy());
            }
            JsonNode consolidatedRaw=ai.analyzeStructured(GroqDocumentAiProvider.CONSOLIDATION_SYSTEM,
                    List.of(new DocumentAiProvider.ConversationMessage("user",write(input))),
                    DocumentAiProvider.StructuredOutputContract.FOLDER_CONSOLIDATION,observer);
            if(!current.getAsBoolean())throw new IllegalStateException("La sincronización dejó de estar vigente durante la consolidación de hallazgos.");
            // Derive status from distinct values while preserving the AI's alternatives and citations.
            JsonNode consolidated=ConsolidatedFieldStateNormalizer.normalize(consolidatedRaw);
            validateConsolidatedEvidence(consolidated,group.sources(),completeCoverage,group.type());
            List<JsonNode> entities=new ArrayList<>();
            if("LICITACION".equals(group.type())){if(consolidated.path("licitacion").isObject())entities.add(consolidated.path("licitacion"));}
            else if(consolidated.path("contratos").isArray())consolidated.path("contratos").forEach(entities::add);
            for(JsonNode entity:entities){
            var proposalData=mapper.createObjectNode();proposalData.put("tipo",group.type());proposalData.put("claveProceso",group.key());
            proposalData.put("tipoProceso",group.processType());proposalData.put("estadoIdentificacion",group.identificationState());
            proposalData.put("identificacion",group.key().substring(group.key().indexOf(':')+1));
            var docs=proposalData.putArray("documentosRelacionados");
            for(String fileId:group.fileIds()){
                ProcessConsolidator.Source source=group.sources().stream().filter(item->item.fileId().equals(fileId)).findFirst().orElse(null);
                var doc=docs.addObject();doc.put("driveFileId",fileId);doc.put("nombre",source==null?fileId:source.fileName());
            }
            proposalData.set("campos",entity.path("campos").deepCopy());var sourceDocs=proposalData.putArray("documentosFuente");docs.forEach(sourceDocs::add);
            ProcessConsolidator.Consolidated proposal=new ProcessConsolidator.Consolidated(group.key(),group.processType(),group.identificationState(),
                    consolidatedName(proposalData,group),group.type(),proposalData,group.fileIds());
            var evidence=mapper.createObjectNode();evidence.put("clave",proposal.key());evidence.put("estado",proposal.identificationState());evidence.set("documentos",proposal.data().path("documentosRelacionados"));
            Long processId=jpa.queryForObject("""
                    INSERT INTO expediente_proceso(id_expediente,clave_proceso,tipo_proceso,nombre,estado_identificacion,evidencia_identificacion)
                    VALUES (?,?,?,?,?,CAST(? AS jsonb)) ON CONFLICT(id_expediente,clave_proceso) DO UPDATE
                    SET tipo_proceso=EXCLUDED.tipo_proceso,nombre=EXCLUDED.nombre,estado_identificacion=EXCLUDED.estado_identificacion,
                        evidencia_identificacion=EXCLUDED.evidencia_identificacion,ultima_actualizacion=NOW()
                    RETURNING id_proceso
                    """,Long.class,folderPk,proposal.key(),proposal.processType(),safe(proposal.name()),proposal.identificationState(),write(evidence));
            proposal.data().put("idProceso",processId);
            for(String fileId:proposal.fileIds()){
                linkedFiles.add(fileId);
                Long docId=jpa.queryForObject("SELECT id_documento FROM expediente_documento WHERE id_expediente=? AND drive_file_id=?",Long.class,folderPk,fileId);
                jpa.update("INSERT INTO expediente_proceso_documento(id_analisis,id_proceso,id_documento,estado_relacion,evidencia,resultado_analisis) VALUES (?,?,?::bigint,?,CAST(? AS jsonb),'PROPUESTAS') ON CONFLICT DO NOTHING",
                        runId,processId,docId,manualKeys.containsKey(fileId)?"ASOCIACION_MANUAL":"AMBIGUO".equals(proposal.identificationState())?"AMBIGUA":"EVIDENCIA",write(evidence));
            }
            ExistingRecord existing=attachExistingRecord(proposal.data(),proposal.type());
            jpa.update("INSERT INTO expediente_propuesta(id_propuesta,id_analisis,tipo,datos,tipo_registro_existente,id_registro_existente,id_proceso,es_consolidada) VALUES (?,?,?,CAST(? AS jsonb),?,?,?,TRUE)",
                    UUID.randomUUID(),runId,proposal.type(),write(proposal.data()),existing==null?null:existing.type(),existing==null?null:existing.id(),processId);
            }
        }
        trackUnproposedDocuments(folderPk,runId,manualKeys,linkedFiles);
    }

    private String consolidatedName(JsonNode data,ProcessConsolidator.Group group){
        String field="LICITACION".equals(group.type())?"nombreLicitacion":"nombreContrato";
        JsonNode value=data.path("campos").path(field).path("alternativas").path(0).path("valor");
        return value.isValueNode()?value.asText():"Proceso sin identificar";
    }

    private void validateConsolidatedEvidence(JsonNode response,List<ProcessConsolidator.Source> sources,boolean completeCoverage,String type){
        if(response==null||!response.isObject()||!response.path("licitacion").isObject()&&!response.path("licitacion").isNull()||!response.path("contratos").isArray())
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"La respuesta de consolidación de la IA no tiene el formato requerido.");
        java.util.Set<String> allowed=new java.util.HashSet<>();
        for(ProcessConsolidator.Source source:sources)source.data().path("campos").properties().forEach(property->{for(JsonNode alternative:property.getValue().path("alternativas"))
            for(JsonNode evidence:alternative.path("evidencias"))allowed.add(property.getKey()+"\u001e"+evidenceKey(evidence));});
        java.util.Set<String> returned=new java.util.HashSet<>();
        List<JsonNode> entities=new ArrayList<>();if(response.path("licitacion").isObject())entities.add(response.path("licitacion"));response.path("contratos").forEach(entities::add);
        if("LICITACION".equals(type)&&(!response.path("licitacion").isObject()||!response.path("contratos").isEmpty()))
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"La IA no devolvió una licitación consolidada con el formato esperado.");
        if("CONTRATO".equals(type)&&(!response.path("licitacion").isNull()||response.path("contratos").isEmpty()))
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"La IA no devolvió contratos consolidados con el formato esperado.");
        java.util.Set<String> allowedFields="LICITACION".equals(type)?java.util.Set.of("nombreLicitacion","numeroLicitacionId","estadoLicitacion","fechaPublicacion","fechaCierre","fechaAdjudicacion","fechaResolucionAdjudicacion","numeroResolucionAdjudicacion","presupuestoEstimado","montoAdjudicado"):
                java.util.Set.of("numeroContrato","nombreContrato","tipoContrato","rutProveedor","razonSocialProveedor","correoProveedor","fechaInicio","fechaTermino","montoTotal","estadoContrato","numeroLicitacionId","numeroContratoOrigen","permiteRenovacion");
        for(JsonNode entity:entities){
            if(!entity.path("campos").isObject())throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"La IA devolvió una entidad sin campos en la consolidación.");
            entity.path("campos").properties().forEach(property->{
                JsonNode field=property.getValue();String state=field.path("estado").asText();JsonNode alternatives=field.path("alternativas");
                if(!allowedFields.contains(property.getKey()))throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"La IA devolvió un campo no permitido en la consolidación.");
                java.util.Set<String> allowedFieldProperties="estadoLicitacion".equals(property.getKey())?java.util.Set.of("estado","alternativas","valorVigente"):java.util.Set.of("estado","alternativas");
                boolean unknownFieldProperty=!field.isObject();if(field.isObject())for(var fieldProperty:field.properties())if(!allowedFieldProperties.contains(fieldProperty.getKey()))unknownFieldProperty=true;
                if(unknownFieldProperty)throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"La IA devolvió propiedades no permitidas en un campo consolidado.");
                long distinctValues=ConsolidatedFieldStateNormalizer.distinctValueCount(alternatives);
                if(!java.util.Set.of("IDENTIFICADO","CONTRADICTORIO","AUSENTE").contains(state)||!alternatives.isArray()||("AUSENTE".equals(state)&&(!completeCoverage||!alternatives.isEmpty()))||(!"AUSENTE".equals(state)&&alternatives.isEmpty())
                        ||("IDENTIFICADO".equals(state)&&distinctValues!=1)||("CONTRADICTORIO".equals(state)&&distinctValues<2))
                    throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"La IA devolvió un campo con estado o alternativas inconsistentes.");
                if("estadoLicitacion".equals(property.getKey())){
                    for(JsonNode alternative:alternatives){if(!alternative.path("valor").isTextual()||ConsolidatedFieldStateNormalizer.canonicalTenderState(alternative.path("valor").asText())==null)throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"La IA devolvió un estado de licitación fuera del catálogo permitido.");}
                    if(field.has("valorVigente")){
                        JsonNode current=field.path("valorVigente");String canonical=current.isTextual()?ConsolidatedFieldStateNormalizer.canonicalTenderState(current.asText()):null;
                        boolean currentIsCandidate=false;if(canonical!=null)for(JsonNode alternative:alternatives)if(canonical.equals(alternative.path("valor").asText()))currentIsCandidate=true;
                        if(!currentIsCandidate)throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"La IA indicó un estado vigente que no coincide con una alternativa respaldada.");
                    }
                }
                for(JsonNode alternative:alternatives){if(!alternative.has("valor")||!alternative.path("evidencias").isArray()||alternative.path("evidencias").isEmpty())throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"La IA devolvió una alternativa sin evidencia.");
                    for(JsonNode evidence:alternative.path("evidencias"))returned.add(property.getKey()+"\u001e"+evidenceKey(evidence));
                }
            });
        }
        if(!allowed.equals(returned))throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"La consolidación de la IA alteró, omitió o inventó evidencia. No se publicaron propuestas consolidadas.");
        if(completeCoverage){for(JsonNode entity:entities)for(String name:allowedFields)if(!entity.path("campos").has(name))
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"La IA omitió un campo requerido en una consolidación de cobertura completa.");}
    }

    private String evidenceKey(JsonNode evidence){return String.join("\u001f",List.of("tipo","driveFileId","nombreDocumento","pagina","ubicacion","fragmento").stream()
            .map(name->evidence.path(name).isNull()?"null":evidence.path(name).asText(evidence.path(name).toString())).toList());}

    private void saveAiResultSnapshot(UUID runId){
        var result=mapper.createObjectNode();var proposals=result.putArray("propuestas");
        jpa.query("SELECT id_propuesta::text,tipo,id_proceso,datos::text FROM expediente_propuesta WHERE id_analisis=? AND es_consolidada=TRUE ORDER BY tipo,id_proceso,id_propuesta",
                (rs,n)->{var row=proposals.addObject();row.put("id",rs.getString(1));row.put("tipo",rs.getString(2));var process=rs.getObject(3);if(process!=null)row.put("idProceso",((Number)process).longValue());row.set("datos",readJson(rs.getString(4)));return null;},runId);
        jpa.update("INSERT INTO expediente_analisis_resultado_ia(id_analisis,resultado) VALUES (?,CAST(? AS jsonb)) ON CONFLICT(id_analisis) DO NOTHING",runId,write(result));
    }

    private void trackUnproposedDocuments(Long folderPk,UUID runId,Map<String,String> manualKeys,java.util.Set<String> linkedFiles){
        List<Object[]> docs=jpa.query("SELECT d.id_documento,d.drive_file_id,d.nombre,d.estado,d.fecha_analisis_ia,d.mensaje_error,d.texto_truncado FROM expediente_analisis_documento ad JOIN expediente_documento d USING(id_documento) WHERE ad.id_analisis=? AND d.eliminado=FALSE",
                (rs,n)->new Object[]{rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getInstant(5),rs.getString(6),rs.getBoolean(7)},runId);
        for(Object[] doc:docs){
            Long docId=(Long)doc[0];String fileId=(String)doc[1];if(linkedFiles.contains(fileId))continue;
            String state=(String)doc[3];boolean isError=state!=null&&state.startsWith("ERROR")||(String)doc[5]!=null||doc[4]==null||Boolean.TRUE.equals(doc[6]);
            String relation=isError?"ERROR_PROCESAMIENTO":"PENDIENTE_ASOCIACION";
            String result=isError?"ERROR":"SIN_PROPUESTA";
            String reason=isError?"El documento no pudo procesarse completamente.":"El análisis no generó una propuesta para este documento; requiere revisión y no se descarta automáticamente.";
            Long processId=null;
            if(!isError&&manualKeys.containsKey(fileId)){
                List<Long> matches=jpa.query("SELECT id_proceso FROM expediente_proceso WHERE id_expediente=? AND clave_proceso=?",(rs,n)->rs.getLong(1),folderPk,manualKeys.get(fileId));
                processId=matches.isEmpty()?null:matches.getFirst();
                if(processId!=null){relation="ASOCIACION_MANUAL";appendDocumentToConsolidatedProposals(runId,processId,fileId,(String)doc[2]);}
            }
            var evidence=mapper.createObjectNode();evidence.put("motivo",reason);evidence.put("driveFileId",fileId);evidence.put("nombre",safe((String)doc[2]));
            jpa.update("INSERT INTO expediente_proceso_documento(id_analisis,id_proceso,id_documento,estado_relacion,evidencia,resultado_analisis) VALUES (?,?,?,?,CAST(? AS jsonb),?) ON CONFLICT DO NOTHING",
                    runId,processId,docId,relation,write(evidence),result);
        }
    }

    private void appendDocumentToConsolidatedProposals(UUID runId,Long processId,String fileId,String fileName){
        var doc=mapper.createObjectNode();doc.put("driveFileId",fileId);doc.put("nombre",safe(fileName));
        List<String> rows=jpa.query("SELECT id_propuesta::text,datos::text FROM expediente_propuesta WHERE id_analisis=? AND id_proceso=? AND es_consolidada=TRUE",
                (rs,n)->{var data=(tools.jackson.databind.node.ObjectNode)readJson(rs.getString(2));var docs=data.path("documentosRelacionados");if(!docs.isArray()){docs=mapper.createArrayNode();data.set("documentosRelacionados",docs);}boolean exists=false;for(JsonNode item:docs)if(fileId.equals(item.path("driveFileId").asText()))exists=true;if(!exists)((tools.jackson.databind.node.ArrayNode)docs).add(doc);return rs.getString(1)+"\n"+write(data);},runId,processId);
        for(String row:rows){int split=row.indexOf('\n');jpa.update("UPDATE expediente_propuesta SET datos=CAST(? AS jsonb) WHERE id_propuesta=?::uuid",row.substring(split+1),row.substring(0,split));}
    }

    public List<JsonNode> processes(Integer employeeId,long expeditionId){
        requireExpeditionOwner(employeeId,expeditionId);
        return jpa.query("SELECT id_proceso,clave_proceso,tipo_proceso,nombre,estado_identificacion FROM expediente_proceso WHERE id_expediente=? ORDER BY ultima_actualizacion DESC",
                (rs,n)->{var o=mapper.createObjectNode();o.put("id",rs.getLong(1));o.put("clave",rs.getString(2));o.put("tipo",rs.getString(3));o.put("nombre",rs.getString(4));o.put("estado",rs.getString(5));return o;},expeditionId);
    }
    public List<JsonNode> analysisDocuments(Integer employeeId,UUID runId){
        requireRunOwner(employeeId,runId);
        return jpa.query("""
                SELECT d.drive_file_id,d.nombre,d.tipo_mime,ad.estado,d.eliminado,
                  CASE WHEN ad.estado NOT IN ('EXTRAIDO','OCR_EXTRAIDO','SIN_CAMBIOS') OR d.texto_truncado THEN d.mensaje_error
                       WHEN EXISTS(SELECT 1 FROM expediente_analisis_error er WHERE er.id_analisis=ad.id_analisis AND er.id_documento=ad.id_documento AND er.codigo_error='AI_DOCUMENT_ANALYSIS_FAILED')
                         THEN (SELECT er.mensaje_usuario FROM expediente_analisis_error er WHERE er.id_analisis=ad.id_analisis AND er.id_documento=ad.id_documento AND er.codigo_error='AI_DOCUMENT_ANALYSIS_FAILED' ORDER BY er.fecha_error DESC LIMIT 1)
                       ELSE NULL END,
                  CASE
                    WHEN ad.estado NOT IN ('EXTRAIDO','OCR_EXTRAIDO','SIN_CAMBIOS') OR d.texto_truncado THEN COALESCE(pd.estado_relacion,'ERROR_PROCESAMIENTO')
                    WHEN EXISTS(SELECT 1 FROM expediente_analisis_error er WHERE er.id_analisis=ad.id_analisis AND er.id_documento=ad.id_documento AND er.codigo_error='AI_DOCUMENT_ANALYSIS_FAILED') THEN 'ERROR_ANALISIS'
                    WHEN EXISTS(SELECT 1 FROM expediente_propuesta p WHERE p.id_analisis=ad.id_analisis AND p.es_consolidada=FALSE AND p.datos->>'sourceFileId'=d.drive_file_id) THEN COALESCE(pd.estado_relacion,'PENDIENTE_ASOCIACION')
                    WHEN a.estado='ERROR' AND pd.id_relacion IS NULL THEN 'ANALISIS_NO_FINALIZADO'
                    ELSE COALESCE(pd.estado_relacion,'PENDIENTE_ASOCIACION')
                  END,
                  CASE
                    WHEN ad.estado NOT IN ('EXTRAIDO','OCR_EXTRAIDO','SIN_CAMBIOS') OR d.texto_truncado THEN 'ERROR'
                    WHEN EXISTS(SELECT 1 FROM expediente_analisis_error er WHERE er.id_analisis=ad.id_analisis AND er.id_documento=ad.id_documento AND er.codigo_error='AI_DOCUMENT_ANALYSIS_FAILED') THEN 'AI_DOCUMENT_ERROR'
                    WHEN EXISTS(SELECT 1 FROM expediente_propuesta p WHERE p.id_analisis=ad.id_analisis AND p.es_consolidada=FALSE AND p.datos->>'sourceFileId'=d.drive_file_id) THEN 'PROPUESTAS'
                    WHEN a.estado='ERROR' AND pd.id_relacion IS NULL THEN 'ANALISIS_GLOBAL_ERROR'
                    ELSE COALESCE(pd.resultado_analisis,'SIN_PROPUESTA')
                  END,
                  pd.evidencia::text,pr.id_proceso,pr.nombre,sd.clasificacion,sd.motivo,sd.estado_analisis,sd.secuencia,
                  ad.motivo_exclusion,ad.detalle_exclusion,(ad.motivo_exclusion IS NULL AND ad.estado IN ('EXTRAIDO','OCR_EXTRAIDO','SIN_CAMBIOS')) AS extraccion_utilizable,
                  (sd.id_analisis IS NOT NULL) AS enviado_catalogo
                FROM expediente_analisis_documento ad JOIN expediente_documento d USING(id_documento)
                JOIN expediente_analisis a ON a.id_analisis=ad.id_analisis
                LEFT JOIN expediente_proceso_documento pd ON pd.id_analisis=ad.id_analisis AND pd.id_documento=ad.id_documento
                LEFT JOIN expediente_proceso pr ON pr.id_proceso=pd.id_proceso
                LEFT JOIN expediente_analisis_seleccion_documento sd ON sd.id_analisis=ad.id_analisis AND sd.id_documento=ad.id_documento
                WHERE ad.id_analisis=? ORDER BY d.nombre,d.drive_file_id
                """,(rs,n)->{var o=mapper.createObjectNode();o.put("driveFileId",rs.getString(1));o.put("nombre",rs.getString(2));o.put("tipoMime",rs.getString(3));o.put("estadoProcesamiento",rs.getString(4));o.put("eliminado",rs.getBoolean(5));var error=rs.getString(6);if(error!=null)o.put("error",error);var association=rs.getString(7);if(association!=null)o.put("estadoAsociacion",association);var result=rs.getString(8);if(result!=null)o.put("resultadoAnalisis",result);var evidence=rs.getString(9);if(evidence!=null)o.set("detalle",readJson(evidence));var processId=rs.getObject(10);if(processId!=null)o.put("idProceso",((Number)processId).longValue());var processName=rs.getString(11);if(processName!=null)o.put("proceso",processName);var classification=rs.getString(12);if(classification!=null)o.put("clasificacionSeleccion",classification);var reason=rs.getString(13);if(reason!=null)o.put("motivoSeleccion",reason);var analysisStatus=rs.getString(14);if(analysisStatus!=null)o.put("estadoAnalisisIA",analysisStatus);Object sequence=rs.getObject(15);if(sequence!=null)o.put("secuenciaSeleccion",((Number)sequence).intValue());var exclusion=rs.getString(16);if(exclusion!=null)o.put("motivoExclusion",exclusion);var exclusionDetail=rs.getString(17);if(exclusionDetail!=null)o.put("detalleExclusion",exclusionDetail);o.put("extraccionUtilizable",rs.getBoolean(18));o.put("enviadoCatalogo",rs.getBoolean(19));return o;},runId);
    }
    public void associate(Integer employeeId,long expeditionId,String fileId,long targetProcessId){
      try(var write=maintenanceGate.enterWrite()) {
        requireExpeditionOwner(employeeId,expeditionId);
        if(fileId==null||fileId.isBlank()||fileId.length()>256)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Identificador de documento no válido.");
        Boolean fileExists=jpa.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM expediente_documento d JOIN expediente_licitacion e USING(id_expediente)
                JOIN expediente_documento_extraccion_version v ON v.id_version=d.id_version_activa AND v.id_documento=d.id_documento
                WHERE d.id_expediente=? AND d.drive_file_id=? AND e.sincronizacion_completa=TRUE AND e.sincronizacion_incompleta=FALSE
                  AND d.id_sincronizacion_actual=e.id_sincronizacion_actual AND d.estado_sincronizacion='PRESENTE' AND d.eliminado=FALSE
                  AND d.texto_truncado=FALSE AND d.estado_ultima_extraccion IN ('EXTRAIDO','OCR_EXTRAIDO')
                  AND d.tamano_drive_extraido IS NOT DISTINCT FROM d.tamano_drive_actual
                  AND d.modified_time_drive_extraido IS NOT DISTINCT FROM d.modified_time_drive_actual)
                """,Boolean.class,expeditionId,fileId);
        Boolean targetExists=jpa.queryForObject("SELECT EXISTS(SELECT 1 FROM expediente_proceso WHERE id_expediente=? AND id_proceso=? AND estado_identificacion='IDENTIFICADO')",Boolean.class,expeditionId,targetProcessId);
        if(!Boolean.TRUE.equals(fileExists)||!Boolean.TRUE.equals(targetExists))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"El documento o proceso no pertenece al expediente indicado.");
        jpa.update("INSERT INTO expediente_asociacion_manual(id_expediente,drive_file_id,id_proceso_destino,id_funcionario_decision) VALUES (?,?,?,?) ON CONFLICT(id_expediente,drive_file_id) DO UPDATE SET id_proceso_destino=EXCLUDED.id_proceso_destino,id_funcionario_decision=EXCLUDED.id_funcionario_decision,fecha_decision=NOW()",expeditionId,fileId,targetProcessId,employeeId);
      }
    }
    private void requireExpeditionOwner(Integer employeeId,long expeditionId){
        Boolean owns=jpa.queryForObject("SELECT EXISTS(SELECT 1 FROM expediente_licitacion WHERE id_expediente=? AND id_funcionario_registro=?)",Boolean.class,expeditionId,employeeId);
        if(!Boolean.TRUE.equals(owns))throw new ResponseStatusException(HttpStatus.NOT_FOUND,"No existe el expediente para este funcionario.");
    }

    private void validateAndStore(UUID runId, Long docPk, ResultadoDocumento source, JsonNode item, String type) {
        if (!item.isObject() || !item.path("campos").isObject()) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "La respuesta estructurada del análisis no es válida.");
        var proposal = mapper.createObjectNode(); proposal.put("tipo", type); proposal.put("sourceFileId", source.id());
        proposal.put("sourceTextHash",sha256(documentText(source)==null?"":documentText(source)));
        proposal.put("sourceFileName", safe(source.nombre())); proposal.set("campos",item.path("campos").deepCopy());
        var docs=proposal.putArray("documentosRelacionados");var doc=docs.addObject();doc.put("driveFileId",source.id());doc.put("nombre",safe(source.nombre()));
        ExistingRecord existing=attachExistingRecord(proposal,type);
        jpa.update("INSERT INTO expediente_propuesta(id_propuesta,id_analisis,tipo,datos,estado_revision,tipo_registro_existente,id_registro_existente) VALUES (?,?,?,CAST(? AS jsonb),'PENDIENTE',?,?)",
                UUID.randomUUID(),runId,type,write(proposal),existing==null?null:existing.type(),existing==null?null:existing.id());
    }

    private ExistingRecord attachExistingRecord(tools.jackson.databind.node.ObjectNode proposal,String type) {
        JsonNode fields=proposal.path("campos");
        String number=proposalValue(fields.path("numeroLicitacionId"));
        String tableType=type;
        if("CONTRATO".equals(type))number=proposalValue(fields.path("numeroContrato"));
        if(number==null||number.isBlank())return null;
        String sql="LICITACION".equals(type)?"""
                SELECT l.id_licitacion,jsonb_build_object('numeroLicitacionId',l.numero_licitacion_id,'nombreLicitacion',l.nombre_licitacion,
                  'estadoLicitacion',e.nombre_estado,'idEstadoLicitacion',l.id_estado_licitacion,'urlExpedienteDigital',l.url_expediente_digital,
                  'fechaPublicacion',l.fecha_publicacion,'fechaCierre',l.fecha_cierre,'fechaAdjudicacion',l.fecha_adjudicacion,
                  'fechaResolucionAdjudicacion',l.fecha_resolucion_adjudicacion,'numeroResolucionAdjudicacion',l.numero_resolucion_adjudicacion,
                  'presupuestoEstimado',l.presupuesto_estimado,'montoAdjudicado',l.monto_adjudicado)::text
                FROM licitacion l JOIN cat_estado_licitacion e USING(id_estado_licitacion) WHERE l.numero_licitacion_id=?
                """:"""
                SELECT c.id_contrato,jsonb_build_object('numeroContrato',c.numero_contrato,'nombreContrato',c.nombre_contrato,
                  'tipoContrato',t.nombre_tipo,'idTipoContrato',c.id_tipo_contrato,'idProveedor',c.id_proveedor,'rutProveedor',p.rut_proveedor,
                  'razonSocialProveedor',p.razon_social,'correoProveedor',p.contacto_email,'fechaInicio',c.fecha_inicio,'fechaTermino',c.fecha_termino,
                  'montoTotal',c.monto_total,'estadoContrato',c.estado_contrato::text,'numeroLicitacionId',l.numero_licitacion_id,
                  'numeroContratoOrigen',o.numero_contrato)::text
                FROM contrato c JOIN cat_tipo_contrato t USING(id_tipo_contrato) JOIN proveedor p USING(id_proveedor)
                LEFT JOIN licitacion l USING(id_licitacion) LEFT JOIN contrato o ON o.id_contrato=c.id_contrato_origen
                WHERE c.numero_contrato=?
                """;
        List<ExistingRecord> found=jpa.query(sql,(rs,n)->new ExistingRecord(rs.getInt(1),readJson(rs.getString(2)),tableType),number);
        if(found.isEmpty())return null;
        ExistingRecord match=found.getFirst();var changes=proposal.putArray("cambios");
        for(var entry:fields.properties()){
            String field=entry.getKey();JsonNode proposed=proposalValueNode(entry.getValue());JsonNode before=match.values().get(field);
            if(proposed==null||proposed.isNull()||before==null||(!before.isNull()&&sameValue(field,before,proposed)))continue;
            if(!hasProposalEvidence(entry.getValue()))continue;
            var change=changes.addObject();change.put("campo",field);change.set("valorAnterior",before);change.set("valorNuevo",proposed);
            change.put("decision","PENDIENTE");change.put("motivo",entry.getValue().path("tipo").asText("DIFERENCIA_DOCUMENTAL"));change.set("evidencia",entry.getValue().path("evidencia"));
        }
        var existing=proposal.putObject("registroExistente");existing.put("tipo",match.type());existing.put("id",match.id());existing.set("valoresAnteriores",match.values());
        existing.put("coincidenciaExacta",changes.isEmpty());
        return match;
    }

    private static boolean sameValue(String field,JsonNode oldValue,JsonNode newValue){
        String oldText=oldValue.isTextual()?oldValue.asText().trim():oldValue.asText();
        String newText=newValue.isTextual()?newValue.asText().trim():newValue.asText();
        if(field.toLowerCase(java.util.Locale.ROOT).contains("monto")||field.toLowerCase(java.util.Locale.ROOT).contains("presupuesto")){
            try{return new java.math.BigDecimal(oldText.replace(",",".")).compareTo(new java.math.BigDecimal(newText.replace(",",".")))==0;}catch(Exception ignored){}
        }
        return oldText.equalsIgnoreCase(newText);
    }
    private static JsonNode proposalValueNode(JsonNode field){
        if(!"IDENTIFICADO".equals(field.path("estado").asText())||field.path("alternativas").size()!=1)return null;
        JsonNode value=field.path("alternativas").get(0).path("valor");return value.isMissingNode()||value.isNull()?null:value;
    }
    private static String proposalValue(JsonNode field){JsonNode value=proposalValueNode(field);return value==null||!value.isValueNode()?null:value.asText();}
    private static boolean hasProposalEvidence(JsonNode field){
        JsonNode alternatives=field.path("alternativas");if(!alternatives.isArray())return false;
        for(JsonNode alternative:alternatives)for(JsonNode evidence:alternative.path("evidencias"))if(!evidence.path("fragmento").asText("").isBlank())return true;
        return false;
    }
    private record ExistingRecord(int id,JsonNode values,String type){}

    private JsonNode approvedValues(JsonNode submitted,JsonNode proposal,UUID proposalId,String existingType,Integer existingId,Integer reviewer){
        if(submitted==null||!submitted.isObject())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"La propuesta no contiene valores válidos.");
        JsonNode changes=proposal.path("cambios");if(existingId==null||!changes.isArray()||changes.isEmpty())return submitted;
        if(existingType==null)throw new ResponseStatusException(HttpStatus.CONFLICT,"Falta la referencia persistida al registro que se actualizará.");
        var accepted=submitted.deepCopy();JsonNode previous=officialValues(existingType,existingId);
        for(JsonNode change:changes){
            String field=change.path("campo").asText();String decision=change.path("decision").asText("PENDIENTE");
            if(!List.of("ACEPTADA","CORREGIDA","DESCARTADA").contains(decision))throw new ResponseStatusException(HttpStatus.CONFLICT,"Decide cada cambio de campo antes de confirmar.");
            if(!field.matches("[A-Za-z][A-Za-z0-9]{0,59}"))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"El cambio contiene un nombre de campo inválido.");
            var object=(tools.jackson.databind.node.ObjectNode)accepted;
            JsonNode before=previous.get(field);JsonNode finalValue=object.get(field);
            if("DESCARTADA".equals(decision)){object.set(field,before==null?mapper.nullNode():before);finalValue=object.get(field);}
            if(finalValue==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Falta el valor revisado para el campo "+field+".");
            jpa.update("INSERT INTO expediente_cambio_campo(id_propuesta,tipo_registro,id_registro,campo,valor_anterior,valor_final,decision,evidencia,id_funcionario_decision) VALUES (?,?,?,?,CAST(? AS jsonb),CAST(? AS jsonb),?,CAST(? AS jsonb),?)",
                    proposalId,existingType,existingId,field,before==null?"null":write(before),write(finalValue),decision,
                    change.path("evidencia").isMissingNode()?"null":write(change.path("evidencia")),reviewer);
        }
        return accepted;
    }

    private JsonNode officialValues(String type,Integer id){
        String sql="LICITACION".equals(type)?"""
                SELECT jsonb_build_object('numeroLicitacionId',l.numero_licitacion_id,'nombreLicitacion',l.nombre_licitacion,
                  'estadoLicitacion',e.nombre_estado,'idEstadoLicitacion',l.id_estado_licitacion,'urlExpedienteDigital',l.url_expediente_digital,
                  'fechaPublicacion',l.fecha_publicacion,'fechaCierre',l.fecha_cierre,'fechaAdjudicacion',l.fecha_adjudicacion,
                  'fechaResolucionAdjudicacion',l.fecha_resolucion_adjudicacion,'numeroResolucionAdjudicacion',l.numero_resolucion_adjudicacion,
                  'presupuestoEstimado',l.presupuesto_estimado,'montoAdjudicado',l.monto_adjudicado)::text
                FROM licitacion l JOIN cat_estado_licitacion e USING(id_estado_licitacion) WHERE l.id_licitacion=? FOR UPDATE OF l
                """:"""
                SELECT jsonb_build_object('numeroContrato',c.numero_contrato,'nombreContrato',c.nombre_contrato,
                  'tipoContrato',t.nombre_tipo,'idTipoContrato',c.id_tipo_contrato,'idProveedor',c.id_proveedor,'rutProveedor',p.rut_proveedor,
                  'razonSocialProveedor',p.razon_social,'correoProveedor',p.contacto_email,'fechaInicio',c.fecha_inicio,'fechaTermino',c.fecha_termino,
                  'montoTotal',c.monto_total,'estadoContrato',c.estado_contrato::text,'numeroLicitacionId',l.numero_licitacion_id,
                  'numeroContratoOrigen',o.numero_contrato)::text
                FROM contrato c JOIN cat_tipo_contrato t USING(id_tipo_contrato) JOIN proveedor p USING(id_proveedor)
                LEFT JOIN licitacion l USING(id_licitacion) LEFT JOIN contrato o ON o.id_contrato=c.id_contrato_origen
                WHERE c.id_contrato=? FOR UPDATE OF c
                """;
        List<JsonNode> values=jpa.query(sql,(rs,n)->readJson(rs.getString(1)),id);
        if(values.isEmpty())throw new ResponseStatusException(HttpStatus.CONFLICT,"El registro confirmado ya no existe; revisa la propuesta antes de continuar.");
        return values.getFirst();
    }

    private String write(JsonNode node){try{return mapper.writeValueAsString(node);}catch(Exception e){throw new IllegalStateException(e);}}
    private JsonNode emptyAnalysisState(){var state=mapper.createObjectNode();state.putNull("licitacion");state.putArray("contratos");return state;}
    private JsonNode readJson(String json){try{return mapper.readTree(json);}catch(Exception e){throw new IllegalStateException(e);}}
    private static String documentText(ResultadoDocumento d){
        if(d.texto()!=null&&!d.texto().isBlank()) return d.texto();
        if(d.paginas()==null||d.paginas().isEmpty())return null;
        StringBuilder b=new StringBuilder(); for(var p:d.paginas()) if(p.texto()!=null&&!p.texto().isBlank())b.append("\n[Página ").append(p.pagina()).append("]\n").append(p.texto());
        return b.isEmpty()?null:b.toString();
    }
    private static String sha256(String text){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}}
    private static Instant instant(Instant timestamp){return timestamp;}
    private static Long parseLong(String value){try{return value==null?null:Long.valueOf(value);}catch(NumberFormatException e){return null;}}
    private static String safe(String value){return value==null?"(sin nombre)":value.substring(0,Math.min(500,value.length()));}

    public record AnalysisStarted(UUID analysisId,String estado,int documentosProcesados,int documentosNuevos,int documentosModificados,int documentosSinCambios,int documentosEliminados,int documentosConError){}
    public record AnalysisProgress(UUID analysisId,String estado,int documentosProcesados,int documentosCompletados,
            String documentoActual,int documentosNuevos,int documentosModificados,int documentosSinCambios,int documentosEliminados,int documentosConError,
            String etapaActual,String documentoDriveActual,int documentosDisponibles,int documentosSeleccionados,int documentosPospuestos,
            int documentosRelevanciaDesconocida,int documentosAnalizados,String cobertura,java.time.Instant checkpointActualizadoEn,
            int fragmentosCheckpoint,Integer ultimaInteraccionSecuencia,String ultimaInteraccionEstado,java.time.Instant ultimaInteraccionEn,
            JsonNode grupoActual,java.time.Instant cuotaEsperaHasta,String cuotaDimension,boolean cuotaEsperaDesconocida){
        public AnalysisProgress(UUID analysisId,String estado,int documentosProcesados,int documentosCompletados,String documentoActual,
                int documentosNuevos,int documentosModificados,int documentosSinCambios,int documentosEliminados,int documentosConError){
            this(analysisId,estado,documentosProcesados,documentosCompletados,documentoActual,documentosNuevos,documentosModificados,documentosSinCambios,
                    documentosEliminados,documentosConError,null,null,0,0,0,0,0,null,null,0,null,null,null,null,null,null,false);
        }
        public AnalysisProgress(UUID analysisId,String estado,int documentosProcesados,int documentosCompletados,String documentoActual,
                int documentosNuevos,int documentosModificados,int documentosSinCambios,int documentosEliminados,int documentosConError,
                String etapaActual,String documentoDriveActual,int documentosDisponibles,int documentosSeleccionados,int documentosPospuestos,
                int documentosRelevanciaDesconocida,int documentosAnalizados,String cobertura){
            this(analysisId,estado,documentosProcesados,documentosCompletados,documentoActual,documentosNuevos,documentosModificados,documentosSinCambios,documentosEliminados,documentosConError,
                    etapaActual,documentoDriveActual,documentosDisponibles,documentosSeleccionados,documentosPospuestos,documentosRelevanciaDesconocida,documentosAnalizados,cobertura,null,0,null,null,null,null,null,null,false);
        }
    }

    public AnalysisProgress status(Integer employeeId, UUID runId) {
        requireRunOwner(employeeId,runId);
        return jpa.queryForObject("""
                SELECT a.estado,a.documentos_totales,a.documentos_completados,a.documento_actual,a.documentos_nuevos,a.documentos_modificados,a.documentos_sin_cambios,a.documentos_eliminados,a.documentos_con_error,
                    c.etapa_actual,c.documento_drive_actual,
                    CASE WHEN EXISTS(SELECT 1 FROM expediente_analisis_catalogo_documento m WHERE m.id_analisis=a.id_analisis AND m.enviado_a_groq=TRUE)
                         THEN (SELECT COUNT(*) FROM expediente_analisis_catalogo_documento m WHERE m.id_analisis=a.id_analisis AND m.enviado_a_groq=TRUE)
                         ELSE (SELECT COUNT(*) FROM expediente_analisis_seleccion_documento s WHERE s.id_analisis=a.id_analisis) END,
                    (SELECT COUNT(*) FROM expediente_analisis_seleccion_documento s WHERE s.id_analisis=a.id_analisis AND s.clasificacion='SELECCIONADO'),
                    (SELECT COUNT(*) FROM expediente_analisis_seleccion_documento s WHERE s.id_analisis=a.id_analisis AND s.clasificacion='POSPUESTO'),
                    (SELECT COUNT(*) FROM expediente_analisis_seleccion_documento s WHERE s.id_analisis=a.id_analisis AND s.clasificacion='RELEVANCIA_DESCONOCIDA'),
                    (SELECT COUNT(*) FROM expediente_analisis_seleccion_documento s WHERE s.id_analisis=a.id_analisis AND s.estado_analisis='COMPLETADO'),
                    CASE
                        WHEN c.etapa_actual='SELECCION_INICIAL' THEN 'PENDIENTE'
                        WHEN NOT EXISTS(SELECT 1 FROM expediente_analisis_seleccion_documento s WHERE s.id_analisis=a.id_analisis)
                             AND a.estado NOT IN ('COMPLETADO','SIN_CAMBIOS') THEN 'PENDIENTE'
                        WHEN a.documentos_con_error>0 OR EXISTS(SELECT 1 FROM expediente_analisis_seleccion_documento s WHERE s.id_analisis=a.id_analisis AND s.clasificacion<>'SELECCIONADO') THEN 'PARCIAL'
                        ELSE 'COMPLETA'
                     END,
                    c.checkpoint_actualizado_en,(SELECT COUNT(*) FROM jsonb_object_keys(COALESCE(c.hashes_documentos_procesados,'{}'::jsonb))),
                    (SELECT MAX(i.secuencia) FROM expediente_analisis_interaccion i WHERE i.id_analisis=a.id_analisis),
                    (SELECT i.estado FROM expediente_analisis_interaccion i WHERE i.id_analisis=a.id_analisis ORDER BY i.secuencia DESC LIMIT 1),
                    (SELECT i.fecha_inicio FROM expediente_analisis_interaccion i WHERE i.id_analisis=a.id_analisis ORDER BY i.secuencia DESC LIMIT 1),
                    c.grupo_actual::text,c.cuota_espera_hasta,c.cuota_dimension,c.cuota_espera_desconocida
                FROM expediente_analisis a LEFT JOIN expediente_analisis_contexto c USING(id_analisis) WHERE a.id_analisis=?
                """,
                (rs,n)->new AnalysisProgress(runId,rs.getString(1),rs.getInt(2),rs.getInt(3),rs.getString(4),rs.getInt(5),rs.getInt(6),rs.getInt(7),rs.getInt(8),rs.getInt(9),
                        rs.getString(10),rs.getString(11),rs.getInt(12),rs.getInt(13),rs.getInt(14),rs.getInt(15),rs.getInt(16),rs.getString(17),
                        instant(rs.getInstant(18)),rs.getInt(19),(Integer)rs.getObject(20),rs.getString(21),instant(rs.getInstant(22)),rs.getString(23)==null?mapper.createArrayNode():readJson(rs.getString(23)),
                        instant(rs.getInstant(24)),rs.getString(25),rs.getBoolean(26)),runId);
    }

    public List<JsonNode> proposals(Integer employeeId, UUID runId) {
        requireRunOwner(employeeId, runId);
        return jpa.query("SELECT id_propuesta::text,tipo,estado_revision,datos::text,datos_revision::text FROM expediente_propuesta WHERE id_analisis=? AND (es_consolidada=TRUE OR id_proceso IS NULL AND NOT EXISTS(SELECT 1 FROM expediente_propuesta c WHERE c.id_analisis=expediente_propuesta.id_analisis AND c.es_consolidada=TRUE)) ORDER BY tipo,id_propuesta",
                (rs,n)->{var o=mapper.createObjectNode();o.put("id",rs.getString(1));o.put("tipo",rs.getString(2));o.put("estadoRevision",rs.getString(3));o.set("datos",readJson(rs.getString(4)));String reviewed=rs.getString(5);if(reviewed!=null)o.set("datosRevision",readJson(reviewed));return o;},runId);
    }

    public JsonNode aiResult(Integer employeeId,UUID runId){
        requireRunOwner(employeeId,runId);
        List<String> saved=jpa.query("SELECT resultado::text FROM expediente_analisis_resultado_ia WHERE id_analisis=?",(rs,n)->rs.getString(1),runId);
        var out=mapper.createObjectNode();
        if(!saved.isEmpty()){out.put("estado","INMUTABLE");out.set("resultado",readJson(saved.getFirst()));return out;}
        out.put("estado","HISTORICO_SIN_SNAPSHOT");var result=mapper.createObjectNode();var rows=result.putArray("propuestas");
        jpa.query("SELECT id_propuesta::text,tipo,id_proceso,datos::text FROM expediente_propuesta WHERE id_analisis=? AND es_consolidada=TRUE ORDER BY tipo,id_proceso,id_propuesta",
                (rs,n)->{var row=rows.addObject();row.put("id",rs.getString(1));row.put("tipo",rs.getString(2));Object process=rs.getObject(3);if(process!=null)row.put("idProceso",((Number)process).longValue());row.set("datos",readJson(rs.getString(4)));return null;},runId);
        out.set("resultado",result);return out;
    }

    public JsonNode compareAnalyses(Integer employeeId,UUID olderId,UUID newerId){
        requireRunOwner(employeeId,olderId);requireRunOwner(employeeId,newerId);
        Boolean sameFolder=jpa.queryForObject("SELECT (a.id_expediente=b.id_expediente) FROM expediente_analisis a CROSS JOIN expediente_analisis b WHERE a.id_analisis=? AND b.id_analisis=?",Boolean.class,olderId,newerId);
        if(!Boolean.TRUE.equals(sameFolder))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Los análisis deben pertenecer a la misma carpeta.");
        Map<String,JsonNode> older=snapshotMap(olderId),newer=snapshotMap(newerId);var out=mapper.createObjectNode();out.put("analisisAnterior",olderId.toString());out.put("analisisActual",newerId.toString());
        var added=out.putArray("nuevas");var changed=out.putArray("modificadas");var unchanged=out.putArray("sinCambios");var disappeared=out.putArray("yaNoAparecen");var unmatched=out.putArray("sinIdentidadEstable");
        for(var entry:newer.entrySet()){JsonNode previous=older.get(entry.getKey());if(previous==null){if(entry.getKey().contains(":AMB:"))unmatched.add(entry.getValue());else added.add(entry.getValue());}else if(previous.equals(entry.getValue()))unchanged.add(entry.getValue());else changed.add(objectWithComparison(entry.getKey(),previous,entry.getValue()));}
        for(var entry:older.entrySet())if(!newer.containsKey(entry.getKey())){if(entry.getKey().contains(":AMB:"))unmatched.add(entry.getValue());else disappeared.add(entry.getValue());}
        return out;
    }

    private Map<String,JsonNode> snapshotMap(UUID runId){
        List<String> stored=jpa.query("SELECT resultado::text FROM expediente_analisis_resultado_ia WHERE id_analisis=?",(rs,n)->rs.getString(1),runId);
        JsonNode result;
        if(!stored.isEmpty())result=readJson(stored.getFirst());else{var array=mapper.createArrayNode();jpa.query("SELECT id_propuesta::text,tipo,id_proceso,datos::text FROM expediente_propuesta WHERE id_analisis=? AND es_consolidada=TRUE",(rs,n)->{var row=array.addObject();row.put("id",rs.getString(1));row.put("tipo",rs.getString(2));Object process=rs.getObject(3);if(process!=null)row.put("idProceso",((Number)process).longValue());row.set("datos",readJson(rs.getString(4)));return null;},runId);result=mapper.createObjectNode().set("propuestas",array);}
        Map<String,JsonNode> values=new java.util.LinkedHashMap<>();for(JsonNode proposal:result.path("propuestas")){String key=proposal.path("tipo").asText()+":"+(proposal.path("idProceso").isNumber()?proposal.path("idProceso").asText():"AMB:"+proposal.path("id").asText());values.put(key,proposal.path("datos").deepCopy());}return values;
    }
    private JsonNode objectWithComparison(String key,JsonNode before,JsonNode after){var value=mapper.createObjectNode();value.put("clave",key);value.set("anterior",before);value.set("actual",after);return value;}

    public List<JsonNode> changeHistory(Integer employeeId,UUID proposalId){
        Boolean owns=jpa.queryForObject("SELECT EXISTS(SELECT 1 FROM expediente_propuesta p JOIN expediente_analisis a USING(id_analisis) JOIN expediente_licitacion e USING(id_expediente) WHERE p.id_propuesta=? AND e.id_funcionario_registro=?)",Boolean.class,proposalId,employeeId);
        if(!Boolean.TRUE.equals(owns))throw new ResponseStatusException(HttpStatus.NOT_FOUND,"No existe la propuesta para este funcionario.");
        return jpa.query("SELECT tipo_registro,id_registro,campo,valor_anterior::text,valor_final::text,decision,evidencia::text,fecha_decision FROM expediente_cambio_campo WHERE id_propuesta=? ORDER BY fecha_decision,id_cambio",
                (rs,n)->{var row=mapper.createObjectNode();row.put("tipoRegistro",rs.getString(1));row.put("registroId",rs.getInt(2));row.put("campo",rs.getString(3));row.set("valorAnterior",readJson(rs.getString(4)));row.set("valorFinal",readJson(rs.getString(5)));row.put("decision",rs.getString(6));var ev=rs.getString(7);if(ev!=null)row.set("evidencia",readJson(ev));var date=rs.getInstant(8);if(date!=null)row.put("fechaDecision",date.toString());return row;},proposalId);
    }

    public JsonNode review(Integer employeeId, UUID proposalId, String action, JsonNode data) {
        if (!List.of("ACEPTADA","CORREGIDA","DESCARTADA").contains(action)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Decisión de revisión no válida.");
        String current = jpa.query("SELECT CASE WHEN p.es_consolidada THEN p.estado_revision ELSE NULL END FROM expediente_propuesta p JOIN expediente_analisis a USING(id_analisis) JOIN expediente_licitacion e USING(id_expediente) WHERE p.id_propuesta=? AND e.id_funcionario_registro=?",
                rs->rs.next()?rs.getString(1):null,proposalId,employeeId);
        if(current==null)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"No existe la propuesta para este funcionario.");
        if("CONFIRMADA".equals(current))throw new ResponseStatusException(HttpStatus.CONFLICT,"La propuesta ya fue confirmada.");
        String json=data==null?null:write(data);
        jpa.update("UPDATE expediente_propuesta p SET estado_revision=?,datos_revision=COALESCE(CAST(? AS jsonb),p.datos_revision),fecha_revision=NOW(),id_funcionario_revision=? WHERE id_propuesta=?",
                action,json,employeeId,proposalId);
        return jpa.queryForObject("SELECT jsonb_build_object('datos',datos,'datosRevision',datos_revision)::text FROM expediente_propuesta WHERE id_propuesta=?",(rs,n)->readJson(rs.getString(1)),proposalId);
    }

    private void requireRunOwner(Integer employeeId, UUID runId) {
        Boolean exists=jpa.queryForObject("SELECT EXISTS(SELECT 1 FROM expediente_analisis a JOIN expediente_licitacion e USING(id_expediente) WHERE a.id_analisis=? AND e.id_funcionario_registro=?)",Boolean.class,runId,employeeId);
        if(!Boolean.TRUE.equals(exists))throw new ResponseStatusException(HttpStatus.NOT_FOUND,"No existe el análisis para este funcionario.");
    }

    public List<JsonNode> expedientes(Integer employeeId) {
        return jpa.query("""
                SELECT e.id_expediente,e.drive_folder_id,e.url_expediente,e.nombre,e.estado,e.fecha_primera_deteccion,e.ultimo_analisis,e.ultima_sincronizacion,
                  e.sincronizacion_completa,e.sincronizacion_incompleta,
                  (SELECT count(*) FROM expediente_documento d WHERE d.id_expediente=e.id_expediente AND d.estado_sincronizacion='PRESENTE' AND d.eliminado=FALSE) documentos_presentes,
                  EXISTS(SELECT 1 FROM expediente_documento d WHERE d.id_expediente=e.id_expediente AND d.estado_sincronizacion='PRESENTE' AND d.eliminado=FALSE AND (d.estado_ultima_extraccion IS NULL OR d.estado_ultima_extraccion NOT IN ('EXTRAIDO','OCR_EXTRAIDO') OR d.texto_truncado)) extraccion_con_error,
                  (SELECT a.estado FROM expediente_analisis a WHERE a.id_expediente=e.id_expediente ORDER BY a.fecha_inicio DESC LIMIT 1) ultimo_estado_analisis,
                  EXISTS(SELECT 1 FROM expediente_documento d WHERE d.id_expediente=e.id_expediente AND d.estado_sincronizacion='PRESENTE' AND d.eliminado=FALSE AND d.sha256_analizado IS DISTINCT FROM d.sha256_contenido) analisis_desactualizado,
                  (SELECT count(*) FROM licitacion l WHERE l.id_expediente_origen=e.id_expediente) licitaciones_oficiales,
                  (SELECT count(*) FROM contrato c WHERE c.id_expediente_origen=e.id_expediente) contratos_oficiales
                FROM expediente_licitacion e WHERE e.id_funcionario_registro=? ORDER BY e.ultima_sincronizacion DESC NULLS LAST
                """,(rs,n)->{
                    var o=mapper.createObjectNode();long id=rs.getLong("id_expediente");o.put("id",id);o.put("driveFolderId",rs.getString("drive_folder_id"));o.put("url",rs.getString("url_expediente"));o.put("nombre",rs.getString("nombre"));o.put("estado",rs.getString("estado"));
                    var first=rs.getInstant("fecha_primera_deteccion");if(first!=null)o.put("primeraDeteccion",first.toString());var last=rs.getInstant("ultimo_analisis");if(last!=null)o.put("ultimoAnalisis",last.toString());var sync=rs.getInstant("ultima_sincronizacion");if(sync!=null)o.put("ultimaSincronizacion",sync.toString());
                    long docs=rs.getLong("documentos_presentes");boolean complete=rs.getBoolean("sincronizacion_completa"),incomplete=rs.getBoolean("sincronizacion_incompleta"),extractError=rs.getBoolean("extraccion_con_error");
                    String extraction=sync==null?"SIN_EXTRAER":!complete?(incomplete&&docs>0?"PARCIAL":"ACTUALIZACION_PENDIENTE"):extractError?"PARCIAL":"COMPLETA";
                    o.put("estadoExtraccion",extraction);o.put("documentosPresentes",docs);
                    String analysis=rs.getString("ultimo_estado_analisis");if(analysis==null)analysis="SIN_ANALISIS";else if(Boolean.TRUE.equals(rs.getObject("analisis_desactualizado"))||last!=null&&sync!=null&&last.isBefore(sync))analysis="DESACTUALIZADO";else if("COMPLETADO_CON_ERRORES".equals(analysis))analysis="CON_ERRORES";
                    o.put("estadoAnalisis",analysis);int tenders=rs.getInt("licitaciones_oficiales"),contracts=rs.getInt("contratos_oficiales");o.put("licitacionesOficiales",tenders);o.put("contratosOficiales",contracts);o.put("estadoRegistroOficial",tenders+contracts==0?"SIN_REGISTROS":"REGISTRADO");return o;
                },employeeId);
    }

    public List<JsonNode> history(Integer employeeId, long expedienteId) {
        Boolean owns=jpa.queryForObject("SELECT EXISTS(SELECT 1 FROM expediente_licitacion WHERE id_expediente=? AND id_funcionario_registro=?)",Boolean.class,expedienteId,employeeId);
        if(!Boolean.TRUE.equals(owns))throw new ResponseStatusException(HttpStatus.NOT_FOUND,"No existe el expediente para este funcionario.");
        return jpa.query("SELECT a.id_analisis::text,a.estado,a.proveedor_ia,a.modelo_ia,a.fecha_inicio,a.fecha_fin,a.documentos_nuevos,a.documentos_modificados,a.documentos_sin_cambios,a.documentos_eliminados,(SELECT count(*) FROM expediente_analisis_error er WHERE er.id_analisis=a.id_analisis) FROM expediente_analisis a WHERE a.id_expediente=? ORDER BY a.fecha_inicio DESC",
                (rs,n)->{var o=mapper.createObjectNode();o.put("id",rs.getString(1));o.put("estado",rs.getString(2));o.put("proveedor",rs.getString(3));o.put("modelo",rs.getString(4));o.put("iniciado",rs.getInstant(5).toString());var end=rs.getInstant(6);if(end!=null)o.put("finalizado",end.toString());o.put("nuevos",rs.getInt(7));o.put("modificados",rs.getInt(8));o.put("sinCambios",rs.getInt(9));o.put("eliminados",rs.getInt(10));o.put("errores",rs.getInt(11));return o;},expedienteId);
    }

    public List<JsonNode> confirm(Integer employeeId, UUID runId, List<ConfirmItem> items) {
        if(items==null||items.isEmpty()||items.size()>20)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Selecciona al menos una propuesta (máximo 20 por confirmación).");
        requireRunOwner(employeeId,runId);
        return transactions.execute(status->{
            List<JsonNode> created=new ArrayList<>();
            for(ConfirmItem item:items){
                UUID proposalId;try{proposalId=UUID.fromString(item.proposalId());}catch(Exception e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Identificador de propuesta inválido.");}
                var rows=jpa.query("SELECT p.tipo,p.estado_revision,e.url_expediente,e.id_expediente,p.tipo_registro_existente,p.id_registro_existente,COALESCE(p.datos_revision,p.datos)::text FROM expediente_propuesta p JOIN expediente_analisis a USING(id_analisis) JOIN expediente_licitacion e USING(id_expediente) WHERE p.id_propuesta=? AND p.id_analisis=? AND e.id_funcionario_registro=? AND p.es_consolidada=TRUE FOR UPDATE OF p",
                        (rs,n)->new Object[]{rs.getString(1),rs.getString(2),rs.getString(3),rs.getLong(4),rs.getString(5),(Integer)rs.getObject(6),readJson(rs.getString(7))},proposalId,runId,employeeId);
                if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"No existe la propuesta para este análisis.");
                String type=(String)rows.getFirst()[0], review=(String)rows.getFirst()[1], url=(String)rows.getFirst()[2];
                long folderPk=(Long)rows.getFirst()[3];
                String existingType=(String)rows.getFirst()[4];Integer existingId=(Integer)rows.getFirst()[5];JsonNode proposalData=(JsonNode)rows.getFirst()[6];
                if(!List.of("ACEPTADA","CORREGIDA").contains(review))throw new ResponseStatusException(HttpStatus.CONFLICT,"Acepta o corrige la propuesta antes de confirmar.");
                Integer createdId;
                if("LICITACION".equals(type)){
                    var values=approvedValues(item.licitacion(),proposalData,proposalId,existingType,existingId,employeeId);
                    LicitacionRequest x=licitacionRequest(values);if(x==null||item.contrato()!=null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Completa los datos de la licitación.");
                    if(existingId!=null){
                        if(!"LICITACION".equals(existingType))throw new ResponseStatusException(HttpStatus.CONFLICT,"La propuesta tiene un tipo de registro existente incompatible.");
                        if(!proposalData.path("cambios").isArray()||proposalData.path("cambios").isEmpty()){createdId=existingId;}
                        else {createdId=existingId;modulo3.editarLicitacion(existingId,new LicitacionRequest(x.numeroLicitacionId(),x.nombreLicitacion(),x.idEstadoLicitacion(),url,x.fechaPublicacion(),x.fechaCierre(),x.fechaAdjudicacion(),x.fechaResolucionAdjudicacion(),x.numeroResolucionAdjudicacion(),x.presupuestoEstimado(),x.montoAdjudicado()));}
                    }else{
                        if(Boolean.TRUE.equals(jpa.queryForObject("SELECT EXISTS(SELECT 1 FROM licitacion WHERE numero_licitacion_id=?)",Boolean.class,x.numeroLicitacionId())))throw new ResponseStatusException(HttpStatus.CONFLICT,"Ya existe una licitación coincidente sin una propuesta de cambio revisada.");
                        createdId=modulo3.crearLicitacion(new LicitacionRequest(x.numeroLicitacionId(),x.nombreLicitacion(),x.idEstadoLicitacion(),url,x.fechaPublicacion(),x.fechaCierre(),x.fechaAdjudicacion(),x.fechaResolucionAdjudicacion(),x.numeroResolucionAdjudicacion(),x.presupuestoEstimado(),x.montoAdjudicado())).id();
                        jpa.update("UPDATE licitacion SET id_expediente_origen=? WHERE id_licitacion=?",folderPk,createdId);
                    }
                }else{
                    var values=approvedValues(item.contrato(),proposalData,proposalId,existingType,existingId,employeeId);
                    ContratoRequest x=contratoRequest(values);if(x==null||item.licitacion()!=null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Completa los datos del contrato.");
                    if(existingId!=null){
                        if(!"CONTRATO".equals(existingType))throw new ResponseStatusException(HttpStatus.CONFLICT,"La propuesta tiene un tipo de registro existente incompatible.");
                        if(!proposalData.path("cambios").isArray()||proposalData.path("cambios").isEmpty())createdId=existingId;
                        else{createdId=existingId;modulo3.editarContrato(existingId,x);}
                    }else{
                        if(Boolean.TRUE.equals(jpa.queryForObject("SELECT EXISTS(SELECT 1 FROM contrato WHERE numero_contrato=?)",Boolean.class,x.numeroContrato())))throw new ResponseStatusException(HttpStatus.CONFLICT,"Ya existe un contrato coincidente sin una propuesta de cambio revisada.");
                        createdId=modulo3.crearContrato(x).id();
                        jpa.update("UPDATE contrato SET id_expediente_origen=?,url_expediente_digital=? WHERE id_contrato=?",folderPk,url,createdId);
                    }
                }
                jpa.update("UPDATE expediente_propuesta SET estado_revision='CONFIRMADA',id_registro_confirmado=?,fecha_revision=NOW(),id_funcionario_revision=? WHERE id_propuesta=?",createdId,employeeId,proposalId);
                var out=mapper.createObjectNode();out.put("propuestaId",proposalId.toString());out.put("tipo",type);out.put("registroId",createdId);created.add(out);
            }
            return created;
        });
    }

    public record ConfirmItem(String proposalId,JsonNode licitacion,JsonNode contrato){}

    private LicitacionRequest licitacionRequest(JsonNode x){
        if(x==null||!x.isObject())return null;
        Integer status=intValue(x,"idEstadoLicitacion");
        if(status==null){String name=stringValue(x,"estadoLicitacion");if(name!=null)status=jpa.query("SELECT id_estado_licitacion FROM cat_estado_licitacion WHERE lower(trim(nombre_estado))=lower(trim(?))",rs->rs.next()?rs.getInt(1):null,name);}
        return new LicitacionRequest(stringValue(x,"numeroLicitacionId"),stringValue(x,"nombreLicitacion"),status,
                stringValue(x,"urlExpedienteDigital"),dateValue(x,"fechaPublicacion"),dateValue(x,"fechaCierre"),dateValue(x,"fechaAdjudicacion"),
                dateValue(x,"fechaResolucionAdjudicacion"),stringValue(x,"numeroResolucionAdjudicacion"),decimalValue(x,"presupuestoEstimado"),decimalValue(x,"montoAdjudicado"));
    }
    private ContratoRequest contratoRequest(JsonNode x){
        if(x==null||!x.isObject())return null;
        Integer type=intValue(x,"idTipoContrato");if(type==null){String name=stringValue(x,"tipoContrato");if(name!=null)type=jpa.query("SELECT id_tipo_contrato FROM cat_tipo_contrato WHERE activo AND lower(trim(nombre_tipo))=lower(trim(?))",rs->rs.next()?rs.getInt(1):null,name);}
        Integer provider=intValue(x,"idProveedor");if(provider==null){String rut=stringValue(x,"rutProveedor");String company=stringValue(x,"razonSocialProveedor");
            if(rut!=null&&company!=null&&!company.isBlank())provider=resolveSupplier(rut,company,stringValue(x,"correoProveedor"));}
        Integer licitation=intValue(x,"idLicitacion");if(licitation==null){String no=stringValue(x,"numeroLicitacionId");if(no!=null&&!no.isBlank())licitation=jpa.query("SELECT id_licitacion FROM licitacion WHERE numero_licitacion_id=?",rs->rs.next()?rs.getInt(1):null,no);}
        Integer origin=intValue(x,"idContratoOrigen");if(origin==null){String no=stringValue(x,"numeroContratoOrigen");if(no!=null&&!no.isBlank())origin=jpa.query("SELECT id_contrato FROM contrato WHERE numero_contrato=?",rs->rs.next()?rs.getInt(1):null,no);}
        return new ContratoRequest(stringValue(x,"numeroContrato"),stringValue(x,"nombreContrato"),type,provider,decimalValue(x,"montoTotal"),
                dateValue(x,"fechaInicio"),dateValue(x,"fechaTermino"),licitation,origin,boolValue(x,"permiteRenovacion"),intValue(x,"diasAlertaContrato"),stringValue(x,"estadoContrato"));
    }
    private Integer resolveSupplier(String rut,String company,String email){
        String normalized=rut.replaceAll("[.\\s]","").toUpperCase(java.util.Locale.ROOT);
        if(!validRut(normalized))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Corrige el RUT del proveedor antes de confirmar.");
        List<Integer> found=jpa.query("SELECT id_proveedor FROM proveedor WHERE regexp_replace(upper(btrim(rut_proveedor)), '[.[:space:]]', '', 'g')=?",(rs,n)->rs.getInt(1),normalized);
        if(!found.isEmpty())return found.getFirst();
        return jpa.queryForObject("INSERT INTO proveedor(rut_proveedor,razon_social,contacto_email) VALUES (?,?,?) RETURNING id_proveedor",Integer.class,normalized,company.trim(),email);
    }
    private static boolean validRut(String rut){if(rut==null||!rut.matches("[0-9]{7,8}[0-9K]"))return false;int sum=0,mul=2;for(int i=rut.length()-2;i>=0;i--){sum+=(rut.charAt(i)-'0')*mul;mul=mul==7?2:mul+1;}int mod=11-sum%11;char dv=mod==11?'0':mod==10?'K':(char)('0'+mod);return rut.charAt(rut.length()-1)==dv;}
    private static String stringValue(JsonNode x,String key){JsonNode v=x.get(key);return v==null||v.isNull()?null:v.isValueNode()?v.asText():null;}
    private static Integer intValue(JsonNode x,String key){try{String v=stringValue(x,key);return v==null||v.isBlank()?null:Integer.valueOf(v);}catch(Exception e){return null;}}
    private static java.math.BigDecimal decimalValue(JsonNode x,String key){try{String v=stringValue(x,key);return v==null||v.isBlank()?null:new java.math.BigDecimal(v.replace(",","."));}catch(Exception e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Corrige los montos para usar valores numéricos.");}}
    private static java.time.LocalDate dateValue(JsonNode x,String key){try{String v=stringValue(x,key);return v==null||v.isBlank()?null:java.time.LocalDate.parse(v);}catch(Exception e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Corrige las fechas para usar formato AAAA-MM-DD.");}}
    private static Boolean boolValue(JsonNode x,String key){JsonNode v=x.get(key);return v==null||v.isNull()?Boolean.FALSE:v.asBoolean(false);}
}
