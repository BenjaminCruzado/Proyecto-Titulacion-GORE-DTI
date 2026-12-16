package cl.gorearaucania.dti.modules.contrato.service;

import java.util.Arrays;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import cl.gorearaucania.dti.modules.contrato.repository.JpaNativeQueryExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

/** Removes RF-CON-01 work data only when explicitly enabled in a local/test profile. */
@Service
public class ExpedienteTestDataResetService {
    private static final Set<String> ALLOWED_PROFILES = Set.of("local", "development", "test");
    private final JpaNativeQueryExecutor jpa;
    private final Environment environment;
    private final GoogleDriveProcessingJobService jobs;
    private final ExpedienteMaintenanceGate gate;
    private final TransactionTemplate transactions;
    private final boolean enabled;

    public ExpedienteTestDataResetService(JpaNativeQueryExecutor jpa, Environment environment,
            GoogleDriveProcessingJobService jobs, ExpedienteMaintenanceGate gate,
            TransactionTemplate transactions,
            @Value("${rfcon01.test-data-reset.enabled:false}") boolean enabled) {
        this.jpa = jpa;
        this.environment = environment;
        this.jobs = jobs;
        this.gate = gate;
        this.transactions = transactions;
        this.enabled = enabled;
    }

    public boolean available() {
        String[] profiles=environment.getActiveProfiles();
        boolean production=Arrays.stream(profiles).anyMatch(profile->Set.of("prod","production").contains(profile));
        return enabled&&!production&&Arrays.stream(profiles).anyMatch(ALLOWED_PROFILES::contains);
    }

    public ResetResult reset() {
        requireEnabled();
        try (var resetPermit = gate.beginReset()) {
          ResetResult result=transactions.execute(status->resetInTransaction());
          if(result==null)throw new IllegalStateException("La transacción de restablecimiento no devolvió un resultado.");
          jobs.clearCompletedJobs();
          return result;
        }
    }

    private ResetResult resetInTransaction() {
            if (jobs.hasActiveJobs()) throw conflict("Hay un trabajo de extracción activo o pendiente.");
            if (exists("SELECT EXISTS(SELECT 1 FROM expediente_analisis WHERE estado='EN_PROCESO')"))
                throw conflict("Hay un análisis de IA en curso.");
            if (exists("SELECT EXISTS(SELECT 1 FROM expediente_bloqueo_carpeta WHERE vence_en>NOW())"))
                throw conflict("Hay una carpeta con un bloqueo de edición vigente.");

            int retained = jpa.queryForObject("""
                    SELECT COUNT(*) FROM expediente_licitacion e
                    WHERE EXISTS(SELECT 1 FROM licitacion l WHERE l.id_expediente_origen=e.id_expediente)
                       OR EXISTS(SELECT 1 FROM contrato c WHERE c.id_expediente_origen=e.id_expediente)
                    """, Integer.class);

            int snapshots = delete("DELETE FROM expediente_resultado_guardado WHERE id_expediente IN (SELECT id_expediente FROM expediente_licitacion)");
            int fieldChanges = delete("DELETE FROM expediente_cambio_campo c USING expediente_propuesta p, expediente_analisis a WHERE c.id_propuesta=p.id_propuesta AND p.id_analisis=a.id_analisis AND a.id_expediente IN (SELECT id_expediente FROM expediente_licitacion)");
            int errors = delete("DELETE FROM expediente_analisis_error WHERE id_analisis IN (SELECT id_analisis FROM expediente_analisis WHERE id_expediente IN (SELECT id_expediente FROM expediente_licitacion))");
            int interactions = delete("DELETE FROM expediente_analisis_interaccion WHERE id_analisis IN (SELECT id_analisis FROM expediente_analisis WHERE id_expediente IN (SELECT id_expediente FROM expediente_licitacion))");
            int contexts = delete("DELETE FROM expediente_analisis_contexto WHERE id_analisis IN (SELECT id_analisis FROM expediente_analisis WHERE id_expediente IN (SELECT id_expediente FROM expediente_licitacion))");
            int processDocuments = delete("""
                    DELETE FROM expediente_proceso_documento r
                    WHERE r.id_analisis IN (SELECT id_analisis FROM expediente_analisis WHERE id_expediente IN (SELECT id_expediente FROM expediente_licitacion))
                       OR r.id_proceso IN (SELECT id_proceso FROM expediente_proceso WHERE id_expediente IN (SELECT id_expediente FROM expediente_licitacion))
                       OR r.id_documento IN (SELECT id_documento FROM expediente_documento WHERE id_expediente IN (SELECT id_expediente FROM expediente_licitacion))
                    """);
            int manualAssociations = delete("DELETE FROM expediente_asociacion_manual WHERE id_expediente IN (SELECT id_expediente FROM expediente_licitacion)");
            int proposals = delete("DELETE FROM expediente_propuesta WHERE id_analisis IN (SELECT id_analisis FROM expediente_analisis WHERE id_expediente IN (SELECT id_expediente FROM expediente_licitacion)) OR id_proceso IN (SELECT id_proceso FROM expediente_proceso WHERE id_expediente IN (SELECT id_expediente FROM expediente_licitacion))");
            int analysisDocuments = delete("DELETE FROM expediente_analisis_documento WHERE id_analisis IN (SELECT id_analisis FROM expediente_analisis WHERE id_expediente IN (SELECT id_expediente FROM expediente_licitacion)) OR id_documento IN (SELECT id_documento FROM expediente_documento WHERE id_expediente IN (SELECT id_expediente FROM expediente_licitacion))");
            int aiResults = delete("DELETE FROM expediente_analisis_resultado_ia WHERE id_analisis IN (SELECT id_analisis FROM expediente_analisis WHERE id_expediente IN (SELECT id_expediente FROM expediente_licitacion))");
            int analyses = delete("DELETE FROM expediente_analisis WHERE id_expediente IN (SELECT id_expediente FROM expediente_licitacion)");
            int processes = delete("DELETE FROM expediente_proceso WHERE id_expediente IN (SELECT id_expediente FROM expediente_licitacion)");
            int attempts = delete("DELETE FROM expediente_documento_intento WHERE id_documento IN (SELECT id_documento FROM expediente_documento WHERE id_expediente IN (SELECT id_expediente FROM expediente_licitacion))");
            int activeVersionRefs = jpa.update("UPDATE expediente_documento SET id_version_activa=NULL WHERE id_expediente IN (SELECT id_expediente FROM expediente_licitacion)");
            int versions = delete("DELETE FROM expediente_documento_extraccion_version WHERE id_documento IN (SELECT id_documento FROM expediente_documento WHERE id_expediente IN (SELECT id_expediente FROM expediente_licitacion))");
            int documents = delete("DELETE FROM expediente_documento WHERE id_expediente IN (SELECT id_expediente FROM expediente_licitacion)");
            int locks = delete("DELETE FROM expediente_bloqueo_carpeta");

            int resetAnchors = jpa.update("""
                    UPDATE expediente_licitacion e SET id_sincronizacion_actual=NULL,
                      sincronizacion_completa=FALSE,sincronizacion_incompleta=FALSE,
                      id_analisis_bloqueado=NULL,ultimo_analisis=NULL,ultima_sincronizacion=NULL
                    WHERE EXISTS(SELECT 1 FROM licitacion l WHERE l.id_expediente_origen=e.id_expediente)
                       OR EXISTS(SELECT 1 FROM contrato c WHERE c.id_expediente_origen=e.id_expediente)
                    """);
            int folders = delete("""
                    DELETE FROM expediente_licitacion e
                    WHERE NOT EXISTS(SELECT 1 FROM licitacion l WHERE l.id_expediente_origen=e.id_expediente)
                      AND NOT EXISTS(SELECT 1 FROM contrato c WHERE c.id_expediente_origen=e.id_expediente)
                    """);
            return new ResetResult(folders, retained, resetAnchors, documents, versions, attempts, analyses,
                    aiResults, proposals, processDocuments, manualAssociations, fieldChanges, errors,
                    interactions, contexts, analysisDocuments, snapshots, locks, activeVersionRefs);
    }

    private void requireEnabled() {
        if (!available()) throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                "El restablecimiento de datos de prueba no está habilitado en este entorno.");
    }
    private boolean exists(String sql) { return Boolean.TRUE.equals(jpa.queryForObject(sql, Boolean.class)); }
    private int delete(String sql) { return jpa.update(sql); }
    private static ResponseStatusException conflict(String message) { return new ResponseStatusException(HttpStatus.CONFLICT, message); }

    public record ResetResult(int expedientesEliminados, int expedientesConRegistrosOficialesConservados,
            int expedientesReiniciados, int documentosEliminados, int versionesExtraccionEliminadas,
            int intentosExtraccionEliminados, int analisisEliminados, int resultadosIaEliminados,
            int propuestasEliminadas, int relacionesProcesoDocumentoEliminadas, int asociacionesManualesEliminadas,
            int cambiosRevisionEliminados, int erroresEliminados, int interaccionesEliminadas,
            int contextosEliminados, int relacionesAnalisisDocumentoEliminadas, int snapshotsGuardadoEliminados,
            int bloqueosEliminados, int referenciasVersionActivaAnuladas) { }
}
