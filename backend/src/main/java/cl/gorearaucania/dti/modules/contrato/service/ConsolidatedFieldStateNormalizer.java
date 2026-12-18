package cl.gorearaucania.dti.modules.contrato.service;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.Set;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** Derives field status from distinct candidate values without merging findings or evidence. */
final class ConsolidatedFieldStateNormalizer {
    private static final java.util.Map<String,String> TENDER_STATES = java.util.Map.of(
            "publicada", "Publicada",
            "recepcion de ofertas", "Recepción de ofertas",
            "en evaluacion", "En evaluación",
            "adjudicada", "Adjudicada",
            "desierta", "Desierta",
            "revocada", "Revocada");
    private ConsolidatedFieldStateNormalizer() {}

    static JsonNode normalize(JsonNode response) {
        if (response == null || !response.isObject()) return response;
        ObjectNode copy = (ObjectNode) response.deepCopy();
        normalizeEntity(copy.path("licitacion"));
        JsonNode contracts = copy.path("contratos");
        if (contracts.isArray()) contracts.forEach(ConsolidatedFieldStateNormalizer::normalizeEntity);
        return copy;
    }

    static long distinctValueCount(JsonNode alternatives) {
        if (alternatives == null || !alternatives.isArray()) return 0;
        Set<String> values = new LinkedHashSet<>();
        for (JsonNode alternative : alternatives) {
            JsonNode value = alternative.path("valor");
            if (!value.isMissingNode() && !value.isNull()) values.add(valueKey(value));
        }
        return values.size();
    }

    private static void normalizeEntity(JsonNode entity) {
        JsonNode fields = entity.path("campos");
        if (!fields.isObject()) return;
        fields.properties().forEach(property -> {
            JsonNode field = property.getValue();
            JsonNode alternatives = field.path("alternativas");
            if (!field.isObject() || !alternatives.isArray()) return;
            if ("estadoLicitacion".equals(property.getKey())) normalizeTenderStateValues((ObjectNode) field, (ArrayNode) alternatives);
            long distinct = distinctValueCount(alternatives);
            if (distinct == 0) return;
            ((ObjectNode) field).put("estado", distinct == 1 ? "IDENTIFICADO" : "CONTRADICTORIO");
        });
    }

    static String canonicalTenderState(String value) {
        if (value == null) return null;
        String key = java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").replaceAll("(?U)\\s+", " ").trim().toLowerCase(java.util.Locale.ROOT);
        return TENDER_STATES.get(key);
    }

    private static void normalizeTenderStateValues(ObjectNode field, ArrayNode alternatives) {
        for (JsonNode alternative : alternatives) {
            if (!alternative.isObject()) continue;
            JsonNode value = alternative.path("valor");
            if (value.isTextual()) {
                String canonical = canonicalTenderState(value.asText());
                if (canonical != null) ((ObjectNode) alternative).put("valor", canonical);
            }
        }
        JsonNode current = field.path("valorVigente");
        if (current.isTextual()) {
            String canonical = canonicalTenderState(current.asText());
            if (canonical != null) field.put("valorVigente", canonical);
        }
    }

    private static String valueKey(JsonNode value) {
        if (value.isTextual()) return value.asText().replaceAll("(?U)\\s+", " ").trim();
        if (value.isNumber()) {
            try { return new BigDecimal(value.asText()).stripTrailingZeros().toPlainString(); }
            catch (NumberFormatException ignored) { return value.toString(); }
        }
        return value.toString();
    }
}
