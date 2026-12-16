package cl.gorearaucania.dti.modules.soporte.ticket;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import cl.gorearaucania.dti.common.persistence.JpaQueryExecutorTestFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker=true)
class SupportTicketV50MigrationTest {
    @Container static final PostgreSQLContainer<?> POSTGRES=new PostgreSQLContainer<>("postgres:18.6-alpine");
    static JdbcTemplate jdbc;static DriverManagerDataSource dataSource;static long legacyTicket;static String legacyOutboxMessageId;static JpaQueryExecutorTestFactory.Context jpaContext;

    @BeforeAll static void seedVersion49ThenApplyV50() {
        Flyway.configure().dataSource(POSTGRES.getJdbcUrl(),POSTGRES.getUsername(),POSTGRES.getPassword())
                .target(MigrationVersion.fromVersion("49")).locations("classpath:db/migration").load().migrate();
        dataSource=new DriverManagerDataSource(POSTGRES.getJdbcUrl(),POSTGRES.getUsername(),POSTGRES.getPassword());
        jdbc=new JdbcTemplate(dataSource);
        jpaContext=JpaQueryExecutorTestFactory.create(dataSource);var repo=new SupportTicketRepository(jpaContext.executor());var tx=new TransactionTemplate(jpaContext.transactionManager());
        tx.executeWithoutResult(status->{
            legacyTicket=repo.createTicket("TK261255","legacy@example.org","Legacy ticket","legacy-thread");repo.insertInitialAudit(legacyTicket);
            long conversation=jdbc.queryForObject("INSERT INTO public.ticket_conversacion_correo(gmail_thread_id,id_ticket,estado) VALUES ('legacy-thread',?,'ASOCIADA') RETURNING id_conversacion",Long.class,legacyTicket);
            jdbc.update("INSERT INTO public.ticket_mensaje(gmail_message_id,id_conversacion,remitente_exterior,asunto,cuerpo,estado) VALUES ('legacy-message',?,'legacy@example.org','Legacy subject','Legacy body','PROCESADO')",conversation);
            legacyOutboxMessageId="<"+UUID.randomUUID()+"@legacy.gore.cl>";
            jdbc.update("""
                    INSERT INTO public.ticket_notificacion_outbox(id_ticket,clave_idempotencia,evento,destinatario,asunto,cuerpo,gmail_thread_id,message_id,estado)
                    VALUES (?,'legacy-outbox-key','ASIGNACION','legacy@example.org','Legacy notice','Legacy body','legacy-thread',?,'PENDIENTE')
                    """,legacyTicket,legacyOutboxMessageId);
            var second=repo.createTicket("TK261257","second@example.org","Ambiguous legacy","duplicate-thread");repo.insertInitialAudit(second);
            var third=repo.createTicket("TK261258","third@example.org","Ambiguous legacy","duplicate-thread");repo.insertInitialAudit(third);
        });
        Flyway.configure().dataSource(POSTGRES.getJdbcUrl(),POSTGRES.getUsername(),POSTGRES.getPassword())
                .locations("classpath:db/migration").load().migrate();
    }

    @Test void backfillAssociatesOnlyUnambiguousNormalThreadAndLeavesOutboxHistorical() {
        var channel=jdbc.queryForMap("SELECT id_canal,estado,gmail_thread_id,id_conversacion FROM public.ticket_canal_comunicacion WHERE id_ticket=? AND canal='NORMAL'",legacyTicket);
        assertEquals("ACTIVO",channel.get("estado"),channel.toString());assertEquals("legacy-thread",channel.get("gmail_thread_id"));
        assertNotNull(channel.get("id_conversacion"));
        assertEquals(channel.get("id_canal"),jdbc.queryForObject("SELECT id_canal FROM public.ticket_conversacion_correo WHERE gmail_thread_id='legacy-thread'",Long.class));
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM public.ticket_mensaje WHERE gmail_message_id='legacy-message' AND estado='PROCESADO'",Integer.class));
        var oldOutbox=jdbc.queryForMap("SELECT estado,destinatario,cuerpo,gmail_thread_id,message_id,id_canal FROM public.ticket_notificacion_outbox WHERE clave_idempotencia='legacy-outbox-key'");
        assertEquals("PENDIENTE",oldOutbox.get("estado"));assertEquals("legacy@example.org",oldOutbox.get("destinatario"));
        assertEquals("Legacy body",oldOutbox.get("cuerpo"));assertEquals("legacy-thread",oldOutbox.get("gmail_thread_id"));
        assertEquals(legacyOutboxMessageId,oldOutbox.get("message_id"));assertNull(oldOutbox.get("id_canal"));
    }

    @Test void duplicateHistoricalThreadIdsAreNotGuessedOrAttachedToEitherTicket() {
        assertEquals(2,jdbc.queryForObject("SELECT count(*) FROM public.ticket_canal_comunicacion WHERE canal='NORMAL' AND estado='FALLIDO' AND id_ticket IN (SELECT id_ticket FROM public.ticket_soporte WHERE asunto='Ambiguous legacy')",Integer.class));
        assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM public.ticket_conversacion_correo WHERE gmail_thread_id='duplicate-thread'",Integer.class));
        assertEquals(2,jdbc.queryForObject("SELECT count(*) FROM public.ticket_soporte WHERE id_hilo_correo='duplicate-thread'",Integer.class));
    }
}
