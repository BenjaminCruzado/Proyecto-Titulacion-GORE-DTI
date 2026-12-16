package cl.gorearaucania.dti.modules.soporte.ticket;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketManagementRepository.Ticket;
import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketDtos.*;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

class SupportTicketManagementServiceTest {
    private SupportTicketManagementRepository repo;
    private SupportTicketLabelSyncRepository labelSync;
    private SupportTicketMaintenanceCoordinator coordinator;
    private SupportTicketManagementService service;
    private Ticket ticket;
    private final Technician technician=new Technician(22,"Técnico DTI","tecnico@gore.cl","JefeDTI");
    private final Technician oldTechnician=new Technician(21,"Técnico Anterior","anterior@gore.cl","PersonalDTI");

    @BeforeEach void setUp(){
        repo=mock(SupportTicketManagementRepository.class);labelSync=mock(SupportTicketLabelSyncRepository.class);coordinator=mock(SupportTicketMaintenanceCoordinator.class);
        when(coordinator.tryWithWriterTransactionLock(any())).thenReturn(true);
        service=new SupportTicketManagementService(repo,labelSync,coordinator,mock(cl.gorearaucania.dti.common.persistence.JpaQueryExecutor.class));
        ReflectionTestUtils.setField(service,"supportAddress","soporte@gorearaucania.cl");
        ticket=new Ticket(10,"TK261201","Nuevo",4,"Redes",null,null,2,"Media","NORMAL","solicitante@gore.cl","Solicitud original",null,"thread-1");
        when(repo.lockTicket(10)).thenReturn(Optional.of(ticket));when(repo.technician(22)).thenReturn(Optional.of(technician));
        when(repo.assignedTechnician(22)).thenReturn(Optional.of(technician));
        when(repo.ensureNormalChannel(10,"thread-1")).thenReturn(new SupportTicketManagementRepository.ChannelEnsure(500,10,"NORMAL","thread-1",501L,"ACTIVO",null,false));
        when(repo.ensureInternalChannel(10)).thenReturn(new SupportTicketManagementRepository.ChannelEnsure(600,10,"INTERNO","internal-thread",502L,"ACTIVO",null,false));
        when(repo.priorities()).thenReturn(List.of(new Priority("Media")));
        when(repo.categoryActive(4)).thenReturn(true);
    }

    @Test void cronologiaYMensajesUsanPaginasFijasDeVeinteYValidanSuTamano(){
        when(repo.timelineCount(10)).thenReturn(41L);when(repo.timeline(10,1,20)).thenReturn(List.of());
        var result=service.timeline(10,1,20);
        assertEquals(3,result.totalPaginas());assertEquals(41,result.totalElementos());verify(repo).timeline(10,1,20);
        var error=assertThrows(ResponseStatusException.class,()->service.timeline(10,0,50));assertEquals(400,error.getStatusCode().value());
        var messageError=assertThrows(ResponseStatusException.class,()->service.channelMessages(10,"NORMAL",0,50));assertEquals(400,messageError.getStatusCode().value());
    }

    @Test void asignacionInicialNormalNotificaSolicitanteTecnicoYSoporte(){
        var result=service.assign(10,7,new Assignment(22,"Revisión inicial","NORMAL",null,null,4));
        assertEquals("En Progreso",result.state());verify(repo).updateAssignment(10,22,"NORMAL",true);
        verify(repo).auditAssignment(10,7,"Asignacion_Tecnico",null,"Técnico DTI","Revisión inicial","NORMAL",22);
        assertOutbox("ASIGNACION","solicitante@gore.cl","tecnico@gore.cl,soporte@gorearaucania.cl","[TK261201] Solicitud en atención",
                "TK261201","Solicitud original","Técnico responsable: Técnico DTI","En Progreso","thread-1");
    }

    @Test void asignacionInicialInternaNoIncluyeSolicitante(){
        when(repo.ensureInternalChannel(10)).thenReturn(new SupportTicketManagementRepository.ChannelEnsure(600,10,"INTERNO",null,null,"CREANDO",null,true));
        service.assign(10,7,new Assignment(22,"Asignación interna","INTERNO",null,null,4));
        verify(repo).updateAssignment(10,22,"INTERNO",true);
        assertOutbox("INICIALIZACION_INTERNA","tecnico@gore.cl","soporte@gorearaucania.cl","[TK261201] Coordinación interna de Mesa de Soporte",
                "TK261201","Solicitud original","Técnico responsable: Técnico DTI","Asignación inicial","<NO_THREAD>");
        verify(repo,never()).enqueue(anyLong(),anyString(),anyString(),eq("solicitante@gore.cl"),any(),anyString(),anyString(),any(),any());
    }

    @Test void puedeCrearResumenInternoSinTecnicoYEnviarSoloAlGrupoDeSoporte(){
        when(repo.ensureInternalChannel(10)).thenReturn(new SupportTicketManagementRepository.ChannelEnsure(600,10,"INTERNO",null,null,"CREANDO",null,true));
        service.communicationMode(10,7,new CommunicationModeChange("INTERNO"));
        assertOutbox("INICIALIZACION_INTERNA","soporte@gorearaucania.cl",null,"[TK261201] Coordinación interna de Mesa de Soporte",
                "TK261201","Solicitud original","Pendiente de asignación","Canal privado DTI","<NO_THREAD>");
        verify(repo,never()).enqueue(anyLong(),anyString(),anyString(),eq("solicitante@gore.cl"),any(),anyString(),anyString(),any(),any());
    }

    @Test void reasignacionNormalNotificaSolicitanteNuevoTecnicoYSoporteSinExponerComentario(){
        Ticket inProgress=ticket("NORMAL",21,"En Progreso");when(repo.lockTicket(10)).thenReturn(Optional.of(inProgress));
        var result=service.assign(10,7,new Assignment(22,"Comentario solo interno","INTERNO",null,null,4));
        assertEquals("En Progreso",result.state());verify(repo).updateAssignment(10,22,"NORMAL",false);
        verify(repo).auditAssignment(10,7,"Reasignacion_Tecnico","Técnico Anterior","Técnico DTI","Comentario solo interno","NORMAL",22);
        assertOutbox("REASIGNACION","solicitante@gore.cl","tecnico@gore.cl,soporte@gorearaucania.cl","[TK261201] Ticket reasignado",
                "TK261201","Solicitud original","responsable de atención","Nuevo técnico responsable: Técnico DTI","thread-1");
        verify(repo,never()).enqueue(anyLong(),anyString(),anyString(),eq("anterior@gore.cl"),any(),anyString(),anyString(),any(),any());
    }

    @Test void reasignacionInternaMantieneModoYNotificaSoloNuevoTecnicoYSoporte(){
        Ticket inProgress=ticket("INTERNO",21,"En Progreso");when(repo.lockTicket(10)).thenReturn(Optional.of(inProgress));
        service.assign(10,7,new Assignment(22,"Redistribución","NORMAL",null,null,4));
        verify(repo).updateAssignment(10,22,"INTERNO",false);
        assertOutbox("REASIGNACION","tecnico@gore.cl","soporte@gorearaucania.cl","[TK261201] Actualización interna",
                "TK261201","Solicitud original","técnico responsable vigente","internal-thread");
        verify(repo,never()).enqueue(anyLong(),anyString(),anyString(),eq("solicitante@gore.cl"),any(),anyString(),anyString(),any(),any());
        verify(repo,never()).enqueue(anyLong(),anyString(),anyString(),eq("anterior@gore.cl"),any(),anyString(),anyString(),any(),any());
    }

    @Test void asignacionInicialExigePrioridadYComentario(){
        Ticket noPriority=new Ticket(10,"TK261201","Nuevo",null,null,null,null,null,null,"NORMAL","solicitante@gore.cl","Solicitud",null,"thread-1");
        when(repo.lockTicket(10)).thenReturn(Optional.of(noPriority));
        assertThrows(ResponseStatusException.class,()->service.assign(10,7,new Assignment(22,"Asignar","NORMAL",null,null,4)));
        verify(repo,never()).updateAssignment(anyLong(),anyInt(),anyString(),anyBoolean());verify(repo,never()).enqueue(anyLong(),anyString(),anyString(),anyString(),any(),anyString(),anyString(),any(),any());
    }

    @Test void asignacionCompletaLaCategoriaAntesDeAsignarTecnico(){
        Ticket noCategory=new Ticket(10,"TK261201","Nuevo",null,null,null,null,2,"Media","NORMAL","solicitante@gore.cl","Solicitud",null,"thread-1");
        when(repo.lockTicket(10)).thenReturn(Optional.of(noCategory));
        when(repo.categories()).thenReturn(List.of(new Category(4,"Redes")));
        var result=service.assign(10,7,new Assignment(22,"Asignar","NORMAL",null,null,4));
        assertEquals("En Progreso",result.state());verify(repo).updateCategory(10,4);verify(repo).updateAssignment(10,22,"NORMAL",true);
        verify(repo).audit(10,7,"Cambio_Categoria",null,"Redes","Asignar","NORMAL",null);
        verify(repo).auditAssignment(10,7,"Asignacion_Tecnico",null,"Técnico DTI","Asignar","NORMAL",22);
    }

    @Test void cambiaModoSinCambiarEstadoYRegistraActorAnteriorYNuevo(){
        var result=service.communicationMode(10,7,new CommunicationModeChange("INTERNO"));
        assertEquals("Nuevo",result.state());verify(repo).updateCommunicationMode(10,"INTERNO");
        verify(repo).audit(10,7,"Cambio_Modo_Comunicacion","NORMAL","INTERNO",null,"INTERNO",null);
    }

    @Test void modoIgualNoGeneraUnEventoDeAuditoria(){
        service.communicationMode(10,7,new CommunicationModeChange("NORMAL"));
        verify(repo,never()).updateCommunicationMode(anyLong(),anyString());
        verify(repo,never()).audit(anyLong(),anyInt(),eq("Cambio_Modo_Comunicacion"),any(),any(),any(),anyString(),any());
    }

    @Test void asignacionInicialSinModoExplicitoConservaElModoYaGuardado(){
        Ticket internal=ticket("INTERNO",null,"Nuevo");when(repo.lockTicket(10)).thenReturn(Optional.of(internal));
        service.assign(10,7,new Assignment(22,"Asignación",null,null,null,4));
        verify(repo).updateAssignment(10,22,"INTERNO",true);
    }

    @Test void encolaResumenCronologicoDesdeDatosDeBitacoraYAsociaEventosConActor(){
        Ticket normal=ticket("NORMAL",22,"En Progreso");when(repo.lockTicket(10)).thenReturn(Optional.of(normal));
        var older=new SupportTicketManagementRepository.HistoricalFact(31,"Asignacion_Tecnico","Jefa DTI",null,"Técnico DTI",Instant.parse("2026-12-01T12:00:00Z"),null,"INTERNO");
        var newer=new SupportTicketManagementRepository.HistoricalFact(32,"Reasignacion_Tecnico","Jefe DTI","Técnico anterior","Técnico DTI",Instant.parse("2026-12-02T12:00:00Z"),null,"INTERNO");
        when(repo.lockEligibleHistoricalEvents(10,List.of(31L,32L))).thenReturn(List.of(older,newer));
        when(repo.historicalNotificationIds(List.of(31L,32L))).thenReturn(Map.of());when(repo.enqueue(eq(10L),eq("INFORMACION_HISTORICA"),anyString(),eq("solicitante@gore.cl"),isNull(),anyString(),anyString(),eq("thread-1"),eq(500L))).thenReturn(71L);
        var result=service.informHistoricalEvents(10,7,new HistoricalNotificationRequest(List.of(32L,31L)));
        assertEquals(71L,result.notificationId());assertEquals("PENDIENTE",result.status());assertEquals(2,result.eventCount());
        ArgumentCaptor<String> body=ArgumentCaptor.forClass(String.class);
        verify(repo).enqueue(eq(10L),eq("INFORMACION_HISTORICA"),startsWith("ticket:10:historical:"),eq("solicitante@gore.cl"),isNull(),contains("TK261201"),body.capture(),eq("thread-1"),eq(500L));
        assertTrue(body.getValue().indexOf("Asignación a Técnico DTI")<body.getValue().indexOf("El responsable cambió de Técnico anterior a Técnico DTI"));
        verify(repo).linkHistoricalEvents(10,List.of(31L,32L),71L,7);
        assertFalse(body.getValue().contains("Comentario interno"));
    }

    @Test void seleccionHistoricaConUnAcontecimientoAnteriorSolicitaDecisionSinEncolar(){
        var selected=new SupportTicketManagementRepository.HistoricalFact(42,"Reasignacion_Tecnico","Jefa DTI","A","B",Instant.parse("2026-12-03T12:00:00Z"),null,"INTERNO");
        var earlier=new SupportTicketManagementRepository.HistoricalFact(41,"Asignacion_Tecnico","Jefa DTI",null,"A",Instant.parse("2026-12-02T12:00:00Z"),null,"INTERNO");
        when(repo.lockEligibleHistoricalEvents(10,List.of(42L))).thenReturn(List.of(selected));when(repo.historicalNotificationIds(List.of(42L))).thenReturn(Map.of());
        when(repo.pendingHistoricalEventsBefore(10,selected,List.of(42L))).thenReturn(List.of(earlier));
        var result=service.informHistoricalEvents(10,7,new HistoricalNotificationRequest(List.of(42L)));
        assertTrue(result.confirmationRequired());assertEquals("CONFIRMACION_REQUERIDA",result.status());assertEquals(List.of(41L),result.earlierEvents().stream().map(HistoricalEvent::id).toList());
        verify(repo,never()).enqueue(eq(10L),eq("INFORMACION_HISTORICA"),anyString(),anyString(),any(),anyString(),anyString(),any(),any());
    }

    @Test void confirmarInclusionManualEncolaUnSoloResumenEnOrdenCronologico(){
        var selected=new SupportTicketManagementRepository.HistoricalFact(42,"Reasignacion_Tecnico","Jefa DTI","A","B",Instant.parse("2026-12-03T12:00:00Z"),null,"INTERNO");
        var earlier=new SupportTicketManagementRepository.HistoricalFact(41,"Asignacion_Tecnico","Jefa DTI",null,"A",Instant.parse("2026-12-02T12:00:00Z"),null,"INTERNO");
        when(repo.lockEligibleHistoricalEvents(10,List.of(42L))).thenReturn(List.of(selected));when(repo.historicalNotificationIds(List.of(42L))).thenReturn(Map.of());when(repo.pendingHistoricalEventsBefore(10,selected,List.of(42L))).thenReturn(List.of(earlier));
        when(repo.enqueue(eq(10L),eq("INFORMACION_HISTORICA"),anyString(),anyString(),any(),anyString(),anyString(),any(),any())).thenReturn(92L);
        var result=service.informHistoricalEvents(10,7,new HistoricalNotificationRequest(List.of(42L),true));
        assertEquals(2,result.eventCount());ArgumentCaptor<String> body=ArgumentCaptor.forClass(String.class);
        verify(repo).enqueue(eq(10L),eq("INFORMACION_HISTORICA"),anyString(),anyString(),any(),anyString(),body.capture(),any(),any());
        assertTrue(body.getValue().indexOf("Asignación a A")<body.getValue().indexOf("El responsable cambió de A a B"));verify(repo).linkHistoricalEvents(10,List.of(41L,42L),92L,7);
    }

    @Test void continuarManualSinIncluirMarcaAnterioresSuperadosYEnviaSoloSeleccion(){
        var selected=new SupportTicketManagementRepository.HistoricalFact(42,"Reasignacion_Tecnico","Jefa DTI","A","B",Instant.parse("2026-12-03T12:00:00Z"),null,"INTERNO");
        var earlier=new SupportTicketManagementRepository.HistoricalFact(41,"Asignacion_Tecnico","Jefa DTI",null,"A",Instant.parse("2026-12-02T12:00:00Z"),null,"INTERNO");
        when(repo.lockEligibleHistoricalEvents(10,List.of(42L))).thenReturn(List.of(selected));when(repo.historicalNotificationIds(List.of(42L))).thenReturn(Map.of());when(repo.pendingHistoricalEventsBefore(10,selected,List.of(42L))).thenReturn(List.of(earlier));
        when(repo.enqueue(eq(10L),eq("INFORMACION_HISTORICA"),anyString(),anyString(),any(),anyString(),anyString(),any(),any())).thenReturn(93L);
        var result=service.informHistoricalEvents(10,7,new HistoricalNotificationRequest(List.of(42L),false));
        assertEquals(1,result.eventCount());verify(repo).linkHistoricalEvents(10,List.of(42L),93L,7);verify(repo).supersedeHistoricalEvents(10,List.of(41L),93L,7);
    }

    @Test void resolucionNormalEncolaAccionYSeleccionHistoricaEnUnaNotificacion(){
        Ticket working=ticket("NORMAL",22,"En Progreso");when(repo.lockTicket(10)).thenReturn(Optional.of(working));
        var earlier=new SupportTicketManagementRepository.HistoricalFact(41,"Reasignacion_Tecnico","Jefa DTI","A","B",Instant.parse("2026-12-02T12:00:00Z"),null,"INTERNO");
        when(repo.pendingHistoricalEvents(10)).thenReturn(List.of(earlier));when(repo.notificationIdByKey(anyString())).thenReturn(88L);
        var result=service.transition(10,7,new StateChange("Resuelto","Solución actual","",List.of(41L),List.of(41L)));
        assertEquals("Resuelto",result.state());assertFalse(result.message().contains("espera una decisión"));
        verify(repo).updateState(10,"Resuelto","Solución actual");
        assertOutbox("RESOLUCION","solicitante@gore.cl","tecnico@gore.cl,soporte@gorearaucania.cl","[TK261201] Solicitud resuelta",
                "Historial informado:","El responsable cambió de A a B","Solución:\nSolución actual","thread-1");
        verify(repo).linkHistoricalEvents(10,List.of(41L),88L,7);verify(repo,never()).reserveHistoricalEvents(anyLong(),anyList(),anyLong(),anyInt());
    }

    @Test void seleccionHistoricaDesactualizadaImpideGuardarLaAccion(){
        Ticket working=ticket("NORMAL",22,"En Progreso");when(repo.lockTicket(10)).thenReturn(Optional.of(working));
        var earlier=new SupportTicketManagementRepository.HistoricalFact(41,"Reasignacion_Tecnico","Jefa DTI","A","B",Instant.parse("2026-12-02T12:00:00Z"),null,"INTERNO");
        when(repo.pendingHistoricalEvents(10)).thenReturn(List.of(earlier));
        var error=assertThrows(ResponseStatusException.class,()->service.transition(10,7,new StateChange("Resuelto","Solución actual","",List.of(),List.of())));
        assertEquals(409,error.getStatusCode().value());
        verify(repo,never()).updateState(anyLong(),anyString(),anyString());
        verify(repo,never()).enqueue(anyLong(),anyString(),anyString(),anyString(),any(),anyString(),anyString(),any(),any());
    }

    @Test void decisionAutomaticaIncluyeEventosEnLaMismaNotificacionPendiente(){
        var earlier=new SupportTicketManagementRepository.HistoricalFact(41,"Reasignacion_Tecnico","Jefa DTI","A","B",Instant.parse("2026-12-02T12:00:00Z"),null,"INTERNO");
        when(repo.lockHistoricalDecision(10,88)).thenReturn(new SupportTicketManagementRepository.DecisionNotification("ESPERA_DECISION","Notificación de resolución"));
        when(repo.reservedHistoricalEvents(10,88)).thenReturn(List.of(earlier));when(repo.resolveHistoricalDecision(eq(10L),eq(88L),eq(7),eq(true),contains("El responsable cambió"))).thenReturn(true);
        var result=service.resolveAutomaticHistoricalDecision(10,88,7,new HistoricalNotificationDecisionRequest(true));
        assertEquals(88L,result.notificationId());verify(repo).resolveReservedHistoricalEvents(10,88,7,true);
    }

    @Test void decisionAutomaticaSinIncluirSuperaLosAcontecimientosReservados(){
        var earlier=new SupportTicketManagementRepository.HistoricalFact(41,"Reasignacion_Tecnico","Jefa DTI","A","B",Instant.parse("2026-12-02T12:00:00Z"),null,"INTERNO");
        when(repo.lockHistoricalDecision(10,88)).thenReturn(new SupportTicketManagementRepository.DecisionNotification("ESPERA_DECISION","Notificación actual"));
        when(repo.reservedHistoricalEvents(10,88)).thenReturn(List.of(earlier));when(repo.resolveHistoricalDecision(eq(10L),eq(88L),eq(7),eq(false),anyString())).thenReturn(true);
        service.resolveAutomaticHistoricalDecision(10,88,7,new HistoricalNotificationDecisionRequest(false));
        verify(repo).resolveReservedHistoricalEvents(10,88,7,false);
    }

    @Test void permiteInformarEventosInternosPendientesAunqueElModoActualSigaInterno(){
        Ticket internal=ticket("INTERNO",22,"En Progreso");when(repo.lockTicket(10)).thenReturn(Optional.of(internal));
        var event=new SupportTicketManagementRepository.HistoricalFact(35,"Reasignacion_Tecnico","Jefa DTI","Técnico anterior","Técnico DTI",Instant.parse("2026-12-03T12:00:00Z"),null,"INTERNO");
        when(repo.lockEligibleHistoricalEvents(10,List.of(35L))).thenReturn(List.of(event));
        when(repo.historicalNotificationIds(List.of(35L))).thenReturn(Map.of());
        when(repo.enqueue(eq(10L),eq("INFORMACION_HISTORICA"),anyString(),eq("solicitante@gore.cl"),isNull(),anyString(),anyString(),eq("thread-1"),eq(500L))).thenReturn(75L);

        var result=service.informHistoricalEvents(10,7,new HistoricalNotificationRequest(List.of(35L)));

        assertEquals(75L,result.notificationId());assertEquals("PENDIENTE",result.status());
        verify(repo).ensureNormalChannel(10,"thread-1");
        verify(repo).enqueue(eq(10L),eq("INFORMACION_HISTORICA"),anyString(),eq("solicitante@gore.cl"),isNull(),anyString(),anyString(),eq("thread-1"),eq(500L));
        verify(repo).linkHistoricalEvents(10,List.of(35L),75L,7);
        verify(repo,never()).updateCommunicationMode(anyLong(),anyString());
        verify(repo,never()).updateAssignment(anyLong(),anyInt(),anyString(),anyBoolean());
    }

    @Test void noPermiteInformarEventoDeOtroTicketODeModoNormal(){
        when(repo.lockEligibleHistoricalEvents(10,List.of(99L))).thenReturn(List.of());
        assertThrows(ResponseStatusException.class,()->service.informHistoricalEvents(10,7,new HistoricalNotificationRequest(List.of(99L))));
        verify(repo,never()).enqueue(eq(10L),eq("INFORMACION_HISTORICA"),anyString(),anyString(),any(),anyString(),anyString(),any(),any());
    }

    @Test void backendRechazaEventoAnteriorAlUltimoYaInformado(){
        var event=new SupportTicketManagementRepository.HistoricalFact(31,"Asignacion_Tecnico","Jefa DTI",null,"Técnico",Instant.parse("2026-12-01T12:00:00Z"),null,"INTERNO");
        when(repo.lockEligibleHistoricalEvents(10,List.of(31L))).thenReturn(List.of(event));when(repo.historicalNotificationIds(List.of(31L))).thenReturn(Map.of());when(repo.hasReportedHistoricalEventAfter(10,event)).thenReturn(true);
        assertThrows(ResponseStatusException.class,()->service.informHistoricalEvents(10,7,new HistoricalNotificationRequest(List.of(31L))));
        verify(repo,never()).enqueue(eq(10L),eq("INFORMACION_HISTORICA"),anyString(),anyString(),any(),anyString(),anyString(),any(),any());
    }

    @Test void resolucionHistoricaSinDetallePublicoNoPuedeExponerNotaInterna(){
        when(repo.lockEligibleHistoricalEvents(10,List.of(33L))).thenReturn(List.of(new SupportTicketManagementRepository.HistoricalFact(33,"Resolucion","Técnico DTI","En Progreso","Resuelto",Instant.now(),null,"INTERNO")));
        assertThrows(ResponseStatusException.class,()->service.informHistoricalEvents(10,7,new HistoricalNotificationRequest(List.of(33L))));
        verify(repo,never()).enqueue(eq(10L),eq("INFORMACION_HISTORICA"),anyString(),anyString(),any(),anyString(),anyString(),any(),any());
    }

    @Test void resolucionHistoricaUsaSnapshotPublicoYResponsableSinLeerComentarioInterno(){
        when(repo.lockEligibleHistoricalEvents(10,List.of(34L))).thenReturn(List.of(new SupportTicketManagementRepository.HistoricalFact(34,"Resolucion","Técnico DTI","En Progreso","Resuelto",Instant.now(),"Reinstalación validada","INTERNO","Técnico DTI")));
        when(repo.historicalNotificationIds(List.of(34L))).thenReturn(Map.of());when(repo.enqueue(eq(10L),eq("INFORMACION_HISTORICA"),anyString(),anyString(),any(),anyString(),anyString(),any(),any())).thenReturn(74L);
        service.informHistoricalEvents(10,7,new HistoricalNotificationRequest(List.of(34L)));
        ArgumentCaptor<String> body=ArgumentCaptor.forClass(String.class);
        verify(repo).enqueue(eq(10L),eq("INFORMACION_HISTORICA"),anyString(),eq("solicitante@gore.cl"),isNull(),anyString(),body.capture(),eq("thread-1"),eq(500L));
        assertTrue(body.getValue().contains("Técnico responsable: Técnico DTI"));assertTrue(body.getValue().contains("Reinstalación validada"));
        assertFalse(body.getValue().contains("Comentario"));
    }

    @Test void repeticionDeLaMismaSolicitudDevuelveElOutboxExistenteSinCrearOtro(){
        when(repo.lockEligibleHistoricalEvents(10,List.of(31L))).thenReturn(List.of(new SupportTicketManagementRepository.HistoricalFact(31,"Asignacion_Tecnico","Jefa DTI",null,"Técnico DTI",Instant.now(),null,"INTERNO")));
        when(repo.historicalNotificationIds(List.of(31L))).thenReturn(Map.of(),Map.of(31L,71L));when(repo.linkedHistoricalEventCount(71L)).thenReturn(1);
        when(repo.historicalNotification(10,71L)).thenReturn(new SupportTicketManagementRepository.OutboxStatus(71,"PROCESANDO",1,Instant.now(),null,null,1));
        when(repo.enqueue(eq(10L),eq("INFORMACION_HISTORICA"),anyString(),anyString(),any(),anyString(),anyString(),any(),any())).thenReturn(71L);
        service.informHistoricalEvents(10,7,new HistoricalNotificationRequest(List.of(31L)));
        var repeated=service.informHistoricalEvents(10,7,new HistoricalNotificationRequest(List.of(31L)));
        assertEquals("PROCESANDO",repeated.status());verify(repo,times(1)).enqueue(eq(10L),eq("INFORMACION_HISTORICA"),anyString(),anyString(),any(),anyString(),anyString(),any(),any());
    }

    @Test void permiteReintentoManualSoloSobreFilaHistoricaFallida(){
        when(repo.historicalNotification(10,71L)).thenReturn(new SupportTicketManagementRepository.OutboxStatus(71,"FALLIDA",2,Instant.now(),"Temporal",null,2));
        when(repo.retryFailedHistoricalNotification(10,71L,7)).thenReturn(true);
        var result=service.retryHistoricalNotification(10,71L,7);
        assertEquals("PENDIENTE",result.status());verify(repo).retryFailedHistoricalNotification(10,71L,7);
    }

    @Test void noPermiteReintentoSiElEnvioYaEstaPendiente(){
        when(repo.historicalNotification(10,71L)).thenReturn(new SupportTicketManagementRepository.OutboxStatus(71,"PENDIENTE",0,Instant.now(),null,null,1));
        assertThrows(ResponseStatusException.class,()->service.retryHistoricalNotification(10,71L,7));
        verify(repo,never()).retryFailedHistoricalNotification(anyLong(),anyLong(),anyInt());
    }

    @Test void resolucionNormalNotificaSolicitanteTecnicoActualYSoporteConSolucion(){
        Ticket working=ticket("NORMAL",22,"En Progreso");when(repo.lockTicket(10)).thenReturn(Optional.of(working));
        service.transition(10,7,new StateChange("Resuelto","Reinicio de equipo",""));
        verify(repo).updateState(10,"Resuelto","Reinicio de equipo");
        verify(repo).auditResolution(10,7,"En Progreso","Resuelto","Solución: Reinicio de equipo","NORMAL","Reinicio de equipo",22,"Técnico DTI");
        verify(labelSync).enqueueTicket(10,"RESUELTO");
        assertOutbox("RESOLUCION","solicitante@gore.cl","tecnico@gore.cl,soporte@gorearaucania.cl","[TK261201] Solicitud resuelta",
                "TK261201","Solicitud original","Técnico responsable: Técnico DTI","Solución:\nReinicio de equipo","thread-1");
        verify(repo,never()).enqueue(anyLong(),anyString(),anyString(),eq("anterior@gore.cl"),any(),anyString(),anyString(),any(),any());
    }

    @Test void resolucionInternaNotificaTecnicoActualYSoporteNuncaAlSolicitante(){
        Ticket working=ticket("INTERNO",22,"En Progreso");when(repo.lockTicket(10)).thenReturn(Optional.of(working));
        service.transition(10,7,new StateChange("Resuelto","Reinicio de equipo",""));
        assertOutbox("RESOLUCION","tecnico@gore.cl","soporte@gorearaucania.cl","[TK261201] Actualización interna",
                "TK261201","Solicitud original","Técnico responsable: Técnico DTI","Solución: Reinicio de equipo","internal-thread");
        verify(repo,never()).enqueue(anyLong(),anyString(),anyString(),eq("solicitante@gore.cl"),any(),anyString(),anyString(),any(),any());
    }

    @Test void resolucionRequiereSolucion(){
        Ticket working=ticket("NORMAL",22,"En Progreso");when(repo.lockTicket(10)).thenReturn(Optional.of(working));
        assertThrows(ResponseStatusException.class,()->service.transition(10,7,new StateChange("Resuelto"," ","")));
        verify(repo,never()).enqueue(anyLong(),anyString(),anyString(),anyString(),any(),anyString(),anyString(),any(),any());
    }

    @Test void reaperturaNormalNotificaSolicitanteTecnicoActualYSoporte(){
        Ticket resolved=ticket("NORMAL",22,"Resuelto");when(repo.lockTicket(10)).thenReturn(Optional.of(resolved));
        service.transition(10,7,new StateChange("En Progreso","","Se requieren antecedentes"));
        assertOutbox("REAPERTURA","solicitante@gore.cl","tecnico@gore.cl,soporte@gorearaucania.cl","[TK261201] Solicitud reabierta",
                "TK261201","Solicitud original","Técnico responsable: Técnico DTI","fue reabierto","thread-1");
    }

    @Test void reaperturaInternaNotificaTecnicoActualYSoporteNuncaAlSolicitante(){
        Ticket resolved=ticket("INTERNO",22,"Resuelto");when(repo.lockTicket(10)).thenReturn(Optional.of(resolved));
        service.transition(10,7,new StateChange("En Progreso","","Revisión pendiente"));
        assertOutbox("REAPERTURA","tecnico@gore.cl","soporte@gorearaucania.cl","[TK261201] Actualización interna",
                "TK261201","Solicitud original","Técnico responsable: Técnico DTI","ticket fue reabierto","internal-thread");
        verify(repo,never()).enqueue(anyLong(),anyString(),anyString(),eq("solicitante@gore.cl"),any(),anyString(),anyString(),any(),any());
    }

    @Test void direccionesExactamenteIgualesSeDeduplicanEntreToYCc(){
        ReflectionTestUtils.setField(service,"supportAddress","tecnico@gore.cl");
        Ticket sameAddress=new Ticket(10,"TK261201","Nuevo",4,"Redes",null,null,2,"Media","NORMAL","tecnico@gore.cl","Solicitud original",null,"thread-1");
        when(repo.lockTicket(10)).thenReturn(Optional.of(sameAddress));
        service.assign(10,7,new Assignment(22,"Revisión","NORMAL",null,null,4));
        assertOutbox("ASIGNACION","tecnico@gore.cl",null,"[TK261201] Solicitud en atención","TK261201","Solicitud original",null,null,"thread-1");
    }

    @Test void categoriaPrioridadYComentarioInternoNoEncolanNotificaciones(){
        when(repo.categoryActive(4)).thenReturn(true);when(repo.categories()).thenReturn(List.of(new Category(4,"Redes")));
        service.category(10,7,new CategoryChange(4,"Actualización"));
        when(repo.priorityExists("Alta")).thenReturn(true);service.priority(10,7,new PriorityChange("Alta","Urgencia"));
        service.comment(10,7,new InternalComment("Solo interno"));
        verify(repo,never()).enqueue(anyLong(),anyString(),anyString(),anyString(),any(),anyString(),anyString(),any(),any());
    }

    @Test void transicionNoPermitidaSigueSiendoRechazada(){
        assertThrows(ResponseStatusException.class,()->service.transition(10,7,new StateChange("Cerrado","", "comentario")));
    }

    @Test void descartarYRecuperarExigenComentario(){
        assertThrows(ResponseStatusException.class,()->service.transition(10,7,new StateChange("Descartado","","")));
        Ticket discarded=ticket("NORMAL",null,"Descartado");when(repo.lockTicket(10)).thenReturn(Optional.of(discarded));
        service.transition(10,7,new StateChange("Nuevo","","Recuperación autorizada"));
        verify(labelSync).enqueueTicket(10,"PROCESADO");
        verify(repo).audit(10,7,"Cambio_Estado","Descartado","Nuevo","Recuperación autorizada","NORMAL",null,null);
        verify(repo,never()).enqueue(anyLong(),anyString(),anyString(),anyString(),any(),anyString(),anyString(),any(),any());
    }

    private void assertOutbox(String event,String toExpected,String ccExpected,String subjectExpected,String... bodyPartsAndThread) {
        String threadExpected="<NO_THREAD>".equals(bodyPartsAndThread[bodyPartsAndThread.length-1])?null:bodyPartsAndThread[bodyPartsAndThread.length-1];
        String[] bodyParts=java.util.Arrays.copyOf(bodyPartsAndThread,bodyPartsAndThread.length-1);
        ArgumentCaptor<String> to=ArgumentCaptor.forClass(String.class),cc=ArgumentCaptor.forClass(String.class),subject=ArgumentCaptor.forClass(String.class),body=ArgumentCaptor.forClass(String.class),thread=ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Long> channel=ArgumentCaptor.forClass(Long.class);
        verify(repo).enqueue(eq(10L),eq(event),anyString(),to.capture(),cc.capture(),subject.capture(),body.capture(),thread.capture(),channel.capture());
        assertEquals(toExpected,to.getValue());assertEquals(ccExpected,cc.getValue());assertEquals(subjectExpected,subject.getValue());assertEquals(threadExpected,thread.getValue());
        assertEquals(("INICIALIZACION_INTERNA".equals(event)||"internal-thread".equals(threadExpected))?600L:500L,channel.getValue());
        for(String part:bodyParts)if(part!=null)assertTrue(body.getValue().contains(part),"El cuerpo debe incluir: "+part);
    }
    private Ticket ticket(String mode,Integer assignedId,String state){String name=assignedId==null?null:assignedId==technician.id()?technician.name():oldTechnician.name();return new Ticket(10,"TK261201",state,4,"Redes",assignedId,name,2,"Media",mode,"solicitante@gore.cl","Solicitud original",null,"thread-1");}
}

