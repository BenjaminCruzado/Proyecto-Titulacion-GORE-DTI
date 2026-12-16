package cl.gorearaucania.dti.modules.soporte.ticket;

import java.util.Arrays;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import cl.gorearaucania.dti.common.persistence.JpaQueryExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SupportTicketResetService {
    private static final Set<String> ALLOWED_PROFILES = Set.of("local", "development", "test");
    private final JpaQueryExecutor jpa;
    private final Environment environment;
    private final SupportTicketMaintenanceCoordinator coordinator;
    private final SupportTicketLabelSyncRepository labelSync;
    private final TransactionTemplate transactions;
    private final boolean enabled;

    public SupportTicketResetService(JpaQueryExecutor jpa, Environment environment,
            SupportTicketMaintenanceCoordinator coordinator, SupportTicketLabelSyncRepository labelSync, PlatformTransactionManager tx,
            @Value("${support.ticket-data-reset.enabled:false}") boolean enabled) {
        this.jpa = jpa;
        this.environment = environment;
        this.coordinator = coordinator;
        this.labelSync = labelSync;
        this.transactions = new TransactionTemplate(tx);
        this.enabled = enabled;
    }

    public Availability availability() {
        boolean allowedProfile = Arrays.stream(environment.getActiveProfiles()).anyMatch(ALLOWED_PROFILES::contains);
        boolean production = Arrays.stream(environment.getActiveProfiles())
                .anyMatch(profile -> profile.equalsIgnoreCase("prod") || profile.equalsIgnoreCase("production"));
        return new Availability(enabled && allowedProfile && !production);
    }

    public ResetResult reset(String confirmation) {
        if (!"REINICIAR".equals(confirmation)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La confirmación debe ser exactamente REINICIAR.");
        }
        if (!availability().available()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "El reinicio de datos de Mesa de Soporte no está habilitado en este entorno.");
        }
        ResetResult result = transactions.execute(status -> resetInTransaction());
        if (result == null) throw new IllegalStateException("La transacción de reinicio no devolvió un resultado.");
        return result;
    }

    private ResetResult resetInTransaction() {
        if (!coordinator.tryWithResetTransactionLock(jpa)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Hay una operación de ingesta, procesamiento o conciliación de Soporte activa. No se borró ningún dato; vuelve a intentar cuando termine.");
        }

        Boolean activeWork = jpa.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM public.support_gmail_oauth_credential
                              WHERE id=1 AND poll_lease_until>NOW())
                    OR EXISTS(SELECT 1 FROM public.ticket_mensaje
                              WHERE estado='PROCESANDO' AND lease_until>NOW())
                    OR EXISTS(SELECT 1 FROM public.ticket_notificacion_outbox
                              WHERE estado='PROCESANDO' AND lease_until>NOW())
                    OR EXISTS(SELECT 1 FROM public.ticket_mensaje_etiqueta_sync
                              WHERE estado='PROCESANDO' AND lease_until>NOW())
                    OR EXISTS(SELECT 1 FROM public.ticket_gmail_label_reconciliation
                              WHERE lease_until>NOW())
                """, Boolean.class);
        if (Boolean.TRUE.equals(activeWork)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Hay un lease de polling, procesamiento o envío Gmail todavía vigente. No se borró ningún dato; vuelve a intentar cuando expire o termine.");
        }

        Integer linkedRequests = jpa.queryForObject(
                "SELECT COUNT(*) FROM public.solicitud_ficha WHERE id_ticket IS NOT NULL", Integer.class);
        if (linkedRequests != null && linkedRequests > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No se puede reiniciar: hay solicitudes de otro módulo vinculadas a tickets. No se modificó ningún dato.");
        }

        int spamEntries = jpa.update("DELETE FROM public.registro_spam");
        jpa.update("DELETE FROM public.ticket_notificacion_outbox");
        jpa.update("UPDATE public.ticket_canal_comunicacion SET id_conversacion=NULL,estado='CREANDO'");
        jpa.update("UPDATE public.ticket_conversacion_correo SET id_canal=NULL");
        int messages = jpa.update("DELETE FROM public.ticket_mensaje");
        int conversations = jpa.update("DELETE FROM public.ticket_conversacion_correo");
        jpa.update("DELETE FROM public.ticket_canal_comunicacion");
        int audit = jpa.update("DELETE FROM public.bitacora_ticket");
        int alerts = jpa.update("DELETE FROM public.alerta_ticket");
        int tickets = jpa.update("DELETE FROM public.ticket_soporte");
        int counters = jpa.update("DELETE FROM public.ticket_secuencia_mensual");
        labelSync.resetReconciliation();
        jpa.update("""
                UPDATE public.support_gmail_oauth_credential
                SET history_id_checkpoint=NULL, history_checkpoint_updated_at=NULL,
                    reconciliation_start_history_id=NULL, reconciliation_page_token=NULL,
                    reconciliation_in_progress=FALSE, history_batch_start_id=NULL,
                    history_page_token=NULL, poll_lease_owner=NULL, poll_lease_until=NULL
                WHERE id=1
                """);
        return new ResetResult(tickets, messages, conversations, audit, alerts, spamEntries, counters);
    }

    public record Availability(boolean available) { }
    public record ResetResult(int ticketsDeleted, int messagesDeleted, int conversationsDeleted,
            int auditEntriesDeleted, int alertsDeleted, int spamEntriesDeleted, int countersDeleted) { }
}
