package cl.gorearaucania.dti.modules.contrato.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.EstadoTrabajo;
import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ResultadoDocumento;
import cl.gorearaucania.dti.modules.contrato.repository.JpaNativeQueryExecutor;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import cl.gorearaucania.dti.common.persistence.JpaQueryExecutor.ResultExtractor;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

class ExpedienteAnalysisIncrementalTest {
    @Test void extractionErrorPreventsAiCallButCompletesPartialConsolidationWithoutAbsenceClaims() throws Exception {
        JpaNativeQueryExecutor jdbc=mock(JpaNativeQueryExecutor.class);var jobs=mock(GoogleDriveProcessingJobService.class);var store=mock(ExpedienteDocumentStore.class);var ai=mock(DocumentAiProvider.class);var mapper=new ObjectMapper();
        when(ai.providerId()).thenReturn("fake");when(ai.modelId()).thenReturn("model");
        var empty=mapper.createObjectNode();empty.putNull("licitacion");empty.putArray("contratos");stubStructuredProvider(ai,mapper,empty);
        String jobId=UUID.randomUUID().toString();UUID syncId=UUID.fromString(jobId);
        when(jobs.status(7,jobId)).thenReturn(new EstadoTrabajo(jobId,"COMPLETADO","folder","Expediente",2,2,0,100,true,false,false,false,"ok","now"));
        var failed=new ResultadoDocumento("bad-file","Scanned.pdf","application/pdf","10","ERROR_OCR",null,1,List.of(),false,"OCR falló",null,"OCR");
        when(jobs.analysisDocuments(7,jobId)).thenReturn(List.of(doc("good-file","Bases.pdf","texto válido"),failed));
        when(jobs.matchesCurrentDriveEntry(eq(7),eq("folder"),eq(syncId),anyString())).thenReturn(true);
        when(store.isCurrentSync(7,"folder",syncId)).thenReturn(true);when(store.claimAnalysis(eq(7),eq("folder"),eq(syncId),any())).thenReturn(true);
        var db=new FakeAnalysisJdbc(jdbc);var service=new ExpedienteAnalysisService(jdbc,jobs,store,ai,mapper,mock(Modulo3Service.class),mock(TransactionTemplate.class),mock(ExpedienteAnalysisErrorStore.class));
        try{
            service.analyze(7,jobId);assertTrue(db.awaitCompletion());
            verify(ai,never()).analyzeConversation(anyList(),any(DocumentAiProvider.AttemptObserver.class));
            verify(jdbc).update(startsWith("DELETE FROM expediente_propuesta WHERE id_analisis=? AND es_consolidada=TRUE"),any(Object[].class));
            verify(jdbc).update(startsWith("INSERT INTO expediente_analisis_resultado_ia"),any(Object[].class));
        }finally{service.stopAnalysisExecutor();}
    }

    @Test void secondUnchangedRunAndRenamePerformZeroAiCalls() throws Exception {
        JpaNativeQueryExecutor jdbc=mock(JpaNativeQueryExecutor.class);
        GoogleDriveProcessingJobService jobs=mock(GoogleDriveProcessingJobService.class);
        ExpedienteDocumentStore store=mock(ExpedienteDocumentStore.class);
        DocumentAiProvider ai=mock(DocumentAiProvider.class);
        var mapper=new ObjectMapper();var response=mapper.createObjectNode();response.putNull("licitacion");response.putArray("contratos");
        when(ai.providerId()).thenReturn("fake");when(ai.modelId()).thenReturn("fake-model");
        stubStructuredProvider(ai,mapper,response);
        when(ai.analyze(anyString(),anyString(),anyString(),anyString())).thenReturn(response);
        when(ai.analyzeConversation(anyList(),any(DocumentAiProvider.AttemptObserver.class))).thenAnswer(i->{var messages=(List<DocumentAiProvider.ConversationMessage>)i.getArgument(0);String prompt=messages.stream().map(DocumentAiProvider.ConversationMessage::content).reduce("",String::concat);return ai.analyze("folder-context","Expediente","text/plain",prompt);});
        String jobId=java.util.UUID.randomUUID().toString();UUID syncId=UUID.fromString(jobId);
        when(jobs.status(7,jobId)).thenReturn(new EstadoTrabajo(jobId,"COMPLETADO","folder","Expediente",1,1,0,100,true,false,false,false,"ok","now"));
        var extracted=new java.util.concurrent.atomic.AtomicReference<>(doc("drive-file-1","Bases.pdf","texto de bases"));
        when(jobs.analysisDocuments(7,jobId)).thenAnswer(i->List.of(extracted.get()));
        when(jobs.matchesCurrentDriveEntry(7,"folder",syncId,"drive-file-1")).thenReturn(true);
        when(store.isCurrentSync(7,"folder",syncId)).thenReturn(true);when(store.claimAnalysis(eq(7),eq("folder"),eq(syncId),any())).thenReturn(true);
        when(store.isCurrentForAnalysis(eq(7),anyLong(),eq(syncId),any(),any(),anyString())).thenReturn(true);
        var db=new FakeAnalysisJdbc(jdbc);
        var errorStore=mock(ExpedienteAnalysisErrorStore.class);var service=new ExpedienteAnalysisService(jdbc,jobs,store,ai,mapper,mock(Modulo3Service.class),mock(TransactionTemplate.class),errorStore);
        try {
            service.analyze(7,jobId);assertTrue(db.awaitCompletion());
            verify(ai).analyzeStructured(anyString(),anyList(),eq(DocumentAiProvider.StructuredOutputContract.SELECTION_CATALOG),any(DocumentAiProvider.AttemptObserver.class));
            verify(ai).analyzeStructured(anyString(),anyList(),eq(DocumentAiProvider.StructuredOutputContract.FOLDER_INCREMENTAL),any(DocumentAiProvider.AttemptObserver.class));
            service.stopAnalysisExecutor();clearInvocations(ai);db.resetCompletion();
            // A fresh service instance shares only the durable JDBC state, as after an application restart.
            service=new ExpedienteAnalysisService(jdbc,jobs,store,ai,mapper,mock(Modulo3Service.class),mock(TransactionTemplate.class),mock(ExpedienteAnalysisErrorStore.class));
            extracted.set(doc("drive-file-1","Bases-renombradas.pdf","texto de bases"));
            service.analyze(7,jobId);assertTrue(db.awaitCompletion());
            verify(ai).analyzeStructured(anyString(),anyList(),eq(DocumentAiProvider.StructuredOutputContract.SELECTION_CATALOG),any(DocumentAiProvider.AttemptObserver.class));
            verify(ai,never()).analyzeStructured(anyString(),anyList(),eq(DocumentAiProvider.StructuredOutputContract.FOLDER_INCREMENTAL),any(DocumentAiProvider.AttemptObserver.class));
        } finally { service.stopAnalysisExecutor(); }
    }

    @Test void onlyNewAndModifiedFilesAreSentToAi() throws Exception {
        JpaNativeQueryExecutor jdbc=mock(JpaNativeQueryExecutor.class);var jobs=mock(GoogleDriveProcessingJobService.class);
        var store=mock(ExpedienteDocumentStore.class);var ai=mock(DocumentAiProvider.class);var mapper=new ObjectMapper();
        var response=mapper.createObjectNode();response.putNull("licitacion");response.putArray("contratos");
        when(ai.providerId()).thenReturn("fake");when(ai.modelId()).thenReturn("model");when(ai.analyze(anyString(),anyString(),anyString(),anyString())).thenReturn(response);
        stubStructuredProvider(ai,mapper,response);
        when(ai.analyzeConversation(anyList(),any(DocumentAiProvider.AttemptObserver.class))).thenAnswer(i->{var messages=(List<DocumentAiProvider.ConversationMessage>)i.getArgument(0);String prompt=messages.stream().map(DocumentAiProvider.ConversationMessage::content).reduce("",String::concat);return ai.analyze("folder-context","Expediente","text/plain",prompt);});
        String jobId=UUID.randomUUID().toString();UUID syncId=UUID.fromString(jobId);
        when(jobs.status(7,jobId)).thenReturn(new EstadoTrabajo(jobId,"COMPLETADO","folder","Expediente",3,3,0,100,true,false,false,false,"ok","now"));
        var docs=new java.util.concurrent.atomic.AtomicReference<>(List.of(doc("stable.txt","texto estable"),doc("changed.txt","versión uno"),doc("changed-2.txt","otra versión uno"),doc("deleted.txt","documento viejo")));
        when(jobs.analysisDocuments(7,jobId)).thenAnswer(i->docs.get());
        when(jobs.matchesCurrentDriveEntry(eq(7),eq("folder"),eq(syncId),anyString())).thenReturn(true);
        when(store.isCurrentSync(7,"folder",syncId)).thenReturn(true);when(store.claimAnalysis(eq(7),eq("folder"),eq(syncId),any())).thenReturn(true);
        when(store.isCurrentForAnalysis(eq(7),anyLong(),eq(syncId),any(),any(),anyString())).thenReturn(true);
        var db=new FakeAnalysisJdbc(jdbc);
        var errorStore=mock(ExpedienteAnalysisErrorStore.class);var service=new ExpedienteAnalysisService(jdbc,jobs,store,ai,mapper,mock(Modulo3Service.class),mock(TransactionTemplate.class),errorStore);
        try {
            service.analyze(7,jobId);assertTrue(db.awaitCompletion());clearInvocations(ai);db.resetCompletion();
            docs.set(List.of(doc("stable.txt","texto estable"),doc("changed.txt","versión dos"),doc("changed-2.txt","otra versión dos"),doc("new.txt","nuevo documento")));
            service.analyze(7,jobId);assertTrue(db.awaitCompletion());
            verify(ai).analyzeStructured(anyString(),anyList(),eq(DocumentAiProvider.StructuredOutputContract.SELECTION_CATALOG),any(DocumentAiProvider.AttemptObserver.class));
            var folderCalls=org.mockito.ArgumentCaptor.forClass(List.class);
            verify(ai,times(3)).analyzeStructured(anyString(),folderCalls.capture(),eq(DocumentAiProvider.StructuredOutputContract.FOLDER_INCREMENTAL),any(DocumentAiProvider.AttemptObserver.class));
            assertTrue(folderCalls.getAllValues().get(0).toString().contains("changed.txt"));assertFalse(folderCalls.getAllValues().get(0).toString().contains("changed-2.txt"));
            assertTrue(folderCalls.getAllValues().get(1).toString().contains("changed-2.txt"));assertFalse(folderCalls.getAllValues().get(1).toString().contains("changed.txt"));
            assertTrue(folderCalls.getAllValues().get(2).toString().contains("new.txt"));assertFalse(folderCalls.getAllValues().get(2).toString().contains("changed.txt"));
        } finally {service.stopAnalysisExecutor();}
    }

    @Test void postponedAndUnknownDocumentsNeverReachSequentialContentCalls() throws Exception {
        JpaNativeQueryExecutor jdbc=mock(JpaNativeQueryExecutor.class);var jobs=mock(GoogleDriveProcessingJobService.class);var store=mock(ExpedienteDocumentStore.class);var ai=mock(DocumentAiProvider.class);var mapper=new ObjectMapper();
        var response=mapper.createObjectNode();response.putNull("licitacion");response.putArray("contratos");when(ai.providerId()).thenReturn("fake");when(ai.modelId()).thenReturn("model");when(ai.analyze(anyString(),anyString(),anyString(),anyString())).thenReturn(response);when(ai.analyzeConversation(anyList(),any(DocumentAiProvider.AttemptObserver.class))).thenReturn(response);stubStructuredProvider(ai,mapper,response);
        String jobId=UUID.randomUUID().toString();UUID syncId=UUID.fromString(jobId);when(jobs.status(7,jobId)).thenReturn(new EstadoTrabajo(jobId,"COMPLETADO","folder","Expediente",3,3,0,100,true,false,false,false,"ok","now"));
        when(jobs.analysisDocuments(7,jobId)).thenReturn(List.of(doc("selected-file","Bases.pdf","SELECTED_BODY"),doc("postponed-file","Lectura.pdf","POSTPONED_BODY"),doc("unknown-file","Anexo.pdf","UNKNOWN_BODY")));
        when(jobs.matchesCurrentDriveEntry(eq(7),eq("folder"),eq(syncId),anyString())).thenReturn(true);when(store.isCurrentSync(7,"folder",syncId)).thenReturn(true);
        when(store.claimAnalysis(eq(7),eq("folder"),eq(syncId),any())).thenReturn(true);when(store.isCurrentForAnalysis(eq(7),anyLong(),eq(syncId),any(),any(),anyString())).thenReturn(true);
        var db=new FakeAnalysisJdbc(jdbc);var service=new ExpedienteAnalysisService(jdbc,jobs,store,ai,mapper,mock(Modulo3Service.class),mock(TransactionTemplate.class),mock(ExpedienteAnalysisErrorStore.class));
        try{
            service.analyze(7,jobId);assertTrue(db.awaitCompletion());
            verify(ai,times(2)).analyzeStructured(anyString(),anyList(),any(DocumentAiProvider.StructuredOutputContract.class),any(DocumentAiProvider.AttemptObserver.class));
            var contentCapture=org.mockito.ArgumentCaptor.forClass(List.class);verify(ai).analyzeStructured(argThat(p->p.contains("único documento")),contentCapture.capture(),eq(DocumentAiProvider.StructuredOutputContract.FOLDER_INCREMENTAL),any(DocumentAiProvider.AttemptObserver.class));String submitted=contentCapture.getValue().toString();assertTrue(submitted.contains("SELECTED_BODY"));assertFalse(submitted.contains("POSTPONED_BODY"));assertFalse(submitted.contains("UNKNOWN_BODY"));
            var catalogCapture=org.mockito.ArgumentCaptor.forClass(List.class);verify(ai).analyzeStructured(argThat(p->p.contains("Clasifica de manera conservadora")),catalogCapture.capture(),eq(DocumentAiProvider.StructuredOutputContract.SELECTION_CATALOG),any(DocumentAiProvider.AttemptObserver.class));
            String catalog=catalogCapture.getAllValues().getFirst().toString();assertTrue(catalog.contains("postponed-file"));assertTrue(catalog.contains("unknown-file"));
            assertFalse(catalog.contains("SELECTED_BODY"));assertFalse(catalog.contains("POSTPONED_BODY"));assertFalse(catalog.contains("UNKNOWN_BODY"));
        }finally{service.stopAnalysisExecutor();}
    }

    private static ResultadoDocumento doc(String name,String text){return doc(name,name,text);}
    private static ResultadoDocumento doc(String id,String name,String text){return new ResultadoDocumento(id,name,"text/plain",String.valueOf(text.length()),"EXTRAIDO",text,null,List.of(),false,null);}

    private static void stubStructuredProvider(DocumentAiProvider ai,ObjectMapper mapper,tools.jackson.databind.JsonNode normalAnswer){
        when(ai.analyzeStructured(anyString(),anyList(),any(DocumentAiProvider.AttemptObserver.class))).thenAnswer(invocation->{
            String system=invocation.getArgument(0);List<DocumentAiProvider.ConversationMessage> messages=invocation.getArgument(1);
            if(system.contains("Clasifica de manera conservadora")){
                String content=messages.getLast().content();int split=content.indexOf('\n');var catalog=mapper.readTree(content.substring(split+1));var rows=mapper.createArrayNode();
                for(var item:catalog){var row=rows.addObject();String id=item.path("driveFileId").asText();row.put("driveFileId",id);row.put("clasificacion",id.contains("postponed")?"POSPUESTO":id.contains("unknown")?"RELEVANCIA_DESCONOCIDA":"SELECCIONADO");row.put("motivo","Fixture seleccionable");}
                var selected=mapper.createObjectNode();selected.set("documentos",rows);return selected;
            }
            return normalAnswer;
        });
        when(ai.analyzeStructured(anyString(),anyList(),any(DocumentAiProvider.StructuredOutputContract.class),any(DocumentAiProvider.AttemptObserver.class))).thenAnswer(invocation->{
            String system=invocation.getArgument(0);List<DocumentAiProvider.ConversationMessage> messages=invocation.getArgument(1);
            return ai.analyzeStructured(system,messages,invocation.getArgument(3));
        });
    }

    private static final class FakeAnalysisJdbc {
        private final Map<String,Stored> records=new ConcurrentHashMap<>();
        private final Map<Long,String> ids=new ConcurrentHashMap<>();
        private volatile CountDownLatch done=new CountDownLatch(1);
        FakeAnalysisJdbc(JpaNativeQueryExecutor jdbc){
            doAnswer(i->{String sql=i.getArgument(0);Object[] args=params(i,2);
                if(sql.startsWith("SELECT EXISTS")||sql.contains("consolidacion_ia_completada"))return false;
                if(sql.startsWith("SELECT drive_parent_folder_actual"))return null;
                if(sql.startsWith("SELECT COALESCE(MAX(numero_lote)"))return 1;
                if(sql.startsWith("SELECT COALESCE(MAX(secuencia)"))return 1;
                if(sql.startsWith("SELECT sha256_analizado IS NOT NULL"))return false;
                if(sql.startsWith("SELECT sha256_analizado"))return null;
                if(sql.startsWith("INSERT INTO expediente_licitacion"))return 1L;
                if(sql.startsWith("INSERT INTO expediente_documento")){String id=(String)args[1];String hash=(String)args[8];long pk=ids.size()+100L;ids.put(pk,id);records.compute(id,(k,v)->new Stored(hash,v!=null&&v.analyzed));return pk;}
                return 1L;
            }).when(jdbc).queryForObject(anyString(),any(Class.class),any(Object[].class));
            doAnswer(i->{String sql=i.getArgument(0);Object[] args=params(i,2);if(args.length<1)return null;String id=sql.startsWith("SELECT id_documento")?(String)args[1]:args[0] instanceof Number number?ids.get(number.longValue()):null;Stored stored=id==null?null:records.get(id);
                Object cell=null;
                if(sql.startsWith("SELECT id_documento")){cell=ids.entrySet().stream().filter(e->e.getValue().equals(id)).map(Map.Entry::getKey).findFirst().orElseGet(()->{long x=ids.size()+100L;ids.put(x,id);return x;});}
                else if(sql.startsWith("SELECT id_version_activa"))cell=1;
                else if(stored!=null)cell=sql.startsWith("SELECT sha256_analizado IS NOT NULL")?stored.analyzed:stored.hash;
                var cursor=cell==null?JpaNativeQueryExecutor.NativeCursor.empty():JpaNativeQueryExecutor.NativeCursor.single(cell);
                return ((ResultExtractor<?>)i.getArgument(1)).extractData(cursor);
            }).when(jdbc).query(anyString(),any(ResultExtractor.class),any(Object[].class));
            doAnswer(i->List.of()).when(jdbc).query(anyString(),any(cl.gorearaucania.dti.modules.contrato.repository.JpaNativeQueryExecutor.RowMapper.class),any(Object[].class));
            doAnswer(i->{String sql=i.getArgument(0);Object[] args=params(i,1);
                if(sql.startsWith("UPDATE expediente_documento SET fecha_analisis_ia")){String id=ids.get(((Number)args[1]).longValue());if(id!=null)records.compute(id,(k,v)->new Stored((String)args[0],true));}
                if(sql.startsWith("UPDATE expediente_analisis SET estado=?")||sql.startsWith("UPDATE expediente_analisis SET estado='ERROR'"))done.countDown();
                return 1;
            }).when(jdbc).update(anyString(),any(Object[].class));
        }
        private static Object[] params(org.mockito.invocation.InvocationOnMock invocation,int start){Object[] all=invocation.getArguments();if(all.length==start+1&&all[start] instanceof Object[] nested)return nested;return java.util.Arrays.copyOfRange(all,start,all.length);}
        boolean awaitCompletion() throws InterruptedException{return done.await(3,TimeUnit.SECONDS);}
        void resetCompletion(){done=new CountDownLatch(1);}
    }
    private record Stored(String hash,boolean analyzed){}
}
