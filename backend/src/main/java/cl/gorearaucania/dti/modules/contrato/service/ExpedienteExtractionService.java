package cl.gorearaucania.dti.modules.contrato.service;

import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ReferenciaPagina;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import cl.gorearaucania.dti.modules.contrato.repository.JpaNativeQueryExecutor;
import cl.gorearaucania.dti.common.persistence.JpaQueryExecutor.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/** Reads bounded portions of the latest persisted extraction without loading whole documents into the API process. */
@Service
public class ExpedienteExtractionService {
    private static final TypeReference<List<ReferenciaPagina>> PAGE_LIST = new TypeReference<>() {};
    private static final int MAX_PAGE_SIZE = 10;
    private static final int MAX_TEXT_CHARS = 20_000;

    private final JpaNativeQueryExecutor jpa;
    private final ObjectMapper mapper;

    public ExpedienteExtractionService(JpaNativeQueryExecutor jpa, ObjectMapper mapper) {
        this.jpa = jpa;
        this.mapper = mapper;
    }

    public Extraction get(Integer ownerId, String folderId, String driveFileId,
            int page, int pageSize, int textOffset, int textLimit) {
        if (page < 0 || pageSize < 1 || pageSize > MAX_PAGE_SIZE || textOffset < 0
                || textLimit < 1 || textLimit > MAX_TEXT_CHARS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El segmento solicitado no es válido.");
        }
        int pageStart = Math.multiplyExact(page, pageSize);
        return jpa.query(SQL, rowMapper(page, pageSize, textOffset, textLimit), textOffset + 1, textLimit,
                pageStart, pageStart + pageSize, ownerId, folderId, driveFileId)
                .stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "No se encontró el documento en este expediente."));
    }

    private RowMapper<Extraction> rowMapper(int page, int pageSize, int textOffset, int textLimit) {
        return (rs, row) -> {
            boolean hasVersion = rs.getObject("id_version") != null;
            String text = rs.getString("texto_segmento");
            String pagesJson = rs.getString("paginas_segmento");
            List<ReferenciaPagina> pages = readPages(pagesJson);
            int totalPages = rs.getInt("total_paginas");
            int totalChars = rs.getInt("total_caracteres");
            boolean truncated = rs.getBoolean("texto_truncado_version") || rs.getBoolean("texto_truncado_documento");
            String state = state(rs.getString("estado_sincronizacion"), rs.getBoolean("eliminado"),
                    rs.getBoolean("sincronizacion_completa"), rs.getBoolean("sincronizacion_incompleta"),
                    hasVersion, rs.getString("texto_completo_presente"), truncated,
                    rs.getString("sha256_documento"), rs.getString("sha256_version"),
                    rs.getInstant("modified_time_drive_actual"), rs.getInstant("modified_time_drive_extraido"),
                    rs.getObject("id_sincronizacion_actual"), rs.getObject("id_sincronizacion_documento"),
                    rs.getObject("id_sincronizacion_version"), rs.getBoolean("tamano_actual_coincide"));
            String message = switch (state) {
                case "VIGENTE" -> "Extracción persistida vigente.";
                case "DESACTUALIZADA" -> "Se muestra la última extracción guardada; el estado de Drive indica que puede estar desactualizada.";
                case "INCOMPLETA" -> "La extracción guardada está marcada como truncada o incompleta.";
                case "NO_PRESENTE" -> "El documento ya no figura en la sincronización actual. La extracción anterior no se muestra como vigente.";
                case "SIN_EXTRACCION" -> "No hay una extracción persistida disponible para este documento.";
                default -> "La extracción no está disponible.";
            };
            return new Extraction(rs.getString("drive_file_id"), rs.getString("nombre"), rs.getString("tipo_mime"),
                    rs.getString("estado_documento"), rs.getString("estado_version"), state, hasVersion, truncated,
                    rs.getObject("id_version", Long.class), rs.getString("sha256_version"),
                    instant(rs.getInstant("fecha_extraccion")), totalPages, page, pageSize,
                    rs.getInt("total_caracteres"), textOffset, textLimit, text,
                    pages, hasVersion && rs.getInt("total_paginas") > 0 ? "PAGINAS" : "CARACTERES",
                    hasVersion && rs.getInt("total_paginas") > 0
                            ? (page + 1) * pageSize < totalPages
                            : textOffset + (text == null ? 0 : text.length()) < totalChars,
                    message);
        };
    }

    private static String state(String syncState, boolean deleted, boolean syncComplete, boolean syncIncomplete,
            boolean hasVersion, String textPresent, boolean truncated, String documentHash, String versionHash,
            Instant currentModified, Instant extractedModified, Object currentSync, Object documentSync,
            Object versionSync, boolean sizeMatches) {
        if (deleted || "NO_PRESENTE".equals(syncState)) return "NO_PRESENTE";
        if (!hasVersion || textPresent == null) return "SIN_EXTRACCION";
        if (truncated) return "INCOMPLETA";
        if (!"PRESENTE".equals(syncState) || !syncComplete || syncIncomplete
                || !java.util.Objects.equals(documentHash, versionHash)
                || !sizeMatches
                || !java.util.Objects.equals(currentModified, extractedModified)
                || !java.util.Objects.equals(currentSync, documentSync)
                || !java.util.Objects.equals(currentSync, versionSync)) return "DESACTUALIZADA";
        return "VIGENTE";
    }

    private List<ReferenciaPagina> readPages(String json) {
        try { return json == null ? List.of() : mapper.readValue(json, PAGE_LIST); }
        catch (Exception ignored) { return List.of(); }
    }

    private static String instant(Instant value) { return value == null ? null : value.toString(); }

    public record Extraction(String driveFileId, String nombre, String tipoMime, String estadoDocumento,
            String estadoVersion, String estadoExtraccion, boolean disponible, boolean textoTruncado, Long versionId, String sha256,
            String fechaExtraccion, int totalPaginas, int pagina, int tamanoPagina, int totalCaracteres,
            int offsetCaracteres, int limiteCaracteres, String texto, List<ReferenciaPagina> paginas,
            String tipoPaginacion, boolean hayMas, String mensaje) {}

    private static final String SQL = """
            SELECT d.drive_file_id,d.nombre,d.tipo_mime,d.estado AS estado_documento,d.estado_sincronizacion,d.eliminado,
              d.texto_truncado AS texto_truncado_documento,d.sha256_contenido AS sha256_documento,
              d.modified_time_drive_actual,d.modified_time_drive_extraido,d.id_sincronizacion_actual AS id_sincronizacion_documento,
              d.tamano_drive_actual IS NOT DISTINCT FROM d.tamano_drive_extraido AS tamano_actual_coincide,
              e.sincronizacion_completa,e.sincronizacion_incompleta,
              e.id_sincronizacion_actual,v.id_sincronizacion AS id_sincronizacion_version,
              v.id_version,v.estado AS estado_version,v.sha256_contenido AS sha256_version,v.fecha_extraccion,
              CASE WHEN v.texto_extraido IS NULL THEN NULL ELSE 'presente' END AS texto_completo_presente,
              v.texto_truncado AS texto_truncado_version,
              char_length(v.texto_extraido) AS total_caracteres,
              CASE WHEN (CASE WHEN jsonb_typeof(v.paginas_extraidas)='array' THEN jsonb_array_length(v.paginas_extraidas) ELSE 0 END)=0
                   THEN substring(v.texto_extraido FROM ? FOR ?) ELSE NULL END AS texto_segmento,
              CASE WHEN jsonb_typeof(v.paginas_extraidas)='array' THEN jsonb_array_length(v.paginas_extraidas) ELSE 0 END AS total_paginas,
              COALESCE((SELECT jsonb_agg(part.pagina ORDER BY part.orden)
                FROM (SELECT p.value AS pagina,p.ordinality AS orden
                      FROM jsonb_array_elements(CASE WHEN jsonb_typeof(v.paginas_extraidas)='array'
                              THEN v.paginas_extraidas ELSE '[]'::jsonb END) WITH ORDINALITY p(value,ordinality)
                      WHERE p.ordinality>? AND p.ordinality<=?) part), '[]'::jsonb)::text AS paginas_segmento
            FROM expediente_licitacion e
            JOIN expediente_documento d ON d.id_expediente=e.id_expediente
            LEFT JOIN expediente_documento_extraccion_version v
              ON v.id_version=d.id_version_activa AND v.id_documento=d.id_documento
            WHERE e.id_funcionario_registro=? AND e.drive_folder_id=? AND d.drive_file_id=?
            """;
}
