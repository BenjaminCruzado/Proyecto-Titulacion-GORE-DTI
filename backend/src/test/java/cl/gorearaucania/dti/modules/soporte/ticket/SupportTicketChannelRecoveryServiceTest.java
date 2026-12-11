package cl.gorearaucania.dti.modules.soporte.ticket;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import cl.gorearaucania.dti.modules.soporte.gmail.SupportGmailService;
import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketDtos.ChannelRecoveryRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

class SupportTicketChannelRecoveryServiceTest {
    private SupportTicketManagementRepository repository;
    private SupportTicketLabelSyncService labelSync;
    private SupportGmailService gmail;
    private SupportTicketChannelRecoveryService service;
    private final SupportTicketManagementRepository.DispatchItem item=new SupportTicketManagementRepository.DispatchItem(
            4,9,12L,"INICIALIZACION_INTERNA","tech@gore.cl","soporte@gore.cl","subject","body",null,"<stable@gore.cl>",null,1);
    @BeforeEach void setUp(){repository=mock(SupportTicketManagementRepository.class);labelSync=mock(SupportTicketLabelSyncService.class);gmail=mock(SupportGmailService.class);var coordinator=mock(SupportTicketMaintenanceCoordinator.class);service=new SupportTicketChannelRecoveryService(repository,labelSync,gmail,new NoopTransactionManager(),coordinator);
        when(coordinator.tryWithWriterLock(any())).thenAnswer(invocation->{java.util.function.Supplier<SupportTicketDtos.ChannelRecoveryResult> operation=invocation.getArgument(0);return new SupportTicketMaintenanceCoordinator.Attempt<>(true,operation.get());});
        when(repository.findChannel(9,"INTERNO")).thenReturn(new SupportTicketManagementRepository.ChannelEnsure(12,9,"INTERNO",null,null,"CREANDO","ambiguous",false));
        when(repository.claimOutboxRecovery(eq(9L),eq(4L),anyString())).thenReturn(item);
    }
    @Test void persistsGmailAcceptedBootstrapAndActivatesExistingThread(){
        when(gmail.lookupSentNotification(item.messageId())).thenReturn(new SupportGmailService.SentNotificationLookup(SupportGmailService.SentLookupStatus.FOUND,"gmail-id","gmail-thread"));when(gmail.mailbox()).thenReturn("account@gore.cl");
        var result=service.recoverNotification(9,4,new ChannelRecoveryRequest(false));assertEquals("ENVIADA",result.status());
        verify(repository).sent(eq(item),anyString(),eq("gmail-id"),eq("gmail-thread"),eq("account@gore.cl"));verify(labelSync).enqueueCurrentTicketState(item.ticketId());verify(gmail,never()).sendNotificationResult(anyString(),any(),anyString(),anyString(),any(),anyString());
    }
    @Test void requiresExplicitConfirmationWhenStableMessageIdWasNotFound(){
        when(gmail.lookupSentNotification(item.messageId())).thenReturn(new SupportGmailService.SentNotificationLookup(SupportGmailService.SentLookupStatus.NOT_FOUND,null,null));
        var result=service.recoverNotification(9,4,new ChannelRecoveryRequest(false));assertEquals("RESULTADO_INCIERTO",result.status());
        verify(repository).uncertain(eq(item),anyString(),contains("confirmación explícita"));verify(repository,never()).failed(anyLong(),anyString(),anyString(),anyInt());
    }
    @Test void explicitAbsenceAllowsRetryOfSameOutboxRow(){
        when(gmail.lookupSentNotification(item.messageId())).thenReturn(new SupportGmailService.SentNotificationLookup(SupportGmailService.SentLookupStatus.NOT_FOUND,null,null));
        var result=service.recoverNotification(9,4,new ChannelRecoveryRequest(true));assertEquals("FALLIDO",result.status());
        verify(repository).failed(eq(4L),anyString(),contains("Ausencia confirmada"),eq(30));
    }
    private static final class NoopTransactionManager extends AbstractPlatformTransactionManager {
        @Override protected Object doGetTransaction(){return new Object();}
        @Override protected void doBegin(Object transaction,TransactionDefinition definition){}
        @Override protected void doCommit(DefaultTransactionStatus status){}
        @Override protected void doRollback(DefaultTransactionStatus status){}
    }
}
