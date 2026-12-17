package cl.gorearaucania.dti.modules.contrato.service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** Accumulates fragment findings verbatim. Semantic value/evidence consolidation belongs to the final AI pass. */
final class IncrementalAnalysisMerger {
    private final ObjectMapper mapper;
    IncrementalAnalysisMerger(ObjectMapper mapper){this.mapper=mapper;}

    ObjectNode merge(JsonNode current,JsonNode delta){
        ObjectNode result=current!=null&&current.isObject()?(ObjectNode)current.deepCopy():empty();
        if(!result.has("licitacion"))result.putNull("licitacion");
        if(!result.path("contratos").isArray())result.putArray("contratos");
        JsonNode license=delta.path("licitacion");
        if(license.isObject()){
            ObjectNode target=result.path("licitacion").isObject()?(ObjectNode)result.path("licitacion"):mapper.createObjectNode();
            if(!result.path("licitacion").isObject())result.set("licitacion",target);
            appendFields(target,license);
        }
        ArrayNode contracts=(ArrayNode)result.path("contratos");
        for(JsonNode contract:delta.path("contratos"))if(contract.isObject())contracts.add(contract.deepCopy());
        return result;
    }

    ObjectNode compactContext(JsonNode state){return mapper.createObjectNode();}

    private void appendFields(ObjectNode target,JsonNode incoming){
        ObjectNode fields=target.path("campos").isObject()?(ObjectNode)target.path("campos"):mapper.createObjectNode();
        if(!target.path("campos").isObject())target.set("campos",fields);
        for(var property:incoming.path("campos").properties()){
            JsonNode source=property.getValue();
            if(!source.path("alternativas").isArray()||source.path("alternativas").isEmpty())continue;
            ObjectNode destination=fields.path(property.getKey()).isObject()?(ObjectNode)fields.path(property.getKey()):mapper.createObjectNode();
            if(!fields.path(property.getKey()).isObject()){destination.putArray("alternativas");fields.set(property.getKey(),destination);}
            ArrayNode alternatives=(ArrayNode)destination.path("alternativas");
            for(JsonNode alternative:source.path("alternativas"))alternatives.add(alternative.deepCopy());
            destination.put("estado",alternatives.size()==1?"IDENTIFICADO":"CONTRADICTORIO");
        }
    }

    private ObjectNode empty(){ObjectNode out=mapper.createObjectNode();out.putNull("licitacion");out.putArray("contratos");return out;}
}
