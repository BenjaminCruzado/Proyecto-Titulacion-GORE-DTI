package cl.gorearaucania.dti.modules.soporte.ticket;

import static org.mockito.Mockito.*;

import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketDtos.CategoryChange;
import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketDtos.ManagementResult;
import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketDtos.CommunicationModeChange;
import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketDtos.HistoricalNotificationRequest;
import cl.gorearaucania.dti.security.FuncionarioPrincipal;
import org.junit.jupiter.api.Test;

class SupportTicketManagementControllerTest {
    @Test void obtainsAuditActorFromAuthenticatedPrincipal(){
        SupportTicketManagementService service=mock(SupportTicketManagementService.class);
        when(service.category(15,84,new CategoryChange(2,""))).thenReturn(new ManagementResult(15,"Nuevo","ok"));
        var controller=new SupportTicketManagementController(service,mock(SupportTicketChannelRecoveryService.class));
        controller.category(15,new CategoryChange(2,""),new FuncionarioPrincipal(84,"jefe@gore.cl","Jefe DTI","JefeDTI","hash"));
        verify(service).category(15,84,new CategoryChange(2,""));
    }
    @Test void modeAndHistoricalNotificationOperationsUseAuthenticatedActor(){
        SupportTicketManagementService service=mock(SupportTicketManagementService.class);var controller=new SupportTicketManagementController(service,mock(SupportTicketChannelRecoveryService.class));
        var principal=new FuncionarioPrincipal(84,"jefe@gore.cl","Jefe DTI","JefeDTI","hash");
        var mode=new CommunicationModeChange("INTERNO");var events=new HistoricalNotificationRequest(java.util.List.of(31L,32L));
        controller.communicationMode(15,mode,principal);controller.historicalNotifications(15,events,principal);controller.retryHistoricalNotification(15,71,principal);
        verify(service).communicationMode(15,84,mode);verify(service).informHistoricalEvents(15,84,events);verify(service).retryHistoricalNotification(15,71,84);
    }
}
