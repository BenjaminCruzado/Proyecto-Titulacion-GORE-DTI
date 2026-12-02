package cl.gorearaucania.dti.modules.contrato.service;

import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ResultadoDocumento;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** Validates Groq's per-document output and removes unsupported citations individually. */
final class GroqAnalysisResponseValidator {
    private static final Set<String> LICENSE_FIELDS = Set.of("numeroLicitacionId", "estadoLicitacion", "nombreLicitacion",
            "fechaPublicacion", "fechaCierre", "fechaAdjudicacion", "fechaResolucionAdjudicacion",
            "numeroResolucionAdjudicacion", "presupuestoEstimado", "montoAdjudicado");
    private static final Set<String> CONTRACT_FIELDS = Set.of("numeroContrato", "tipoContrato", "nombreContrato", "rutProveedor",
            "razonSocialProveedor", "correoProveedor", "fechaInicio", "fechaTermino", "montoTotal", "estadoContrato",
            "numeroLicitacionId", "numeroContratoOrigen", "permiteRenovacion");
    private static final Set<String> DATE_FIELDS = Set.of("fechaPublicacion", "fechaCierre", "fechaAdjudicacion", "fechaResolucionAdjudicacion", "fechaInicio", "fechaTermino");
    private static final Set<String> AMOUNT_FIELDS = Set.of("presupuestoEstimado", "montoAdjudicado", "montoTotal");
    private final ObjectMapper mapper;

    static final class ResponseValidationException extends IllegalArgumentException {
        private final String code;
        private final String path;
        ResponseValidationException(String code,String path,String reason){super(path+": "+reason);this.code=code;this.path=path;}
        String code(){return code;} String path(){return path;}
    }
    record ValidationResult(JsonNode response,JsonNode safeMetadata) {}

    GroqAnalysisResponseValidator(ObjectMapper mapper) { this.mapper = mapper; }

    JsonNode validate(JsonNode response, ResultadoDocumento source, String submittedText) {
        return validate(response,Map.of(source.id(),source),Map.of(source.id(),submittedText));
    }

    JsonNode validate(JsonNode response, Map<String,ResultadoDocumento> sources, Map<String,String> submittedBySource) {
        if (response == null || !response.isObject() || !response.has("licitacion")
                || !(response.path("licitacion").isNull() || response.path("licitacion").isObject())
                || !response.path("contratos").isArray()) invalid();
        ObjectNode result = mapper.createObjectNode();
        JsonNode license = response.path("licitacion");
        result.set("licitacion", license.isNull() ? mapper.nullNode() : validateEntity(license, "LICITACION", sources, submittedBySource));
        ArrayNode contracts = result.putArray("contratos");
        for (JsonNode contract : response.path("contratos")) contracts.add(validateEntity(contract, "CONTRATO", sources, submittedBySource));
        return result;
    }

    /** Validates only findings from the current fragment; absent fields are deliberately omitted. */
    JsonNode validateIncremental(JsonNode response,Map<String,ResultadoDocumento> sources,Map<String,String> submittedBySource){
        return validateIncrementalWithReport(response,sources,submittedBySource).response();
    }

    ValidationResult validateIncrementalWithReport(JsonNode response,Map<String,ResultadoDocumento> sources,Map<String,String> submittedBySource){
        if(response==null||!response.isObject())invalid("$","objeto requerido");
        if(!response.has("licitacion"))invalid("licitacion","propiedad requerida");
        if(!(response.path("licitacion").isNull()||response.path("licitacion").isObject()))invalid("licitacion","debe ser objeto o null");
        if(!response.path("contratos").isArray())invalid("contratos","debe ser arreglo");
        for(String key:List.of("licitacion","contratos"))if(!response.has(key))invalid(key,"propiedad requerida");
        for(var p:response.properties())if(!Set.of("licitacion","contratos").contains(p.getKey()))invalid("$","propiedad no permitida");
        List<String> rejected=new ArrayList<>();
        ObjectNode result=mapper.createObjectNode();JsonNode license=response.path("licitacion");
        result.set("licitacion",license.isNull()?mapper.nullNode():validateIncrementalEntity(license,"LICITACION","licitacion",sources,submittedBySource,rejected));
        ArrayNode contracts=result.putArray("contratos");int i=0;for(JsonNode contract:response.path("contratos")){ObjectNode validated=validateIncrementalEntity(contract,"CONTRATO","contratos["+i+"]",sources,submittedBySource,rejected);if(hasEvidence(validated))contracts.add(validated);i++;}
        if(result.path("licitacion").isObject()&&!hasEvidence(result.path("licitacion")))result.putNull("licitacion");
        ObjectNode metadata=mapper.createObjectNode();metadata.put("evidenciasRecibidas",countEvidence(response));metadata.put("evidenciasRechazadas",rejected.size());ArrayNode rejectedPaths=metadata.putArray("evidenciasRechazadasDetalle");rejected.forEach(rejectedPaths::add);
        return new ValidationResult(result,metadata);
    }

    private ObjectNode validateIncrementalEntity(JsonNode entity,String type,String entityPath,Map<String,ResultadoDocumento> sources,Map<String,String> submittedBySource,List<String> rejected){
        Set<String> allowed="LICITACION".equals(type)?LICENSE_FIELDS:CONTRACT_FIELDS;JsonNode fields=entity.path("campos");
        if(!entity.isObject())invalid(entityPath,"debe ser objeto");
        Set<String> entityFields="LICITACION".equals(type)?LICENSE_FIELDS:CONTRACT_FIELDS;
        for(var p:entity.properties())if(!"campos".equals(p.getKey()))invalid(entityPath+(entityFields.contains(p.getKey())?"."+p.getKey():".propiedad_no_permitida"),"propiedad fuera de campos");
        if(!fields.isObject())invalid(entityPath+".campos","objeto ausente");ObjectNode out=mapper.createObjectNode();ObjectNode clean=out.putObject("campos");
        for(var property:fields.properties()){
            String path=entityPath+".campos."+property.getKey();if(!allowed.contains(property.getKey()))invalid(entityPath+".campos.<campo_no_permitido>","campo no permitido");JsonNode supplied=property.getValue();
            if(!supplied.isObject())invalid(path,"objeto de campo requerido");
            if("AUSENTE".equals(supplied.path("estado").asText()))invalid(path+".estado","AUSENTE no se admite en hallazgos incrementales");
            ObjectNode value=validateIncrementalField(property.getKey(),supplied,path,sources,submittedBySource,rejected);
            if(!value.path("alternativas").isEmpty())clean.set(property.getKey(),value);
        }
        return out;
    }

    private ObjectNode validateIncrementalField(String name,JsonNode field,String path,Map<String,ResultadoDocumento> sources,Map<String,String> submitted,List<String> rejected){
        JsonNode alternatives=field.path("alternativas");String state=field.path("estado").asText();
        if(!Set.of("IDENTIFICADO","CONTRADICTORIO").contains(state))invalid(path+".estado","estado incremental no permitido");
        if(!field.has("estado")||!field.has("alternativas"))invalid(path,"estado y alternativas son obligatorios");
        for(var p:field.properties())if(!Set.of("estado","alternativas").contains(p.getKey()))invalid(path+".propiedad_no_permitida","propiedad no permitida");
        if(!alternatives.isArray()||alternatives.isEmpty())invalid(path+".alternativas","se requiere al menos una alternativa");
        Map<String,ObjectNode> grouped=new LinkedHashMap<>();int ai=0;
        for(JsonNode alternative:alternatives){String ap=path+".alternativas["+ai+"]";if(!alternative.isObject()||!alternative.has("valor")||!alternative.path("evidencias").isArray())invalid(ap,"alternativa inválida");
            for(var p:alternative.properties())if(!Set.of("valor","evidencias").contains(p.getKey()))invalid(ap+".propiedad_no_permitida","propiedad no permitida");
            JsonNode value=alternative.path("valor");if(!validValue(name,value))invalid(ap+".valor","tipo o valor inválido");String key=value.isTextual()?value.asText().trim():value.toString();
            ObjectNode target=grouped.computeIfAbsent(key,k->{ObjectNode n=mapper.createObjectNode();n.set("valor",value.deepCopy());n.putArray("evidencias");return n;});ArrayNode evidenceOut=(ArrayNode)target.path("evidencias");int ei=0;
            for(JsonNode evidence:alternative.path("evidencias")){String ep=ap+".evidencias["+ei+"]";String rejection=evidenceRejection(evidence,sources,submitted);
                if(rejection!=null){rejected.add(ep+":"+rejection);ei++;continue;}
                if("permiteRenovacion".equals(name)&&!"EXPLICITA".equals(evidence.path("tipo").asText())){rejected.add(ep+":RENOVACION_REQUIERE_EVIDENCIA_EXPLICITA");ei++;continue;}
                ObjectNode valid=cleanEvidence(evidence);if(!hasExactEvidence(evidenceOut,valid))evidenceOut.add(valid);ei++;
            }ai++;
        }
        ObjectNode out=mapper.createObjectNode();ArrayNode kept=out.putArray("alternativas");grouped.values().stream().filter(a->!a.path("evidencias").isEmpty()).forEach(kept::add);
        if(kept.isEmpty())return out;
        if("IDENTIFICADO".equals(state)&&grouped.size()>1)invalid(path+".estado","IDENTIFICADO admite un único valor distinto");
        if("CONTRADICTORIO".equals(state)&&grouped.size()<2)invalid(path+".estado","CONTRADICTORIO requiere valores distintos");
        out.put("estado",kept.size()==1?"IDENTIFICADO":"CONTRADICTORIO");return out;
    }

    private int countEvidence(JsonNode response){int count=0;for(JsonNode entity:List.of(response.path("licitacion")))count+=countEvidenceInEntity(entity);for(JsonNode entity:response.path("contratos"))count+=countEvidenceInEntity(entity);return count;}
    private int countEvidenceInEntity(JsonNode entity){int count=0;for(JsonNode field:entity.path("campos"))for(JsonNode alt:field.path("alternativas"))count+=alt.path("evidencias").size();return count;}
    private ObjectNode cleanEvidence(JsonNode evidence){ObjectNode out=mapper.createObjectNode();for(String k:List.of("tipo","driveFileId","nombreDocumento","pagina","ubicacion","fragmento")){JsonNode v=evidence.get(k);out.set(k,v==null?mapper.nullNode():v.deepCopy());}return out;}
    private String evidenceRejection(JsonNode evidence,Map<String,ResultadoDocumento> sources,Map<String,String> submitted){
        if(!evidence.isObject())return "EVIDENCIA_NO_ES_OBJETO";String id=evidence.path("driveFileId").asText();ResultadoDocumento source=sources.get(id);
        Set<String> evidenceKeys=Set.of("tipo","driveFileId","nombreDocumento","pagina","ubicacion","fragmento");
        if(evidence.size()!=evidenceKeys.size()||!evidenceKeys.stream().allMatch(evidence::has))return "ESTRUCTURA_EVIDENCIA_INVALIDA";
        for(var p:evidence.properties())if(!evidenceKeys.contains(p.getKey()))return "ESTRUCTURA_EVIDENCIA_INVALIDA";
        if(source==null)return "DOCUMENTO_FUERA_DEL_TURNO";
        if(!List.of("EXTRAIDO","OCR_EXTRAIDO","SIN_CAMBIOS").contains(source.estado())||source.textoTruncado())return "EXTRACCION_NO_VIGENTE";
        if(!source.nombre().equals(evidence.path("nombreDocumento").asText()))return "NOMBRE_DOCUMENTO_NO_COINCIDE";
        if(!Set.of("EXPLICITA","INFERIDA").contains(evidence.path("tipo").asText()))return "TIPO_EVIDENCIA_INVALIDO";
        String fragment=evidence.path("fragmento").asText();if(fragment.isBlank())return "FRAGMENTO_VACIO";
        if(evidence.path("pagina").isMissingNode()||(!evidence.path("pagina").isNull()&&(!evidence.path("pagina").isInt()||evidence.path("pagina").intValue()<1)))return "PAGINA_INVALIDA";
        if(evidence.has("ubicacion")&&!evidence.path("ubicacion").isNull()&&!evidence.path("ubicacion").isTextual())return "UBICACION_INVALIDA";
        String sent=submitted.get(id);if(!containsNormalized(sent,fragment))return "FRAGMENTO_NO_ENVIADO_EN_ESTE_TURNO";
        if(!evidence.path("pagina").isNull()){
            int page=evidence.path("pagina").intValue();if(source.paginas()==null)return "PAGINAS_NO_DISPONIBLES";
            String text=source.paginas().stream().filter(p->p.pagina()==page).map(p->p.texto()).filter(java.util.Objects::nonNull).findFirst().orElse(null);
            if(text==null)return "PAGINA_NO_EXISTE";if(!containsNormalized(text,fragment))return "FRAGMENTO_NO_EN_PAGINA";
        }
        return null;
    }
    private boolean containsNormalized(String source,String fragment){return source!=null&&normalizeWhitespace(source).contains(normalizeWhitespace(fragment));}
    private String normalizeWhitespace(String value){return value.replaceAll("(?U)\\s+"," ").trim();}

    private boolean hasEvidence(JsonNode entity){for(JsonNode field:entity.path("campos"))if(!field.path("alternativas").isEmpty())return true;return false;}

    private ObjectNode validateEntity(JsonNode entity, String type, Map<String,ResultadoDocumento> sources, Map<String,String> submittedBySource) {
        Set<String> allowed = "LICITACION".equals(type) ? LICENSE_FIELDS : CONTRACT_FIELDS;
        JsonNode fields = entity.path("campos");
        if (!entity.isObject() || !fields.isObject() || fields.size() != allowed.size()) invalid();
        for (String field : allowed) if (!fields.has(field)) invalid();
        for (var field : fields.properties()) if (!allowed.contains(field.getKey())) invalid();
        ObjectNode out = mapper.createObjectNode();
        ObjectNode cleanFields = out.putObject("campos");
        for (String name : allowed) cleanFields.set(name, validateField(name, fields.path(name), sources, submittedBySource));
        return out;
    }

    private ObjectNode validateField(String name, JsonNode field, Map<String,ResultadoDocumento> sources, Map<String,String> submittedBySource) {
        if (!field.isObject() || !field.path("alternativas").isArray() || !Set.of("IDENTIFICADO", "CONTRADICTORIO", "AUSENTE").contains(field.path("estado").asText())) invalid();
        String suppliedState = field.path("estado").asText();
        ArrayNode alternatives = (ArrayNode) field.path("alternativas");
        if ("AUSENTE".equals(suppliedState) != alternatives.isEmpty()) invalid();
        Map<String,ObjectNode> byValue = new LinkedHashMap<>();
        for (JsonNode alternative : alternatives) {
            if (!alternative.isObject() || !alternative.has("valor") || !alternative.path("evidencias").isArray()
                    || !validValue(name, alternative.path("valor"))) invalid();
            JsonNode value = alternative.path("valor");
            String key = value.isTextual() ? value.asText().trim() : value.toString();
            ObjectNode grouped = byValue.computeIfAbsent(key, ignored -> {
                ObjectNode node = mapper.createObjectNode(); node.set("valor", value.deepCopy()); node.set("evidencias", mapper.createArrayNode()); return node;
            });
            ArrayNode evidenceOut = (ArrayNode) grouped.path("evidencias");
            for (JsonNode evidence : alternative.path("evidencias")) {
                if ("permiteRenovacion".equals(name) && !"EXPLICITA".equals(evidence.path("tipo").asText())) continue;
                ObjectNode valid = validateEvidence(evidence, sources, submittedBySource);
                // Exact duplicate citations can arise where adjacent chunks overlap. Keep distinct
                // locations, pages, extraction types and fragments as independent evidence.
                if (valid != null && !hasExactEvidence(evidenceOut,valid)) evidenceOut.add(valid);
            }
        }
        if ("IDENTIFICADO".equals(suppliedState) && alternatives.size() != 1) invalid();
        if ("CONTRADICTORIO".equals(suppliedState) && alternatives.size() < 2) invalid();

        ObjectNode out = mapper.createObjectNode(); ArrayNode kept = out.putArray("alternativas");
        for (ObjectNode alternative : byValue.values()) if (!alternative.path("evidencias").isEmpty()) kept.add(alternative);
        out.put("estado", kept.isEmpty() ? "AUSENTE" : kept.size() == 1 ? "IDENTIFICADO" : "CONTRADICTORIO");
        return out;
    }

    private boolean validValue(String field, JsonNode value) {
        if (DATE_FIELDS.contains(field)) {
            if (!value.isTextual()) return false;
            try { return LocalDate.parse(value.asText()).toString().equals(value.asText()); }
            catch (DateTimeParseException e) { return false; }
        }
        if ("permiteRenovacion".equals(field)) return value.isBoolean();
        if (AMOUNT_FIELDS.contains(field)) {
            if (value.isTextual()) return !value.asText().isBlank(); // Preserve currency-ambiguous source text.
            if (!value.isNumber()) return false;
            BigDecimal amount = value.decimalValue();
            return amount.signum() >= 0 && Math.max(0, amount.stripTrailingZeros().scale()) <= 2;
        }
        return value.isTextual() && !value.asText().isBlank();
    }

    private ObjectNode validateEvidence(JsonNode evidence, Map<String,ResultadoDocumento> sources, Map<String,String> submittedBySource) {
        if (!evidence.isObject()) return null;
        String type = evidence.path("tipo").asText();
        String fileId = evidence.path("driveFileId").asText();
        String fileName = evidence.path("nombreDocumento").asText();
        String fragment = evidence.path("fragmento").asText();
        ResultadoDocumento source=sources.get(fileId);
        String submittedText=submittedBySource.get(fileId);
        if (source==null || !Set.of("EXPLICITA", "INFERIDA").contains(type)
                || !source.nombre().equals(fileName) || fragment.isBlank()) return null;
        Integer page = evidence.path("pagina").isNull() ? null : evidence.path("pagina").canConvertToInt() ? evidence.path("pagina").intValue() : null;
        if (!evidence.has("pagina") || (!evidence.path("pagina").isNull() && page == null)) return null;
        String location = evidence.path("ubicacion").isNull() ? null : evidence.path("ubicacion").asText(null);
        if (evidence.has("ubicacion") && !evidence.path("ubicacion").isNull() && location == null) return null;
        if (submittedText == null || !submittedText.contains(fragment)) return null;
        if (page == null) {
            // submittedText is built only from the extracted source slices sent in this turn.
        } else {
            if (source.paginas() == null) return null;
            String pageText = source.paginas().stream().filter(p -> p.pagina() == page).map(p -> p.texto()).filter(s -> s != null).findFirst().orElse(null);
            if (pageText == null || !pageText.contains(fragment)) return null;
        }
        ObjectNode out = mapper.createObjectNode(); out.put("tipo", type); out.put("driveFileId", fileId);
        out.put("nombreDocumento", fileName); if (page == null) out.putNull("pagina"); else out.put("pagina", page);
        if (location == null) out.putNull("ubicacion"); else out.put("ubicacion", location);
        out.put("fragmento", fragment); return out;
    }

    private boolean hasExactEvidence(ArrayNode evidence,JsonNode candidate){for(JsonNode item:evidence)if(item.equals(candidate))return true;return false;}

    private static void invalid() {invalid("$","respuesta incompatible");}
    private static void invalid(String path,String reason){throw new ResponseValidationException("AI_RESPONSE_INVALID",path,reason);}
}
