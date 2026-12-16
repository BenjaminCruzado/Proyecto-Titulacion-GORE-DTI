package cl.gorearaucania.dti.modules.soporte.ticket;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import cl.gorearaucania.dti.modules.soporte.gmail.SupportGmailProperties;
import cl.gorearaucania.dti.common.persistence.JpaQueryExecutor;
import cl.gorearaucania.dti.common.persistence.JpaQueryExecutorTestFactory;
import cl.gorearaucania.dti.modules.soporte.gmail.SupportGmailRepository;
import cl.gorearaucania.dti.modules.soporte.gmail.SupportGmailService;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import java.util.UUID;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class SupportTicketPostgresIntegrationTest {
    @Container static final PostgreSQLContainer<?> POSTGRES=new PostgreSQLContainer<>("postgres:18.6-alpine");
    static JdbcTemplate jdbc;static SupportTicketRepository repo;static SupportTicketDashboardRepository dashboardRepo;static TransactionTemplate tx;
    static DataSource dataSource;static SupportTicketMaintenanceCoordinator coordinator;static JpaQueryExecutor jpa;static JpaQueryExecutorTestFactory.Context jpaContext;static org.springframework.transaction.PlatformTransactionManager transactionManager;

    @BeforeAll static void migrateIsolatedDatabase() {
        Flyway.configure().dataSource(POSTGRES.getJdbcUrl(),POSTGRES.getUsername(),POSTGRES.getPassword())
                .locations("classpath:db/migration").load().migrate();
        DriverManagerDataSource ds=new DriverManagerDataSource(POSTGRES.getJdbcUrl(),POSTGRES.getUsername(),POSTGRES.getPassword());
        dataSource=ds;jdbc=new JdbcTemplate(ds);jpaContext=JpaQueryExecutorTestFactory.create(ds);jpa=jpaContext.executor();transactionManager=jpaContext.transactionManager();repo=new SupportTicketRepository(jpa);dashboardRepo=new SupportTicketDashboardRepository(jpa);tx=new TransactionTemplate(transactionManager);
        coordinator=new SupportTicketMaintenanceCoordinator(ds);
    }
    @BeforeEach void cleanIsolatedTables() {
        tx.executeWithoutResult(status->cleanSupportRows());
    }

    @Test void dashboardAggregatesHistoricalCohortsAndCurrentWorkloadWithoutCountingDiscardedOrReopenedAsResolved(){
        int techOne=seedFuncionario("PersonalDTI","CONTRATA","Activo");int techTwo=seedFuncionario("JefeDTI","CONTRATA","Activo");
        jdbc.update("UPDATE public.funcionario SET primer_nombre='Tecnico' WHERE id_funcionario=?",techOne);
        jdbc.update("UPDATE public.funcionario SET primer_nombre='Resolutor' WHERE id_funcionario=?",techTwo);
        int hardware=jdbc.queryForObject("SELECT id_categoria FROM public.categoria_soporte WHERE nombre_categoria='Hardware'",Integer.class);
        int software=jdbc.queryForObject("SELECT id_categoria FROM public.categoria_soporte WHERE nombre_categoria='Software'",Integer.class);
        var management=new SupportTicketManagementRepository(jpa);
        long fresh=createDashboardTicket("TK261301","Nuevo","2026-10-05T10:00:00-03:00",techOne,hardware,"Alta",null,management);
        long unclassified=createDashboardTicket("TK261302","Nuevo","2026-10-10T10:00:00-03:00",null,null,null,null,management);
        createDashboardTicket("TK261303","En Progreso","2026-09-30T10:00:00-03:00",techOne,software,"Media",null,management);
        long resolved=createDashboardTicket("TK261304","Resuelto","2026-10-03T12:00:00-03:00",techOne,hardware,"Alta","2026-10-25T12:00:00-03:00",management);
        createDashboardTicket("TK261305","Descartado","2026-10-12T10:00:00-03:00",null,hardware,"Alta",null,management);
        long reopened=createDashboardTicket("TK261306","En Progreso","2026-10-13T10:00:00-03:00",techTwo,software,"Media",null,management);
        management.audit(resolved,techTwo,"Resolucion","En Progreso","Resuelto","Solución","NORMAL","Resuelta",null);
        management.audit(reopened,techTwo,"Resolucion","En Progreso","Resuelto","Resolución anterior","NORMAL","Solución anterior",null);

        var from=java.time.LocalDate.parse("2026-10-01");var to=java.time.LocalDate.parse("2026-10-31");var zone=java.time.ZoneId.of("America/Santiago");
        var result=new SupportTicketDashboardService(dashboardRepo).dashboard(from,to);

        assertEquals(5,result.kpis().totalTicketsCreados());assertEquals(2,result.kpis().nuevosCreadosAbiertos());assertEquals(1,result.kpis().creadosEnProceso());
        assertEquals(1,result.kpis().resueltosEnElPeriodo());assertEquals(528.0,result.kpis().tiempoPromedioResolucionHoras());
        assertEquals(1,result.kpis().ticketsIncluidosEnPromedio());
        assertEquals(2,result.porCategoria().stream().filter(x->x.nombre().equals("Hardware")).findFirst().orElseThrow().cantidad());
        assertEquals(1,result.porCategoria().stream().filter(x->x.nombre().equals("Sin categoría")).findFirst().orElseThrow().cantidad());
        assertEquals(1,result.porPrioridad().stream().filter(x->x.nombre().equals("Sin prioridad")).findFirst().orElseThrow().cantidad());
        assertEquals(1,result.cargaActualPorTecnico().stream().filter(x->x.idFuncionario()!=null&&x.idFuncionario()==techOne).findFirst().orElseThrow().ticketsActivos());
        assertEquals(1,result.cargaActualPorTecnico().stream().filter(x->x.idFuncionario()!=null&&x.idFuncionario()==techTwo).findFirst().orElseThrow().ticketsActivos());
        assertFalse(result.cargaActualPorTecnico().stream().anyMatch(x->x.tipo().equals("SIN_ASIGNACION")));
        var unavailableOwner=result.tiempoPorResponsable().stream()
                .filter(x->x.nombre().equals("Responsable no disponible")).findFirst().orElseThrow();
        assertEquals(1,unavailableOwner.tickets());
        assertNull(unavailableOwner.horasPromedio());
        assertEquals(1,unavailableOwner.ticketsSinFechaAsignacion());
        assertEquals(1,result.evolucion().stream().filter(x->x.periodo().equals(java.time.LocalDate.parse("2026-10-05"))).findFirst().orElseThrow().solicitudesCreadas());
        assertTrue(result.evolucion().stream().anyMatch(x->x.periodo().equals(java.time.LocalDate.parse("2026-10-25"))&&x.solicitudesResueltas()==1));
    }

    @Test void dashboardCountsOnlyExplicitEmailDiscardDecisionsAndKeepsTheirDecisionDateSeparateFromTicketDiscard(){
        int staff=seedFuncionario("PersonalDTI","CONTRATA","Activo");
        var today=java.time.LocalDate.now(java.time.ZoneId.of("America/Santiago"));
        var now=java.time.OffsetDateTime.now(java.time.ZoneId.of("America/Santiago"))
                .withHour(12).withMinute(0).withSecond(0).withNano(0);
        createDashboardTicket("TK261357","Nuevo",now.toString(),staff,null,null,null,new SupportTicketManagementRepository(jpa));
        createDashboardTicket("TK261358","En Progreso",now.toString(),staff,null,null,null,new SupportTicketManagementRepository(jpa));
        createDashboardTicket("TK261359","Resuelto",now.minusDays(1).toString(),staff,null,null,now.toString(),new SupportTicketManagementRepository(jpa));
        createDashboardTicket("TK261360","Descartado",now.toString(),null,null,null,null,new SupportTicketManagementRepository(jpa));
        createDashboardTicket("TK261361","En Progreso",now.toString(),null,null,null,null,new SupportTicketManagementRepository(jpa));

        long discarded=captureReviewMessage("discarded-message","DESCARTADO");
        long pending=captureReviewMessage("pending-message","PENDIENTE");
        long ignored=captureReviewMessage("ignored-message","IGNORADO");
        long stateOnly=captureReviewMessage("state-only-message","DESCARTADO");
        long outside=captureReviewMessage("outside-period-message","DESCARTADO");
        long ambiguousLegacy=captureReviewMessage("ambiguous-legacy-message","DESCARTADO");
        jdbc.update("INSERT INTO public.ticket_mensaje_revision_evento(id_mensaje,tipo_decision,motivo,id_funcionario,estado_anterior,estado_nuevo,fecha_registro,descarte_explicito) VALUES (?,'DESCARTAR','Decisión explícita',?,'PENDIENTE','DESCARTADO',?,TRUE)",discarded,staff,now.minusHours(2));
        jdbc.update("INSERT INTO public.ticket_mensaje_revision_evento(id_mensaje,tipo_decision,motivo,id_funcionario,estado_anterior,estado_nuevo,fecha_registro,descarte_explicito) VALUES (?,'IGNORAR','Ignorado explícitamente',?,'PENDIENTE','DESCARTADO',?,FALSE)",ignored,staff,now.minusHours(1));
        jdbc.update("INSERT INTO public.ticket_mensaje_revision_evento(id_mensaje,tipo_decision,motivo,id_funcionario,estado_anterior,estado_nuevo,fecha_registro,descarte_explicito) VALUES (?,'DESCARTAR','Decisión antigua',?,'PENDIENTE','DESCARTADO',?,TRUE)",outside,staff,now.minusMonths(2));
        jdbc.update("INSERT INTO public.ticket_mensaje_revision_evento(id_mensaje,tipo_decision,motivo,id_funcionario,estado_anterior,estado_nuevo,fecha_registro) VALUES (?,'DESCARTAR','Registro legado ambiguo',?,'PENDIENTE','DESCARTADO',?)",ambiguousLegacy,staff,now.minusHours(1));

        var result=new SupportTicketDashboardService(dashboardRepo).dashboard(today.minusDays(7),today);
        assertEquals(5,result.kpis().totalTicketsCreados());
        assertEquals(1,result.kpis().correosDescartados());
        assertEquals(1,result.kpis().nuevosCreadosAbiertos());assertEquals(2,result.kpis().creadosEnProceso());assertEquals(1,result.kpis().resueltosEnElPeriodo());
        assertFalse(result.cargaActualPorTecnico().stream().anyMatch(row->row.tipo().equals("SIN_ASIGNACION")));
        assertEquals(1,result.cargaActualPorTecnico().stream().filter(row->row.tipo().equals("TECNICO")&&row.idFuncionario()==staff).findFirst().orElseThrow().ticketsActivos());
        assertEquals(1,result.cargaActualPorTecnico().stream().filter(row->row.tipo().equals("SIN_TECNICO")).findFirst().orElseThrow().ticketsActivos());
        assertEquals(1,result.evolucion().stream().filter(row->row.periodo().equals(today)).findFirst().orElseThrow().correosDescartados());
        assertEquals(4,result.evolucion().stream().filter(row->row.periodo().equals(today)).findFirst().orElseThrow().solicitudesCreadas());
        assertEquals(result.cargaActualPorTecnico(),new SupportTicketDashboardService(dashboardRepo)
                .dashboard(today.minusDays(180),today).cargaActualPorTecnico());
        assertNotEquals(pending,discarded);assertNotEquals(stateOnly,discarded);assertNotEquals(ambiguousLegacy,discarded);
    }

    private long captureReviewMessage(String gmailId,String status){
        long conversation=repo.ensureConversation("review-thread-"+gmailId);
        repo.capture(conversation,gmailId,"requester@example.org",null,"requester@example.org","","Review "+gmailId,java.time.Instant.now(),"Test body");
        jdbc.update("UPDATE public.ticket_mensaje SET estado=? WHERE gmail_message_id=?",status,gmailId);
        return jdbc.queryForObject("SELECT id_mensaje FROM public.ticket_mensaje WHERE gmail_message_id=?",Long.class,gmailId);
    }

    @Test void technicianResolutionAverageUsesAssignedOwnerAndLastAssignmentInsteadOfExecutorOrCreationDate(){
        int juan=seedFuncionario("PersonalDTI","CONTRATA","Activo");
        int vanesa=seedFuncionario("JefeDTI","CONTRATA","Activo");
        jdbc.update("UPDATE public.funcionario SET primer_nombre='Juan' WHERE id_funcionario=?",juan);
        jdbc.update("UPDATE public.funcionario SET primer_nombre='Vanesa' WHERE id_funcionario=?",vanesa);
        var management=new SupportTicketManagementRepository(jpa);
        var today=java.time.LocalDate.now(java.time.ZoneId.of("America/Santiago"));
        long ticket=createDashboardTicket("TK261355","En Progreso",java.time.OffsetDateTime.now().minusDays(2).toString(),juan,null,null,null,management);

        tx.executeWithoutResult(status->{
            management.auditAssignment(ticket,juan,"Asignacion_Tecnico",null,"Juan","Asignación inicial","NORMAL",juan);
            jdbc.update("UPDATE public.ticket_asignacion_historial SET fecha_asignacion=NOW()-INTERVAL '30 hours' WHERE id_ticket=?",ticket);
            jdbc.update("UPDATE public.ticket_soporte SET id_funcionario_ti_asignado=? WHERE id_ticket=?",vanesa,ticket);
            management.auditAssignment(ticket,juan,"Reasignacion_Tecnico","Juan","Vanesa","Reasignación","NORMAL",vanesa);
            jdbc.update("UPDATE public.ticket_asignacion_historial SET fecha_asignacion=NOW()-INTERVAL '5 hours' WHERE id_ticket=? AND id_funcionario_tecnico=?",ticket,vanesa);
            management.updateState(ticket,"Resuelto","Solución registrada");
            management.auditResolution(ticket,juan,"En Progreso","Resuelto","Solución registrada","NORMAL","Solución registrada",vanesa,"Vanesa Prueba");
        });

        var row=new SupportTicketDashboardService(dashboardRepo).dashboard(today,today).tiempoPorResponsable().stream()
                .filter(value->value.nombre().startsWith("Vanesa")).findFirst().orElseThrow();
        assertEquals(1,row.tickets());
        assertEquals(0,row.ticketsSinFechaAsignacion());
        assertEquals(5.0,row.horasPromedio(),0.05);
        var juanAverage=new SupportTicketDashboardService(dashboardRepo).dashboard(today,today).tiempoPorResponsable().stream()
                .filter(value->value.nombre().startsWith("Juan")).findFirst().orElseThrow();
        assertEquals(0,juanAverage.tickets());
        assertNull(juanAverage.horasPromedio());
        assertEquals(0,juanAverage.ticketsSinFechaAsignacion());
        assertEquals(juan,jdbc.queryForObject("SELECT id_funcionario_ti_registro FROM public.bitacora_ticket WHERE id_ticket=? AND tipo_evento='Resolucion'",Integer.class,ticket));
        assertEquals(vanesa,jdbc.queryForObject("SELECT id_funcionario_responsable FROM public.bitacora_ticket WHERE id_ticket=? AND tipo_evento='Resolucion'",Integer.class,ticket));

        jdbc.update("UPDATE public.ticket_soporte SET id_funcionario_ti_asignado=?,estado_ticket='En Progreso',fecha_resolucion=NULL WHERE id_ticket=?",juan,ticket);
        assertEquals(vanesa,jdbc.queryForObject("SELECT id_funcionario_responsable FROM public.bitacora_ticket WHERE id_ticket=? AND tipo_evento='Resolucion'",Integer.class,ticket));
        assertNotNull(jdbc.queryForObject("SELECT fecha_asignacion_responsable FROM public.bitacora_ticket WHERE id_ticket=? AND tipo_evento='Resolucion'",java.time.OffsetDateTime.class,ticket));
    }

    @Test void ownerAverageExcludesResolutionWithoutTrustworthyAssignmentDateAndReportsItsCount(){
        int actor=seedFuncionario("PersonalDTI","CONTRATA","Activo");
        int otherActiveTechnician=seedFuncionario("JefeDTI","CONTRATA","Activo");
        jdbc.update("UPDATE public.funcionario SET primer_nombre='Activo',primer_apellido='Con Registro' WHERE id_funcionario=?",actor);
        jdbc.update("UPDATE public.funcionario SET primer_nombre='Activo',primer_apellido='Sin Resoluciones' WHERE id_funcionario=?",otherActiveTechnician);
        var today=java.time.LocalDate.now(java.time.ZoneId.of("America/Santiago"));
        long ticket=tx.execute(status->{long id=repo.createTicket("TK261356","requester@example.org","Legacy assignment","thread-legacy-assignment");repo.insertInitialAudit(id);return id;});
        jdbc.update("UPDATE public.ticket_soporte SET estado_ticket='Resuelto',solucion_aplicada='Solución',fecha_resolucion=NOW(),id_funcionario_ti_asignado=?,fecha_asignacion=NULL WHERE id_ticket=?",actor,ticket);
        var management=new SupportTicketManagementRepository(jpa);
        management.auditResolution(ticket,actor,"En Progreso","Resuelto","Sin responsable identificable","NORMAL","Solución",null,null);

        long identifiedTicket=tx.execute(status->{long id=repo.createTicket("TK261362","requester@example.org","Identified owner","thread-identified-owner");repo.insertInitialAudit(id);return id;});
        jdbc.update("UPDATE public.ticket_soporte SET estado_ticket='Resuelto',solucion_aplicada='Solución',fecha_resolucion=NOW(),id_funcionario_ti_asignado=?,fecha_asignacion=NOW()-INTERVAL '3 hours' WHERE id_ticket=?",actor,identifiedTicket);
        management.auditResolution(identifiedTicket,actor,"En Progreso","Resuelto","Resolución con responsable","NORMAL","Solución",actor,"Activo Con Registro");

        var averages=new SupportTicketDashboardService(dashboardRepo).dashboard(today,today).tiempoPorResponsable();
        var row=averages.stream()
                .filter(value->value.nombre().equals("Responsable no disponible")).findFirst().orElseThrow();
        assertEquals(1,row.tickets());
        assertNull(row.horasPromedio());
        assertEquals(1,row.ticketsSinFechaAsignacion());
        var actorRow=averages.stream().filter(value->value.nombre().equals("Activo Con Registro")).findFirst().orElseThrow();
        assertEquals(1,actorRow.tickets());
        assertEquals(3.0,actorRow.horasPromedio(),0.05);
        assertEquals(0,actorRow.ticketsSinFechaAsignacion());
        var otherTechnicianRow=averages.stream().filter(value->value.nombre().equals("Activo Sin Resoluciones")).findFirst().orElseThrow();
        assertEquals(0,otherTechnicianRow.tickets());
        assertNull(otherTechnicianRow.horasPromedio());
        assertEquals(0,otherTechnicianRow.ticketsSinFechaAsignacion());
        assertEquals(2,averages.stream().mapToLong(SupportTicketDashboardDtos.ResolutionAverage::tickets).sum());
    }

    private long createDashboardTicket(String code,String state,String createdAt,Integer technician,Integer category,String priority,String resolvedAt,SupportTicketManagementRepository management){
        long id=tx.execute(status->{long ticket=repo.createTicket(code,"requester@example.org","Dashboard "+code,"thread-"+code);repo.insertInitialAudit(ticket);return ticket;});
        jdbc.update("""
                UPDATE public.ticket_soporte SET estado_ticket=CAST(? AS public.ticket_estado),fecha_ingreso=?::timestamptz,
                    fecha_resolucion=?::timestamptz,solucion_aplicada=CASE WHEN ?='Resuelto' THEN 'Solución de prueba' ELSE NULL END,
                    id_funcionario_ti_asignado=?,id_categoria=?,prioridad_operativa=CAST(? AS public.sla_prioridad)
                WHERE id_ticket=?
                """,state,createdAt,resolvedAt,state,technician,category,priority,id);
        return id;
    }

    @Test void v48SeedsCategoriesAndEligibilityExcludesInactiveAndPractitioners(){
        int jefe=seedFuncionario("JefeDTI","CONTRATA","Activo");int personal=seedFuncionario("PersonalDTI","PLANTA","Activo");
        seedFuncionario("Practicante","PRACTICANTE","Activo");seedFuncionario("PersonalDTI","CONTRATA","Desactivado");
        var management=new SupportTicketManagementRepository(jpa);
        assertEquals(8,management.categories().size());
        assertTrue(management.technicians().stream().anyMatch(t->t.id()==jefe&&t.role().equals("JefeDTI")));
        assertTrue(management.technicians().stream().anyMatch(t->t.id()==personal&&t.role().equals("PersonalDTI")));
        assertEquals(2,management.technicians().stream().filter(t->t.id()==jefe||t.id()==personal).count());
    }

    @Test void v53QueueTracksTicketMessagesAndNewestStateGenerationWins(){
        SupportTicketLabelSyncRepository labels=new SupportTicketLabelSyncRepository(jpa);
        long conversation=repo.ensureConversation("label-sync-thread");
        repo.capture(conversation,"label-incoming","requester@example.org",null,"support@example.org","","Solicitud",Instant.now(),"Texto");
        long ticket=tx.execute(status->{long id=repo.createTicket("TK261201","requester@example.org","Solicitud","label-sync-thread");repo.insertInitialAudit(id);repo.markConversation(conversation,id,"ASOCIADA",null);return id;});
        jdbc.update("UPDATE public.ticket_mensaje SET estado='PROCESADO' WHERE gmail_message_id='label-incoming'");
        jdbc.update("INSERT INTO public.ticket_mensaje(gmail_message_id,id_conversacion,direccion,estado,asunto,cuerpo) VALUES ('label-outgoing',?,'SALIENTE','PROCESADO','Aviso','Texto')",conversation);
        tx.executeWithoutResult(status->assertEquals(2,labels.enqueueTicket(ticket,"PROCESADO")));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_mensaje_etiqueta_sync s JOIN public.ticket_mensaje m USING(id_mensaje) WHERE m.direccion='SALIENTE'",Integer.class));
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_mensaje_etiqueta_sync WHERE etiqueta_deseada='PROCESADO' AND estado='PENDIENTE'",Integer.class));
        tx.executeWithoutResult(status->{jdbc.update("UPDATE public.ticket_soporte SET estado_ticket='Resuelto',solucion_aplicada='Prueba' WHERE id_ticket=?",ticket);labels.enqueueTicket(ticket,"RESUELTO");});
        tx.executeWithoutResult(status->{jdbc.update("UPDATE public.ticket_soporte SET estado_ticket='Descartado' WHERE id_ticket=?",ticket);labels.enqueueTicket(ticket,"DESCARTADO");});
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_mensaje_etiqueta_sync",Integer.class));
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_mensaje_etiqueta_sync WHERE etiqueta_deseada='DESCARTADO'",Integer.class));
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_mensaje_etiqueta_sync WHERE generacion=3",Integer.class));
        assertTrue(labels.claimOne("label-worker",120).isPresent());
    }

    @Test void resetClearsLabelQueueAndReconciliationButKeepsGmailCredential(){
        seedResetData();SupportTicketLabelSyncRepository labels=new SupportTicketLabelSyncRepository(jpa);
        jdbc.update("UPDATE public.ticket_mensaje SET estado='PROCESADO' WHERE gmail_message_id='reset-message'");
        labels.enqueueMessage(jdbc.queryForObject("SELECT id_mensaje FROM public.ticket_mensaje WHERE gmail_message_id='reset-message'",Long.class),"PROCESADO");
        jdbc.update("UPDATE public.ticket_gmail_label_reconciliation SET fase='COMPLETADA',cursor_ticket_id=200,tickets_revisados=1 WHERE id=1");
        resetService(true,"local").reset("REINICIAR");
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_mensaje_etiqueta_sync",Integer.class));
        assertEquals("NO_INICIADA",jdbc.queryForObject("SELECT fase FROM public.ticket_gmail_label_reconciliation WHERE id=1",String.class));
        assertEquals("practicainformatica1@gorearaucania.cl",jdbc.queryForObject("SELECT mailbox_email FROM public.support_gmail_oauth_credential WHERE id=1",String.class));
        assertArrayEquals(new byte[]{1,2,3},jdbc.queryForObject("SELECT refresh_token_encrypted FROM public.support_gmail_oauth_credential WHERE id=1",byte[].class));
    }

    @Test void initialLabelReconciliationPersistsCursorAndCompletesInBoundedBatches(){
        SupportTicketLabelSyncRepository labels=new SupportTicketLabelSyncRepository(jpa);long conversation=repo.ensureConversation("reconciliation-label-thread");
        repo.capture(conversation,"reconcile-label-message","p@example.org",null,"support@example.org","","Ayuda",Instant.now(),"Cuerpo");
        repo.capture(conversation,"reconcile-label-message-pending","p@example.org",null,"support@example.org","","Seguimiento",Instant.now().plusSeconds(1),"Seguimiento");
        long ticket=tx.execute(status->{long id=repo.createTicket("TK261201","p@example.org","Ayuda","reconciliation-label-thread");repo.insertInitialAudit(id);repo.markConversation(conversation,id,"ASOCIADA",null);return id;});
        jdbc.update("UPDATE public.ticket_mensaje SET estado='PROCESADO' WHERE gmail_message_id='reconcile-label-message'");
        jdbc.update("UPDATE public.ticket_mensaje SET estado='PROCESADO' WHERE gmail_message_id='reconcile-label-message-pending'");
        assertEquals(2,labels.enqueueTicket(ticket,"PROCESADO"));
        jdbc.update("UPDATE public.ticket_mensaje_etiqueta_sync s SET estado='SINCRONIZADA',generacion_aplicada=generacion,fecha_sincronizacion=NOW() FROM public.ticket_mensaje m WHERE s.id_mensaje=m.id_mensaje AND m.gmail_message_id='reconcile-label-message'");
        var service=new SupportTicketLabelSyncService(labels,mock(SupportGmailService.class),coordinator,transactionManager,jpa,true,1,120);
        assertTrue(service.tick());var progress=service.status().reconciliation();assertEquals("EN_CURSO",progress.phase());assertEquals(ticket,progress.cursorTicketId());
        assertEquals(1,progress.ticketsReviewed());assertEquals(2,progress.eligibleMessages());
        assertEquals("PENDIENTE",jdbc.queryForObject("SELECT s.estado FROM public.ticket_mensaje_etiqueta_sync s JOIN public.ticket_mensaje m USING(id_mensaje) WHERE m.gmail_message_id='reconcile-label-message'",String.class));
        assertEquals(2,jdbc.queryForObject("SELECT s.generacion FROM public.ticket_mensaje_etiqueta_sync s JOIN public.ticket_mensaje m USING(id_mensaje) WHERE m.gmail_message_id='reconcile-label-message'",Integer.class));
        assertEquals(1,jdbc.queryForObject("SELECT s.generacion FROM public.ticket_mensaje_etiqueta_sync s JOIN public.ticket_mensaje m USING(id_mensaje) WHERE m.gmail_message_id='reconcile-label-message-pending'",Integer.class),"Same-state pending work is reused instead of duplicated");
        assertTrue(service.tick());assertEquals("COMPLETADA",service.status().reconciliation().phase());
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_mensaje_etiqueta_sync WHERE etiqueta_deseada='PROCESADO'",Integer.class));
    }

    @Test void labelWorkerMarksAppliedWorkAndRetriesTemporaryGmailFailure(){
        SupportTicketLabelSyncRepository labels=new SupportTicketLabelSyncRepository(jpa);long conversation=repo.ensureConversation("label-worker-thread");
        repo.capture(conversation,"label-worker-message","p@example.org",null,"support@example.org","","Ayuda",Instant.now(),"Cuerpo");
        long ticket=tx.execute(status->{long id=repo.createTicket("TK261201","p@example.org","Ayuda","label-worker-thread");repo.insertInitialAudit(id);repo.markConversation(conversation,id,"ASOCIADA",null);return id;});
        long message=jdbc.queryForObject("SELECT id_mensaje FROM public.ticket_mensaje WHERE gmail_message_id='label-worker-message'",Long.class);
        jdbc.update("UPDATE public.ticket_mensaje SET estado='PROCESADO' WHERE id_mensaje=?",message);labels.enqueueMessage(message,"PROCESADO");
        jdbc.update("UPDATE public.ticket_gmail_label_reconciliation SET fase='COMPLETADA' WHERE id=1");
        SupportGmailService gmail=mock(SupportGmailService.class);var service=new SupportTicketLabelSyncService(labels,gmail,coordinator,transactionManager,jpa,true,5,120);
        org.mockito.Mockito.doThrow(new org.springframework.web.server.ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Gmail temporalmente fuera de servicio"))
                .when(gmail).synchronizeThreadLabels("label-worker-thread","PROCESADO");
        assertTrue(service.tick());assertEquals("REINTENTO",jdbc.queryForObject("SELECT estado FROM public.ticket_mensaje_etiqueta_sync WHERE id_mensaje=?",String.class,message));
        assertEquals(1,jdbc.queryForObject("SELECT intentos FROM public.ticket_mensaje_etiqueta_sync WHERE id_mensaje=?",Integer.class,message));
        assertEquals("Gmail temporalmente fuera de servicio",jdbc.queryForObject("SELECT ultimo_error FROM public.ticket_mensaje_etiqueta_sync WHERE id_mensaje=?",String.class,message));
        jdbc.update("UPDATE public.ticket_mensaje_etiqueta_sync SET siguiente_intento_en=NOW() WHERE id_mensaje=?",message);
        org.mockito.Mockito.doNothing().when(gmail).synchronizeThreadLabels("label-worker-thread","PROCESADO");
        assertTrue(service.tick());assertEquals("SINCRONIZADA",jdbc.queryForObject("SELECT estado FROM public.ticket_mensaje_etiqueta_sync WHERE id_mensaje=?",String.class,message));
        assertEquals(1,jdbc.queryForObject("SELECT generacion_aplicada FROM public.ticket_mensaje_etiqueta_sync WHERE id_mensaje=?",Integer.class,message));
        org.mockito.Mockito.verify(gmail,org.mockito.Mockito.times(2)).synchronizeThreadLabels("label-worker-thread","PROCESADO");
        org.mockito.Mockito.verify(gmail,org.mockito.Mockito.never()).synchronizeMessageLabels(anyString(),anyString());
    }

    @Test void threadLabelWorkerCoalescesMessagesAndReopenReplacesResolvedWithProcessed(){
        SupportTicketLabelSyncRepository labels=new SupportTicketLabelSyncRepository(jpa);long conversation=repo.ensureConversation("thread-state-sync");
        repo.capture(conversation,"thread-state-incoming-1","p@example.org",null,"support@example.org","","Uno",Instant.now(),"Uno");
        repo.capture(conversation,"thread-state-incoming-2","p@example.org",null,"support@example.org","","Dos",Instant.now().plusSeconds(1),"Dos");
        long ticket=tx.execute(status->{long id=repo.createTicket("TK261201","p@example.org","Uno","thread-state-sync");repo.insertInitialAudit(id);repo.markConversation(conversation,id,"ASOCIADA",null);return id;});
        jdbc.update("UPDATE public.ticket_mensaje SET estado='PROCESADO' WHERE id_conversacion=?",conversation);
        jdbc.update("INSERT INTO public.ticket_mensaje(gmail_message_id,id_conversacion,direccion,estado,asunto,cuerpo) VALUES ('thread-state-outgoing',?,'SALIENTE','PROCESADO','Aviso','Texto')",conversation);
        jdbc.update("UPDATE public.ticket_soporte SET estado_ticket='Resuelto',solucion_aplicada='Solución' WHERE id_ticket=?",ticket);
        assertEquals(3,labels.enqueueTicket(ticket,"RESUELTO"));
        jdbc.update("UPDATE public.ticket_gmail_label_reconciliation SET fase='COMPLETADA' WHERE id=1");
        SupportGmailService gmail=mock(SupportGmailService.class);var service=new SupportTicketLabelSyncService(labels,gmail,coordinator,transactionManager,jpa,true,5,120);
        assertTrue(service.tick());verify(gmail).synchronizeThreadLabels("thread-state-sync","RESUELTO");
        assertEquals(3,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_mensaje_etiqueta_sync WHERE estado='SINCRONIZADA' AND etiqueta_deseada='RESUELTO' AND generacion_aplicada=generacion",Integer.class));
        assertFalse(service.tick(),"The rest of the per-message rows in the thread are completed by the same Gmail threads.modify call");

        jdbc.update("UPDATE public.ticket_soporte SET estado_ticket='En Progreso',fecha_resolucion=NULL WHERE id_ticket=?",ticket);
        assertEquals(3,labels.enqueueTicket(ticket,"PROCESADO"));
        assertTrue(service.tick());verify(gmail).synchronizeThreadLabels("thread-state-sync","PROCESADO");
        assertEquals(3,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_mensaje_etiqueta_sync WHERE estado='SINCRONIZADA' AND etiqueta_deseada='PROCESADO' AND generacion_aplicada=generacion",Integer.class));
        assertFalse(service.tick());verify(gmail,times(2)).synchronizeThreadLabels(anyString(),anyString());
        verify(gmail,never()).synchronizeMessageLabels(anyString(),anyString());
    }

    @Test void newPendingMessageInResolvedTicketThreadQueuesCurrentTicketLabel(){
        long conversation=repo.ensureConversation("resolved-ticket-new-message-thread");
        long ticket=tx.execute(status->{long id=repo.createTicket("TK261202","p@example.org","Resolved request","resolved-ticket-new-message-thread");repo.insertInitialAudit(id);repo.markConversation(conversation,id,"ASOCIADA",null);jdbc.update("UPDATE public.ticket_soporte SET estado_ticket='Resuelto',solucion_aplicada='Solución' WHERE id_ticket=?",id);return id;});
        var incoming=ingestionService();var message=pending("new-reply-to-resolved-ticket","resolved-ticket-new-message-thread","person@example.org","<reply@external.org>",List.of("label-pending"));
        assertTrue(incoming.capture(message));assertEquals(1,processor().processBatch());
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_soporte",Integer.class));
        assertEquals("Resuelto",jdbc.queryForObject("SELECT estado_ticket::text FROM public.ticket_soporte WHERE id_ticket=?",String.class,ticket));
        assertEquals("RESUELTO",jdbc.queryForObject("SELECT etiqueta_deseada FROM public.ticket_mensaje_etiqueta_sync s JOIN public.ticket_mensaje m USING(id_mensaje) WHERE m.gmail_message_id='new-reply-to-resolved-ticket'",String.class));
        jdbc.update("UPDATE public.ticket_gmail_label_reconciliation SET fase='COMPLETADA' WHERE id=1");
        SupportGmailService gmail=mock(SupportGmailService.class);var labels=new SupportTicketLabelSyncService(new SupportTicketLabelSyncRepository(jpa),gmail,coordinator,transactionManager,jpa,true,5,120);
        assertTrue(labels.tick());verify(gmail).synchronizeThreadLabels("resolved-ticket-new-message-thread","RESUELTO");
    }

    @Test void newerTicketStateDuringThreadRequestKeepsLeaseAndAppliesLatestGenerationAfterward(){
        SupportTicketLabelSyncRepository labels=new SupportTicketLabelSyncRepository(jpa);long conversation=repo.ensureConversation("thread-generation-fence");
        repo.capture(conversation,"thread-generation-in-1","p@example.org",null,"support@example.org","","Uno",Instant.now(),"Uno");
        repo.capture(conversation,"thread-generation-in-2","p@example.org",null,"support@example.org","","Dos",Instant.now().plusSeconds(1),"Dos");
        long ticket=tx.execute(status->{long id=repo.createTicket("TK261201","p@example.org","Uno","thread-generation-fence");repo.insertInitialAudit(id);repo.markConversation(conversation,id,"ASOCIADA",null);return id;});
        jdbc.update("UPDATE public.ticket_mensaje SET estado='PROCESADO' WHERE id_conversacion=?",conversation);
        jdbc.update("UPDATE public.ticket_soporte SET estado_ticket='Resuelto',solucion_aplicada='Solución' WHERE id_ticket=?",ticket);
        assertEquals(2,labels.enqueueTicket(ticket,"RESUELTO"));
        var oldWork=labels.claimOne("thread-worker-old",120).orElseThrow();assertTrue(oldWork.threadScoped());assertEquals("RESUELTO",oldWork.desired());

        jdbc.update("UPDATE public.ticket_soporte SET estado_ticket='En Progreso',fecha_resolucion=NULL WHERE id_ticket=?",ticket);
        labels.enqueueTicket(ticket,"PROCESADO");
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_mensaje_etiqueta_sync WHERE estado='PROCESANDO' AND lease_owner='thread-worker-old' AND etiqueta_deseada='PROCESADO'",Integer.class));
        assertTrue(labels.claimOne("thread-worker-new",120).isEmpty(),"A newer label state must wait until the in-flight Gmail thread request releases its lease");

        labels.synchronizedThreadWork(oldWork,"thread-worker-old");
        var newWork=labels.claimOne("thread-worker-new",120).orElseThrow();
        assertEquals("PROCESADO",newWork.desired());assertTrue(newWork.threadScoped());
        labels.synchronizedThreadWork(newWork,"thread-worker-new");
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_mensaje_etiqueta_sync WHERE estado='SINCRONIZADA' AND etiqueta_deseada='PROCESADO' AND generacion_aplicada=generacion",Integer.class));
    }

    @Test void concurrentLabelWorkersClaimDifferentConversationThreadsUsingSkipLocked() throws Exception {
        SupportTicketLabelSyncRepository labels=new SupportTicketLabelSyncRepository(jpa);long firstConversation=repo.ensureConversation("label-skip-thread-one"),secondConversation=repo.ensureConversation("label-skip-thread-two");
        repo.capture(firstConversation,"label-skip-one","p@example.org",null,"support@example.org","","Uno",Instant.now(),"Cuerpo");
        repo.capture(secondConversation,"label-skip-two","p@example.org",null,"support@example.org","","Dos",Instant.now().plusSeconds(1),"Cuerpo");
        long ticket=tx.execute(status->{long id=repo.createTicket("TK261201","p@example.org","Uno","label-skip-thread-one");repo.insertInitialAudit(id);repo.markConversation(firstConversation,id,"ASOCIADA",null);repo.markConversation(secondConversation,id,"ASOCIADA",null);return id;});
        jdbc.update("UPDATE public.ticket_mensaje SET estado='PROCESADO' WHERE id_conversacion IN (?,?)",firstConversation,secondConversation);labels.enqueueTicket(ticket,"PROCESADO");
        ExecutorService executor=Executors.newFixedThreadPool(2);CountDownLatch start=new CountDownLatch(1);
        Future<SupportTicketLabelSyncRepository.LabelWork> first=executor.submit(()->{await(start);return labels.claimOne("label-worker-1",120).orElseThrow();});
        Future<SupportTicketLabelSyncRepository.LabelWork> second=executor.submit(()->{await(start);return labels.claimOne("label-worker-2",120).orElseThrow();});start.countDown();
        try{var firstWork=first.get(10,TimeUnit.SECONDS);var secondWork=second.get(10,TimeUnit.SECONDS);assertNotEquals(firstWork.gmailThreadId(),secondWork.gmailThreadId());}
        finally{executor.shutdownNow();}
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_mensaje_etiqueta_sync WHERE estado='PROCESANDO'",Integer.class));
    }

    @Test void manualDecisionHistoryAppendsProcessingOutcomeOnceAndLinksCreatedTicket(){
        int actor=seedFuncionario("PersonalDTI","CONTRATA","Activo");long conversation=repo.ensureConversation("review-result-thread");
        repo.capture(conversation,"review-result-message","p@example.org",null,"support@example.org","","Ayuda",Instant.now(),"Cuerpo");
        long ticket=tx.execute(status->{long id=repo.createTicket("TK261201","p@example.org","Ayuda","review-result-thread");repo.insertInitialAudit(id);repo.markConversation(conversation,id,"ASOCIADA",null);return id;});
        long message=jdbc.queryForObject("SELECT id_mensaje FROM public.ticket_mensaje WHERE gmail_message_id='review-result-message'",Long.class);
        jdbc.update("UPDATE public.ticket_mensaje SET estado='PROCESADO' WHERE id_mensaje=?",message);
        var labels=new SupportTicketLabelSyncRepository(jpa);labels.appendReviewEvent(message,"CREAR_TICKET","Varios códigos existentes",null,actor,null,"REVISION_MANUAL","PENDIENTE");
        labels.appendProcessingResult(message,ticket);labels.appendProcessingResult(message,ticket);
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_mensaje_revision_evento WHERE id_mensaje=? AND tipo_decision='RESULTADO_PROCESAMIENTO'",Integer.class,message));
        assertEquals(actor,jdbc.queryForObject("SELECT id_funcionario FROM public.ticket_mensaje_revision_evento WHERE id_mensaje=? AND tipo_decision='RESULTADO_PROCESAMIENTO'",Integer.class,message));
        assertEquals(ticket,((Number)jdbc.queryForObject("SELECT id_ticket_asociado FROM public.ticket_mensaje_revision_evento WHERE id_mensaje=? AND tipo_decision='RESULTADO_PROCESAMIENTO'",Number.class,message)).longValue());
    }

    @Test void manualCreationPreservesOriginalMessageAndRejectsDuplicateCreation(){
        int actor=seedFuncionario("PersonalDTI","CONTRATA","Activo");long conversation=repo.ensureConversation("manual-review-create-thread");
        repo.capture(conversation,"manual-review-create-message","outer@example.org","Requester <requester@example.org>","support@example.org","","Original subject",Instant.parse("2026-12-10T10:00:00Z"),"Original full body");
        long message=jdbc.queryForObject("SELECT id_mensaje FROM public.ticket_mensaje WHERE gmail_message_id='manual-review-create-message'",Long.class);
        jdbc.update("UPDATE public.ticket_mensaje SET estado='REVISION_MANUAL',motivo_resultado='Requires human decision' WHERE id_mensaje=?",message);
        var labels=new SupportTicketLabelSyncRepository(jpa);var service=new SupportTicketIngestionReviewService(labels,
                mock(SupportTicketLabelSyncService.class),coordinator,jpa,repo);
        var result=tx.execute(status->service.createTicket(message,actor,new SupportTicketDtos.ManualTicketCreateRequest("requester@example.org","Edited subject")));
        assertNotNull(result);assertEquals("PROCESADO",result.processingStatus());assertTrue(result.ticketCode().matches("TK[0-9]{4}[0-9]{2,}"));
        long ticket=jdbc.queryForObject("SELECT id_ticket FROM public.ticket_soporte WHERE codigo_ticket=?",Long.class,result.ticketCode());
        assertEquals("Edited subject",jdbc.queryForObject("SELECT asunto FROM public.ticket_soporte WHERE id_ticket=?",String.class,ticket));
        assertEquals(ticket,jdbc.queryForObject("SELECT id_ticket FROM public.ticket_conversacion_correo WHERE id_conversacion=?",Long.class,conversation));
        assertEquals("PROCESADO",jdbc.queryForObject("SELECT estado FROM public.ticket_mensaje WHERE id_mensaje=?",String.class,message));
        assertEquals("manual-review-create-message",jdbc.queryForObject("SELECT gmail_message_id FROM public.ticket_mensaje WHERE id_mensaje=?",String.class,message));
        assertEquals("Original full body",jdbc.queryForObject("SELECT cuerpo FROM public.ticket_mensaje WHERE id_mensaje=?",String.class,message));
        assertEquals(actor,jdbc.queryForObject("SELECT id_funcionario_ti_registro FROM public.bitacora_ticket WHERE id_ticket=? AND tipo_evento='Creacion_Manual'",Integer.class,ticket));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_mensaje_revision_evento WHERE id_mensaje=? AND tipo_decision='CREAR_TICKET' AND id_ticket_asociado=?",Integer.class,message,ticket));
        assertEquals("PROCESADO",jdbc.queryForObject("SELECT etiqueta_deseada FROM public.ticket_mensaje_etiqueta_sync WHERE id_mensaje=?",String.class,message));
        assertThrows(ResponseStatusException.class,()->tx.execute(status->service.createTicket(message,actor,new SupportTicketDtos.ManualTicketCreateRequest("requester@example.org","Edited subject"))));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_soporte",Integer.class));
    }

    @Test void discardRecordsActorReasonAndQueuesTheDiscardedGmailLabel(){
        int actor=seedFuncionario("PersonalDTI","CONTRATA","Activo");long conversation=repo.ensureConversation("review-discard-thread");
        repo.capture(conversation,"review-discard-message","requester@example.org",null,"support@example.org","","Noise",Instant.now(),"Body not deleted");
        long message=jdbc.queryForObject("SELECT id_mensaje FROM public.ticket_mensaje WHERE gmail_message_id='review-discard-message'",Long.class);
        jdbc.update("UPDATE public.ticket_mensaje SET estado='REVISION_MANUAL',motivo_resultado='Needs human review' WHERE id_mensaje=?",message);
        var labels=new SupportTicketLabelSyncRepository(jpa);var service=new SupportTicketIngestionReviewService(labels,
                mock(SupportTicketLabelSyncService.class),coordinator,jpa,repo);
        tx.executeWithoutResult(status->service.decide(message,actor,new SupportTicketDtos.IngestionReviewDecision("DESCARTAR","No corresponde a soporte",null)));
        assertEquals("DESCARTADO",jdbc.queryForObject("SELECT estado FROM public.ticket_mensaje WHERE id_mensaje=?",String.class,message));
        assertEquals("Body not deleted",jdbc.queryForObject("SELECT cuerpo FROM public.ticket_mensaje WHERE id_mensaje=?",String.class,message));
        assertEquals("DESCARTADO",jdbc.queryForObject("SELECT etiqueta_deseada FROM public.ticket_mensaje_etiqueta_sync WHERE id_mensaje=?",String.class,message));
        assertEquals(actor,jdbc.queryForObject("SELECT id_funcionario FROM public.ticket_mensaje_revision_evento WHERE id_mensaje=? AND tipo_decision='DESCARTAR'",Integer.class,message));
        assertEquals("No corresponde a soporte",jdbc.queryForObject("SELECT comentario FROM public.ticket_mensaje_revision_evento WHERE id_mensaje=? AND tipo_decision='DESCARTAR'",String.class,message));
        assertTrue(jdbc.queryForObject("SELECT descarte_explicito FROM public.ticket_mensaje_revision_evento WHERE id_mensaje=? AND tipo_decision='DESCARTAR'",Boolean.class,message));
        jdbc.update("UPDATE public.ticket_gmail_label_reconciliation SET fase='COMPLETADA' WHERE id=1");
        SupportGmailService gmail=mock(SupportGmailService.class);var sync=new SupportTicketLabelSyncService(labels,gmail,coordinator,transactionManager,jpa,true,1,120);
        assertTrue(sync.tick());verify(gmail).synchronizeMessageLabels("review-discard-message","DESCARTADO");
        assertEquals("SINCRONIZADA",jdbc.queryForObject("SELECT estado FROM public.ticket_mensaje_etiqueta_sync WHERE id_mensaje=?",String.class,message));
    }

    @Test void simultaneousManualCreationRequestsForTheSameMessageCreateOnlyOneTicket() throws Exception {
        int actor=seedFuncionario("PersonalDTI","CONTRATA","Activo");long conversation=repo.ensureConversation("manual-review-race-thread");
        repo.capture(conversation,"manual-review-race-message","requester@example.org",null,"support@example.org","","Request",Instant.now(),"Body");
        long message=jdbc.queryForObject("SELECT id_mensaje FROM public.ticket_mensaje WHERE gmail_message_id='manual-review-race-message'",Long.class);
        jdbc.update("UPDATE public.ticket_mensaje SET estado='REVISION_MANUAL' WHERE id_mensaje=?",message);
        var service=new SupportTicketIngestionReviewService(new SupportTicketLabelSyncRepository(jpa),mock(SupportTicketLabelSyncService.class),coordinator,jpa,repo);
        CountDownLatch start=new CountDownLatch(1);ExecutorService executor=Executors.newFixedThreadPool(2);
        Future<Boolean> first=executor.submit(()->manualCreateAttempt(start,service,message,actor));
        Future<Boolean> second=executor.submit(()->manualCreateAttempt(start,service,message,actor));start.countDown();
        try {assertEquals(1,(first.get(15,TimeUnit.SECONDS)?1:0)+(second.get(15,TimeUnit.SECONDS)?1:0));}
        finally {executor.shutdownNow();}
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_soporte",Integer.class));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_mensaje_revision_evento WHERE id_mensaje=? AND tipo_decision='CREAR_TICKET'",Integer.class,message));
    }

    private boolean manualCreateAttempt(CountDownLatch start,SupportTicketIngestionReviewService service,long message,int actor) {
        await(start);
        try {tx.execute(status->service.createTicket(message,actor,new SupportTicketDtos.ManualTicketCreateRequest("requester@example.org","Request")));return true;}
        catch(ResponseStatusException expectedConflict){return false;}
    }

    @Test void requesterIsResolvedByTrimmedCaseInsensitiveExactMatchAndNeverChangedByLaterMessages(){
        int requester=seedFuncionario("PersonalDTI","CONTRATA","Activo");
        jdbc.update("UPDATE public.funcionario SET correo_institucional='Ana.Perez@GoreAraucania.cl' WHERE id_funcionario=?",requester);
        long conversation=repo.ensureConversation("requester-association-thread");
        repo.capture(conversation,"requester-association-first"," ANA.PEREZ@gorearaucania.cl ",null,"support@gorearaucania.cl","","Solicitud institucional",Instant.parse("2026-12-09T10:00:00Z"),"Cuerpo original");
        new SupportTicketLabelSyncRepository(jpa).forceNewTicket(jdbc.queryForObject("SELECT id_mensaje FROM public.ticket_mensaje WHERE gmail_message_id='requester-association-first'",Long.class));
        var props=new SupportTicketIngestionProperties(true,30000,100,100,5,120,15);
        var processor=new SupportTicketProcessor(repo,new SupportTicketLabelSyncRepository(jpa),props,coordinator,transactionManager);
        assertEquals(1,processor.processBatch());
        long ticket=jdbc.queryForObject("SELECT id_ticket FROM public.ticket_soporte WHERE asunto='Solicitud institucional'",Long.class);
        assertEquals(requester,jdbc.queryForObject("SELECT id_funcionario_solicitante FROM public.ticket_soporte WHERE id_ticket=?",Integer.class,ticket));
        assertEquals("ANA.PEREZ@gorearaucania.cl",jdbc.queryForObject("SELECT email_remitente FROM public.ticket_soporte WHERE id_ticket=?",String.class,ticket));

        repo.capture(conversation,"requester-association-later","otra.persona@gorearaucania.cl","Otra Persona <otra.persona@gorearaucania.cl>","support@gorearaucania.cl","","Reenvío adicional",Instant.parse("2026-12-09T11:00:00Z"),"Respuesta posterior");
        assertEquals(1,processor.processBatch());
        assertEquals(requester,jdbc.queryForObject("SELECT id_funcionario_solicitante FROM public.ticket_soporte WHERE id_ticket=?",Integer.class,ticket));
        assertEquals("ANA.PEREZ@gorearaucania.cl",jdbc.queryForObject("SELECT email_remitente FROM public.ticket_soporte WHERE id_ticket=?",String.class,ticket));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_soporte",Integer.class));
    }

    @Test void pendingLabelCreatesNewTicketAutomaticallyWithoutTicketCodeAndCaptureIsIdempotent(){
        var incoming=ingestionService();
        var original=pending("legitimate-sent-original","legitimate-original-thread","practicainformatica1@gorearaucania.cl",
                "<legitimate-original@gorearaucania.cl>",List.of("SENT","label-pending"));
        assertTrue(incoming.capture(original),"SENT alone must not suppress a legitimate original sent to the support group");
        assertFalse(incoming.capture(original),"The Gmail Message ID remains idempotent");
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_soporte",Integer.class));
        assertEquals(1,processor().processBatch());
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_soporte",Integer.class));
        long ticket=jdbc.queryForObject("SELECT id_ticket FROM public.ticket_soporte WHERE id_hilo_correo='legitimate-original-thread'",Long.class);
        long message=jdbc.queryForObject("SELECT id_mensaje FROM public.ticket_mensaje WHERE gmail_message_id='legitimate-sent-original'",Long.class);
        assertEquals("PROCESADO",jdbc.queryForObject("SELECT estado FROM public.ticket_mensaje WHERE id_mensaje=?",String.class,message));
        assertEquals(ticket,jdbc.queryForObject("SELECT id_ticket FROM public.ticket_conversacion_correo WHERE gmail_thread_id='legitimate-original-thread'",Long.class));
        assertEquals("PROCESADO",jdbc.queryForObject("SELECT etiqueta_deseada FROM public.ticket_mensaje_etiqueta_sync WHERE id_mensaje=?",String.class,message));
        assertEquals(0,processor().processBatch(),"A processed message must not create another ticket on a later batch");
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_soporte",Integer.class));
    }

    @Test void aUniqueExistingTicketCodeAssociatesTheMessageInsteadOfCreatingAnotherTicket(){
        long existing=tx.execute(status->{long id=repo.createTicket("TK261299","requester@example.org","Existing request","existing-request-thread");repo.insertInitialAudit(id);return id;});
        long conversation=repo.ensureConversation("different-thread-with-code");
        repo.capture(conversation,"message-with-existing-code","person@example.org",null,"soporte@gorearaucania.cl","","Consulta TK261299",Instant.now(),"Solicito antecedentes del TK261299");
        assertEquals(1,processor().processBatch());
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_soporte",Integer.class));
        assertEquals(existing,jdbc.queryForObject("SELECT id_ticket FROM public.ticket_conversacion_correo WHERE gmail_thread_id='different-thread-with-code'",Long.class));
        assertEquals("PROCESADO",jdbc.queryForObject("SELECT estado FROM public.ticket_mensaje WHERE gmail_message_id='message-with-existing-code'",String.class));
    }

    @Test void multipleExistingTicketCodesRemainInManualReview(){
        tx.executeWithoutResult(status->{long first=repo.createTicket("TK261291","one@example.org","One","known-one");repo.insertInitialAudit(first);long second=repo.createTicket("TK261292","two@example.org","Two","known-two");repo.insertInitialAudit(second);});
        long conversation=repo.ensureConversation("ambiguous-ticket-codes");
        repo.capture(conversation,"ambiguous-ticket-code-message","person@example.org",null,"soporte@gorearaucania.cl","","Consulta TK261291 y TK261292",Instant.now(),"Necesito apoyo con TK261291 o TK261292");
        assertEquals(1,processor().processBatch());
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_soporte",Integer.class));
        assertEquals("REVISION_MANUAL",jdbc.queryForObject("SELECT estado FROM public.ticket_mensaje WHERE gmail_message_id='ambiguous-ticket-code-message'",String.class));
        assertTrue(jdbc.queryForObject("SELECT motivo_resultado FROM public.ticket_mensaje WHERE gmail_message_id='ambiguous-ticket-code-message'",String.class).contains("varios códigos TK existentes"));
    }

    @Test void exactOutgoingMessageIdsAndOutboxMessageIdsAreExcludedButThreadIdIsNotUsedAsIdentity(){
        long conversation=repo.ensureConversation("outbound-correlation-thread");
        long ticket=tx.execute(status->{long id=repo.createTicket("TK261201","requester@example.org","Outbound","outbound-correlation-thread");repo.insertInitialAudit(id);repo.markConversation(conversation,id,"ASOCIADA",null);return id;});
        jdbc.update("INSERT INTO public.ticket_mensaje(gmail_message_id,id_conversacion,direccion,estado,asunto,cuerpo) VALUES ('outgoing-reply-id',?,'SALIENTE','PROCESADO','Respuesta','Texto')",conversation);
        insertOutbox(ticket,"outgoing-resolution-key","RESOLUCION","<resolution-out@gorearaucania.cl>","outgoing-resolution-id");
        insertOutbox(ticket,"internal-coordination-key","COORDINACION","<internal-out@gorearaucania.cl>",null);
        var incoming=ingestionService();
        assertFalse(incoming.capture(pending("outgoing-reply-id","outbound-correlation-thread","support@gorearaucania.cl","<reply@gorearaucania.cl>",List.of("SENT","label-pending"))));
        assertFalse(incoming.capture(pending("outgoing-resolution-id","outbound-correlation-thread","support@gorearaucania.cl","<resolution-out@gorearaucania.cl>",List.of("SENT","label-pending"))));
        assertFalse(incoming.capture(pending("distributed-internal-copy","different-thread","support@gorearaucania.cl","<internal-out@gorearaucania.cl>",List.of("INBOX","label-pending"))),
                "A distributed copy with a different Gmail ID is correlated only by the exact stable RFC Message-ID");
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_mensaje WHERE direccion='SALIENTE'",Integer.class));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_mensaje WHERE gmail_message_id IN ('outgoing-resolution-id','distributed-internal-copy')",Integer.class));
    }

    @Test void distributedCopyIsASeparateMessageAndAssociatedReplyDoesNotReopenResolvedTicket(){
        long threadConversation=repo.ensureConversation("group-copy-thread");
        long ticket=tx.execute(status->{long id=repo.createTicket("TK261201","requester@example.org","Solicitud original","group-copy-thread");repo.insertInitialAudit(id);repo.markConversation(threadConversation,id,"ASOCIADA",null);jdbc.update("UPDATE public.ticket_soporte SET estado_ticket='Resuelto',solucion_aplicada='Solución registrada' WHERE id_ticket=?",id);return id;});
        var copy=pending("group-distributed-copy-id","group-copy-thread","soporte@gorearaucania.cl",
                "<customer-original-copy@gorearaucania.cl>",List.of("SENT","INBOX","label-pending"));
        assertTrue(ingestionService().capture(copy),"Different Gmail Message IDs must be evaluated independently even in the same Gmail thread");
        assertEquals(1,processor().processBatch());
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_mensaje WHERE gmail_message_id='group-distributed-copy-id' AND direccion='ENTRANTE' AND estado='PROCESADO'",Integer.class));
        assertEquals("Resuelto",jdbc.queryForObject("SELECT estado_ticket::text FROM public.ticket_soporte WHERE id_ticket=?",String.class,ticket));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_soporte",Integer.class));
    }

    @Test void associatedRepliesAreAddedWithoutChangingInProgressOrResolvedState(){
        for(String state:List.of("En Progreso","Resuelto")) {
            long conversation=repo.ensureConversation("associated-reply-"+state.replace(' ','-'));
            long ticket=tx.execute(status->{long id=repo.createTicket("TK26120"+(state.equals("Resuelto")?"2":"3"),"requester@example.org","Known ticket", "associated-reply-"+state.replace(' ','-'));repo.insertInitialAudit(id);repo.markConversation(conversation,id,"ASOCIADA",null);if(state.equals("Resuelto"))jdbc.update("UPDATE public.ticket_soporte SET estado_ticket=?::public.ticket_estado,solucion_aplicada='Solución registrada' WHERE id_ticket=?",state,id);else jdbc.update("UPDATE public.ticket_soporte SET estado_ticket=?::public.ticket_estado WHERE id_ticket=?",state,id);return id;});
            String gmailId="reply-"+state.replace(' ','-');
            repo.capture(conversation,gmailId,"requester@example.org",null,"support@gorearaucania.cl","","Re: Known ticket",Instant.now(),"Respuesta al ticket");
            assertEquals(1,processor().processBatch());
            assertEquals(state,jdbc.queryForObject("SELECT estado_ticket::text FROM public.ticket_soporte WHERE id_ticket=?",String.class,ticket));
            assertEquals("PROCESADO",jdbc.queryForObject("SELECT estado FROM public.ticket_mensaje WHERE gmail_message_id=?",String.class,gmailId));
            assertEquals(state.equals("Resuelto")?"RESUELTO":"PROCESADO",jdbc.queryForObject("SELECT etiqueta_deseada FROM public.ticket_mensaje_etiqueta_sync s JOIN public.ticket_mensaje m USING(id_mensaje) WHERE m.gmail_message_id=?",String.class,gmailId));
        }
    }

    @Test void pendingUnassociatedMessagesCreateTicketsInsteadOfRemainingInManualReview(){
        long paperCut=repo.ensureConversation("papercut-review-thread");
        repo.capture(paperCut,"papercut-review-id","scanner@gorearaucania.cl",null,"support@gorearaucania.cl","","PaperCut MF Notificación - Printer",Instant.now(),"Estado de impresora");
        long vzdump=repo.ensureConversation("vzdump-review-thread");
        repo.capture(vzdump,"vzdump-review-id","backup@example.org",null,"support@gorearaucania.cl","","vzdump backup status host",Instant.now(),"Estado de respaldo");
        long plain=repo.ensureConversation("unassociated-review-thread");
        repo.capture(plain,"unassociated-review-id","person@example.org",null,"support@gorearaucania.cl","","Ayuda",Instant.now(),"Necesito soporte");
        assertEquals(3,processor().processBatch());
        assertEquals(3,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_soporte",Integer.class));
        assertEquals(3,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_mensaje WHERE estado='PROCESADO'",Integer.class));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_mensaje WHERE estado='IGNORADO'",Integer.class));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_mensaje_revision_evento WHERE tipo_decision='REVISION_AUTOMATICA'",Integer.class));
    }

    @Test void explicitlyDiscardedMessageIsNotReprocessedAndDoesNotBlockLaterMessageInThread(){
        long conversation=repo.ensureConversation("discarded-does-not-block-thread");
        repo.capture(conversation,"discarded-first-message","person@example.org",null,"support@gorearaucania.cl","","First",Instant.parse("2026-12-10T10:00:00Z"),"Discarded request");
        repo.capture(conversation,"later-pending-message","person@example.org",null,"support@gorearaucania.cl","","Follow-up",Instant.parse("2026-12-10T11:00:00Z"),"New request");
        long discarded=jdbc.queryForObject("SELECT id_mensaje FROM public.ticket_mensaje WHERE gmail_message_id='discarded-first-message'",Long.class);
        new SupportTicketLabelSyncRepository(jpa).discardReview(discarded);
        assertEquals(1,processor().processBatch());
        assertEquals("DESCARTADO",jdbc.queryForObject("SELECT estado FROM public.ticket_mensaje WHERE id_mensaje=?",String.class,discarded));
        assertEquals("PROCESADO",jdbc.queryForObject("SELECT estado FROM public.ticket_mensaje WHERE gmail_message_id='later-pending-message'",String.class));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_soporte",Integer.class));
        assertEquals(0,processor().processBatch(),"Terminal discarded messages are never claimed again");
    }

    @Test void newPendingMessageInLegacyThreadCreatesTicketButHistoricalIgnoredMessageStaysIgnored(){
        repo.reconcileLegacy("legacy-ignored-message","legacy-thread-with-new-mail",null);
        long conversation=repo.ensureConversation("legacy-thread-with-new-mail");
        repo.capture(conversation,"new-pending-after-legacy","person@example.org",null,"support@gorearaucania.cl","","Solicitud nueva",Instant.now(),"Necesito asistencia");
        assertEquals(1,processor().processBatch());
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_soporte",Integer.class));
        assertEquals("IGNORADO",jdbc.queryForObject("SELECT estado FROM public.ticket_mensaje WHERE gmail_message_id='legacy-ignored-message'",String.class));
        assertEquals("PROCESADO",jdbc.queryForObject("SELECT estado FROM public.ticket_mensaje WHERE gmail_message_id='new-pending-after-legacy'",String.class));
    }

    private SupportTicketIngestionService ingestionService(){
        var props=new SupportTicketIngestionProperties(true,30000,20,20,10,120,15);
        return new SupportTicketIngestionService(mock(SupportGmailService.class),mock(SupportGmailRepository.class),repo,props,coordinator,transactionManager);
    }
    private SupportGmailService.PendingMessage pending(String id,String thread,String sender,String rfcMessageId,List<String> labels){
        return new SupportGmailService.PendingMessage(id,thread,sender,null,"Solicitud",Instant.now(),Instant.now(),"Cuerpo", "soporte@gorearaucania.cl", "",labels,rfcMessageId,true);
    }
    private SupportTicketProcessor processor(){
        var props=new SupportTicketIngestionProperties(true,30000,20,20,10,120,15);
        return new SupportTicketProcessor(repo,new SupportTicketLabelSyncRepository(jpa),props,coordinator,transactionManager);
    }
    private void insertOutbox(long ticket,String key,String event,String rfcMessageId,String gmailMessageId){
        jdbc.update("INSERT INTO public.ticket_notificacion_outbox(id_ticket,clave_idempotencia,evento,destinatario,asunto,cuerpo,message_id,gmail_message_id) VALUES (?,?,?,'test@example.org','Aviso','Texto',?,?)",ticket,key,event,rfcMessageId,gmailMessageId);
    }

    @Test void externalUnmatchedAndAmbiguousRequestersRemainUnassociated(){
        int first=seedFuncionario("PersonalDTI","CONTRATA","Activo");
        jdbc.update("UPDATE public.funcionario SET correo_institucional='duplicado@gorearaucania.cl' WHERE id_funcionario=?",first);
        assertEquals(first,repo.findUniqueRequesterId("duplicado@gorearaucania.cl"));
        int second=seedFuncionario("PersonalDTI","CONTRATA","Activo");
        jdbc.update("UPDATE public.funcionario SET correo_institucional='DUPLICADO@gorearaucania.cl' WHERE id_funcionario=?",second);
        assertNull(repo.findUniqueRequesterId("duplicado@gorearaucania.cl"));
        assertNull(repo.findUniqueRequesterId("inexistente@gorearaucania.cl"));
        assertNull(repo.findUniqueRequesterId("externo@example.net"));
    }

    @Test void ticketSearchAndRequesterHistoryAreServerSideMetadataAndUseRequesterRelationOnly(){
        int requester=seedFuncionario("PersonalDTI","CONTRATA","Activo");
        jdbc.update("UPDATE public.funcionario SET primer_nombre='Nombre Buscable',correo_institucional='buscable@gorearaucania.cl' WHERE id_funcionario=?",requester);
        long associated=tx.execute(status->{long id=repo.createTicket("TK261291","buscable@gorearaucania.cl","Asunto de prueba multicriterio","search-thread-a",requester);repo.insertInitialAudit(id);return id;});
        long onlyTechnician=tx.execute(status->{long id=repo.createTicket("TK261292","externo@example.net","Otro asunto","search-thread-b");repo.insertInitialAudit(id);jdbc.update("UPDATE public.ticket_soporte SET id_funcionario_ti_asignado=? WHERE id_ticket=?",requester,id);return id;});
        var queries=new SupportTicketQueryService(repo);
        assertEquals(1,queries.list("TK261291","",null,null,null,null,null,0,20).totalElementos());
        assertEquals(1,queries.list("Asunto de prueba","",null,null,null,null,null,0,20).totalElementos());
        assertEquals(1,queries.list("Nombre Buscable","",null,null,null,null,null,0,20).totalElementos());
        assertEquals(1,queries.list(jdbc.queryForObject("SELECT rut FROM public.funcionario WHERE id_funcionario=?",String.class,requester),"",null,null,null,null,null,0,20).totalElementos());
        assertEquals(1,queries.list("buscable@gorearaucania.cl","",null,null,null,null,null,0,20).totalElementos());
        int category=jdbc.queryForObject("SELECT id_categoria FROM public.categoria_soporte WHERE nombre_categoria='Hardware'",Integer.class);
        jdbc.update("UPDATE public.ticket_soporte SET id_categoria=?,prioridad_operativa='Alta',estado_ticket='En Progreso',id_funcionario_ti_asignado=?,fecha_ingreso='2026-12-01 12:00:00-03' WHERE id_ticket=?",category,requester,associated);
        jdbc.update("UPDATE public.ticket_soporte SET id_categoria=?,prioridad_operativa='Alta',estado_ticket='En Progreso',fecha_ingreso='2026-12-02 12:00:00-03' WHERE id_ticket=?",category,onlyTechnician);
        var combined=queries.list("Nombre Buscable","En Progreso",category,requester,"Alta",java.time.LocalDate.parse("2026-12-01"),java.time.LocalDate.parse("2026-12-01"),0,20);
        assertEquals(1,combined.totalElementos());assertEquals(associated,combined.contenido().getFirst().idTicket());
        assertEquals(combined.totalElementos(),repo.listCount(new SupportTicketDtos.TicketListFilters("Nombre Buscable","En Progreso",category,requester,"Alta",java.time.LocalDate.parse("2026-12-01").atStartOfDay(java.time.ZoneId.of("America/Santiago")).toInstant(),java.time.LocalDate.parse("2026-12-02").atStartOfDay(java.time.ZoneId.of("America/Santiago")).toInstant())));
        assertEquals(associated,queries.requesterTickets(requester,0,20).contenido().getFirst().idTicket());
        assertEquals(1,queries.requesterTickets(requester,0,20).totalElementos());
        assertTrue(queries.requesterTickets(requester,0,20).contenido().stream().noneMatch(t->t.idTicket()==onlyTechnician));
        assertThrows(ResponseStatusException.class,()->queries.list("","",null,null,null,java.time.LocalDate.parse("2026-12-10"),java.time.LocalDate.parse("2026-12-09"),0,20));
    }

    @Test void v49PreservesHistoricalReportLinksAcrossModeChangesAndReturnsOnlyUnsentEvents(){
        int actor=seedFuncionario("JefeDTI","CONTRATA","Activo");
        long ticket=tx.execute(status->{long id=repo.createTicket("TK261238","requester@example.org","Mode history","thread-mode-history");repo.insertInitialAudit(id);
            jdbc.update("UPDATE public.ticket_soporte SET modo_comunicacion='INTERNO' WHERE id_ticket=?",id);
            var management=new SupportTicketManagementRepository(jpa);
            management.audit(id,actor,"Asignacion_Tecnico",null,"Técnico Uno",null,"INTERNO",null);
            management.audit(id,actor,"Reasignacion_Tecnico","Técnico Uno","Técnico Dos",null,"INTERNO",null);
            jdbc.update("UPDATE public.ticket_soporte SET modo_comunicacion='NORMAL' WHERE id_ticket=?",id);return id;});
        var management=new SupportTicketManagementRepository(jpa);
        var historical=management.historicalEvents(ticket);assertEquals(2,historical.size());
        var facts=management.lockEligibleHistoricalEvents(ticket,historical.stream().map(SupportTicketDtos.HistoricalEvent::id).toList());
        long notification=management.enqueue(ticket,"INFORMACION_HISTORICA","test-historical-notification","requester@example.org",null,"Update","Summary", "thread-mode-history");
        management.linkHistoricalEvents(ticket,facts.stream().map(SupportTicketManagementRepository.HistoricalFact::id).toList(),notification,actor);
        jdbc.update("UPDATE public.ticket_notificacion_outbox SET estado='ENVIADA',fecha_envio=NOW() WHERE id_notificacion=?",notification);

        tx.executeWithoutResult(status->{jdbc.update("UPDATE public.ticket_soporte SET modo_comunicacion='INTERNO' WHERE id_ticket=?",ticket);
            management.audit(ticket,actor,"Reasignacion_Tecnico","Técnico Dos","Técnico Tres",null,"INTERNO",null);
            jdbc.update("UPDATE public.ticket_soporte SET modo_comunicacion='NORMAL' WHERE id_ticket=?",ticket);});

        var pending=management.historicalEvents(ticket);
        assertEquals(1,pending.size());assertEquals("Técnico Tres",pending.getFirst().newValue());
        assertNull(pending.getFirst().notificationId());
        assertEquals(2,jdbc.queryForObject("SELECT count(*) FROM public.ticket_notificacion_historica_evento WHERE id_notificacion=?",Integer.class,notification));
    }

    @Test void v50KeepsOneCanonicalNormalThreadAndOneReusableInternalThread(){
        long ticket=tx.execute(status->{long id=repo.createTicket("TK261250","requester@example.org","Canonical channels","normal-thread-50");repo.insertInitialAudit(id);return id;});
        var management=new SupportTicketManagementRepository(jpa);
        var normal=management.ensureNormalChannel(ticket,"normal-thread-50");
        assertEquals("ACTIVO",normal.status());assertEquals("normal-thread-50",normal.gmailThreadId());
        assertEquals("normal-thread-50",management.lockTicket(ticket).orElseThrow().threadId());
        var internal=management.ensureInternalChannel(ticket);var repeated=management.ensureInternalChannel(ticket);
        assertTrue(internal.created());assertFalse(repeated.created());assertEquals(internal.id(),repeated.id());
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM public.ticket_canal_comunicacion WHERE id_ticket=? AND canal='INTERNO'",Integer.class,ticket));
    }

    @Test void timelineCombinesSourcesWithoutDuplicatingSentMessageAndMarksHistoricalOutboxWithoutChannel(){
        int actor=seedFuncionario("PersonalDTI","CONTRATA","Activo");
        long ticket=tx.execute(status->{long id=repo.createTicket("TK261260","requester@example.org","Timeline","timeline-thread");repo.insertInitialAudit(id);
            var management=new SupportTicketManagementRepository(jpa);var channel=management.ensureNormalChannel(id,"timeline-thread");
            long conversation=channel.conversationId();String time="2026-12-08T10:00:00Z";
            jdbc.update("""
                INSERT INTO public.ticket_mensaje(gmail_message_id,id_conversacion,remitente_original,asunto,cuerpo,fecha_recepcion,fecha_envio_original,direccion,estado,fecha_captura)
                VALUES ('timeline-gmail-message',?, 'requester@example.org','Respuesta','Contenido',?::timestamptz,?::timestamptz,'SALIENTE','PROCESADO',?::timestamptz)
                """,conversation,time,time,time);
            long sent=management.enqueue(id,"ASIGNACION","timeline-linked-outbox","requester@example.org",null,"Asignación","Aviso enviado","timeline-thread",channel.id());
            jdbc.update("UPDATE public.ticket_notificacion_outbox SET gmail_message_id='timeline-gmail-message',estado='ENVIADA',fecha_creacion=?::timestamptz,fecha_envio=?::timestamptz WHERE id_notificacion=?",time,time,sent);
            long historic=management.enqueue(id,"LEGACY","timeline-unclassified-outbox","destinatario@example.org",null,"Histórico","Aviso antiguo",null);
            jdbc.update("UPDATE public.ticket_notificacion_outbox SET fecha_creacion=?::timestamptz WHERE id_notificacion=?",time,historic);
            management.audit(id,actor,"Cambio_Categoria","A","B","Nota interna","INTERNO",null);
            jdbc.update("UPDATE public.bitacora_ticket SET fecha_registro=?::timestamptz WHERE id_ticket=?",time,id);
            return id;});
        var management=new SupportTicketManagementRepository(jpa);var first=management.timeline(ticket,0,20);
        assertEquals(4,management.timelineCount(ticket));assertEquals(4,first.size());
        assertEquals(List.of("MENSAJE","AUDITORIA","AUDITORIA","NOTIFICACION"),first.stream().map(SupportTicketDtos.TimelineItem::kind).toList());
        var message=first.getFirst();assertEquals("ENVIADA",message.notificationStatus());assertEquals("NORMAL",message.channel());
        var historic=first.getLast();assertEquals("SIN_CANAL_HISTORICO",historic.channel());assertEquals("LEGACY",historic.description().lines().findFirst().orElseThrow());
        assertTrue(first.stream().filter(item->item.kind().equals("AUDITORIA")).anyMatch(item->"INTERNO".equals(item.channel())));
    }

    @Test void timelinePagesTwentyItemsWithStableOrderWithoutRepeatsOrGaps(){
        int actor=seedFuncionario("PersonalDTI","CONTRATA","Activo");
        long ticket=tx.execute(status->{long id=repo.createTicket("TK261261","requester@example.org","Timeline pages","timeline-pages-thread");repo.insertInitialAudit(id);
            var management=new SupportTicketManagementRepository(jpa);
            for(int index=0;index<24;index++)management.audit(id,actor,"Cambio_Categoria",null,"Categoria "+index,"Nota "+index,"NORMAL",null);
            jdbc.update("UPDATE public.bitacora_ticket SET fecha_registro='2026-12-08T10:00:00Z'::timestamptz WHERE id_ticket=?",id);return id;});
        var management=new SupportTicketManagementRepository(jpa);var first=management.timeline(ticket,0,20);var second=management.timeline(ticket,1,20);
        assertEquals(25,management.timelineCount(ticket));assertEquals(20,first.size());assertEquals(5,second.size());
        var ids=new java.util.HashSet<String>(first.stream().map(SupportTicketDtos.TimelineItem::id).toList());
        assertTrue(second.stream().map(SupportTicketDtos.TimelineItem::id).allMatch(ids::add));
        assertEquals(25,ids.size());
        var firstPageIds=first.stream().map(item->Long.parseLong(item.id().substring(2))).toList();
        assertEquals(firstPageIds.stream().sorted().toList(),firstPageIds);
    }

    @Test void timelineDoesNotSubstituteCaptureTimeWhenOriginalAndReceptionDatesAreMissing(){
        long ticket=tx.execute(status->{long id=repo.createTicket("TK261263","requester@example.org","Missing date","missing-date-thread");repo.insertInitialAudit(id);
            var channel=new SupportTicketManagementRepository(jpa).ensureNormalChannel(id,"missing-date-thread");
            jdbc.update("INSERT INTO public.ticket_mensaje(gmail_message_id,id_conversacion,asunto,cuerpo,estado) VALUES ('missing-dates-message',?,'Asunto','Cuerpo','PROCESADO')",channel.conversationId());
            return id;});
        var management=new SupportTicketManagementRepository(jpa);
        assertNull(management.timeline(ticket,0,20).stream().filter(item->item.kind().equals("MENSAJE")).findFirst().orElseThrow().occurredAt());
        assertNull(management.channelMessages(ticket,"NORMAL",0,20).getFirst().sentAt());
    }

    @Test void normalAndInternalMessageChannelsPageIndependentlyAtTwentyItems(){
        long ticket=tx.execute(status->{long id=repo.createTicket("TK261262","requester@example.org","Channel pages","normal-pages-thread");repo.insertInitialAudit(id);
            var management=new SupportTicketManagementRepository(jpa);var normal=management.ensureNormalChannel(id,"normal-pages-thread");
            var internal=management.ensureInternalChannel(id);String thread="internal-pages-thread";
            long internalConversation=jdbc.queryForObject("INSERT INTO public.ticket_conversacion_correo(gmail_thread_id,id_ticket,estado,id_canal) VALUES (?,?,'ASOCIADA',?) RETURNING id_conversacion",Long.class,thread,id,internal.id());
            jdbc.update("UPDATE public.ticket_canal_comunicacion SET gmail_thread_id=?,id_conversacion=?,estado='ACTIVO' WHERE id_canal=?",thread,internalConversation,internal.id());
            for(int index=0;index<27;index++){
                long conversation=index<25?normal.conversationId():internalConversation;
                jdbc.update("""
                    INSERT INTO public.ticket_mensaje(gmail_message_id,id_conversacion,asunto,cuerpo,fecha_envio_original,direccion,estado)
                    VALUES (?,?,'Asunto','Cuerpo',?::timestamptz,'ENTRANTE','PROCESADO')
                    ""","channel-page-message-"+index,conversation,"2026-12-08T10:00:00Z");
            }
            return id;});
        var management=new SupportTicketManagementRepository(jpa);
        var normalFirst=management.channelMessages(ticket,"NORMAL",0,20);var normalSecond=management.channelMessages(ticket,"NORMAL",1,20);
        var internalFirst=management.channelMessages(ticket,"INTERNO",0,20);
        assertEquals(25,management.channelMessageCount(ticket,"NORMAL"));assertEquals(20,normalFirst.size());assertEquals(5,normalSecond.size());
        assertTrue(java.util.Collections.disjoint(normalFirst.stream().map(SupportTicketDtos.GmailChannelMessage::idMensaje).toList(),normalSecond.stream().map(SupportTicketDtos.GmailChannelMessage::idMensaje).toList()));
        assertEquals(2,management.channelMessageCount(ticket,"INTERNO"));assertEquals(2,internalFirst.size());
    }

    @Test void v51DecisionWaitingIsDurableNotDispatchableAndResumesOnceResolved(){
        int actor=seedFuncionario("JefeDTI","CONTRATA","Activo");
        long ticket=tx.execute(status->{long id=repo.createTicket("TK261255","requester@example.org","Chronology gate","normal-thread-v51");repo.insertInitialAudit(id);
            var management=new SupportTicketManagementRepository(jpa);var channel=management.ensureNormalChannel(id,"normal-thread-v51");
            management.audit(id,actor,"Reasignacion_Tecnico","Anterior","Actual",null,"INTERNO",null);
            long event=jdbc.queryForObject("SELECT id_bitacora FROM public.bitacora_ticket WHERE id_ticket=? AND tipo_evento='Reasignacion_Tecnico'",Long.class,id);
            long notification=management.enqueue(id,"RESOLUCION","v51-waiting-notification","requester@example.org",null,"Resolved","Resolution body","normal-thread-v51",channel.id(),"ESPERA_DECISION");
            management.reserveHistoricalEvents(id,List.of(event),notification,actor);return id;});
        var management=new SupportTicketManagementRepository(jpa);long waiting=jdbc.queryForObject("SELECT id_notificacion FROM public.ticket_notificacion_outbox WHERE id_ticket=?",Long.class,ticket);
        assertEquals("ESPERA_DECISION",jdbc.queryForObject("SELECT estado FROM public.ticket_notificacion_outbox WHERE id_notificacion=?",String.class,waiting));
        assertTrue(management.claimNext("worker-v51").isEmpty());
        tx.executeWithoutResult(status->{var decision=management.lockHistoricalDecision(ticket,waiting);assertNotNull(decision);
            assertTrue(management.resolveHistoricalDecision(ticket,waiting,actor,false,decision.body()));management.resolveReservedHistoricalEvents(ticket,waiting,actor,false);});
        assertEquals("SUPERADO",jdbc.queryForObject("SELECT estado_evento FROM public.ticket_notificacion_historica_evento WHERE id_notificacion=?",String.class,waiting));
        var claimed=management.claimNext("worker-v51");assertEquals(1,claimed.size());assertEquals(waiting,claimed.getFirst().id());
    }

    @Test void v51PermanentlySupersedesPendingEventsThatWouldFallBehindAnAlreadySentEvent(){
        int actor=seedFuncionario("JefeDTI","CONTRATA","Activo");
        long ticket=tx.execute(status->{long id=repo.createTicket("TK261256","requester@example.org","Out of order","normal-thread-order-v51");repo.insertInitialAudit(id);
            var management=new SupportTicketManagementRepository(jpa);management.audit(id,actor,"Asignacion_Tecnico",null,"Uno",null,"INTERNO",null);management.audit(id,actor,"Reasignacion_Tecnico","Uno","Dos",null,"INTERNO",null);
            jdbc.update("UPDATE public.ticket_soporte SET modo_comunicacion='NORMAL' WHERE id_ticket=?",id);return id;});
        List<Long> eventIds=jdbc.query("SELECT id_bitacora FROM public.bitacora_ticket WHERE id_ticket=? AND tipo_evento IN ('Asignacion_Tecnico','Reasignacion_Tecnico') ORDER BY fecha_registro,id_bitacora",(rs,n)->rs.getLong(1),ticket);
        var management=new SupportTicketManagementRepository(jpa);long notification=management.enqueue(ticket,"INFORMACION_HISTORICA","v51-later-already-sent","requester@example.org",null,"Update","Later event",null);
        management.linkHistoricalEvents(ticket,List.of(eventIds.getLast()),notification,actor);jdbc.update("UPDATE public.ticket_notificacion_outbox SET estado='ENVIADA' WHERE id_notificacion=?",notification);
        assertEquals(1,management.supersedeChronologicallyIneligibleEvents(ticket,null));
        assertEquals("SUPERADO",jdbc.queryForObject("SELECT estado_evento FROM public.ticket_notificacion_historica_evento WHERE id_bitacora=?",String.class,eventIds.getFirst()));
        assertNull(jdbc.queryForObject("SELECT id_funcionario_informa FROM public.ticket_notificacion_historica_evento WHERE id_bitacora=?",Integer.class,eventIds.getFirst()));
        assertTrue(management.lockEligibleHistoricalEvents(ticket,List.of(eventIds.getFirst())).isEmpty());
    }

    @Test void concurrentInternalChannelCreationUsesUniqueDatabaseRowAndSingleCreator() throws Exception {
        long ticket=tx.execute(status->{long id=repo.createTicket("TK261251","requester@example.org","Channel race","normal-thread-race");repo.insertInitialAudit(id);return id;});
        var management=new SupportTicketManagementRepository(jpa);ExecutorService executor=Executors.newFixedThreadPool(2);CountDownLatch start=new CountDownLatch(1);
        Future<SupportTicketManagementRepository.ChannelEnsure> first=executor.submit(()->{await(start);return management.ensureInternalChannel(ticket);});
        Future<SupportTicketManagementRepository.ChannelEnsure> second=executor.submit(()->{await(start);return management.ensureInternalChannel(ticket);});start.countDown();
        try {var a=first.get(10,TimeUnit.SECONDS);var b=second.get(10,TimeUnit.SECONDS);assertEquals(a.id(),b.id());assertEquals(1,(a.created()?1:0)+(b.created()?1:0));}
        finally {executor.shutdownNow();}
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM public.ticket_canal_comunicacion WHERE id_ticket=? AND canal='INTERNO'",Integer.class,ticket));
    }

    @Test void knownNormalAndInternalThreadsRemainMappedToTheirOwnChannelOnIngest(){
        long ticket=tx.execute(status->{long id=repo.createTicket("TK261252","requester@example.org","Channel routing","normal-thread-route");repo.insertInitialAudit(id);return id;});
        var management=new SupportTicketManagementRepository(jpa);var normal=management.ensureNormalChannel(ticket,"normal-thread-route");
        var internal=management.ensureInternalChannel(ticket);
        long internalConversation=jdbc.queryForObject("INSERT INTO public.ticket_conversacion_correo(gmail_thread_id,id_ticket,id_canal,estado) VALUES ('internal-thread-route',?,?,'ASOCIADA') RETURNING id_conversacion",Long.class,ticket,internal.id());
        jdbc.update("UPDATE public.ticket_canal_comunicacion SET gmail_thread_id='internal-thread-route',id_conversacion=?,estado='ACTIVO' WHERE id_canal=?",internalConversation,internal.id());
        long normalCapture=repo.ensureConversation("normal-thread-route"),internalCapture=repo.ensureConversation("internal-thread-route");
        assertEquals(normal.conversationId(),normalCapture);assertEquals(internalConversation,internalCapture);
        var normalLock=repo.lockConversation(normalCapture).orElseThrow();var internalLock=repo.lockConversation(internalCapture).orElseThrow();
        assertEquals("NORMAL",normalLock.channel());assertEquals("INTERNO",internalLock.channel());assertEquals(ticket,internalLock.ticketId());
    }

    @Test void internalOutboxWaitsForBootstrapAndKeepsPerChannelOrder(){
        long ticket=tx.execute(status->{long id=repo.createTicket("TK261253","requester@example.org","Outbox order","normal-thread-order");repo.insertInitialAudit(id);return id;});
        var management=new SupportTicketManagementRepository(jpa);var channel=management.ensureInternalChannel(ticket);
        long bootstrap=management.enqueue(ticket,"INICIALIZACION_INTERNA","boot-order","tech@example.org","soporte@gore.cl","Initial","summary",null,channel.id());
        long next=management.enqueue(ticket,"REASIGNACION","next-order","new-tech@example.org","soporte@gore.cl","Reassigned","update",null,channel.id());
        var first=management.claimNext("worker-a").getFirst();assertEquals(bootstrap,first.id());
        long conversation=jdbc.queryForObject("INSERT INTO public.ticket_conversacion_correo(gmail_thread_id,id_ticket,id_canal,estado) VALUES ('internal-order-thread',?,?,'ASOCIADA') RETURNING id_conversacion",Long.class,ticket,channel.id());
        jdbc.update("UPDATE public.ticket_canal_comunicacion SET gmail_thread_id='internal-order-thread',id_conversacion=?,estado='ACTIVO' WHERE id_canal=?",conversation,channel.id());
        jdbc.update("UPDATE public.ticket_notificacion_outbox SET estado='ENVIADA',lease_owner=NULL,lease_until=NULL WHERE id_notificacion=?",bootstrap);
        var second=management.claimNext("worker-b").getFirst();assertEquals(next,second.id());assertEquals("internal-order-thread",second.threadId());
    }

    @Test void uncertainInternalBootstrapRecoversAcceptedGmailIdsIdempotently(){
        long ticket=tx.execute(status->{long id=repo.createTicket("TK261254","requester@example.org","Recover thread","normal-thread-recover");repo.insertInitialAudit(id);return id;});
        var management=new SupportTicketManagementRepository(jpa);var channel=management.ensureInternalChannel(ticket);
        long bootstrap=management.enqueue(ticket,"INICIALIZACION_INTERNA","recover-bootstrap","support@example.org",null,"Initial","summary",null,channel.id());
        jdbc.update("UPDATE public.ticket_notificacion_outbox SET estado='RESULTADO_INCIERTO',ultimo_error='response lost' WHERE id_notificacion=?",bootstrap);
        var claimed=management.claimOutboxRecovery(ticket,bootstrap,"recovery-owner");assertNotNull(claimed);assertEquals(bootstrap,claimed.id());
        management.sent(claimed,"recovery-owner","gmail-accepted-id","gmail-accepted-thread","support@example.org");
        assertEquals("ACTIVO",management.findChannel(ticket,"INTERNO").status());
        assertEquals("gmail-accepted-thread",management.findChannel(ticket,"INTERNO").gmailThreadId());
        assertEquals("ENVIADA",management.notifications(ticket).getFirst().status());
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM public.ticket_mensaje WHERE gmail_message_id='gmail-accepted-id' AND direccion='SALIENTE'",Integer.class));
        assertNull(management.claimOutboxRecovery(ticket,bootstrap,"second-recovery"));
    }

    @Test void concurrentHistoricalSubmissionCreatesOneOutboxAndOnePermanentEventAssociation() throws Exception {
        int actor=seedFuncionario("JefeDTI","CONTRATA","Activo");
        long ticket=tx.execute(status->{long id=repo.createTicket("TK261239","requester@example.org","History concurrency","thread-history-concurrent");repo.insertInitialAudit(id);
            var management=new SupportTicketManagementRepository(jpa);management.audit(id,actor,"Reasignacion_Tecnico","Anterior","Actual",null,"INTERNO",null);
            jdbc.update("UPDATE public.ticket_soporte SET modo_comunicacion='NORMAL' WHERE id_ticket=?",id);return id;});
        long eventId=jdbc.queryForObject("SELECT id_bitacora FROM public.bitacora_ticket WHERE id_ticket=? AND tipo_evento='Reasignacion_Tecnico'",Long.class,ticket);
        SupportTicketManagementService service=new SupportTicketManagementService(new SupportTicketManagementRepository(jpa),new SupportTicketLabelSyncRepository(jpa),coordinator,jpa);
        ExecutorService executor=Executors.newFixedThreadPool(2);CountDownLatch start=new CountDownLatch(1);
        Future<SupportTicketDtos.HistoricalNotificationResult> first=executor.submit(()->submitHistoricalOnce(service,ticket,actor,eventId,start));
        Future<SupportTicketDtos.HistoricalNotificationResult> second=executor.submit(()->submitHistoricalOnce(service,ticket,actor,eventId,start));start.countDown();
        try {
            var firstResult=first.get(10,TimeUnit.SECONDS);var secondResult=second.get(10,TimeUnit.SECONDS);
            assertEquals(firstResult.notificationId(),secondResult.notificationId());
        } finally {executor.shutdownNow();}
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM public.ticket_notificacion_outbox WHERE id_ticket=? AND evento='INFORMACION_HISTORICA'",Integer.class,ticket));
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM public.ticket_notificacion_historica_evento WHERE id_bitacora=?",Integer.class,eventId));
        assertEquals(actor,jdbc.queryForObject("SELECT id_funcionario_informa FROM public.ticket_notificacion_historica_evento WHERE id_bitacora=?",Integer.class,eventId));
    }

    @Test void failedHistoricalOutboxCanBeSafelyRequeuedWithoutChangingMessageIdOrEventLinks(){
        int actor=seedFuncionario("JefeDTI","CONTRATA","Activo");
        long ticket=tx.execute(status->{long id=repo.createTicket("TK261240","requester@example.org","Retry history","thread-history-retry");repo.insertInitialAudit(id);
            var management=new SupportTicketManagementRepository(jpa);management.audit(id,actor,"Reasignacion_Tecnico","Anterior","Actual",null,"INTERNO",null);
            jdbc.update("UPDATE public.ticket_soporte SET modo_comunicacion='NORMAL' WHERE id_ticket=?",id);return id;});
        int eventId=jdbc.queryForObject("SELECT id_bitacora FROM public.bitacora_ticket WHERE id_ticket=? AND tipo_evento='Reasignacion_Tecnico'",Integer.class,ticket);
        var management=new SupportTicketManagementRepository(jpa);long notification=management.enqueue(ticket,"INFORMACION_HISTORICA","test-historical-retry","requester@example.org",null,"Update","Summary",null);
        management.linkHistoricalEvents(ticket,List.of((long)eventId),notification,actor);
        jdbc.update("UPDATE public.ticket_notificacion_outbox SET estado='FALLIDA',ultimo_error='Temporal',intentos=2 WHERE id_notificacion=?",notification);
        String messageId=jdbc.queryForObject("SELECT message_id FROM public.ticket_notificacion_outbox WHERE id_notificacion=?",String.class,notification);
        assertTrue(management.retryFailedHistoricalNotification(ticket,notification,actor));
        assertFalse(management.retryFailedHistoricalNotification(ticket,notification,actor));
        assertEquals(messageId,jdbc.queryForObject("SELECT message_id FROM public.ticket_notificacion_outbox WHERE id_notificacion=?",String.class,notification));
        assertEquals("PENDIENTE",jdbc.queryForObject("SELECT estado FROM public.ticket_notificacion_outbox WHERE id_notificacion=?",String.class,notification));
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM public.ticket_notificacion_historica_evento WHERE id_notificacion=?",Integer.class,notification));
        assertEquals(actor,jdbc.queryForObject("SELECT id_funcionario_reintento FROM public.ticket_notificacion_historica_evento WHERE id_notificacion=?",Integer.class,notification));
    }

    @Test void operationalPriorityReusesSeededSlaConfigurationWithoutDuplicatingRows(){
        Integer media=jdbc.queryForObject("SELECT id_sla FROM public.configuracion_sla WHERE prioridad='Media'",Integer.class);
        assertEquals(12,jdbc.queryForObject("SELECT horas_maximas_resolucion FROM public.configuracion_sla WHERE prioridad='Media'",Integer.class));
        long id=tx.execute(status->{long ticket=repo.createTicket("TK261229","requester@example.org","Priority","priority-thread");repo.insertInitialAudit(ticket);return ticket;});
        jdbc.update("UPDATE public.ticket_soporte SET id_sla=? WHERE id_ticket=?",media,id);
        var management=new SupportTicketManagementRepository(jpa);assertEquals("Media",management.lockTicket(id).orElseThrow().priority());
        assertTrue(management.priorityExists("Alta"));management.updatePriority(id,"Alta");
        assertEquals("Alta",management.lockTicket(id).orElseThrow().priority());
        assertEquals(jdbc.queryForObject("SELECT id_sla FROM public.configuracion_sla WHERE prioridad='Alta'",Integer.class),
                jdbc.queryForObject("SELECT id_sla FROM public.ticket_soporte WHERE id_ticket=?",Integer.class,id));
        assertEquals(4,jdbc.queryForObject("SELECT count(*) FROM public.configuracion_sla",Integer.class));
    }

    @Test void v58CreatesOnlyMissingSlaDefaultsAndAUniqueGlobalAlertConfiguration(){
        assertEquals(4,jdbc.queryForObject("SELECT count(*) FROM public.configuracion_sla",Integer.class));
        assertEquals(24,jdbc.queryForObject("SELECT horas_maximas_resolucion FROM public.configuracion_sla WHERE prioridad='Baja'",Integer.class));
        assertEquals(12,jdbc.queryForObject("SELECT horas_maximas_resolucion FROM public.configuracion_sla WHERE prioridad='Media'",Integer.class));
        assertEquals(8,jdbc.queryForObject("SELECT horas_maximas_resolucion FROM public.configuracion_sla WHERE prioridad='Alta'",Integer.class));
        assertEquals(4,jdbc.queryForObject("SELECT horas_maximas_resolucion FROM public.configuracion_sla WHERE prioridad='Critica'",Integer.class));
        assertEquals(2,jdbc.queryForObject("SELECT horas_maximas_asignacion FROM public.configuracion_sla_alertas WHERE id_configuracion=1",Integer.class));
        assertEquals(80,jdbc.queryForObject("SELECT porcentaje_alerta_preventiva FROM public.configuracion_sla_alertas WHERE id_configuracion=1",Integer.class));
    }

    @Test void assignmentClockUsesTheFirstAssociatedIncomingGmailReceiptAndFallsBackToTicketCreation(){
        long receivedTicket=tx.execute(status->{long id=repo.createTicket("TK261381","requester@example.org","Received at Gmail","assignment-received-thread");repo.insertInitialAudit(id);return id;});
        long conversation=repo.ensureConversation("assignment-received-thread");
        jdbc.update("UPDATE public.ticket_conversacion_correo SET id_ticket=?,estado='ASOCIADA' WHERE id_conversacion=?",receivedTicket,conversation);
        Instant received=Instant.now().minusSeconds(34*60L).truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        assertTrue(repo.capture(conversation,"assignment-received-message","requester@example.org",null,"support@example.org",null,"Received at Gmail",received,received,"Body"));
        long fallbackTicket=tx.execute(status->{long id=repo.createTicket("TK261382","requester@example.org","No received timestamp","assignment-fallback-thread");repo.insertInitialAudit(id);return id;});
        Instant created=jdbc.queryForObject("SELECT fecha_ingreso FROM public.ticket_soporte WHERE id_ticket=?",(rs,n)->rs.getObject(1,java.time.OffsetDateTime.class).toInstant(),fallbackTicket);

        SupportSlaRepository slaRepository=new SupportSlaRepository(jpa,new tools.jackson.databind.ObjectMapper());
        var candidates=slaRepository.activeCandidates();
        assertEquals(received,candidates.stream().filter(candidate->candidate.id()==receivedTicket).findFirst().orElseThrow().assignmentStartedAt());
        assertEquals(created,candidates.stream().filter(candidate->candidate.id()==fallbackTicket).findFirst().orElseThrow().assignmentStartedAt());
    }

    @Test void slaSettingsAndAuditCommitTogetherAndRollbackTogether(){
        jdbc.update("INSERT INTO public.configuracion_sla(prioridad,horas_maximas_resolucion) VALUES ('Baja',24),('Media',12),('Alta',8),('Critica',4) ON CONFLICT (prioridad) DO NOTHING");
        int actor=seedFuncionario("PersonalDTI","CONTRATA","Activo");
        var service=new SupportSlaService(new SupportSlaRepository(jpa,new tools.jackson.databind.ObjectMapper()));
        var first=new SupportSlaDtos.ConfigurationUpdate(3,70,30,15,10,5);
        tx.executeWithoutResult(status->service.update(first,actor));
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM public.bitacora_configuracion_sla WHERE id_funcionario=?",Integer.class,actor));
        assertTrue(jdbc.queryForObject("SELECT jsonb_exists(configuracion_anterior,'horasMaximasAsignacion') AND jsonb_exists(configuracion_nueva,'horasMaximasResolucion') FROM public.bitacora_configuracion_sla WHERE id_funcionario=?",Boolean.class,actor));
        assertEquals(30,service.audit().getFirst().nueva().horasMaximasResolucion().get("Baja"));
        int audits=jdbc.queryForObject("SELECT count(*) FROM public.bitacora_configuracion_sla",Integer.class);
        jdbc.execute("CREATE FUNCTION public.fail_support_sla_audit() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'forced SLA audit failure'; END $$");
        jdbc.execute("CREATE TRIGGER fail_support_sla_audit BEFORE INSERT ON public.bitacora_configuracion_sla FOR EACH ROW EXECUTE FUNCTION public.fail_support_sla_audit()");
        try {
            var second=new SupportSlaDtos.ConfigurationUpdate(4,65,36,18,12,6);
            assertThrows(RuntimeException.class,()->tx.executeWithoutResult(status->service.update(second,actor)));
            assertEquals(3,jdbc.queryForObject("SELECT horas_maximas_asignacion FROM public.configuracion_sla_alertas WHERE id_configuracion=1",Integer.class));
            assertEquals(30,jdbc.queryForObject("SELECT horas_maximas_resolucion FROM public.configuracion_sla WHERE prioridad='Baja'",Integer.class));
            assertEquals(audits,jdbc.queryForObject("SELECT count(*) FROM public.bitacora_configuracion_sla",Integer.class));
        } finally {jdbc.execute("DROP TRIGGER fail_support_sla_audit ON public.bitacora_configuracion_sla");jdbc.execute("DROP FUNCTION public.fail_support_sla_audit()");}
    }

    @Test void rowLockSerializesConcurrentTransitionsAndAuditIsAtomic(){
        int actor=seedFuncionario("JefeDTI","CONTRATA","Activo");
        long ticket=tx.execute(status->{long id=repo.createTicket("TK261231","requester@example.org","Concurrency","thread-concurrent");repo.insertInitialAudit(id);return id;});
        SupportTicketManagementRepository managementRepo=new SupportTicketManagementRepository(jpa);
        SupportTicketManagementService service=new SupportTicketManagementService(managementRepo,new SupportTicketLabelSyncRepository(jpa),coordinator,jpa);
        ExecutorService executor=Executors.newFixedThreadPool(2);CountDownLatch start=new CountDownLatch(1);
        Future<Boolean> first=executor.submit(()->transitionOnce(service,ticket,actor,start));
        Future<Boolean> second=executor.submit(()->transitionOnce(service,ticket,actor,start));start.countDown();
        try {assertTrue(first.get(10,TimeUnit.SECONDS)^second.get(10,TimeUnit.SECONDS));}
        catch(Exception ex){throw new AssertionError("Concurrent transition did not finish",ex);}finally{executor.shutdownNow();}
        assertEquals("Descartado",jdbc.queryForObject("SELECT estado_ticket::text FROM ticket_soporte WHERE id_ticket=?",String.class,ticket));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM bitacora_ticket WHERE id_ticket=? AND estado_nuevo='Descartado'",Integer.class,ticket));
    }

    @Test void managementChangeRollsBackWhenAuditInsertFails(){
        int actor=seedFuncionario("PersonalDTI","CONTRATA","Activo");long ticket=tx.execute(status->{long id=repo.createTicket("TK261230","requester@example.org","Rollback","thread-rollback");repo.insertInitialAudit(id);return id;});
        jdbc.execute("CREATE FUNCTION public.fail_support_management_audit() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.tipo_evento='Descarte' THEN RAISE EXCEPTION 'forced management failure'; END IF; RETURN NEW; END $$");
        jdbc.execute("CREATE TRIGGER fail_support_management_audit BEFORE INSERT ON public.bitacora_ticket FOR EACH ROW EXECUTE FUNCTION public.fail_support_management_audit()");
        try {
            SupportTicketManagementService service=new SupportTicketManagementService(new SupportTicketManagementRepository(jpa),new SupportTicketLabelSyncRepository(jpa),coordinator,jpa);
            assertThrows(RuntimeException.class,()->tx.executeWithoutResult(status->service.transition(ticket,actor,new SupportTicketDtos.StateChange("Descartado","","Descartable"))));
            assertEquals("Nuevo",jdbc.queryForObject("SELECT estado_ticket::text FROM ticket_soporte WHERE id_ticket=?",String.class,ticket));
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM bitacora_ticket WHERE id_ticket=?",Integer.class,ticket));
            assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM bitacora_ticket WHERE id_ticket=? AND tipo_evento='Descarte'",Integer.class,ticket));
        } finally {jdbc.execute("DROP TRIGGER fail_support_management_audit ON public.bitacora_ticket");jdbc.execute("DROP FUNCTION public.fail_support_management_audit()");}
    }

    @Test void v47AddsNullableOriginalSentDateAndDatabaseEnforcesMessageIdIdempotency() {
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.columns WHERE table_name='ticket_mensaje' AND column_name='cuerpo'",Integer.class));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.columns WHERE table_name='ticket_mensaje' AND column_name='fecha_envio_original' AND is_nullable='YES'",Integer.class));
        long conversation=repo.ensureConversation("thread-unique");
        assertTrue(repo.capture(conversation,"message-unique","person@example.org",null,"person@example.org","","Ayuda",Instant.parse("2026-12-09T11:00:00Z"),Instant.parse("2026-12-09T10:30:00Z"),"Cuerpo completo"));
        assertFalse(repo.capture(conversation,"message-unique","person@example.org",null,"person@example.org","","Ayuda",Instant.parse("2026-12-09T11:00:00Z"),"Cuerpo completo"));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM ticket_mensaje WHERE gmail_message_id='message-unique'",Integer.class));
        assertEquals(Instant.parse("2026-12-09T10:30:00Z"),jdbc.queryForObject("SELECT fecha_envio_original FROM ticket_mensaje WHERE gmail_message_id='message-unique'",(rs,n)->rs.getObject(1,java.time.OffsetDateTime.class).toInstant()));
    }

    @Test void listAndDetailExposeOriginalEmailSentDateAndPreserveTicketCreationDate() {
        Instant received=Instant.parse("2026-12-09T11:00:00Z"),sent=Instant.parse("2026-12-09T10:30:00Z");
        long conversation=repo.ensureConversation("thread-dates");
        repo.capture(conversation,"message-dates","person@example.org",null,"person@example.org","","Ayuda",received,sent,"Cuerpo");
        Long ticket=tx.execute(status->{long id=repo.createTicket("TK261220","person@example.org","Ayuda","thread-dates");repo.insertInitialAudit(id);repo.markConversation(conversation,id,"ASOCIADA",null);return id;});
        // Mark the captured row processed directly; this test focuses on the response mapping.
        jdbc.update("UPDATE ticket_mensaje SET estado='PROCESADO' WHERE gmail_message_id='message-dates'");
        var summary=repo.list("","",0,10).getFirst();var detail=repo.detail(ticket).orElseThrow();
        assertEquals(sent,summary.fechaEnvioCorreo());assertEquals(sent,detail.fechaEnvioCorreo());
        assertNotNull(detail.fechaCreacionTicket());assertNotEquals(sent,detail.fechaCreacionTicket());
        assertEquals(sent,repo.messages(ticket,0,10).getFirst().fechaEnvioOriginal());
    }

    @Test void claimUsesSkipLockedAndDoesNotClaimAnOlderMessageOutOfOrder() throws Exception {
        long conversation=repo.ensureConversation("thread-order");
        repo.capture(conversation,"msg-1","a@example.org",null,"a@example.org","","first",Instant.parse("2026-12-09T10:00:00Z"),"first");
        repo.capture(conversation,"msg-2","a@example.org",null,"a@example.org","","second",Instant.parse("2026-12-09T11:00:00Z"),"second");
        ExecutorService executor=Executors.newSingleThreadExecutor();CountDownLatch locked=new CountDownLatch(1);CountDownLatch release=new CountDownLatch(1);
        Future<?> holder=executor.submit(()->tx.executeWithoutResult(status->{jdbc.queryForObject("SELECT id_mensaje FROM ticket_mensaje WHERE gmail_message_id='msg-1' FOR UPDATE",Long.class);locked.countDown();try{release.await(5,TimeUnit.SECONDS);}catch(InterruptedException ex){Thread.currentThread().interrupt();}}));
        assertTrue(locked.await(5,TimeUnit.SECONDS));
        try {assertTrue(repo.claimOne("worker-b",120).isEmpty());} finally {release.countDown();holder.get(5,TimeUnit.SECONDS);executor.shutdownNow();}
        var first=repo.claimOne("worker-a",120).getFirst();assertEquals("msg-1",first.gmailId());
        assertTrue(repo.claimOne("worker-b",120).isEmpty());
        repo.markMessage(first.id(),"worker-a","PROCESADO",null);
        assertEquals("msg-2",repo.claimOne("worker-b",120).getFirst().gmailId());
    }

    @Test void twoConversationsCanAssociateToSameTicketWithoutDuplicateTicketOrAuditLoss() throws Exception {
        long ticketId=tx.execute(status->{long id=repo.createTicket("TK261299","owner@example.org","Existing", "root-thread");repo.insertInitialAudit(id);return id;});
        long c1=repo.ensureConversation("other-thread-a"),c2=repo.ensureConversation("other-thread-b");
        repo.capture(c1,"cross-1","a@example.org",null,"a@example.org","","Consulta TK261299",Instant.parse("2026-12-09T10:00:00Z"),"Por favor revisar TK261299");
        repo.capture(c2,"cross-2","b@example.org",null,"b@example.org","","Consulta TK261299",Instant.parse("2026-12-09T10:01:00Z"),"Por favor revisar TK261299");
        var props=new SupportTicketIngestionProperties(true,30000,100,100,1,120,15);
        var processor=new SupportTicketProcessor(repo,new SupportTicketLabelSyncRepository(jpa),props,coordinator,transactionManager);
        ExecutorService executor=Executors.newFixedThreadPool(2);CountDownLatch start=new CountDownLatch(1);
        Future<?> a=executor.submit(()->{await(start);processor.processBatch();});Future<?> b=executor.submit(()->{await(start);processor.processBatch();});start.countDown();a.get(10,TimeUnit.SECONDS);b.get(10,TimeUnit.SECONDS);executor.shutdownNow();
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM ticket_soporte WHERE codigo_ticket='TK261299'",Integer.class));
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM ticket_conversacion_correo WHERE id_ticket=?",Integer.class,ticketId));
        assertEquals(3,jdbc.queryForObject("SELECT COUNT(*) FROM bitacora_ticket WHERE id_ticket=?",Integer.class,ticketId));
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM ticket_mensaje WHERE estado='PROCESADO'",Integer.class));
    }

    @Test void failureCreatingAuditRollsBackTicketButKeepsDurableMessageForRetry() {
        long conversation=repo.ensureConversation("thread-failure");
        repo.capture(conversation,"message-failure","person@example.org",null,"person@example.org","","Nuevo",Instant.now(),"Necesito soporte");
        new SupportTicketLabelSyncRepository(jpa).forceNewTicket(jdbc.queryForObject("SELECT id_mensaje FROM public.ticket_mensaje WHERE gmail_message_id='message-failure'",Long.class));
        jdbc.execute("CREATE FUNCTION public.fail_support_initial_audit() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.nota_comentario='Ticket creado desde correo Gmail.' THEN RAISE EXCEPTION 'forced test failure'; END IF; RETURN NEW; END $$");
        jdbc.execute("CREATE TRIGGER test_fail_support_initial_audit BEFORE INSERT ON public.bitacora_ticket FOR EACH ROW EXECUTE FUNCTION public.fail_support_initial_audit()");
        try {
            var props=new SupportTicketIngestionProperties(true,30000,100,100,1,120,15);
            var processor=new SupportTicketProcessor(repo,new SupportTicketLabelSyncRepository(jpa),props,coordinator,transactionManager);
            processor.processBatch();
            assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM ticket_soporte",Integer.class));
            assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM bitacora_ticket",Integer.class));
            assertEquals("FALLIDO",jdbc.queryForObject("SELECT estado FROM ticket_mensaje WHERE gmail_message_id='message-failure'",String.class));
        } finally {jdbc.execute("DROP TRIGGER test_fail_support_initial_audit ON public.bitacora_ticket");jdbc.execute("DROP FUNCTION public.fail_support_initial_audit()");}
    }

    @Test void resetDeletesSupportDataResetsSyncAndCounterButPreservesOAuthAndOtherModuleRows() {
        seedResetData();
        int otherModuleRows=jdbc.queryForObject("SELECT COUNT(*) FROM public.sistema_institucional",Integer.class);
        int configuredSpamFilters=jdbc.queryForObject("SELECT COUNT(*) FROM public.filtro_spam",Integer.class);
        SupportTicketResetService service=resetService(true,"local");
        var result=service.reset("REINICIAR");
        assertEquals(1,result.ticketsDeleted());assertEquals(1,result.messagesDeleted());
        assertEquals(1,result.conversationsDeleted());assertEquals(1,result.auditEntriesDeleted());
        assertEquals(1,result.alertsDeleted());assertEquals(1,result.spamEntriesDeleted());assertEquals(1,result.countersDeleted());
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_soporte",Integer.class));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_mensaje",Integer.class));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_mensaje_etiqueta_sync",Integer.class));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_conversacion_correo",Integer.class));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_canal_comunicacion",Integer.class));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_notificacion_outbox",Integer.class));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM public.bitacora_ticket",Integer.class));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM public.alerta_ticket",Integer.class));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM public.registro_spam",Integer.class));
        assertEquals(otherModuleRows,jdbc.queryForObject("SELECT COUNT(*) FROM public.sistema_institucional",Integer.class));
        assertEquals(configuredSpamFilters,jdbc.queryForObject("SELECT COUNT(*) FROM public.filtro_spam",Integer.class));
        assertEquals("practicainformatica1@gorearaucania.cl",jdbc.queryForObject("SELECT mailbox_email FROM public.support_gmail_oauth_credential WHERE id=1",String.class));
        assertArrayEquals(new byte[]{1,2,3},jdbc.queryForObject("SELECT refresh_token_encrypted FROM public.support_gmail_oauth_credential WHERE id=1",byte[].class));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.support_gmail_oauth_credential WHERE id=1 AND history_id_checkpoint IS NULL AND history_checkpoint_updated_at IS NULL AND reconciliation_start_history_id IS NULL AND reconciliation_page_token IS NULL AND reconciliation_in_progress=FALSE AND history_batch_start_id IS NULL AND history_page_token IS NULL AND poll_lease_owner IS NULL AND poll_lease_until IS NULL",Integer.class));
        assertEquals("NO_INICIADA",jdbc.queryForObject("SELECT fase FROM public.ticket_gmail_label_reconciliation WHERE id=1",String.class));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_secuencia_mensual",Integer.class));
        assertEquals(1,repo.nextTicketSequence("2612"));
    }

    @Test void resetSucceedsWithIngestionEnabledOrDisabledWithoutChangingItsConfiguration() {
        for(boolean ingestionEnabled:new boolean[]{false,true}) {
            seedResetData();
            var ingestionProperties=new SupportTicketIngestionProperties(ingestionEnabled,30000,10,10,5,120,15);
            var result=resetService(true,"local").reset("REINICIAR");
            assertEquals(1,result.ticketsDeleted());
            assertEquals(ingestionEnabled,ingestionProperties.enabled(),"Reset must not mutate the scheduler configuration");
            tx.executeWithoutResult(status->cleanSupportRows());
        }
    }

    @Test void resetWorksWithIngestionConfiguredOnOrOffAndRejectsWritersDuringExclusiveWindow() throws Exception {
        for(boolean ingestionEnabled:new boolean[]{false,true}) {
            tx.executeWithoutResult(status->{jdbc.update("DELETE FROM public.ticket_mensaje");jdbc.update("DELETE FROM public.ticket_conversacion_correo");jdbc.update("DELETE FROM public.bitacora_ticket");jdbc.update("DELETE FROM public.ticket_soporte");jdbc.update("DELETE FROM public.ticket_secuencia_mensual");});
            long conversation=repo.ensureConversation("maintenance-"+ingestionEnabled);
            repo.capture(conversation,"maintenance-message-"+ingestionEnabled,"p@example.org",null,"p@example.org","","Ayuda",Instant.now(),"Cuerpo");
            var props=new SupportTicketIngestionProperties(ingestionEnabled,30000,10,10,5,120,15);
            var processor=new SupportTicketProcessor(repo,new SupportTicketLabelSyncRepository(jpa),props,coordinator,transactionManager);
            CountDownLatch lockHeld=new CountDownLatch(1),releaseLock=new CountDownLatch(1);
            ExecutorService executor=Executors.newSingleThreadExecutor();
            Future<?> resetWindow=executor.submit(()->tx.executeWithoutResult(status->{
                assertTrue(coordinator.tryWithResetTransactionLock(jpa));lockHeld.countDown();
                try{assertTrue(releaseLock.await(5,TimeUnit.SECONDS));}catch(InterruptedException ex){Thread.currentThread().interrupt();throw new IllegalStateException(ex);}
            }));
            try {
                assertTrue(lockHeld.await(5,TimeUnit.SECONDS));
                assertEquals(0,processor.processBatch(),"A new processor cycle must skip while the reset owns the PostgreSQL lock");
                assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_soporte",Integer.class));
            } finally {releaseLock.countDown();resetWindow.get(5,TimeUnit.SECONDS);executor.shutdownNow();}
            assertEquals(1,processor.processBatch(),"The worker resumes on a later cycle after the reset lock is released");
        }
    }

    @Test void pollingSkipsWhileResetLockIsHeldAndResumesOnTheNextCycle() {
        var gmail=mock(SupportGmailService.class);var credentials=mock(SupportGmailRepository.class);
        when(credentials.acquirePollLease(anyString(),anyInt())).thenReturn(true);
        when(credentials.find()).thenReturn(java.util.Optional.of(new SupportGmailRepository.Credential(
                "mailbox",new byte[]{1},"old-history","reconcile-start",null,true,null,null)));
        when(gmail.listPendingPage(null,10)).thenReturn(new SupportGmailService.PendingPage(java.util.List.of(),null));
        var ingestion=new SupportTicketIngestionService(gmail,credentials,repo,
                new SupportTicketIngestionProperties(true,30000,10,10,5,120,15),coordinator,
                transactionManager);
        tx.executeWithoutResult(status->{
            assertTrue(coordinator.tryWithResetTransactionLock(jpa));
            assertEquals(0,ingestion.pollOnce());
            verifyNoInteractions(gmail,credentials);
        });
        assertEquals(0,ingestion.pollOnce());
        verify(gmail).listPendingPage(null,10);
        verify(credentials).releasePollLease(org.mockito.ArgumentMatchers.anyString());
    }

    @Test void resetReturnsConflictWhenAnotherBackendInstanceIsWriting() {
        seedResetData();SupportTicketMaintenanceCoordinator secondInstance=new SupportTicketMaintenanceCoordinator(dataSource);
        var service=resetService(true,"local");
        coordinator.tryWithWriterLock(()->{
            ResponseStatusException error=assertThrows(ResponseStatusException.class,()->service.reset("REINICIAR"));
            assertEquals(HttpStatus.CONFLICT,error.getStatusCode());return true;
        });
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_soporte",Integer.class));
        assertTrue(secondInstance.tryWithWriterLock(()->true).acquired());
    }

    @Test void resetRejectsCrossModuleTicketReferencesWithoutChangingEitherModule() {
        seedResetData();long ticket=jdbc.queryForObject("SELECT id_ticket FROM public.ticket_soporte WHERE codigo_ticket='TK261201'",Long.class);
        jdbc.update("INSERT INTO public.solicitud_ficha(id_ticket,codigo_solicitud,tipo_solicitud,datos_json_recibidos,estado_solicitud) VALUES (?,?,'Habilitacion','{}'::jsonb,'Pendiente')",ticket,"RST-"+UUID.randomUUID());
        ResponseStatusException error=assertThrows(ResponseStatusException.class,()->resetService(true,"local").reset("REINICIAR"));
        assertEquals(HttpStatus.CONFLICT,error.getStatusCode());
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_soporte WHERE id_ticket=?",Integer.class,ticket));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.solicitud_ficha WHERE id_ticket=?",Integer.class,ticket));
    }

    @Test void resetRejectsStillValidPollOrMessageLeasesWithoutDeletingRows() {
        seedResetData();
        jdbc.update("UPDATE public.support_gmail_oauth_credential SET poll_lease_until=NOW()+INTERVAL '1 minute' WHERE id=1");
        ResponseStatusException pollError=assertThrows(ResponseStatusException.class,()->resetService(true,"local").reset("REINICIAR"));
        assertEquals(HttpStatus.CONFLICT,pollError.getStatusCode());
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_soporte",Integer.class));
        jdbc.update("UPDATE public.support_gmail_oauth_credential SET poll_lease_until=NOW()-INTERVAL '1 minute' WHERE id=1");
        jdbc.update("UPDATE public.ticket_mensaje SET estado='PROCESANDO',lease_owner='active-test',lease_until=NOW()+INTERVAL '1 minute'");
        ResponseStatusException messageError=assertThrows(ResponseStatusException.class,()->resetService(true,"local").reset("REINICIAR"));
        assertEquals(HttpStatus.CONFLICT,messageError.getStatusCode());
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_mensaje",Integer.class));
        jdbc.update("UPDATE public.ticket_mensaje SET estado='FALLIDO',lease_owner=NULL,lease_until=NULL, siguiente_intento_en=NOW()-INTERVAL '1 minute'");
        jdbc.update("UPDATE public.ticket_notificacion_outbox SET estado='PROCESANDO',lease_owner='active-send',lease_until=NOW()+INTERVAL '1 minute'");
        ResponseStatusException sendError=assertThrows(ResponseStatusException.class,()->resetService(true,"local").reset("REINICIAR"));
        assertEquals(HttpStatus.CONFLICT,sendError.getStatusCode());assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_canal_comunicacion",Integer.class));
    }

    @Test void resetRollbackRestoresAllRowsAndReleasesTheDatabaseLock() {
        seedResetData();
        jdbc.execute("CREATE FUNCTION public.fail_support_ticket_reset() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'forced reset failure'; END $$");
        jdbc.execute("CREATE TRIGGER test_fail_support_ticket_reset BEFORE DELETE ON public.ticket_mensaje FOR EACH ROW EXECUTE FUNCTION public.fail_support_ticket_reset()");
        try {
            assertThrows(RuntimeException.class,()->resetService(true,"local").reset("REINICIAR"));
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_soporte",Integer.class));
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_mensaje",Integer.class));
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_conversacion_correo",Integer.class));
            assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_canal_comunicacion",Integer.class));
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_notificacion_outbox",Integer.class));
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.bitacora_ticket",Integer.class));
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.alerta_ticket",Integer.class));
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.registro_spam",Integer.class));
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_secuencia_mensual",Integer.class));
            assertEquals("reset-history",jdbc.queryForObject("SELECT history_id_checkpoint FROM public.support_gmail_oauth_credential WHERE id=1",String.class));
            assertTrue(coordinator.tryWithWriterLock(()->true).acquired(),"Rollback must release the exclusive lock");
        } finally {jdbc.execute("DROP TRIGGER test_fail_support_ticket_reset ON public.ticket_mensaje");jdbc.execute("DROP FUNCTION public.fail_support_ticket_reset()");}
    }

    @Test void resetFeatureRequiresExplicitEnabledLocalProfileAndExactConfirmation() {
        SupportTicketResetService disabled=resetService(false,"local");assertFalse(disabled.availability().available());
        SupportTicketResetService defaultProfile=resetService(true,"default");assertFalse(defaultProfile.availability().available());
        SupportTicketResetService production=resetService(true,"production","local");assertFalse(production.availability().available());
        seedResetData();
        assertThrows(ResponseStatusException.class,()->resetService(true,"local").reset("reiniciar"));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_soporte",Integer.class));
    }

    private void seedResetData() {
        jdbc.update("""
                INSERT INTO public.support_gmail_oauth_credential(id,mailbox_email,refresh_token_encrypted,
                    history_id_checkpoint,history_checkpoint_updated_at,reconciliation_start_history_id,
                    reconciliation_page_token,reconciliation_in_progress,history_batch_start_id,
                    history_page_token,poll_lease_owner,poll_lease_until)
                VALUES (1,'practicainformatica1@gorearaucania.cl',?,'reset-history',NOW(),'reset-start',
                    'reset-page',TRUE,'reset-batch','batch-page','stale-lease',NOW()-INTERVAL '1 minute')
                """,new byte[]{1,2,3});
        long ticket=tx.execute(status->{long id=repo.createTicket("TK261201","requester@example.org","Reset test","reset-thread");repo.insertInitialAudit(id);return id;});
        long conversation=repo.ensureConversation("reset-thread");
        var management=new SupportTicketManagementRepository(jpa);var normal=management.ensureNormalChannel(ticket,"reset-thread");
        assertEquals(conversation,normal.conversationId());
        var internal=management.ensureInternalChannel(ticket);
        management.enqueue(ticket,"INICIALIZACION_INTERNA","reset-internal-bootstrap","support@example.org",null,"Internal summary","safe summary",null,internal.id());
        repo.capture(conversation,"reset-message","requester@example.org",null,"support@example.org","","Reset test",Instant.now(),"test body");
        jdbc.update("UPDATE public.ticket_mensaje SET estado='PROCESANDO',lease_owner='expired-message',lease_until=NOW()-INTERVAL '1 minute' WHERE gmail_message_id='reset-message'");
        jdbc.update("INSERT INTO public.alerta_ticket(id_ticket,tipo_alerta,mensaje_alerta) VALUES (?,'Nuevo_Ingreso','test')",ticket);
        int filter=jdbc.queryForObject("INSERT INTO public.filtro_spam(tipo_filtro,valor_patron) VALUES ('Patron_Asunto','reset-test') RETURNING id_filtro",Integer.class);
        jdbc.update("INSERT INTO public.registro_spam(id_filtro,email_remitente,asunto,contenido_cuerpo) VALUES (?,'reset-test@example.org','test','test body')",filter);
        jdbc.update("INSERT INTO public.ticket_secuencia_mensual(periodo,ultimo_correlativo) VALUES ('2612',1)");
    }

    private SupportTicketResetService resetService(boolean enabled,String... profiles) {
        StandardEnvironment environment=new StandardEnvironment();environment.setActiveProfiles(profiles);
        return new SupportTicketResetService(jpa,environment,coordinator,new SupportTicketLabelSyncRepository(jpa),transactionManager,enabled);
    }

    private int seedFuncionario(String role,String link,String status){
        jdbc.update("INSERT INTO public.unidad_organizacional(id_unidad_org,nombre_unidad_org,tipo_nivel) VALUES (10,'Departamento DTI','Departamento') ON CONFLICT (id_unidad_org) DO NOTHING");
        String key=UUID.randomUUID().toString().replace("-","").substring(0,8);String email=key+"@gore.cl";String rut="R"+key;
        return jdbc.queryForObject("""
                INSERT INTO public.funcionario(id_unidad_org,rut,primer_nombre,primer_apellido,correo_institucional,cargo,
                    rol_sistema,vinculo_institucional,estado_operativo,fecha_ingreso)
                VALUES (10,?,?,?, ?, 'Técnico de prueba',CAST(? AS public.funcionario_rol_sistema),
                    CAST(? AS public.funcionario_vinculo),CAST(? AS public.funcionario_estado_operativo),CURRENT_DATE)
                RETURNING id_funcionario
                """,Integer.class,rut,"Persona","Prueba",email,role,link,status);
    }
    private boolean transitionOnce(SupportTicketManagementService service,long ticket,int actor,CountDownLatch start){
        try {start.await();tx.executeWithoutResult(status->service.transition(ticket,actor,new SupportTicketDtos.StateChange("Descartado","","No requiere atención")));return true;}
        catch(ResponseStatusException ex){return false;}catch(InterruptedException ex){Thread.currentThread().interrupt();throw new RuntimeException(ex);}
    }
    private SupportTicketDtos.HistoricalNotificationResult submitHistoricalOnce(SupportTicketManagementService service,long ticket,int actor,long event,CountDownLatch start){
        await(start);return tx.execute(status->service.informHistoricalEvents(ticket,actor,new SupportTicketDtos.HistoricalNotificationRequest(java.util.List.of(event))));
    }

    private void cleanSupportRows() {
        jdbc.update("DELETE FROM public.solicitud_ficha WHERE codigo_solicitud LIKE 'RST-%'");
        jdbc.update("DELETE FROM public.registro_spam WHERE email_remitente='reset-test@example.org'");
        jdbc.update("DELETE FROM public.ticket_notificacion_outbox");
        jdbc.update("UPDATE public.ticket_canal_comunicacion SET id_conversacion=NULL,estado='CREANDO'");
        jdbc.update("UPDATE public.ticket_conversacion_correo SET id_canal=NULL");
        jdbc.update("DELETE FROM public.ticket_mensaje");jdbc.update("DELETE FROM public.ticket_conversacion_correo");jdbc.update("DELETE FROM public.ticket_canal_comunicacion");
        jdbc.update("DELETE FROM public.alerta_ticket");jdbc.update("DELETE FROM public.bitacora_ticket");
        jdbc.update("DELETE FROM public.ticket_soporte");jdbc.update("DELETE FROM public.ticket_secuencia_mensual");
        jdbc.update("DELETE FROM public.bitacora_configuracion_sla");
        jdbc.update("UPDATE public.configuracion_sla SET horas_maximas_resolucion=CASE prioridad WHEN 'Baja' THEN 24 WHEN 'Media' THEN 12 WHEN 'Alta' THEN 8 WHEN 'Critica' THEN 4 END");
        jdbc.update("UPDATE public.configuracion_sla_alertas SET horas_maximas_asignacion=2,porcentaje_alerta_preventiva=80,id_funcionario_actualizacion=NULL");
        jdbc.update("UPDATE public.ticket_gmail_label_reconciliation SET fase='NO_INICIADA',cursor_ticket_id=0,tickets_revisados=0,mensajes_elegibles=0,mensajes_omitidos=0,errores=0,lease_owner=NULL,lease_until=NULL,ultimo_error=NULL,fecha_inicio=NULL,fecha_termino=NULL WHERE id=1");
        jdbc.update("DELETE FROM public.support_gmail_oauth_credential");
    }

    private static void await(CountDownLatch latch){try{latch.await();}catch(InterruptedException ex){Thread.currentThread().interrupt();}}
}


