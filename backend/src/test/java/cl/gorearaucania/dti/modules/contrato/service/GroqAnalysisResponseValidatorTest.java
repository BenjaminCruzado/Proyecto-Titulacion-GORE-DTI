package cl.gorearaucania.dti.modules.contrato.service;

import static org.junit.jupiter.api.Assertions.*;

import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ReferenciaPagina;
import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ResultadoDocumento;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class GroqAnalysisResponseValidatorTest {
    private final ObjectMapper mapper=new ObjectMapper();
    private final GroqAnalysisResponseValidator validator=new GroqAnalysisResponseValidator(mapper);

    @Test void keepsValidEvidenceAndDropsInvalidEvidenceWithoutLosingItsAlternative(){
        JsonNode output=validate(response("IDENTIFICADO", "\"evidencias\":["+evidence("file-1","Bases.pdf",1,"Nombre contractual exacto")+","+evidence("unknown","Other.pdf",1,"fantasma")+"]"));
        JsonNode field=output.path("licitacion").path("campos").path("nombreLicitacion");
        assertEquals("IDENTIFICADO",field.path("estado").asText());
        assertEquals(1,field.path("alternativas").size());
        assertEquals(1,field.path("alternativas").get(0).path("evidencias").size());
        assertEquals("file-1",field.path("alternativas").get(0).path("evidencias").get(0).path("driveFileId").asText());
    }

    @Test void statusIsDerivedFromOneDistinctValueRatherThanTheModelsContradictoryLabel(){
        JsonNode output=validate(response("CONTRADICTORIO", "\"evidencias\":["+evidence("file-1","Bases.pdf",1,"Nombre contractual exacto")+"]"));
        JsonNode field=output.path("licitacion").path("campos").path("nombreLicitacion");
        assertEquals("IDENTIFICADO",field.path("estado").asText());
        assertEquals(1,field.path("alternativas").size());
    }

    @Test void multipleDifferentCandidatesBecomeContradictoryEvenIfTheModelLabelsThemIdentified(){
        var input=incrementalResponse("IDENTIFICADO", "\"evidencias\":["+evidence("file-1","Bases.pdf",1,"Nombre contractual exacto")+"]");
        var alternatives=(tools.jackson.databind.node.ArrayNode)input.path("licitacion").path("campos").path("nombreLicitacion").path("alternativas");
        var second=mapper.createObjectNode();second.put("valor","Otra denominación");second.set("evidencias",mapper.readTree("["+evidence("file-1","Bases.pdf",1,"Nombre contractual exacto")+"]"));alternatives.add(second);
        JsonNode output=validator.validateIncremental(input,java.util.Map.of("file-1",document()),java.util.Map.of("file-1","Nombre contractual exacto"));
        assertEquals("CONTRADICTORIO",output.path("licitacion").path("campos").path("nombreLicitacion").path("estado").asText());
    }

    @Test void alternativeWithoutValidEvidenceBecomesAbsent(){
        JsonNode output=validate(response("IDENTIFICADO", "\"evidencias\":["+evidence("file-1","Bases.pdf",3,"Nombre contractual exacto")+"]"));
        JsonNode field=output.path("licitacion").path("campos").path("nombreLicitacion");
        assertEquals("AUSENTE",field.path("estado").asText());assertTrue(field.path("alternativas").isEmpty());
    }

    @Test void malformedGeneralStructureIsRejected(){
        var error=assertThrows(GroqAnalysisResponseValidator.ResponseValidationException.class,()->validator.validateIncremental(mapper.createObjectNode().putArray("contratos"),java.util.Map.of("file-1",document()),java.util.Map.of()));
        assertEquals("$",error.path());
    }

    @Test void eachGroqResponseMustCiteTheDocumentItReceived(){
        JsonNode output=validate(response("IDENTIFICADO", "\"evidencias\":["+evidence("file-other","Other.pdf",null,"Nombre contractual exacto")+"]"));
        assertEquals("AUSENTE",output.path("licitacion").path("campos").path("nombreLicitacion").path("estado").asText());
    }

    @Test void incrementalFormatAcceptsSparseFieldsAndDropsInvalidEvidenceIndividually(){
        var response=mapper.createObjectNode();var license=response.putObject("licitacion");var fields=license.putObject("campos");
        var field=fields.putObject("nombreLicitacion");field.put("estado","IDENTIFICADO");var alternatives=field.putArray("alternativas");var alternative=alternatives.addObject();alternative.put("valor","Nombre contractual exacto");
        var evidence=alternative.putArray("evidencias");evidence.add(mapper.readTree(evidence("file-1","Bases.pdf",1,"Nombre contractual exacto")));evidence.add(mapper.readTree(evidence("wrong","Otro.pdf",1,"Nombre contractual exacto")));
        response.putArray("contratos");JsonNode output=validator.validateIncremental(response,java.util.Map.of("file-1",document()),java.util.Map.of("file-1","Nombre contractual exacto"));
        assertEquals(1,output.path("licitacion").path("campos").size());var clean=output.path("licitacion").path("campos").path("nombreLicitacion");
        assertEquals("IDENTIFICADO",clean.path("estado").asText());assertEquals(1,clean.path("alternativas").get(0).path("evidencias").size());
    }

    @Test void incrementalTenderStateAcceptsOnlyCatalogValuesAndCanonicalizesThem(){
        var input=mapper.createObjectNode();var fields=input.putObject("licitacion").putObject("campos");var field=fields.putObject("estadoLicitacion");field.put("estado","IDENTIFICADO");var alternative=field.putArray("alternativas").addObject();alternative.put("valor","en evaluacion");
        alternative.set("evidencias",mapper.readTree("[{\"tipo\":\"INFERIDA\",\"driveFileId\":\"file-1\",\"nombreDocumento\":\"Bases.pdf\",\"pagina\":1,\"ubicacion\":\"Acta oficial\",\"fragmento\":\"Nombre contractual exacto\"}]"));input.putArray("contratos");
        JsonNode output=validator.validateIncremental(input,java.util.Map.of("file-1",document()),java.util.Map.of("file-1","Nombre contractual exacto"));
        assertEquals("En evaluación",output.path("licitacion").path("campos").path("estadoLicitacion").path("alternativas").get(0).path("valor").asText());
        alternative.put("valor","Proceso cerrado por plazo vencido");
        var error=assertThrows(GroqAnalysisResponseValidator.ResponseValidationException.class,()->validator.validateIncremental(input,java.util.Map.of("file-1",document()),java.util.Map.of("file-1","Nombre contractual exacto")));
        assertEquals("licitacion.campos.estadoLicitacion.alternativas[0].valor",error.path());
    }

    @Test void exactDuplicateCitationsFromChunkOverlapAreRemovedButIndependentLocationsRemain(){
        String exact=evidence("file-1","Bases.pdf",1,"Nombre contractual exacto");
        String otherLocation=exact.replace("\"ubicacion\":null","\"ubicacion\":\"Sección 2\"");
        JsonNode output=validate(response("IDENTIFICADO", "\"evidencias\":["+exact+","+exact+","+otherLocation+"]"));
        var citations=output.path("licitacion").path("campos").path("nombreLicitacion").path("alternativas").get(0).path("evidencias");
        assertEquals(2,citations.size());assertEquals("Sección 2",citations.get(1).path("ubicacion").asText());
    }

    @Test void folderValidationKeepsEvidenceFromAnotherManifestDocumentOnlyWhenSubmitted(){
        var other=new ResultadoDocumento("file-2","Resolucion.pdf","application/pdf",null,"EXTRAIDO","Nombre contractual exacto",1,
                List.of(new ReferenciaPagina(1,"Nombre contractual exacto")),false,null,null,null,null,null,null,null,null);
        JsonNode cross=response("IDENTIFICADO", "\"evidencias\":["+evidence("file-2","Resolucion.pdf",1,"Nombre contractual exacto")+"]");
        JsonNode kept=validator.validate(cross,java.util.Map.of("file-1",document(),"file-2",other),java.util.Map.of("file-1","Nombre contractual exacto","file-2","Nombre contractual exacto"));
        assertEquals("file-2",kept.path("licitacion").path("campos").path("nombreLicitacion").path("alternativas").get(0).path("evidencias").get(0).path("driveFileId").asText());
        JsonNode notSubmitted=validator.validate(cross,java.util.Map.of("file-1",document(),"file-2",other),java.util.Map.of("file-1","Nombre contractual exacto"));
        assertEquals("AUSENTE",notSubmitted.path("licitacion").path("campos").path("nombreLicitacion").path("estado").asText());
    }

    @Test void rejectsCitationWithWrongDocumentNameOrTextOutsideSubmittedChunk(){
        JsonNode wrongName=validate(response("IDENTIFICADO", "\"evidencias\":["+evidence("file-1","Renamed.pdf",1,"Nombre contractual exacto")+"]"));
        assertEquals("AUSENTE",wrongName.path("licitacion").path("campos").path("nombreLicitacion").path("estado").asText());
        String wrongChunkEvidence="{\"tipo\":\"EXPLICITA\",\"driveFileId\":\"file-1\",\"nombreDocumento\":\"Bases.pdf\",\"pagina\":1,\"ubicacion\":null,\"fragmento\":\"texto solo de otra parte\"}";
        JsonNode outsideChunk=validate(response("IDENTIFICADO", "\"evidencias\":["+wrongChunkEvidence+"]"));
        assertEquals("AUSENTE",outsideChunk.path("licitacion").path("campos").path("nombreLicitacion").path("estado").asText());
    }

    @Test void rejectsMissingCamposAndDirectEntityFieldsWithExactSafePath(){
        var missing=mapper.createObjectNode();missing.putObject("licitacion");missing.putArray("contratos");
        var error=assertThrows(GroqAnalysisResponseValidator.ResponseValidationException.class,()->validator.validateIncremental(missing,java.util.Map.of("file-1",document()),java.util.Map.of()));
        assertEquals("licitacion.campos",error.path());assertTrue(error.getMessage().contains("objeto ausente"));
        var direct=mapper.createObjectNode();direct.putObject("licitacion").putObject("nombreLicitacion");direct.putArray("contratos");
        error=assertThrows(GroqAnalysisResponseValidator.ResponseValidationException.class,()->validator.validateIncremental(direct,java.util.Map.of("file-1",document()),java.util.Map.of()));
        assertEquals("licitacion.nombreLicitacion",error.path());
    }

    @Test void evidenceOutsideSubmittedChunkIsRejectedEvenWhenPresentInFullExtraction(){
        String full="Inicio\nNombre   contractual\nexacto\nFin";
        var source=new ResultadoDocumento("file-1","Bases.pdf","application/pdf",null,"EXTRAIDO",full,1,
                List.of(new ReferenciaPagina(1,full)),false,null,null,null,null,null,null,null,null);
        JsonNode input=incrementalResponse("IDENTIFICADO", "\"evidencias\":["+evidence("file-1","Bases.pdf",1,"Nombre contractual exacto")+"]");
        JsonNode output=validator.validateIncremental(input,java.util.Map.of("file-1",source),java.util.Map.of("file-1","Inicio"));
        assertTrue(output.path("licitacion").isNull());
    }

    @Test void validationReportDiscardsOnlyInvalidEvidenceAndDoesNotExposeCitationText(){
        String input=incrementalResponse("IDENTIFICADO", "\"evidencias\":["+evidence("file-1","Bases.pdf",1,"Nombre contractual exacto")+","+evidence("file-1","Bases.pdf",1,"no está en el documento")+"]").toString();
        try{
            var parsed=mapper.readTree(input);var report=validator.validateIncrementalWithReport(parsed,java.util.Map.of("file-1",document()),java.util.Map.of("file-1","Nombre contractual exacto"));
            assertEquals(1,report.safeMetadata().path("evidenciasRechazadas").asInt());assertTrue(report.safeMetadata().toString().contains("FRAGMENTO_NO_ENVIADO_EN_ESTE_TURNO"));
            assertFalse(report.safeMetadata().toString().contains("no está en el documento"));assertEquals(1,report.response().path("licitacion").path("campos").path("nombreLicitacion").path("alternativas").get(0).path("evidencias").size());
        }catch(Exception e){throw new AssertionError(e);}
    }

    @Test void renewalFlagRequiresExplicitEvidence(){
        var root=mapper.createObjectNode();root.putNull("licitacion");var contracts=root.putArray("contratos");var fields=contracts.addObject().putObject("campos");
        for(String name:List.of("numeroContrato","tipoContrato","nombreContrato","rutProveedor","razonSocialProveedor","correoProveedor","fechaInicio","fechaTermino","montoTotal","estadoContrato","numeroLicitacionId","numeroContratoOrigen")){
            var field=fields.putObject(name);field.put("estado","AUSENTE");field.putArray("alternativas");
        }
        var renewal=fields.putObject("permiteRenovacion");renewal.put("estado","IDENTIFICADO");var alternatives=renewal.putArray("alternativas");var alternative=alternatives.addObject();alternative.put("valor",true);
        alternative.set("evidencias",mapper.readTree("[{\"tipo\":\"INFERIDA\",\"driveFileId\":\"file-1\",\"nombreDocumento\":\"Bases.pdf\",\"pagina\":1,\"ubicacion\":\"Cláusula\",\"fragmento\":\"Nombre contractual exacto\"}]"));
        JsonNode output=validator.validate(root,document(),"Nombre contractual exacto");
        assertEquals("AUSENTE",output.path("contratos").get(0).path("campos").path("permiteRenovacion").path("estado").asText());
    }

    private JsonNode validate(JsonNode input){return validator.validate(input,document(),"Nombre contractual exacto");}
    private ResultadoDocumento document(){
        String text="Nombre contractual exacto";
        return new ResultadoDocumento("file-1","Bases.pdf","application/pdf",null,"EXTRAIDO",text,1,
                List.of(new ReferenciaPagina(1,text)),false,null,null,null,null,null,null,null,null);
    }
    private JsonNode response(String state,String alternative){
        var root=mapper.createObjectNode();var license=root.putObject("licitacion");var fields=license.putObject("campos");
        for(String name:List.of("numeroLicitacionId","estadoLicitacion","nombreLicitacion","fechaPublicacion","fechaCierre","fechaAdjudicacion","fechaResolucionAdjudicacion","numeroResolucionAdjudicacion","presupuestoEstimado","montoAdjudicado")){
            var field=fields.putObject(name);if("nombreLicitacion".equals(name)){field.put("estado",state);var values=field.putArray("alternativas");values.add(mapper.readTree("{\"valor\":\"Nombre contractual exacto\","+alternative+"}"));}
            else {field.put("estado","AUSENTE");field.putArray("alternativas");}
        }
        root.putArray("contratos");return root;
    }
    private JsonNode incrementalResponse(String state,String alternative){
        var root=mapper.createObjectNode();var fields=root.putObject("licitacion").putObject("campos");var field=fields.putObject("nombreLicitacion");field.put("estado",state);field.putArray("alternativas").add(mapper.readTree("{\"valor\":\"Nombre contractual exacto\","+alternative+"}"));root.putArray("contratos");return root;
    }
    private String evidence(String file,String name,Integer page,String fragment){
        String p=page==null?"null":page.toString();
        return "{\"tipo\":\"EXPLICITA\",\"driveFileId\":\""+file+"\",\"nombreDocumento\":\""+name+"\",\"pagina\":"+p+",\"ubicacion\":null,\"fragmento\":\""+fragment+"\"}";
    }
}
