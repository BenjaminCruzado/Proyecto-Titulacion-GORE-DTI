package cl.gorearaucania.dti.modules.contrato.service;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class ProcessConsolidatorTest {
    private final ObjectMapper mapper=new ObjectMapper();
    private final ProcessConsolidator consolidator=new ProcessConsolidator(mapper);

    @Test void consolidatesComplementaryDocumentsForOneTenderAndKeepsEvidence() {
        var result=consolidator.consolidate(List.of(source("p1","LICITACION","bases","Bases.pdf","numeroLicitacionId","1234-5-LQ26","nombreLicitacion","Servicio TI"),
                source("p2","LICITACION","resolution","Resolucion.pdf","numeroLicitacionId","1234-5-LQ26","montoAdjudicado","1000")));
        assertEquals(1,result.size());assertEquals(2,result.getFirst().fileIds().size());
        assertEquals("Servicio TI",result.getFirst().data().path("campos").path("nombreLicitacion").path("alternativas").get(0).path("valor").asText());
        assertEquals("resolution",result.getFirst().data().path("campos").path("montoAdjudicado").path("alternativas").get(0).path("evidencias").get(0).path("driveFileId").asText());
    }

    @Test void identicalVendorDoesNotMergeDifferentTenderIds() {
        var a=source("p1","LICITACION","a","A.pdf","numeroLicitacionId","111-1","rutProveedor","76.123.456-7");
        var b=source("p2","LICITACION","b","B.pdf","numeroLicitacionId","222-2","rutProveedor","76.123.456-7");
        assertEquals(2,consolidator.consolidate(List.of(a,b)).size());
    }

    @Test void differingValuesBecomeContradictoryWithBothCitations() {
        var result=consolidator.consolidate(List.of(source("p1","LICITACION","a","A.pdf","numeroLicitacionId","111-1","montoAdjudicado","100"),
                source("p2","LICITACION","b","B.pdf","numeroLicitacionId","111-1","montoAdjudicado","120")));
        JsonNode field=result.getFirst().data().path("campos").path("montoAdjudicado");
        assertEquals("CONTRADICTORIO",field.path("estado").asText());assertEquals(2,field.path("alternativas").size());
        assertEquals(1,field.path("alternativas").get(0).path("evidencias").size());
    }

    @Test void consolidatesMatchingValueAndKeepsEvidenceFromDifferentDriveDocuments() {
        var result=consolidator.consolidate(List.of(
                source("p1","LICITACION","bases","Bases.pdf","numeroLicitacionId","111-1","nombreLicitacion","Servicio TI"),
                source("p2","LICITACION","resolution","Resolucion.pdf","numeroLicitacionId","111-1","nombreLicitacion","Servicio TI")));
        JsonNode field=result.getFirst().data().path("campos").path("nombreLicitacion");
        assertEquals("IDENTIFICADO",field.path("estado").asText());
        assertEquals(1,field.path("alternativas").size());
        assertEquals(2,field.path("alternativas").get(0).path("evidencias").size());
        assertEquals("bases",field.path("alternativas").get(0).path("evidencias").get(0).path("driveFileId").asText());
        assertEquals("resolution",field.path("alternativas").get(0).path("evidencias").get(1).path("driveFileId").asText());
        assertEquals("Bases.pdf",field.path("alternativas").get(0).path("evidencias").get(0).path("nombreDocumento").asText());
        assertEquals(1,field.path("alternativas").get(0).path("evidencias").get(0).path("pagina").asInt());
        assertEquals("Sección nombreLicitacion",field.path("alternativas").get(0).path("evidencias").get(0).path("ubicacion").asText());
        assertEquals("nombreLicitacion=Servicio TI",field.path("alternativas").get(0).path("evidencias").get(0).path("fragmento").asText());
        assertEquals("Resolucion.pdf",field.path("alternativas").get(0).path("evidencias").get(1).path("nombreDocumento").asText());
        assertEquals(1,field.path("alternativas").get(0).path("evidencias").get(1).path("pagina").asInt());
        assertEquals("Sección nombreLicitacion",field.path("alternativas").get(0).path("evidencias").get(1).path("ubicacion").asText());
        assertEquals("nombreLicitacion=Servicio TI",field.path("alternativas").get(0).path("evidencias").get(1).path("fragmento").asText());
    }

    @Test void groupingKeepsAllRawCandidatesForTheFinalAiConsolidation(){
        var first=source("p1","LICITACION","bases","Bases.pdf","numeroLicitacionId","111-1","nombreLicitacion","Servicio TI");
        var second=source("p2","LICITACION","resolution","Resolucion.pdf","numeroLicitacionId","111-1","nombreLicitacion","Servicio TI");
        var groups=consolidator.groups(List.of(first,second),java.util.Map.of());
        assertEquals(1,groups.size());assertEquals(2,groups.getFirst().sources().size());
        assertEquals(2,groups.getFirst().sources().stream().map(s->s.data().path("campos").path("nombreLicitacion").path("alternativas").size()).mapToInt(Integer::intValue).sum());
        assertEquals(2,groups.getFirst().fileIds().size());
    }

    @Test void differentValuesKeepTheirOwnEvidence() {
        var result=consolidator.consolidate(List.of(
                source("p1","LICITACION","a","A.pdf","numeroLicitacionId","111-1","nombreLicitacion","Nombre A"),
                source("p2","LICITACION","b","B.pdf","numeroLicitacionId","111-1","nombreLicitacion","Nombre B")));
        JsonNode alternatives=result.getFirst().data().path("campos").path("nombreLicitacion").path("alternativas");
        assertEquals(2,alternatives.size());
        assertEquals("a",alternatives.get(0).path("evidencias").get(0).path("driveFileId").asText());
        assertEquals("b",alternatives.get(1).path("evidencias").get(0).path("driveFileId").asText());
        assertEquals("nombreLicitacion=Nombre A",alternatives.get(0).path("evidencias").get(0).path("fragmento").asText());
        assertEquals("nombreLicitacion=Nombre B",alternatives.get(1).path("evidencias").get(0).path("fragmento").asText());
    }

    @Test void sameAlternativePreservesExplicitAndInferredEvidenceTypes() {
        var explicit=source("p1","LICITACION","a","A.pdf","numeroLicitacionId","111-1","nombreLicitacion","Servicio TI");
        var inferred=source("p2","LICITACION","b","B.pdf","numeroLicitacionId","111-1","nombreLicitacion","Servicio TI");
        ((tools.jackson.databind.node.ObjectNode)inferred.data().path("campos").path("nombreLicitacion").path("alternativas").get(0).path("evidencias").get(0)).put("tipo","INFERIDA");
        var result=consolidator.consolidate(List.of(explicit,inferred));
        JsonNode evidence=result.getFirst().data().path("campos").path("nombreLicitacion").path("alternativas").get(0).path("evidencias");
        assertEquals(2,evidence.size());assertEquals("EXPLICITA",evidence.get(0).path("tipo").asText());assertEquals("INFERIDA",evidence.get(1).path("tipo").asText());
    }

    @Test void invalidEvidenceIsDroppedWithoutDroppingValidEvidenceOrAlternative() {
        var valid=source("p1","LICITACION","a","A.pdf","numeroLicitacionId","111-1","nombreLicitacion","Servicio TI");
        var invalid=source("p2","LICITACION","b","B.pdf","numeroLicitacionId","111-1","nombreLicitacion","Servicio TI");
        ((tools.jackson.databind.node.ObjectNode)invalid.data().path("campos").path("nombreLicitacion").path("alternativas").get(0).path("evidencias").get(0)).put("driveFileId","foreign-file");
        var result=consolidator.consolidate(List.of(valid,invalid));
        JsonNode field=result.getFirst().data().path("campos").path("nombreLicitacion");
        assertEquals("IDENTIFICADO",field.path("estado").asText());assertEquals(1,field.path("alternativas").size());
        JsonNode evidence=field.path("alternativas").get(0).path("evidencias");assertEquals(1,evidence.size());assertEquals("a",evidence.get(0).path("driveFileId").asText());
    }

    @Test void insufficientEvidenceStaysAsSeparateAmbiguousProcesses() {
        var a=source("p1","CONTRATO","a","A.pdf","razonSocialProveedor","Proveedor común");
        var b=source("p2","CONTRATO","b","B.pdf","razonSocialProveedor","Proveedor común");
        var result=consolidator.consolidate(List.of(a,b));
        assertEquals(2,result.size());assertTrue(result.stream().allMatch(p->p.identificationState().equals("AMBIGUO")));
    }

    @Test void contractWithExplicitTenderIdJoinsThatTenderWithoutDuplicatePerType() {
        var tender=source("p1","LICITACION","a","Bases.pdf","numeroLicitacionId","111-1","nombreLicitacion","Servicio");
        var contract=source("p2","CONTRATO","b","Contrato.pdf","numeroLicitacionId","111-1","numeroContrato","C-01");
        var result=consolidator.consolidate(List.of(tender,contract));
        assertEquals(2,result.size());assertTrue(result.stream().allMatch(p->p.processType().equals("MIXTO")));
        assertEquals(1,result.stream().map(ProcessConsolidator.Consolidated::key).distinct().count());
    }

    @Test void manualAssociationOverridesAnAmbiguousSingletonKey() {
        var a=source("p1","LICITACION","a","A.pdf","numeroLicitacionId","111-1","nombreLicitacion","Servicio");
        var b=source("p2","LICITACION","b","B.pdf","nombreLicitacion","Anexo complementario");
        var result=consolidator.consolidate(List.of(a,b),java.util.Map.of("b","LIC:1111"));
        assertEquals(1,result.size());assertEquals(2,result.getFirst().fileIds().size());
    }

    @Test void newOrModifiedDocumentJoinsPreviouslyIdentifiedProcessWithoutDuplicateProposal() {
        var unchanged=source("p1","LICITACION","stable-other","Bases.pdf","numeroLicitacionId","111-1","fechaPublicacion","2026-01-01");
        var added=source("p2","LICITACION","new","Anexo.pdf","numeroLicitacionId","111-1","montoAdjudicado","250");
        var refreshed=source("p3","LICITACION","stable","Bases-v2.pdf","numeroLicitacionId","111-1","nombreLicitacion","Servicio actualizado");
        var result=consolidator.consolidate(List.of(unchanged,added,refreshed));
        assertEquals(1,result.size());assertEquals(3,result.getFirst().fileIds().size());
        assertEquals("Servicio actualizado",result.getFirst().data().path("campos").path("nombreLicitacion").path("alternativas").get(0).path("valor").asText());
        assertEquals("AUSENTE",result.getFirst().data().path("campos").path("fechaCierre").path("estado").asText());
    }

    @Test void partialCoverageDoesNotTurnFieldsWithoutEvidenceIntoAbsent() {
        var valid=source("p1","LICITACION","a","Bases.pdf","numeroLicitacionId","111-1","nombreLicitacion","Servicio");
        var result=consolidator.consolidate(List.of(valid),java.util.Map.of(),false);
        JsonNode fields=result.getFirst().data().path("campos");
        assertEquals("IDENTIFICADO",fields.path("nombreLicitacion").path("estado").asText());
        assertFalse(fields.has("fechaCierre"));
    }

    @Test void completeCoverageStillProducesAbsentFields() {
        var result=consolidator.consolidate(List.of(source("p1","LICITACION","a","Bases.pdf","numeroLicitacionId","111-1")));
        assertEquals("AUSENTE",result.getFirst().data().path("campos").path("fechaCierre").path("estado").asText());
    }

    private ProcessConsolidator.Source source(String proposal,String type,String file,String name,String... fields){
        var data=mapper.createObjectNode();var object=data.putObject("campos");
        for(int i=0;i<fields.length;i+=2){var field=object.putObject(fields[i]);field.put("estado","IDENTIFICADO");var alternatives=field.putArray("alternativas");var alt=alternatives.addObject();alt.put("valor",fields[i+1]);var evidence=alt.putArray("evidencias");var ev=evidence.addObject();ev.put("tipo","EXPLICITA");ev.put("driveFileId",file);ev.put("nombreDocumento",name);ev.put("pagina",1);ev.put("ubicacion","Sección "+fields[i]);ev.put("fragmento",fields[i]+"="+fields[i+1]);}
        return new ProcessConsolidator.Source(proposal,type,file,name,data);
    }
}
