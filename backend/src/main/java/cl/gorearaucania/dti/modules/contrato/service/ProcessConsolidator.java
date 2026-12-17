package cl.gorearaucania.dti.modules.contrato.service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import java.text.Normalizer;
import java.util.*;

/** Conservative, deterministic process grouping. Shared vendor/service names never establish identity. */
public final class ProcessConsolidator {
    private final ObjectMapper mapper;
    public ProcessConsolidator(ObjectMapper mapper) { this.mapper = mapper; }

    public List<Consolidated> consolidate(List<Source> sources) {
        return consolidate(sources,Map.of(),true);
    }
    public List<Consolidated> consolidate(List<Source> sources,Map<String,String> manualProcessKeys) {
        return consolidate(sources,manualProcessKeys,true);
    }
    public List<Consolidated> consolidate(List<Source> sources,Map<String,String> manualProcessKeys,boolean completeCoverage) {
        Map<String,List<Source>> groups = new LinkedHashMap<>();
        for (Source source : sources) groups.computeIfAbsent(manualProcessKeys.getOrDefault(source.fileId(),processKey(source)), ignored -> new ArrayList<>()).add(source);
        List<Consolidated> result = new ArrayList<>();
        for (var entry : groups.entrySet()) {
            List<Source> group = entry.getValue();
            String processType = group.stream().map(Source::type).distinct().count() > 1 ? "MIXTO" : group.getFirst().type();
            String state = entry.getKey().startsWith("AMB:") ? "AMBIGUO" : "IDENTIFICADO";
            Set<String> docs = new LinkedHashSet<>(); group.forEach(s -> docs.add(s.fileId()));
            for (String type : group.stream().map(Source::type).distinct().toList()) {
                List<Source> typed = group.stream().filter(s -> s.type().equals(type)).toList();
                ObjectNode data = mapper.createObjectNode(); data.put("tipo", type); data.put("claveProceso",entry.getKey());
                data.put("tipoProceso",processType);data.put("estadoIdentificacion",state);
                data.put("identificacion", entry.getKey().substring(entry.getKey().indexOf(':')+1));
                ArrayNode documents=data.putArray("documentosRelacionados");
                Map<String, List<JsonNode>> fields = new LinkedHashMap<>();
                for(Source source:typed){
                    ObjectNode doc=documents.addObject();doc.put("driveFileId",source.fileId());doc.put("nombre",source.fileName());
                    source.data().path("campos").properties().forEach(p->{JsonNode cited=citation(source,p.getValue());if(completeCoverage||!cited.path("alternativas").isEmpty())fields.computeIfAbsent(p.getKey(),x->new ArrayList<>()).add(cited);});
                }
                ObjectNode merged=data.putObject("campos");
                for(var field:fields.entrySet()) merged.set(field.getKey(),merge(field.getValue()));
                List<String> expected="LICITACION".equals(type)
                        ?List.of("numeroLicitacionId","estadoLicitacion","nombreLicitacion","fechaPublicacion","fechaCierre","fechaAdjudicacion","fechaResolucionAdjudicacion","numeroResolucionAdjudicacion","presupuestoEstimado","montoAdjudicado")
                        :List.of("numeroContrato","tipoContrato","nombreContrato","rutProveedor","razonSocialProveedor","correoProveedor","fechaInicio","fechaTermino","montoTotal","estadoContrato","numeroLicitacionId","numeroContratoOrigen","permiteRenovacion");
                if(completeCoverage)for(String field:expected)if(!merged.has(field)){ObjectNode absent=merged.putObject(field);absent.put("estado","AUSENTE");absent.putArray("alternativas");}
                ArrayNode sourceDocs=data.putArray("documentosFuente");docs.forEach(sourceDocs::add);
                String name=bestName(typed);
                result.add(new Consolidated(entry.getKey(),processType,state,name,type,data,List.copyOf(docs)));
            }
        }
        return result;
    }

    /** Groups source proposals by conservative process identifiers without merging any field findings. */
    public List<Group> groups(List<Source> sources,Map<String,String> manualProcessKeys){
        Map<String,List<Source>> byProcess=new LinkedHashMap<>();
        for(Source source:sources)byProcess.computeIfAbsent(manualProcessKeys.getOrDefault(source.fileId(),processKey(source)),ignored->new ArrayList<>()).add(source);
        List<Group> result=new ArrayList<>();
        for(var entry:byProcess.entrySet()){
            List<Source> processSources=entry.getValue();String processType=processSources.stream().map(Source::type).distinct().count()>1?"MIXTO":processSources.getFirst().type();
            String state=entry.getKey().startsWith("AMB:")?"AMBIGUO":"IDENTIFICADO";
            List<String> fileIds=processSources.stream().map(Source::fileId).distinct().toList();
            for(String type:processSources.stream().map(Source::type).distinct().toList())
                result.add(new Group(entry.getKey(),processType,state,type,processSources.stream().filter(s->s.type().equals(type)).toList(),fileIds));
        }
        return List.copyOf(result);
    }

    private ObjectNode citation(Source source, JsonNode field) {
        ObjectNode out=mapper.createObjectNode();ArrayNode kept=out.putArray("alternativas");
        if(field.path("alternativas").isArray())for(JsonNode alternative:field.path("alternativas")){
            JsonNode value=alternative.path("valor");if(value.isMissingNode()||value.isNull()||!alternative.path("evidencias").isArray())continue;
            ObjectNode validAlternative=mapper.createObjectNode();validAlternative.set("valor",value.deepCopy());ArrayNode evidence=validAlternative.putArray("evidencias");
            for(JsonNode item:alternative.path("evidencias"))if(validEvidence(source,item))evidence.add(item.deepCopy());
            if(!evidence.isEmpty())kept.add(validAlternative);
        }
        out.put("estado",kept.isEmpty()?"AUSENTE":kept.size()==1?"IDENTIFICADO":"CONTRADICTORIO");return out;
    }

    private boolean validEvidence(Source source,JsonNode evidence){
        if(!evidence.isObject()||!Set.of("EXPLICITA","INFERIDA").contains(evidence.path("tipo").asText())
                ||!source.fileId().equals(evidence.path("driveFileId").asText())
                ||!source.fileName().equals(evidence.path("nombreDocumento").asText())
                ||!evidence.has("pagina")||(!evidence.path("pagina").isNull()&&(!evidence.path("pagina").canConvertToInt()||evidence.path("pagina").intValue()<1))
                ||!evidence.has("ubicacion")||(!evidence.path("ubicacion").isNull()&&!evidence.path("ubicacion").isTextual())
                ||!evidence.path("fragmento").isTextual()||evidence.path("fragmento").asText().isBlank())return false;
        return true;
    }

    private ObjectNode merge(List<JsonNode> candidates) {
        ObjectNode out=mapper.createObjectNode();Map<String,ObjectNode> alternatives=new LinkedHashMap<>();
        for(JsonNode candidate:candidates)for(JsonNode alternative:candidate.path("alternativas")){
            JsonNode value=alternative.path("valor");if(value.isMissingNode()||value.isNull())continue;
            String key=normalizeValue(value);ObjectNode merged=alternatives.computeIfAbsent(key,ignored->{ObjectNode a=mapper.createObjectNode();a.set("valor",value.deepCopy());a.putArray("evidencias");return a;});
            ArrayNode evidence=(ArrayNode)merged.path("evidencias");
            for(JsonNode citation:alternative.path("evidencias"))if(!containsEvidence(evidence,citation))evidence.add(citation.deepCopy());
        }
        ArrayNode result=out.putArray("alternativas");alternatives.values().stream().filter(a->!a.path("evidencias").isEmpty()).forEach(result::add);
        out.put("estado",result.isEmpty()?"AUSENTE":result.size()==1?"IDENTIFICADO":"CONTRADICTORIO");return out;
    }

    private boolean containsEvidence(ArrayNode existing,JsonNode candidate){
        for(JsonNode item:existing)if(item.equals(candidate))return true;return false;
    }

    private String processKey(Source source) {
        JsonNode fields=source.data().path("campos");
        String tender=value(fields,"numeroLicitacionId");
        if(tender!=null)return "LIC:"+normalizeId(tender);
        String contract=value(fields,"numeroContrato");
        if("CONTRATO".equals(source.type())&&contract!=null)return "CON:"+normalizeId(contract);
        String token=source.proposalId().replace("-","");if(token.length()>12)token=token.substring(0,12);
        return "AMB:"+source.type()+":"+source.fileId()+":"+token;
    }
    private static String value(JsonNode fields,String name){JsonNode field=fields.path(name);JsonNode alternatives=field.path("alternativas");if(!alternatives.isArray()||alternatives.isEmpty())return null;String selected=null;
        for(JsonNode alternative:alternatives){JsonNode v=alternative.path("valor");boolean explicit=false;for(JsonNode evidence:alternative.path("evidencias"))if("EXPLICITA".equals(evidence.path("tipo").asText())&&!evidence.path("fragmento").asText("").isBlank())explicit=true;
            if(!explicit||(!v.isTextual()&&!v.isNumber()))return null;String x=v.asText().trim();if(x.isBlank())return null;if(selected!=null&&!normalizeId(selected).equals(normalizeId(x)))return null;selected=x;}
        return selected;}
    private static String normalizeId(String id){return Normalizer.normalize(id,Normalizer.Form.NFD).replaceAll("\\p{M}","").toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]","");}
    private static String normalizeValue(JsonNode v){return v.isTextual()?v.asText().trim().toLowerCase(Locale.ROOT):v.toString();}
    private static String bestName(List<Source> sources){for(Source s:sources){String n=value(s.data().path("campos"),"nombreLicitacion");if(n==null)n=value(s.data().path("campos"),"nombreContrato");if(n!=null)return n;}return "Proceso sin identificar";}
    public record Source(String proposalId,String type,String fileId,String fileName,JsonNode data){}
    public record Group(String key,String processType,String identificationState,String type,List<Source> sources,List<String> fileIds){}
    public record Consolidated(String key,String processType,String identificationState,String name,String type,ObjectNode data,List<String> fileIds){}
}
