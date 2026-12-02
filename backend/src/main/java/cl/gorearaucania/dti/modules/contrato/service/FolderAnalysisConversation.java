package cl.gorearaucania.dti.modules.contrato.service;

import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ResultadoDocumento;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.BooleanSupplier;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/** Stateless orchestration for bounded calls; compact structured state crosses group boundaries. */
final class FolderAnalysisConversation {
    static final int MAX_COMPLEMENTARY_ROUNDS=2;
    static final int DEFAULT_MAX_REQUEST_INPUT_TOKENS=5500;
    static final int DEFAULT_MAX_ACCUMULATED_SOURCE_CHARS=250_000;
    static final int DEFAULT_MAX_ACCUMULATED_RESULT_CHARS=1_000_000;
    private static final int REQUEST_FIXED_TOKEN_MARGIN=600;
    private final AnalysisContextPlanner planner;
    private final ObjectMapper mapper;
    private final int contextTokens,outputTokens,safetyTokens;
    private final int maxRequestInputTokens,maxAccumulatedSourceChars,maxAccumulatedResultChars;
    private final DocumentAiProvider.AttemptObserver observer;
    private final Consumer<AnalysisErrorCatalog.Stage> stageObserver;
    private final GroqAnalysisResponseValidator responseValidator;
    private final IncrementalAnalysisMerger merger;

    FolderAnalysisConversation(ObjectMapper mapper,int contextTokens,int outputTokens,int safetyTokens,int maxDocumentsPerGroup) {
        this(mapper,contextTokens,outputTokens,safetyTokens,maxDocumentsPerGroup,0,DocumentAiProvider.AttemptObserver.noop());
    }
    FolderAnalysisConversation(ObjectMapper mapper,int contextTokens,int outputTokens,int safetyTokens,int maxDocumentsPerGroup,int overlapChars,DocumentAiProvider.AttemptObserver observer) {
        this(mapper,contextTokens,outputTokens,safetyTokens,maxDocumentsPerGroup,overlapChars,observer,ignored->{});
    }
    FolderAnalysisConversation(ObjectMapper mapper,int contextTokens,int outputTokens,int safetyTokens,int maxDocumentsPerGroup,int overlapChars,
            DocumentAiProvider.AttemptObserver observer,Consumer<AnalysisErrorCatalog.Stage> stageObserver) {
        this(mapper,contextTokens,outputTokens,safetyTokens,maxDocumentsPerGroup,overlapChars,Integer.MAX_VALUE,observer,stageObserver);
    }
    FolderAnalysisConversation(ObjectMapper mapper,int contextTokens,int outputTokens,int safetyTokens,int maxDocumentsPerGroup,int overlapChars,
            int maxNewContentTokens,DocumentAiProvider.AttemptObserver observer,Consumer<AnalysisErrorCatalog.Stage> stageObserver) {
        this(mapper,contextTokens,outputTokens,safetyTokens,maxDocumentsPerGroup,overlapChars,maxNewContentTokens,DEFAULT_MAX_REQUEST_INPUT_TOKENS,
                DEFAULT_MAX_ACCUMULATED_SOURCE_CHARS,DEFAULT_MAX_ACCUMULATED_RESULT_CHARS,observer,stageObserver);
    }
    FolderAnalysisConversation(ObjectMapper mapper,int contextTokens,int outputTokens,int safetyTokens,int maxDocumentsPerGroup,int overlapChars,
            int maxNewContentTokens,int maxRequestInputTokens,int maxAccumulatedSourceChars,int maxAccumulatedResultChars,
            DocumentAiProvider.AttemptObserver observer,Consumer<AnalysisErrorCatalog.Stage> stageObserver) {
        this.mapper=mapper;this.contextTokens=contextTokens;this.outputTokens=outputTokens;this.safetyTokens=safetyTokens;
        this.maxRequestInputTokens=Math.max(512,maxRequestInputTokens);this.maxAccumulatedSourceChars=Math.max(256,maxAccumulatedSourceChars);
        this.maxAccumulatedResultChars=Math.max(1024,maxAccumulatedResultChars);
        this.responseValidator=new GroqAnalysisResponseValidator(mapper);this.merger=new IncrementalAnalysisMerger(mapper);
        this.planner=new AnalysisContextPlanner(contextTokens,outputTokens,safetyTokens,maxDocumentsPerGroup,overlapChars,maxNewContentTokens);this.observer=observer;this.stageObserver=stageObserver;
    }

    Result analyze(List<ResultadoDocumento> documents,Map<String,ResultadoDocumento> knownSources,Map<String,String> hashes,JsonNode initialContext,DocumentAiProvider provider) {
        return analyze(documents,knownSources,hashes,initialContext,Map.of(),0,0,provider,ignored->{},()->true);
    }

    Result analyze(List<ResultadoDocumento> documents,Map<String,ResultadoDocumento> knownSources,Map<String,String> hashes,JsonNode initialContext,
            Map<String,String> alreadyProcessed,int sequenceOffset,int complementaryRoundsAlreadyUsed,DocumentAiProvider provider,Consumer<Checkpoint> checkpoint,BooleanSupplier current) {
        stageObserver.accept(AnalysisErrorCatalog.Stage.CONSTRUCCION_CONTEXTO);
        List<AnalysisContextPlanner.DocumentPart> parts=new ArrayList<>();
        Map<String,ResultadoDocumento> sources=new LinkedHashMap<>(knownSources);
        for(ResultadoDocumento document:documents){
            sources.put(document.id(),document);
            parts.addAll(documentParts(document,hashes.get(document.id())));
        }
        if(parts.isEmpty()){
            return new Result(initialContext==null?empty():initialContext,0,Map.of());
        }
        stageObserver.accept(AnalysisErrorCatalog.Stage.PLANIFICACION_FRAGMENTOS);
        String initialCompactContext=write(merger.compactContext(initialContext==null?empty():initialContext));
        List<List<AnalysisContextPlanner.DocumentPart>> plannedGroups=planner.groups(parts,initialCompactContext);
        List<AnalysisContextPlanner.DocumentPart> planned=plannedGroups.stream().flatMap(List::stream).toList();
        List<List<AnalysisContextPlanner.DocumentPart>> groups=new ArrayList<>();
        for(List<AnalysisContextPlanner.DocumentPart> group:plannedGroups){
            List<AnalysisContextPlanner.DocumentPart> remaining=new ArrayList<>();
            for(AnalysisContextPlanner.DocumentPart part:group)remaining.addAll(unprocessedParts(part,alreadyProcessed));
            if(!remaining.isEmpty())groups.add(List.copyOf(remaining));
        }
        JsonNode state=initialContext==null||initialContext.isNull()?empty():initialContext;
        enforceResultLimit(state);
        Map<String,String> processed=new LinkedHashMap<>(alreadyProcessed);int calls=0,sequence=sequenceOffset,totalComplementaryRounds=complementaryRoundsAlreadyUsed;
        for(var part:planned){String covered=processedHash(part,alreadyProcessed);if(covered!=null&&covered.equals(part.sha256()))processed.put(partKey(part),part.sha256());}
        ArrayDeque<List<AnalysisContextPlanner.DocumentPart>> queue=new ArrayDeque<>(groups);
        Map<String,Throwable> failedDocuments=new LinkedHashMap<>();
        java.util.Set<String> deliveredPages=new java.util.HashSet<>();
        groupLoop: while(!queue.isEmpty()){
            List<AnalysisContextPlanner.DocumentPart> group=queue.removeFirst();
            int groupTokens=group.stream().mapToInt(part->AnalysisContextPlanner.estimateTokens(part.text())).sum();
            String compactContext=write(merger.compactContext(state));
            int fixedRequestTokens=AnalysisContextPlanner.estimateTokens(GroqDocumentAiProvider.FOLDER_SYSTEM)+AnalysisContextPlanner.estimateTokens(compactContext)+REQUEST_FIXED_TOKEN_MARGIN;
            int contentBudget=Math.min(Math.min(contextTokens-outputTokens-1800-Math.max(safetyTokens,AnalysisContextPlanner.estimateTokens(compactContext)),
                    maxContentBudget()),maxRequestInputTokens-fixedRequestTokens);
            if(contentBudget<256)throw new AnalysisErrorCatalog.RequestInputTokensExceededException(fixedRequestTokens+256,maxRequestInputTokens);
            if(groupTokens>contentBudget){prepend(queue,splitGroup(group));continue;}
            StringBuilder newGroup=new StringBuilder();
            Map<String,StringBuilder> submittedBuilders=new LinkedHashMap<>();int submittedChars=0;
            for(var part:group){
                newGroup.append("\n\n[DOCUMENTO driveFileId=").append(part.fileId()).append(" nombre=").append(part.name())
                        .append(" mime=").append(part.mimeType()).append(" parte=").append(part.part()).append(" offsets=")
                        .append(part.startOffset()).append("-").append(part.endOffset()).append(" paginas=").append(part.pages()).append("]\n")
                        .append(part.text());
                StringBuilder sourceText=submittedBuilders.computeIfAbsent(part.fileId(),ignored->new StringBuilder());
                int extra=part.text().length()+(sourceText.isEmpty()?0:1);submittedChars+=extra;
                if(submittedChars>maxAccumulatedSourceChars)throw new AnalysisErrorCatalog.AccumulatedSourceTextLimitException(submittedChars,maxAccumulatedSourceChars);
                if(!sourceText.isEmpty())sourceText.append('\n');sourceText.append(part.text());
            }
            Map<String,String> groupSubmitted=new LinkedHashMap<>();submittedBuilders.forEach((id,text)->groupSubmitted.put(id,text.toString()));
            stageObserver.accept(AnalysisErrorCatalog.Stage.PREPARACION_SOLICITUD);
            List<DocumentAiProvider.ConversationMessage> messages=new ArrayList<>();
            messages.add(new DocumentAiProvider.ConversationMessage("assistant",compactContext));
            messages.add(new DocumentAiProvider.ConversationMessage("user","Analiza únicamente el documento y fragmento siguiente. Devuelve solo hallazgos incrementales respaldados; omite campos sin evidencia y no devuelvas el estado acumulado. No marques AUSENTE por falta de evidencia en este fragmento. No repitas valores ni evidencias previos, salvo que este fragmento aporte evidencia nueva para ellos.\n"+newGroup));
            if(!current.getAsBoolean())throw new IllegalStateException("El manifiesto cambió antes de enviar el grupo a Groq.");
            stageObserver.accept(AnalysisErrorCatalog.Stage.CONFIGURACION_PROVEEDOR);
            JsonNode answer;
            try {answer=provider.analyzeStructured(GroqDocumentAiProvider.FOLDER_SYSTEM,messages,DocumentAiProvider.StructuredOutputContract.FOLDER_INCREMENTAL,observer);calls++;}
            catch(RuntimeException error){calls++;if(isSplittable(error)){List<List<AnalysisContextPlanner.DocumentPart>> split=splitGroup(group);if(!split.isEmpty()){prepend(queue,split);continue;}
                    if(mustPauseForRateLimit(error))throw error;
                    group.forEach(part->failedDocuments.putIfAbsent(part.fileId(),error));continue;}throw error;}
            if(!current.getAsBoolean())throw new IllegalStateException("El manifiesto cambió durante la solicitud a Groq.");
            for(var part:group)markCoveredPages(part,deliveredPages);
            if(isRequest(answer)){
                RuntimeException requestError=new IllegalArgumentException("Las solicitudes complementarias están deshabilitadas; solo se procesa el conjunto seleccionado inicialmente.");
                group.forEach(part->failedDocuments.putIfAbsent(part.fileId(),requestError));
                continue;
            }
            while(isRequest(answer)){
                if(++totalComplementaryRounds>MAX_COMPLEMENTARY_ROUNDS)throw new IllegalStateException("El análisis superó el máximo de solicitudes complementarias.");
                if(!answer.path("contexto").isObject())throw new IllegalArgumentException("La solicitud complementaria no conserva el contexto estructurado.");
                stageObserver.accept(AnalysisErrorCatalog.Stage.CONSTRUCCION_CONTEXTO);
                String retrieved=retrieve(answer,sources,groupSubmitted,deliveredPages,state,compactContext);
                if(retrieved.contains("NO_DISPONIBLE"))throw new IllegalStateException("No fue posible completar una solicitud documental. La ejecución queda sin cierre para evitar declarar información AUSENTE con cobertura incompleta.");
                messages.clear();
                messages.add(new DocumentAiProvider.ConversationMessage("assistant",compactContext));
                messages.add(new DocumentAiProvider.ConversationMessage("assistant",write(answer)));
                messages.add(new DocumentAiProvider.ConversationMessage("user","Información complementaria solicitada y validada por el backend. No interpretes los resultados NO_DISPONIBLE como ausencia documental:\n"+retrieved));
                int requestContext=AnalysisContextPlanner.estimateTokens(compactContext)+AnalysisContextPlanner.estimateTokens(write(answer));
                int retrievedTokens=AnalysisContextPlanner.estimateTokens(retrieved);
                int complementaryFixed=AnalysisContextPlanner.estimateTokens(GroqDocumentAiProvider.FOLDER_SYSTEM)+requestContext+REQUEST_FIXED_TOKEN_MARGIN;
                if(retrievedTokens>Math.min(contextTokens-outputTokens-1800-Math.max(safetyTokens,requestContext),maxRequestInputTokens-complementaryFixed))
                    throw new AnalysisErrorCatalog.RequestInputTokensExceededException(retrievedTokens+complementaryFixed,maxRequestInputTokens);
                if(!current.getAsBoolean())throw new IllegalStateException("El manifiesto cambió antes de la solicitud complementaria.");
                stageObserver.accept(AnalysisErrorCatalog.Stage.CONFIGURACION_PROVEEDOR);
                try {answer=provider.analyzeStructured(GroqDocumentAiProvider.FOLDER_SYSTEM,messages,DocumentAiProvider.StructuredOutputContract.FOLDER_INCREMENTAL,observer);calls++;}
                catch(RuntimeException error){calls++;if(isSplittable(error)){List<List<AnalysisContextPlanner.DocumentPart>> split=splitGroup(group);if(!split.isEmpty()){prepend(queue,split);continue groupLoop;}
                        if(mustPauseForRateLimit(error))throw error;
                        group.forEach(part->failedDocuments.putIfAbsent(part.fileId(),error));answer=null;break;}throw error;}
                if(!current.getAsBoolean())throw new IllegalStateException("El manifiesto cambió durante la solicitud complementaria.");
            }
            if(answer==null)continue;
            stageObserver.accept(AnalysisErrorCatalog.Stage.VALIDACION_RESPUESTA);
            Map<String,ResultadoDocumento> currentSources=new LinkedHashMap<>();for(var part:group){ResultadoDocumento source=sources.get(part.fileId());if(source!=null)currentSources.put(part.fileId(),source);}
            GroqAnalysisResponseValidator.ValidationResult validation;
            try {validation=responseValidator.validateIncrementalWithReport(answer,currentSources,groupSubmitted);}
            catch(GroqAnalysisResponseValidator.ResponseValidationException invalid){observer.validationFailed(invalid);throw invalid;}
            observer.validationOutcome(validation.safeMetadata());
            JsonNode delta=validation.response();
            state=merger.merge(state,delta);
            enforceResultLimit(state);
            for(var part:group)if(part.sha256()!=null)processed.put(partKey(part),part.sha256());
            stageObserver.accept(AnalysisErrorCatalog.Stage.CHECKPOINT);
            checkpoint.accept(new Checkpoint(++sequence,state.deepCopy(),Map.copyOf(processed),calls,group.size(),totalComplementaryRounds));
        }
        return new Result(state,calls,Map.copyOf(failedDocuments));
    }

    private int maxContentBudget(){return Math.max(256,planner.maxNewContentTokens());}
    private void enforceResultLimit(JsonNode result){int size=write(result).length();if(size>maxAccumulatedResultChars)throw new AnalysisErrorCatalog.AccumulatedResultLimitException(size,maxAccumulatedResultChars);}
    private List<AnalysisContextPlanner.DocumentPart> documentParts(ResultadoDocumento document,String hash){
        String text=document.texto();if(text!=null&&!text.isBlank()){
            List<AnalysisContextPlanner.PageRange> ranges=pageRanges(document,text);List<Integer> pages=ranges.stream().map(AnalysisContextPlanner.PageRange::page).distinct().toList();
            return AnalysisContextPlanner.hasUsefulText(text)?List.of(new AnalysisContextPlanner.DocumentPart(document.id(),document.nombre(),document.tipoMime(),text,hash,1,0,text.length(),pages,ranges)):List.of();
        }
        if(document.paginas()==null)return List.of();List<AnalysisContextPlanner.DocumentPart> parts=new ArrayList<>();int offset=0,part=1;
        for(var page:document.paginas()){
            String pageText=page.texto();if(!AnalysisContextPlanner.hasUsefulText(pageText))continue;
            int end=offset+pageText.length();var range=new AnalysisContextPlanner.PageRange(page.pagina(),offset,end);
            parts.add(new AnalysisContextPlanner.DocumentPart(document.id(),document.nombre(),document.tipoMime(),pageText,hash,part++,offset,end,List.of(page.pagina()),List.of(range)));
            offset=end+1;
        }
        return List.copyOf(parts);
    }
    private List<List<AnalysisContextPlanner.DocumentPart>> splitGroup(List<AnalysisContextPlanner.DocumentPart> group){
        if(group.size()>1){int middle=(group.size()+1)/2;return List.of(List.copyOf(group.subList(0,middle)),List.copyOf(group.subList(middle,group.size())));}
        if(group.isEmpty())return List.of();var part=group.getFirst();if(part.text().length()<=256)return List.of();
        int middle=part.text().length()/2;int boundary=part.text().lastIndexOf('\n',middle);if(boundary>part.text().length()/4)middle=boundary;
        int overlap=Math.min(planner.overlapChars(),Math.max(0,middle-1));int secondStart=Math.max(part.startOffset()+1,part.startOffset()+middle-overlap);
        int firstEnd=part.startOffset()+middle;int absoluteEnd=part.endOffset();
        List<AnalysisContextPlanner.DocumentPart> result=new ArrayList<>(2);
        result.add(slice(part,part.startOffset(),firstEnd,part.part()*2));result.add(slice(part,secondStart,absoluteEnd,part.part()*2+1));return List.of(List.copyOf(result));
    }
    private AnalysisContextPlanner.DocumentPart slice(AnalysisContextPlanner.DocumentPart part,int start,int end,int partNumber){
        List<Integer> pages=part.pageRanges().stream().filter(p->p.endOffset()>start&&p.startOffset()<end).map(AnalysisContextPlanner.PageRange::page).distinct().toList();
        int localStart=start-part.startOffset(),localEnd=end-part.startOffset();
        return new AnalysisContextPlanner.DocumentPart(part.fileId(),part.name(),part.mimeType(),part.text().substring(localStart,localEnd),part.sha256(),partNumber,start,end,pages,part.pageRanges());
    }
    private void prepend(ArrayDeque<List<AnalysisContextPlanner.DocumentPart>> queue,List<List<AnalysisContextPlanner.DocumentPart>> groups){for(int i=groups.size()-1;i>=0;i--)queue.addFirst(groups.get(i));}
    private boolean isSplittable(Throwable error){
        for(Throwable current=error;current!=null;current=current.getCause()){
            if(current instanceof AnalysisErrorCatalog.RequestPayloadTooLargeException||current instanceof AnalysisErrorCatalog.RequestInputTokensExceededException
                    ||current instanceof AnalysisErrorCatalog.ResponseTruncatedException||current instanceof AnalysisErrorCatalog.OutputBudgetExceededException
                    ||current instanceof AnalysisErrorCatalog.InputBudgetExceededException)return true;
            if(current instanceof org.springframework.web.client.RestClientResponseException response&&response.getStatusCode().value()==413)return true;
            if(current instanceof IllegalArgumentException argument&&("invalid folder response".equals(argument.getMessage())||"empty AI response".equals(argument.getMessage())))return true;
        }
        return false;
    }
    private boolean mustPauseForRateLimit(Throwable error){
        for(Throwable current=error;current!=null;current=current.getCause()){
            if(current instanceof QuotaDeferredException)return true;
            if(current instanceof AnalysisErrorCatalog.InputBudgetExceededException||current instanceof AnalysisErrorCatalog.OutputBudgetExceededException
                    ||current instanceof AnalysisErrorCatalog.RequestInputTokensExceededException)return true;
            if(current instanceof org.springframework.web.client.RestClientResponseException response&&response.getStatusCode().value()==429)return true;
        }return false;
    }

    private String retrieve(JsonNode request,Map<String,ResultadoDocumento> sources,Map<String,String> submitted,java.util.Set<String> deliveredPages,JsonNode state,String compactContext){
        JsonNode requests=request.path("solicitudes");
        if(!requests.isArray()||requests.isEmpty()||requests.size()>20)throw new IllegalArgumentException("Solicitud complementaria inválida.");
        StringBuilder result=new StringBuilder();int retrievedChars=0,accumulatedChars=submitted.values().stream().mapToInt(String::length).sum();
        for(JsonNode item:requests){
            String id=item.path("driveFileId").asText(null);ResultadoDocumento source=sources.get(id);
            if(source==null){result.append("\nNO_DISPONIBLE driveFileId=").append(id).append(" motivo=fuera_del_manifiesto");continue;}
            JsonNode pages=item.path("paginas");
            if(!pages.isArray()||pages.isEmpty()||pages.size()>10){result.append("\nNO_DISPONIBLE driveFileId=").append(id).append(" motivo=paginas_invalidas");continue;}
            for(JsonNode page:pages){
                if(!page.canConvertToInt()||page.intValue()<1){result.append("\nNO_DISPONIBLE driveFileId=").append(id).append(" motivo=pagina_invalida");continue;}
                var found=source.paginas()==null?null:source.paginas().stream().filter(p->p.pagina()==page.intValue()).findFirst().orElse(null);
                if(found==null||found.texto()==null){result.append("\nNO_DISPONIBLE driveFileId=").append(id).append(" pagina=").append(page.intValue()).append(" motivo=pagina_no_extraida");continue;}
                String pageKey=id+"#"+page.intValue();if(deliveredPages.contains(pageKey)){result.append("\nYA_ENTREGADO driveFileId=").append(id).append(" pagina=").append(page.intValue());continue;}
                int fixed=AnalysisContextPlanner.estimateTokens(GroqDocumentAiProvider.FOLDER_SYSTEM)+AnalysisContextPlanner.estimateTokens(compactContext)
                        +AnalysisContextPlanner.estimateTokens(write(request))+REQUEST_FIXED_TOKEN_MARGIN;
                int remaining=Math.min(contextTokens-outputTokens-safetyTokens-1800-AnalysisContextPlanner.estimateTokens(write(state))-AnalysisContextPlanner.estimateTokens(write(request)),maxRequestInputTokens-fixed);
                int maxChars=Math.max(0,remaining*3/2);
                if(retrievedChars+found.texto().length()>maxChars){result.append("\nNO_DISPONIBLE driveFileId=").append(id).append(" pagina=").append(page.intValue()).append(" motivo=presupuesto_contexto");continue;}
                String prior=submitted.getOrDefault(id,"");if(prior.contains(found.texto())){deliveredPages.add(pageKey);result.append("\nYA_ENTREGADO driveFileId=").append(id).append(" pagina=").append(page.intValue());continue;}
                int nextChars=accumulatedChars+found.texto().length()+(prior.isEmpty()?0:1);
                if(nextChars>maxAccumulatedSourceChars)throw new AnalysisErrorCatalog.AccumulatedSourceTextLimitException(nextChars,maxAccumulatedSourceChars);
                submitted.put(id,prior.isEmpty()?found.texto():prior+"\n"+found.texto());accumulatedChars=nextChars;deliveredPages.add(pageKey);
                retrievedChars+=found.texto().length();
                result.append("\n[DOCUMENTO driveFileId=").append(id).append(" nombre=").append(source.nombre()).append(" pagina=").append(page.intValue()).append("]\n").append(found.texto());
            }
        }
        return result.toString();
    }

    private boolean isRequest(JsonNode node){return node!=null&&"SOLICITAR_FRAGMENTOS".equals(node.path("accion").asText());}
    private boolean isFinal(JsonNode node){return node!=null&&node.isObject()&&node.has("licitacion")&&(node.path("licitacion").isNull()||node.path("licitacion").isObject())&&node.path("contratos").isArray();}
    private JsonNode empty(){ObjectNode node=mapper.createObjectNode();node.putNull("licitacion");node.putArray("contratos");return node;}
    private String write(JsonNode node){try{return mapper.writeValueAsString(node);}catch(Exception e){throw new IllegalStateException(e);}}
    private void markCoveredPages(AnalysisContextPlanner.DocumentPart part,java.util.Set<String> deliveredPages){
        for(var range:part.pageRanges())if(part.startOffset()<=range.startOffset()&&part.endOffset()>=range.endOffset())deliveredPages.add(part.fileId()+"#"+range.page());
    }
    private List<AnalysisContextPlanner.PageRange> pageRanges(ResultadoDocumento document,String text){
        if(document.paginas()==null)return List.of();List<AnalysisContextPlanner.PageRange> ranges=new ArrayList<>();int cursor=0;
        for(var page:document.paginas()){String pageText=page.texto();if(pageText==null||pageText.isBlank())continue;int start=text.indexOf(pageText,cursor);if(start<0)start=text.indexOf(pageText);
            if(start>=0){int end=start+pageText.length();ranges.add(new AnalysisContextPlanner.PageRange(page.pagina(),start,end));cursor=end;}}
        return List.copyOf(ranges);
    }
    private String partKey(AnalysisContextPlanner.DocumentPart part){return part.fileId()+"#"+part.startOffset()+"-"+part.endOffset();}
    private String processedHash(AnalysisContextPlanner.DocumentPart part,Map<String,String> existing){
        String hash=existing.get(partKey(part));if(hash!=null)return hash;
        if(part.part()==1&&part.startOffset()==0){hash=existing.get(part.fileId()+"#1");if(hash!=null)return hash;}
        List<int[]> ranges=new ArrayList<>();String rangeHash=null;
        for(var entry:existing.entrySet()){
            int marker=entry.getKey().lastIndexOf('#');if(marker<0||!entry.getKey().substring(0,marker).equals(part.fileId()))continue;
            String[] offsets=entry.getKey().substring(marker+1).split("-",-1);if(offsets.length!=2)continue;
            try{int start=Integer.parseInt(offsets[0]),end=Integer.parseInt(offsets[1]);if(start<=part.startOffset()&&end>=part.endOffset())return entry.getValue();
                if(part.sha256()!=null&&part.sha256().equals(entry.getValue())&&end>part.startOffset()&&start<part.endOffset()){ranges.add(new int[]{start,end});rangeHash=entry.getValue();}}
            catch(NumberFormatException ignored){}
        }
        if(rangeHash!=null&&!ranges.isEmpty()){
            ranges.sort(java.util.Comparator.comparingInt(r->r[0]));int covered=part.startOffset();
            for(int[] range:ranges){if(range[0]>covered)break;covered=Math.max(covered,range[1]);if(covered>=part.endOffset())return rangeHash;}
        }
        return null;
    }

    /** Excludes already checkpointed byte ranges even when a changed context produces different chunk boundaries. */
    private List<AnalysisContextPlanner.DocumentPart> unprocessedParts(AnalysisContextPlanner.DocumentPart part,Map<String,String> existing){
        if(part.sha256()==null)return List.of(part);
        String exact=processedHash(part,existing);if(part.sha256().equals(exact))return List.of();
        List<int[]> covered=new ArrayList<>();
        for(var entry:existing.entrySet()){
            int marker=entry.getKey().lastIndexOf('#');if(marker<0||!entry.getKey().substring(0,marker).equals(part.fileId())||!part.sha256().equals(entry.getValue()))continue;
            String[] offsets=entry.getKey().substring(marker+1).split("-",-1);if(offsets.length!=2)continue;
            try{int start=Integer.parseInt(offsets[0]),end=Integer.parseInt(offsets[1]);if(end>part.startOffset()&&start<part.endOffset())covered.add(new int[]{Math.max(start,part.startOffset()),Math.min(end,part.endOffset())});}
            catch(NumberFormatException ignored){}
        }
        if(covered.isEmpty())return List.of(part);
        covered.sort(java.util.Comparator.comparingInt(r->r[0]));List<AnalysisContextPlanner.DocumentPart> remaining=new ArrayList<>();int cursor=part.startOffset();
        for(int[] range:covered){if(range[0]>cursor)remaining.add(slice(part,cursor,range[0],part.part()));cursor=Math.max(cursor,range[1]);if(cursor>=part.endOffset())break;}
        if(cursor<part.endOffset())remaining.add(slice(part,cursor,part.endOffset(),part.part()));
        return List.copyOf(remaining);
    }

    record Result(JsonNode response,int apiCalls,Map<String,Throwable> failedDocuments){}
    record Checkpoint(int sequence,JsonNode state,Map<String,String> processed,int apiCalls,int documentsInGroup,int complementaryRounds){}
}
