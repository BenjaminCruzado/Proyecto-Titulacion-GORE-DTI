package cl.gorearaucania.dti.modules.contrato.service;

import static org.junit.jupiter.api.Assertions.*;
import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ReferenciaPagina;
import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ResultadoDocumento;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class FolderAnalysisConversationTest {
    private final ObjectMapper mapper=new ObjectMapper();

    @Test void smallFolderUsesOneCallAndFinalPointOneJson() {
        FakeProvider provider=new FakeProvider(json("{\"licitacion\":null,\"contratos\":[]}"));
        var document=doc("a","Bases.pdf","texto breve",List.of(new ReferenciaPagina(1,"texto breve","DOCX","EXTRAIDO",null)));
        var result=conversation(131072,provider).analyze(List.of(document),Map.of("a",document),Map.of("a","hash"),null,provider);
        assertEquals(1,result.apiCalls());assertTrue(result.response().path("contratos").isArray());
        assertTrue(provider.calls.getFirst().getLast().content().contains("texto breve"));
    }

    @Test void initializesRawFindingsWhenPersistedContextStartsAsEmptyObject(){
        String finding="{\"licitacion\":null,\"contratos\":[{\"campos\":{\"numeroContrato\":{\"estado\":\"IDENTIFICADO\",\"alternativas\":[{\"valor\":\"C-1\",\"evidencias\":[{\"tipo\":\"EXPLICITA\",\"driveFileId\":\"a\",\"nombreDocumento\":\"Contrato.pdf\",\"pagina\":null,\"ubicacion\":null,\"fragmento\":\"C-1\"}]}]}}}] }";
        var document=doc("a","Contrato.pdf","C-1",List.of());var provider=new FakeProvider(json(finding));
        var result=conversation(131072,provider).analyze(List.of(document),Map.of("a",document),Map.of("a","hash"),json("{}"),Map.of(),0,0,provider,ignored->{},()->true);
        assertEquals(1,result.response().path("contratos").size());
    }

    @Test void incrementalFindingsRemainSeparateAndPriorFindingsAreNotResent(){
        String first="{\"licitacion\":{\"campos\":{\"nombreLicitacion\":{\"estado\":\"IDENTIFICADO\",\"alternativas\":[{\"valor\":\"Servicio gestor documental\",\"evidencias\":[{\"tipo\":\"EXPLICITA\",\"driveFileId\":\"a\",\"nombreDocumento\":\"Bases.pdf\",\"pagina\":null,\"ubicacion\":null,\"fragmento\":\"nombre de bases\"}]}]}}},\"contratos\":[]}";
        String second="{\"licitacion\":{\"campos\":{\"nombreLicitacion\":{\"estado\":\"IDENTIFICADO\",\"alternativas\":[{\"valor\":\"Servicio gestor documental\",\"evidencias\":[{\"tipo\":\"INFERIDA\",\"driveFileId\":\"b\",\"nombreDocumento\":\"Anexo.pdf\",\"pagina\":2,\"ubicacion\":\"Anexo 1\",\"fragmento\":\"servicio de gestor documental\"}]}]}}},\"contratos\":[]}";
        var a=doc("a","Bases.pdf","nombre de bases",List.of());var b=doc("b","Anexo.pdf","servicio de gestor documental",List.of(new ReferenciaPagina(2,"servicio de gestor documental","PDF","EXTRAIDO",null)));
        var provider=new FakeProvider(json(first),json(second));var checkpoints=new ArrayList<FolderAnalysisConversation.Checkpoint>();
        var result=new FolderAnalysisConversation(mapper,131072,700,100,1).analyze(List.of(a,b),Map.of("a",a,"b",b),Map.of("a","ha","b","hb"),null,Map.of(),0,0,provider,checkpoints::add,()->true);
        JsonNode field=result.response().path("licitacion").path("campos").path("nombreLicitacion");
        assertEquals("CONTRADICTORIO",field.path("estado").asText());assertEquals(2,field.path("alternativas").size());assertEquals(1,field.path("alternativas").get(0).path("evidencias").size());
        assertEquals("a",field.path("alternativas").get(0).path("evidencias").get(0).path("driveFileId").asText());
        assertEquals("INFERIDA",field.path("alternativas").get(1).path("evidencias").get(0).path("tipo").asText());
        String secondRequest=provider.calls.get(1).stream().map(DocumentAiProvider.ConversationMessage::content).reduce("",String::concat);
        assertTrue(secondRequest.contains("BETA_TEXT")||secondRequest.contains("servicio de gestor documental"));
        assertFalse(secondRequest.contains("nombre de bases"));assertFalse(secondRequest.contains("driveFileId\\\":\\\"a"));
        assertEquals(2,checkpoints.size());assertEquals(2,checkpoints.getLast().state().path("licitacion").path("campos").path("nombreLicitacion").path("alternativas").size());
    }

    @Test void schemaInvalidResponseIsRejectedWithoutCheckpointOrMergeAndNotSplit(){
        var invalid=json("{\"licitacion\":{\"nombreLicitacion\":{\"estado\":\"IDENTIFICADO\",\"alternativas\":[]}},\"contratos\":[]}");
        var document=doc("a","Bases.pdf","Texto fuente",List.of());var checkpoints=new ArrayList<FolderAnalysisConversation.Checkpoint>();var failures=new ArrayList<RuntimeException>();
        var observer=new DocumentAiProvider.AttemptObserver(){public long started(int n,List<DocumentAiProvider.ConversationMessage> messages){return n;}public void completed(long s,JsonNode response){}public void failed(long s,RuntimeException e,boolean retry){}
            public void validationFailed(RuntimeException error){failures.add(error);}};
        var provider=new FakeProvider(invalid);
        var conversation=new FolderAnalysisConversation(mapper,131072,500,100,10,0,8000,observer,ignored->{});
        var error=assertThrows(GroqAnalysisResponseValidator.ResponseValidationException.class,()->conversation.analyze(List.of(document),Map.of("a",document),Map.of("a","hash"),null,Map.of(),0,0,provider,checkpoints::add,()->true));
        assertEquals("licitacion.nombreLicitacion",error.path());assertEquals(1,failures.size());assertTrue(checkpoints.isEmpty());assertEquals(1,provider.calls.size());
    }

    @Test void incrementalMergePreservesDifferentValuesAsAlternatives(){
        String first="{\"licitacion\":{\"campos\":{\"nombreLicitacion\":{\"estado\":\"IDENTIFICADO\",\"alternativas\":[{\"valor\":\"Proceso A\",\"evidencias\":[{\"tipo\":\"EXPLICITA\",\"driveFileId\":\"a\",\"nombreDocumento\":\"A.pdf\",\"pagina\":null,\"ubicacion\":null,\"fragmento\":\"Proceso A\"}]}]}}},\"contratos\":[]}";
        String second="{\"licitacion\":{\"campos\":{\"nombreLicitacion\":{\"estado\":\"IDENTIFICADO\",\"alternativas\":[{\"valor\":\"Proceso B\",\"evidencias\":[{\"tipo\":\"EXPLICITA\",\"driveFileId\":\"b\",\"nombreDocumento\":\"B.pdf\",\"pagina\":null,\"ubicacion\":null,\"fragmento\":\"Proceso B\"}]}]}}},\"contratos\":[]}";
        var a=doc("a","A.pdf","Proceso A",List.of());var b=doc("b","B.pdf","Proceso B",List.of());
        var result=new FolderAnalysisConversation(mapper,131072,700,100,1).analyze(List.of(a,b),Map.of("a",a,"b",b),Map.of(),null,new FakeProvider(json(first),json(second)));
        var field=result.response().path("licitacion").path("campos").path("nombreLicitacion");assertEquals("CONTRADICTORIO",field.path("estado").asText());assertEquals(2,field.path("alternativas").size());
    }

    @Test void manyDocumentsAreGroupedAndEarlierTextIsNotResent() {
        FakeProvider provider=new FakeProvider(json("{\"licitacion\":null,\"contratos\":[]}"),json("{\"licitacion\":null,\"contratos\":[]}"));
        var a=doc("a","a.txt","ALPHA_TEXT",List.of());var b=doc("b","b.txt","BETA_TEXT",List.of());
        var result=conversation(5000,provider).analyze(List.of(a,b),Map.of("a",a,"b",b),Map.of(),null,provider);
        assertEquals(2,result.apiCalls());
        String second=provider.calls.get(1).stream().map(DocumentAiProvider.ConversationMessage::content).reduce("",String::concat);
        assertTrue(second.contains("BETA_TEXT"));assertFalse(second.contains("ALPHA_TEXT"));
    }

    @Test void longDocumentIsSplitIntoBoundedParts() {
        var planner=new AnalysisContextPlanner(3000,500,100,5);
        String text="x".repeat(10000);
        var groups=planner.groups(List.of(new AnalysisContextPlanner.DocumentPart("a","a.pdf","application/pdf",text,"hash")),"");
        assertTrue(groups.size()>1);assertEquals(text.length(),groups.stream().mapToInt(g->g.getFirst().text().length()).sum());
    }

    @Test void longDocumentDoesNotAccumulatePreviousFragmentTextAcrossGroups(){
        String source="Línea de prueba para fragmentación.\n".repeat(5000);var document=doc("long","long.txt",source,List.of());
        var calls=new ArrayList<String>();var checkpoints=new ArrayList<FolderAnalysisConversation.Checkpoint>();JsonNode empty=json("{\"licitacion\":null,\"contratos\":[]}");
        DocumentAiProvider provider=new DocumentAiProvider(){public String providerId(){return "fixture";}public String modelId(){return "fixture";}public JsonNode analyze(String id,String name,String mime,String text){throw new AssertionError();}
            public JsonNode analyzeStructured(String system,List<ConversationMessage> messages,StructuredOutputContract contract,AttemptObserver observer){long seq=observer.started(1,messages);String request=messages.stream().map(ConversationMessage::content).reduce("",String::concat);calls.add(request);observer.completed(seq,empty);return empty;}};
        var result=new FolderAnalysisConversation(mapper,131072,500,100,1,400,8000,5500,250000,100000,DocumentAiProvider.AttemptObserver.noop(),ignored->{}).analyze(
                List.of(document),Map.of("long",document),Map.of("long","hash"),null,Map.of(),0,0,provider,checkpoints::add,()->true);
        assertTrue(calls.size()>10);assertEquals(calls.size(),checkpoints.size());assertTrue(result.failedDocuments().isEmpty());
        assertTrue(calls.stream().allMatch(call->call.length()<20_000),"each request must contain only one bounded fragment, never all earlier document fragments");
    }

    @Test void separateFragmentsHaveIndependentSourceTextBudgets(){
        var first=doc("a","a.txt","A".repeat(160),List.of());var second=doc("b","b.txt","B".repeat(160),List.of());var calls=new java.util.concurrent.atomic.AtomicInteger();
        DocumentAiProvider provider=new DocumentAiProvider(){public String providerId(){return "fixture";}public String modelId(){return "fixture";}public JsonNode analyze(String id,String name,String mime,String text){throw new AssertionError();}
            public JsonNode analyzeStructured(String system,List<ConversationMessage> messages,StructuredOutputContract contract,AttemptObserver observer){calls.incrementAndGet();return json("{\"licitacion\":null,\"contratos\":[]}");}};
        var conversation=new FolderAnalysisConversation(mapper,131072,500,100,2,0,8000,5500,256,100_000,DocumentAiProvider.AttemptObserver.noop(),ignored->{});
        var result=conversation.analyze(List.of(first,second),Map.of("a",first,"b",second),Map.of(),null,Map.of(),0,0,provider,ignored->{},()->true);
        assertEquals(2,calls.get());assertTrue(result.failedDocuments().isEmpty());
    }

    @Test void accumulatedResultLimitKeepsPriorCheckpointAndDoesNotSilentlyDropFindings(){
        String citation="B".repeat(800);var first=doc("a","a.txt","Nombre de licitación",List.of());var second=doc("b","b.txt",citation,List.of());var checkpoints=new ArrayList<FolderAnalysisConversation.Checkpoint>();
        var firstResponse=json("{\"licitacion\":{\"campos\":{\"nombreLicitacion\":{\"estado\":\"IDENTIFICADO\",\"alternativas\":[{\"valor\":\"Servicio A\",\"evidencias\":[{\"tipo\":\"EXPLICITA\",\"driveFileId\":\"a\",\"nombreDocumento\":\"a.txt\",\"pagina\":null,\"ubicacion\":null,\"fragmento\":\"Nombre de licitación\"}]}]}}},\"contratos\":[]}");
        var calls=new java.util.concurrent.atomic.AtomicInteger();DocumentAiProvider provider=new DocumentAiProvider(){public String providerId(){return "fixture";}public String modelId(){return "fixture";}public JsonNode analyze(String id,String name,String mime,String text){throw new AssertionError();}
            public JsonNode analyzeStructured(String system,List<ConversationMessage> messages,StructuredOutputContract contract,AttemptObserver observer){long seq=observer.started(1,messages);String secondJson="{\"licitacion\":{\"campos\":{\"numeroLicitacionId\":{\"estado\":\"IDENTIFICADO\",\"alternativas\":[{\"valor\":\"ID-1\",\"evidencias\":[{\"tipo\":\"EXPLICITA\",\"driveFileId\":\"b\",\"nombreDocumento\":\"b.txt\",\"pagina\":null,\"ubicacion\":null,\"fragmento\":\""+citation+"\"}]}]}}},\"contratos\":[]}";JsonNode answer=calls.getAndIncrement()==0?firstResponse:json(secondJson);observer.completed(seq,answer);return answer;}};
        var conversation=new FolderAnalysisConversation(mapper,131072,500,100,1,0,8000,5500,250000,1024,DocumentAiProvider.AttemptObserver.noop(),ignored->{});
        var error=assertThrows(AnalysisErrorCatalog.AccumulatedResultLimitException.class,()->conversation.analyze(List.of(first,second),Map.of("a",first,"b",second),Map.of(),null,Map.of(),0,0,provider,checkpoints::add,()->true));
        assertEquals(1,checkpoints.size());assertEquals("Servicio A",checkpoints.getFirst().state().path("licitacion").path("campos").path("nombreLicitacion").path("alternativas").get(0).path("valor").asText());
        var pendingField=checkpoints.getFirst().state().path("licitacion").path("campos").path("numeroLicitacionId");
        assertTrue(pendingField.isMissingNode());
        assertEquals("ANALYSIS_RESULT_LIMIT_REACHED",AnalysisErrorCatalog.classify(AnalysisErrorCatalog.Stage.CHECKPOINT,error).code());
    }

    @Test void splitPartsOverlapAndRetainSourceOffsetsAndPageReferences(){
        String text="line-one\n"+"x".repeat(20000)+"\nline-last";
        var source=new AnalysisContextPlanner.DocumentPart("a","a.pdf","application/pdf",text,"hash",1,0,text.length(),List.of(1,2),
                List.of(new AnalysisContextPlanner.PageRange(1,0,7000),new AnalysisContextPlanner.PageRange(2,7000,text.length())));
        var planner=new AnalysisContextPlanner(6000,300,100,2,80);
        var parts=planner.groups(List.of(source),"").stream().flatMap(List::stream).toList();
        assertTrue(parts.size()>1);assertTrue(parts.get(1).startOffset()<parts.get(0).endOffset());
        assertEquals(parts.get(0).endOffset(),parts.get(0).startOffset()+parts.get(0).text().length());
        assertTrue(parts.stream().anyMatch(p->p.pages().contains(1)));assertTrue(parts.stream().anyMatch(p->p.pages().contains(2)));
        boolean[] covered=new boolean[text.length()];for(var part:parts)for(int i=part.startOffset();i<part.endOffset();i++)covered[i]=true;
        for(boolean value:covered)assertTrue(value);
    }

    @Test void textWithoutAlphanumericContentIsNotSelected(){assertFalse(AnalysisContextPlanner.hasUsefulText(" --- \n... "));assertTrue(AnalysisContextPlanner.hasUsefulText("§ 2. Licitación"));}

    @Test void completedDocumentPartIsReusedAfterServiceRecreation(){
        FakeProvider provider=new FakeProvider();var doc=doc("a","a.txt","already analyzed text",List.of());
        JsonNode checkpoint=json("{\"licitacion\":null,\"contratos\":[]}");
        var result=new FolderAnalysisConversation(mapper,131072,500,100,10).analyze(List.of(doc),Map.of("a",doc),Map.of("a","hash"),checkpoint,
                Map.of("a#1","hash"),1,0,provider,ignored->{},()->true);
        assertEquals(0,result.apiCalls());assertEquals(checkpoint,result.response());assertTrue(result.failedDocuments().isEmpty());
    }

    @Test void eachDocumentIsSentInItsOwnRequestAndCheckpoint(){
        var a=doc("a","a.txt","ALPHA_TEXT",List.of());var b=doc("b","b.txt","BETA_TEXT",List.of());
        var checkpoints=new ArrayList<FolderAnalysisConversation.Checkpoint>();
        DocumentAiProvider provider=new DocumentAiProvider(){int calls;
            public String providerId(){return "fixture";}public String modelId(){return "fixture";}public JsonNode analyze(String id,String name,String mime,String text){throw new AssertionError();}
            public JsonNode analyzeConversation(List<ConversationMessage> messages){calls++;String text=messages.getLast().content();if(text.contains("ALPHA_TEXT")&&text.contains("BETA_TEXT"))throw new AnalysisErrorCatalog.RequestPayloadTooLargeException(120000,98304);return json("{\"licitacion\":null,\"contratos\":[]}");}
        };
        var result=new FolderAnalysisConversation(mapper,131072,500,100,10,0,8000,DocumentAiProvider.AttemptObserver.noop(),ignored->{}).analyze(
                List.of(a,b),Map.of("a",a,"b",b),Map.of("a","hash-a","b","hash-b"),null,Map.of(),0,0,provider,checkpoints::add,()->true);
        assertEquals(2,result.apiCalls());assertTrue(result.failedDocuments().isEmpty());assertEquals(2,checkpoints.size());
        assertTrue(checkpoints.getLast().processed().containsKey("a#0-10"));assertTrue(checkpoints.getLast().processed().containsKey("b#0-9"));
    }

    @Test void malformedSingleDocumentPartIsSplitWithoutLosingSourceCoverage(){
        String source=java.util.stream.IntStream.range(0,1200).mapToObj(i->String.format("%04d",i)).collect(java.util.stream.Collectors.joining());var document=doc("a","long.txt",source,List.of());var seen=new ArrayList<String>();
        DocumentAiProvider provider=new DocumentAiProvider(){public String providerId(){return "fixture";}public String modelId(){return "fixture";}public JsonNode analyze(String id,String name,String mime,String text){throw new AssertionError();}
            public JsonNode analyzeConversation(List<ConversationMessage> messages){String message=messages.getLast().content();int start=message.indexOf("\n",message.indexOf("offsets="));String body=message.substring(start+1);seen.add(body);if(body.length()>1000)throw new IllegalArgumentException("invalid folder response");return json("{\"licitacion\":null,\"contratos\":[]}");}};
        var result=new FolderAnalysisConversation(mapper,131072,500,100,10,80,8000,DocumentAiProvider.AttemptObserver.noop(),ignored->{}).analyze(
                List.of(document),Map.of("a",document),Map.of("a","hash"),null,Map.of(),0,0,provider,ignored->{},()->true);
        assertTrue(result.failedDocuments().isEmpty(),result.failedDocuments().toString());assertTrue(result.apiCalls()>1);assertTrue(seen.stream().anyMatch(s->s.length()>1000));
        boolean[] covered=new boolean[source.length()];for(String fragment:seen){int at=source.indexOf(fragment);if(at>=0)for(int i=at;i<at+fragment.length();i++)covered[i]=true;}for(boolean value:covered)assertTrue(value);
    }

    @Test void failedDocumentGroupDoesNotPreventOtherDocumentsFromCompleting(){
        var bad=doc("bad","bad.pdf","BAD_DOCUMENT_TEXT",List.of());var good=doc("good","good.pdf","GOOD_DOCUMENT_TEXT",List.of());
        DocumentAiProvider provider=new DocumentAiProvider(){public String providerId(){return "fixture";}public String modelId(){return "fixture";}public JsonNode analyze(String id,String name,String mime,String text){throw new AssertionError();}
            public JsonNode analyzeConversation(List<ConversationMessage> messages){String group=messages.getLast().content();if(group.contains("bad.pdf"))throw new IllegalArgumentException("invalid folder response");return json("{\"licitacion\":null,\"contratos\":[]}");}};
        var result=new FolderAnalysisConversation(mapper,131072,500,100,10,0,8000,DocumentAiProvider.AttemptObserver.noop(),ignored->{}).analyze(
                List.of(bad,good),Map.of("bad",bad,"good",good),Map.of("bad","bad-hash","good","good-hash"),null,Map.of(),0,0,provider,ignored->{},()->true);
        assertEquals(java.util.Set.of("bad"),result.failedDocuments().keySet());
    }

    @Test void checkpointedSubrangesAreReusedAsACompleteRange(){
        var document=doc("a","a.txt","0123456789",List.of());JsonNode checkpoint=json("{\"licitacion\":null,\"contratos\":[]}");FakeProvider provider=new FakeProvider();
        var result=new FolderAnalysisConversation(mapper,131072,500,100,10).analyze(List.of(document),Map.of("a",document),Map.of("a","hash"),checkpoint,
                Map.of("a#0-5","hash","a#5-10","hash"),2,0,provider,ignored->{},()->true);
        assertEquals(0,result.apiCalls());assertEquals(checkpoint,result.response());
    }

    @Test void changedDriveSnapshotStopsBeforeProviderCall(){
        FakeProvider provider=new FakeProvider(json("{\"licitacion\":null,\"contratos\":[]}"));var doc=doc("a","a.txt","text",List.of());
        assertThrows(IllegalStateException.class,()->new FolderAnalysisConversation(mapper,131072,500,100,10).analyze(List.of(doc),Map.of("a",doc),Map.of("a","hash"),null,
                Map.of(),0,0,provider,ignored->{},()->false));
        assertTrue(provider.calls.isEmpty());
    }

    @Test void complementaryPageRequestIsRejectedWithoutExpandingInitialSelection() {
        var first=json("{\"accion\":\"SOLICITAR_FRAGMENTOS\",\"contexto\":{},\"solicitudes\":[{\"driveFileId\":\"a\",\"paginas\":[2],\"motivo\":\"verificar plazo\"}]}");
        var finalAnswer=json("{\"licitacion\":null,\"contratos\":[]}");FakeProvider provider=new FakeProvider(first,finalAnswer);
        var doc=doc("a","bases.pdf","PAGE_ONE_FULLTEXT",List.of(new ReferenciaPagina(1,"PAGE_ONE_FULLTEXT","PDF","EXTRAIDO",null),new ReferenciaPagina(2,"PAGE_TWO_FRAGMENT","PDF","EXTRAIDO",null)));
        var result=conversation(131072,provider).analyze(List.of(doc),Map.of("a",doc),Map.of(),null,provider);
        assertEquals(1,result.apiCalls());assertTrue(result.failedDocuments().containsKey("a"));
        assertEquals(1,provider.calls.size());assertFalse(provider.calls.get(0).getLast().content().contains("PAGE_TWO_FRAGMENT"));
    }

    @Test void outgoingPartHeaderCarriesPageAndOffsetProvenance(){
        FakeProvider provider=new FakeProvider(json("{\"licitacion\":null,\"contratos\":[]}"));
        var document=doc("a","bases.pdf","source text",List.of(new ReferenciaPagina(7,"source text","PDF","EXTRAIDO",null)));
        conversation(131072,provider).analyze(List.of(document),Map.of("a",document),Map.of("a","hash"),null,provider);
        assertTrue(provider.calls.getFirst().getLast().content().contains("offsets=0-11 paginas=[7]"));
    }

    @Test void requestForUnknownDocumentIsNotFetched() {
        FakeProvider provider=new FakeProvider(json("{\"accion\":\"SOLICITAR_FRAGMENTOS\",\"contexto\":{},\"solicitudes\":[{\"driveFileId\":\"foreign\",\"paginas\":[1]}]}"),json("{\"licitacion\":null,\"contratos\":[]}"));
        var doc=doc("a","a.txt","source",List.of());
        var result=conversation(131072,provider).analyze(List.of(doc),Map.of("a",doc),Map.of(),null,provider);
        assertTrue(result.failedDocuments().containsKey("a"));assertEquals(1,provider.calls.size());
    }

    @Test void moreThanTwoComplementaryRoundsFailsClosed() {
        JsonNode request=json("{\"accion\":\"SOLICITAR_FRAGMENTOS\",\"contexto\":{},\"solicitudes\":[{\"driveFileId\":\"a\",\"paginas\":[1]}]}");
        FakeProvider provider=new FakeProvider(request,request,request);
        var doc=doc("a","a.txt","source",List.of(new ReferenciaPagina(1,"source","PDF","EXTRAIDO",null)));
        var result=conversation(131072,provider).analyze(List.of(doc),Map.of("a",doc),Map.of(),null,provider);
        assertTrue(result.failedDocuments().containsKey("a"));assertEquals(1,provider.calls.size());
    }

    private FolderAnalysisConversation conversation(int context,FakeProvider provider){return new FolderAnalysisConversation(mapper,context,500,100,1);}
    private JsonNode json(String value){try{return mapper.readTree(value);}catch(Exception e){throw new IllegalStateException(e);}}
    private ResultadoDocumento doc(String id,String name,String text,List<ReferenciaPagina> pages){return new ResultadoDocumento(id,name,"text/plain",String.valueOf(text.length()),"EXTRAIDO",text,null,pages,false,null);}

    private static final class FakeProvider implements DocumentAiProvider {
        private final List<JsonNode> responses;private int index;private final List<List<ConversationMessage>> calls=new ArrayList<>();
        FakeProvider(JsonNode... responses){this.responses=List.of(responses);}
        public String providerId(){return "fake";}public String modelId(){return "fake";}
        public JsonNode analyze(String id,String name,String mime,String text){throw new AssertionError("Conversation endpoint expected");}
        public JsonNode analyzeConversation(List<ConversationMessage> messages){calls.add(List.copyOf(messages));return responses.get(index++);}
    }
}
