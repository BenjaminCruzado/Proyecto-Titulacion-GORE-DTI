package cl.gorearaucania.dti.modules.contrato.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class ConsolidatedFieldStateNormalizerTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test void oneCandidateIsIdentifiedEvenIfTheModelLabelsItContradictory() throws Exception {
        JsonNode input = mapper.readTree("""
                {"licitacion":{"campos":{"presupuestoEstimado":{"estado":"CONTRADICTORIO","alternativas":[
                  {"valor":25000000,"evidencias":[{"tipo":"EXPLICITA","fragmento":"Presupuesto: 25.000.000"}]}
                ]}}},"contratos":[]}
                """);

        JsonNode output = ConsolidatedFieldStateNormalizer.normalize(input);
        JsonNode field = output.path("licitacion").path("campos").path("presupuestoEstimado");
        assertEquals("IDENTIFICADO", field.path("estado").asText());
        assertEquals(1, field.path("alternativas").size());
        assertEquals(1, field.path("alternativas").get(0).path("evidencias").size());
    }

    @Test void differentInferredTenderNamesRemainSeparateAlternatives() throws Exception {
        JsonNode input = mapper.readTree("""
                {"licitacion":{"campos":{"nombreLicitacion":{"estado":"IDENTIFICADO","alternativas":[
                  {"valor":"Servicio de Implementación SGD e Interoperabilidad","evidencias":[{"tipo":"INFERIDA","fragmento":"CRITERIOS DE EVALUACIÓN: SERVICIO DE IMPLEMENTACIÓN SGD E INTEROPERABILIDAD"}]},
                  {"valor":"Sistema de Gestión Documental (SGD) e Interoperabilidad","evidencias":[{"tipo":"INFERIDA","fragmento":"PROYECTO: SISTEMA DE GESTIÓN DOCUMENTAL (SGD) E INTEROPERABILIDAD"}]}
                ]}}},"contratos":[]}
                """);

        JsonNode output = ConsolidatedFieldStateNormalizer.normalize(input);
        JsonNode field = output.path("licitacion").path("campos").path("nombreLicitacion");
        assertEquals("CONTRADICTORIO", field.path("estado").asText());
        assertEquals(2, field.path("alternativas").size());
        assertTrue(field.toString().contains("INFERIDA"));
    }

    @Test void repeatedSameCandidateCountsAsOneValueWithoutBackendMergingEvidence() throws Exception {
        JsonNode input = mapper.readTree("""
                {"licitacion":{"campos":{"nombreLicitacion":{"estado":"CONTRADICTORIO","alternativas":[
                  {"valor":"Módulo SGD","evidencias":[{"tipo":"INFERIDA","fragmento":"Módulo SGD"}]},
                  {"valor":"Módulo   SGD","evidencias":[{"tipo":"INFERIDA","fragmento":"Módulo   SGD"}]}
                ]}}},"contratos":[]}
                """);

        JsonNode output = ConsolidatedFieldStateNormalizer.normalize(input);
        JsonNode field = output.path("licitacion").path("campos").path("nombreLicitacion");
        assertEquals("IDENTIFICADO", field.path("estado").asText());
        assertEquals(2, field.path("alternativas").size(), "The backend derives status but leaves AI consolidation untouched.");
    }

    @Test void canonicalizesTenderStatesAndKeepsTheAiCurrentStateSelection() throws Exception {
        JsonNode input = mapper.readTree("""
                {"licitacion":{"campos":{"estadoLicitacion":{"estado":"IDENTIFICADO","valorVigente":"EN EVALUACION","alternativas":[
                  {"valor":"PUBLICADA","evidencias":[{"tipo":"EXPLICITA","fragmento":"Publicada"}]},
                  {"valor":"En evaluacion","evidencias":[{"tipo":"INFERIDA","fragmento":"Acta de evaluación"}]}
                ]}}},"contratos":[]}
                """);

        JsonNode field = ConsolidatedFieldStateNormalizer.normalize(input).path("licitacion").path("campos").path("estadoLicitacion");
        assertEquals("CONTRADICTORIO", field.path("estado").asText());
        assertEquals("En evaluación", field.path("valorVigente").asText());
        assertEquals("Publicada", field.path("alternativas").get(0).path("valor").asText());
        assertEquals("En evaluación", field.path("alternativas").get(1).path("valor").asText());
        assertEquals(1, field.path("alternativas").get(0).path("evidencias").size());
        assertEquals(1, field.path("alternativas").get(1).path("evidencias").size());
    }
}
