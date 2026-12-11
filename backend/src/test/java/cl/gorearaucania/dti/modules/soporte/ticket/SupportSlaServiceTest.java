package cl.gorearaucania.dti.modules.soporte.ticket;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SupportSlaServiceTest {
    private SupportSlaRepository repository;private SupportSlaService service;
    @BeforeEach void setup(){repository=mock(SupportSlaRepository.class);service=new SupportSlaService(repository);}
    private SupportSlaDtos.Configuration configuration(){return new SupportSlaDtos.Configuration(2,80,Map.of("Baja",24,"Media",12,"Alta",8,"Critica",4),Instant.now());}
    private SupportSlaDtos.Configuration configuration(int assignmentHours,int warningPercent){return new SupportSlaDtos.Configuration(assignmentHours,warningPercent,Map.of("Baja",24,"Media",12,"Alta",8,"Critica",4),Instant.now());}
    private SupportSlaRepository.AlertCandidate candidate(String state,String priority,Instant created,Instant assignment,Instant reopened,boolean unassigned){
        return new SupportSlaRepository.AlertCandidate(1,"TK261201","Solicitud",state,priority,created,assignment,reopened,unassigned);
    }
    private SupportSlaRepository.AlertCandidate candidate(long id,String code,String state,Instant start,boolean unassigned){
        return new SupportSlaRepository.AlertCandidate(id,code,"Solicitud",state,null,start,null,null,unassigned);
    }
    @Test void assignmentWarningStartsAtEightyPercentAndIsReplacedByBreachAtOneHundred(){
        when(repository.configuration()).thenReturn(configuration());
        when(repository.activeCandidates()).thenReturn(List.of(candidate("Nuevo",null,Instant.now().minusSeconds(5760),null,null,true)));
        var warning=service.alerts().alertas().getFirst();assertEquals("ASIGNACION_PREVENTIVA",warning.tipo());assertEquals(80,warning.porcentajeUmbral());
        when(repository.activeCandidates()).thenReturn(List.of(candidate("Nuevo",null,Instant.now().minusSeconds(7200),null,null,true)));
        var breached=service.alerts().alertas().getFirst();assertEquals("ASIGNACION_VENCIDA",breached.tipo());assertEquals(100,breached.porcentajeUmbral());
    }
    @Test void assignmentAlertCategoriesUseCurrentAgeAndAreMutuallyExclusiveForEachFilter(){
        Instant now=Instant.now();var config=configuration(1,50);
        when(repository.configuration()).thenReturn(config);when(repository.activeCandidates()).thenReturn(List.of(
                candidate(247,"TK261247","Nuevo",now.minusSeconds(34*60L),true),
                candidate(246,"TK261246","Nuevo",now.minusSeconds(61*60L),true),
                candidate(245,"TK261245","Nuevo",now.minusSeconds(66*60L),true),
                candidate(244,"TK261244","Nuevo",now.minusSeconds(20*60L),true),
                candidate(243,"TK261243","Nuevo",now.minusSeconds(90*60L),false)));
        var alerts=service.alerts().alertas();
        assertEquals(Map.of(247L,"ASIGNACION_PREVENTIVA",246L,"ASIGNACION_VENCIDA",245L,"ASIGNACION_VENCIDA",244L,"NUEVO_INGRESO"),
                alerts.stream().collect(java.util.stream.Collectors.toMap(SupportSlaDtos.Alert::ticketId,SupportSlaDtos.Alert::tipo)));
        assertEquals(List.of(244L),service.ticketIdsForFilter("NUEVO_INGRESO"));
        assertEquals(List.of(247L),service.ticketIdsForFilter("ASIGNACION_PREVENTIVA"));
        assertEquals(List.of(245L,246L),service.ticketIdsForFilter("ASIGNACION_VENCIDA"));
    }
    @Test void assignmentCategoryIsRecalculatedWhenTheCurrentConfigurationChanges(){
        Instant received=Instant.now().minusSeconds(61*60L);
        when(repository.activeCandidates()).thenReturn(List.of(candidate(246,"TK261246","Nuevo",received,true)));
        when(repository.configuration()).thenReturn(configuration(1,50),configuration(2,50));
        assertEquals("ASIGNACION_VENCIDA",service.alerts().alertas().getFirst().tipo());
        assertEquals("ASIGNACION_PREVENTIVA",service.alerts().alertas().getFirst().tipo());
    }
    @Test void resolutionClockUsesInitialAssignmentOrLatestReopenAndIgnoresReassignmentAsReset(){
        when(repository.configuration()).thenReturn(configuration());
        Instant oldAssignment=Instant.now().minusSeconds(100*3600L);Instant reopen=Instant.now().minusSeconds(10*3600L);
        when(repository.activeCandidates()).thenReturn(List.of(candidate("En Progreso","Media",oldAssignment,oldAssignment,reopen,false)));
        var alert=service.alerts().alertas().getFirst();assertEquals("SLA_PREVENTIVO",alert.tipo());assertEquals(reopen,alert.inicioReloj());
        when(repository.activeCandidates()).thenReturn(List.of(candidate("En Progreso","Media",oldAssignment,oldAssignment,null,false)));
        assertEquals("SLA_INCUMPLIDO",service.alerts().alertas().getFirst().tipo());
    }
    @Test void uncertainLegacyAssignmentDateDoesNotInventAnActiveResolutionClock(){
        when(repository.configuration()).thenReturn(configuration());
        when(repository.activeCandidates()).thenReturn(List.of(candidate("En Progreso","Alta",Instant.now().minusSeconds(200*3600L),null,null,false)));
        assertTrue(service.alerts().alertas().isEmpty());
    }
    @Test void alertFilterReturnsOnlyMatchingTicketIdsAndRejectsUnknownTypes(){
        when(repository.configuration()).thenReturn(configuration());
        when(repository.activeCandidates()).thenReturn(List.of(candidate("Nuevo",null,Instant.now(),null,null,true)));
        assertEquals(List.of(1L),service.ticketIdsForFilter("NUEVO_INGRESO"));
        assertTrue(service.ticketIdsForFilter("SLA_PREVENTIVO").isEmpty());
        assertEquals(400,assertThrows(org.springframework.web.server.ResponseStatusException.class,()->service.ticketIdsForFilter("OTHER")).getStatusCode().value());
    }
    @Test void configurationUpdateAuditsBeforeAndAfterTogether(){
        var before=configuration();var after=new SupportSlaDtos.Configuration(3,75,Map.of("Baja",30,"Media",15,"Alta",10,"Critica",5),Instant.now());
        when(repository.lockConfiguration()).thenReturn(before);when(repository.configuration()).thenReturn(after);
        var update=new SupportSlaDtos.ConfigurationUpdate(3,75,30,15,10,5);
        assertEquals(after,service.update(update,17));verify(repository).update(update,17);verify(repository).audit(17,before,after);
    }
}
