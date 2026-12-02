package cl.gorearaucania.dti.modules.contrato.service;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** Merges validated per-fragment findings without allowing a later response to erase prior evidence. */
final class IncrementalAnalysisMerger {
    private static final Set<String> LICENSE_FIELDS=Set.of("nombreLicitacion","numeroLicitacionId","estadoLicitacion","fechaPublicacion","fechaCierre","fechaAdjudicacion","fechaResolucionAdjudicacion","numeroResolucionAdjudicacion","presupuestoEstimado","montoAdjudicado");
    private static final Set<String> CONTRACT_FIELDS=Set.of("numeroContrato","nombreContrato","tipoContrato","rutProveedor","razonSocialProveedor","correoProveedor","fechaInicio","fechaTermino","montoTotal","estadoContrato","numeroLicitacionId","numeroContratoOrigen","permiteRenovacion");
    private final ObjectMapper mapper;
    IncrementalAnalysisMerger(ObjectMapper mapper){this.mapper=mapper;}

    ObjectNode merge(JsonNode current,JsonNode delta){
        ObjectNode result=current!=null&&current.isObject()?((ObjectNode)current.deepCopy()):empty();
        if(!result.path("licitacion").isObject())result.putNull("licitacion");
        if(!result.path("contratos").isArray())result.putArray("contratos");
        JsonNode license=delta.path("licitacion");
        if(license.isObject()){
            ObjectNode target;if(result.path("licitacion").isObject())target=(ObjectNode)result.path("licitacion");else{target=emptyEntity(LICENSE_FIELDS);result.set("licitacion",target);}
            mergeEntity(target,license,LICENSE_FIELDS);
        }
        ArrayNode targetContracts=(ArrayNode)result.path("contratos");
        for(JsonNode incoming:delta.path("contratos"))if(incoming.isObject()){
            int target=findExistingContract(targetContracts,incoming);
            ObjectNode entity=target>=0?(ObjectNode)targetContracts.get(target):emptyEntity(CONTRACT_FIELDS);
            if(target<0)targetContracts.add(entity);
            mergeEntity(entity,incoming,CONTRACT_FIELDS);
        }
        return result;
    }

    ObjectNode compactContext(JsonNode state){
        ObjectNode context=mapper.createObjectNode();context.put("nota","Identidades resumidas para reconocer entidades existentes; no repetir los valores ni evidencias previos.");
        JsonNode license=state==null?null:state.path("licitacion");
        if(license!=null&&license.isObject())context.set("licitacion",identityFields(license.path("campos"),Set.of("numeroLicitacionId","nombreLicitacion")));
        ArrayNode contracts=context.putArray("contratos");if(state!=null&&state.path("contratos").isArray())for(JsonNode contract:state.path("contratos")){
            ObjectNode item=identityFields(contract.path("campos"),Set.of("numeroContrato","numeroLicitacionId","nombreContrato","rutProveedor","razonSocialProveedor"));
            if(!item.isEmpty())contracts.add(item);
        }
        return context;
    }

    private ObjectNode identityFields(JsonNode fields,Set<String> allowed){
        ObjectNode out=mapper.createObjectNode();for(String name:allowed){JsonNode field=fields.path(name);if(!"IDENTIFICADO".equals(field.path("estado").asText())||field.path("alternativas").size()!=1)continue;
            JsonNode value=field.path("alternativas").get(0).path("valor");if(value.isValueNode())out.set(name,value.deepCopy());}return out;
    }

    private int findExistingContract(ArrayNode existing,JsonNode incoming){
        String number=singleExplicitValue(incoming.path("campos").path("numeroContrato"));if(number==null)return -1;
        int found=-1;for(int i=0;i<existing.size();i++){String candidate=singleExplicitValue(existing.get(i).path("campos").path("numeroContrato"));if(candidate!=null&&normalize(candidate).equals(normalize(number))){if(found>=0)return -1;found=i;}}
        return found;
    }
    private String singleExplicitValue(JsonNode field){if(!"IDENTIFICADO".equals(field.path("estado").asText())||field.path("alternativas").size()!=1)return null;JsonNode alternative=field.path("alternativas").get(0);boolean explicit=false;for(JsonNode evidence:alternative.path("evidencias"))if("EXPLICITA".equals(evidence.path("tipo").asText()))explicit=true;JsonNode value=alternative.path("valor");return explicit&&value.isValueNode()?value.asText():null;}

    private void mergeEntity(ObjectNode target,JsonNode incoming,Set<String> allowed){
        JsonNode oldFields=target.path("campos");ObjectNode fields=oldFields.isObject()?(ObjectNode)oldFields:mapper.createObjectNode();if(!oldFields.isObject())target.set("campos",fields);
        for(var property:incoming.path("campos").properties()){String name=property.getKey();if(!allowed.contains(name))continue;JsonNode source=property.getValue();if(!source.path("alternativas").isArray()||source.path("alternativas").isEmpty())continue;
            ObjectNode destination=fields.has(name)&&fields.path(name).isObject()?(ObjectNode)fields.path(name):emptyField();if(!fields.has(name))fields.set(name,destination);
            Map<String,ObjectNode> alternatives=new LinkedHashMap<>();for(JsonNode value:destination.path("alternativas"))if(value.isObject())alternatives.put(valueKey(value.path("valor")),(ObjectNode)value);
            for(JsonNode value:source.path("alternativas")){JsonNode proposed=value.path("valor");if(!proposed.isValueNode()||!value.path("evidencias").isArray())continue;String key=valueKey(proposed);
                ObjectNode alternative=alternatives.get(key);if(alternative==null){alternative=mapper.createObjectNode();alternative.set("valor",proposed.deepCopy());alternative.putArray("evidencias");((ArrayNode)destination.path("alternativas")).add(alternative);alternatives.put(key,alternative);}
                ArrayNode evidence=(ArrayNode)alternative.path("evidencias");for(JsonNode item:value.path("evidencias"))if(!contains(evidence,item))evidence.add(item.deepCopy());
            }
            refreshState(destination);
        }
    }
    private void refreshState(ObjectNode field){int count=0;for(JsonNode item:field.path("alternativas"))if(item.path("evidencias").isArray()&&!item.path("evidencias").isEmpty())count++;field.put("estado",count==0?"AUSENTE":count==1?"IDENTIFICADO":"CONTRADICTORIO");}
    private boolean contains(ArrayNode items,JsonNode value){for(JsonNode item:items)if(item.equals(value))return true;return false;}
    private String valueKey(JsonNode value){if(value.isTextual())return "T:"+normalize(value.asText());if(value.isNumber())try{return "N:"+value.decimalValue().stripTrailingZeros().toPlainString();}catch(Exception ignored){}return value.toString();}
    private String normalize(String value){return Normalizer.normalize(value.trim(),Normalizer.Form.NFD).replaceAll("\\p{M}","").toUpperCase(Locale.ROOT);}
    private ObjectNode empty(){ObjectNode out=mapper.createObjectNode();out.putNull("licitacion");out.putArray("contratos");return out;}
    private ObjectNode emptyEntity(Set<String> fields){ObjectNode out=mapper.createObjectNode();ObjectNode values=out.putObject("campos");for(String name:fields)values.set(name,emptyField());return out;}
    private ObjectNode emptyField(){ObjectNode field=mapper.createObjectNode();field.put("estado","AUSENTE");field.putArray("alternativas");return field;}
}
