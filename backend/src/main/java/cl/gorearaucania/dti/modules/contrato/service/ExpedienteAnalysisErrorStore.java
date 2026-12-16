package cl.gorearaucania.dti.modules.contrato.service;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import cl.gorearaucania.dti.modules.contrato.repository.JpaNativeQueryExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Append-only technical error history for RF-CON-01 analysis runs. */
@Service
public class ExpedienteAnalysisErrorStore {
    private final JpaNativeQueryExecutor jpa;

    public ExpedienteAnalysisErrorStore(JpaNativeQueryExecutor jpa) { this.jpa = jpa; }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void append(ErrorEvent event) {
        jpa.update("""
                INSERT INTO expediente_analisis_error(
                    id_analisis,id_documento,drive_file_id,nombre_documento,etapa,codigo_error,
                    mensaje_usuario,accion_sugerida,tipo_excepcion,tipo_causa_raiz,
                    detalle_tecnico_saneado,codigo_http,intento_analisis,intento_proveedor,
                    secuencia_interaccion,id_correlacion,fecha_error)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,COALESCE(?,NOW()))
                """, event.analysisId(), event.documentId(), event.driveFileId(), event.documentName(),
                event.failure().stage().name(), event.failure().code(), event.failure().userMessage(),
                event.failure().suggestedAction(), event.failure().exceptionType(), event.failure().rootCauseType(),
                event.failure().technicalDetail(), event.failure().httpStatus(), event.analysisAttempt(),
                event.providerAttempt(), event.interactionSequence(), event.analysisId(), jpaTimestamp(event.occurredAt()));
    }

    static OffsetDateTime jpaTimestamp(Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }

    public List<ErrorView> list(Integer employeeId, UUID analysisId) {
        return jpa.query("""
                SELECT er.id_error,er.id_analisis,er.etapa,er.codigo_error,er.mensaje_usuario,
                       er.accion_sugerida,er.tipo_excepcion,er.tipo_causa_raiz,
                       er.detalle_tecnico_saneado,er.codigo_http,er.intento_analisis,
                       er.intento_proveedor,er.secuencia_interaccion,er.fecha_error,
                       er.id_documento,er.drive_file_id,COALESCE(er.nombre_documento,d.nombre)
                FROM expediente_analisis_error er
                JOIN expediente_analisis a ON a.id_analisis=er.id_analisis
                JOIN expediente_licitacion e ON e.id_expediente=a.id_expediente
                LEFT JOIN expediente_documento d ON d.id_documento=er.id_documento
                WHERE er.id_analisis=? AND e.id_funcionario_registro=?
                ORDER BY er.fecha_error,er.id_error
                """, (rs,n)->new ErrorView(rs.getLong(1),rs.getObject(2,UUID.class),rs.getString(3),
                    rs.getString(4),rs.getString(5),rs.getString(6),rs.getString(7),rs.getString(8),
                    rs.getString(9),rs.getObject(10,Integer.class),rs.getInt(11),rs.getObject(12,Integer.class),
                    rs.getObject(13,Integer.class),rs.getInstant(14),
                    rs.getObject(15,Long.class),rs.getString(16),rs.getString(17)),analysisId,employeeId);
    }

    public Integer count(UUID analysisId) {
        return jpa.queryForObject("SELECT count(*) FROM expediente_analisis_error WHERE id_analisis=?",Integer.class,analysisId);
    }

    public record ErrorEvent(UUID analysisId, Long documentId, String driveFileId, String documentName,
            AnalysisErrorCatalog.Failure failure, int analysisAttempt, Integer providerAttempt,
            Integer interactionSequence, Instant occurredAt) {}
    public record ErrorView(long id, UUID analysisId, String stage, String code, String userMessage,
            String suggestedAction, String exceptionType, String rootCauseType, String technicalDetail,
            Integer httpStatus, int analysisAttempt, Integer providerAttempt, Integer interactionSequence,
            Instant occurredAt, Long documentId, String driveFileId, String documentName) {}
}
