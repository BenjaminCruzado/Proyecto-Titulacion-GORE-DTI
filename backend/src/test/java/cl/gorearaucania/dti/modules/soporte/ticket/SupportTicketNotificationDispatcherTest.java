package cl.gorearaucania.dti.modules.soporte.ticket;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import cl.gorearaucania.dti.modules.soporte.gmail.SupportGmailService;
import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketManagementRepository.DispatchItem;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

class SupportTicketNotificationDispatcherTest {
    private SupportTicketManagementRepository repository;
    private SupportTicketLabelSyncService labelSync;
    private SupportGmailService gmail;
    private SupportTicketNotificationDispatcher dispatcher;
    private SupportTicketMaintenanceCoordinator coordinator;
    private final DispatchItem item=new DispatchItem(5,10,600L,"INICIALIZACION_INTERNA","technician@gore.cl","soporte@gorearaucania.cl","Subject","Body",null,"<stable@gore.cl>",null,1);

    @BeforeEach void setUp(){repository=mock(SupportTicketManagementRepository.class);labelSync=mock(SupportTicketLabelSyncService.class);gmail=mock(SupportGmailService.class);coordinator=mock(SupportTicketMaintenanceCoordinator.class);dispatcher=new SupportTicketNotificationDispatcher(repository,labelSync,gmail,new NoopTransactionManager(),coordinator);ReflectionTestUtils.setField(dispatcher,"enabled",true);when(repository.claimNext(anyString())).thenReturn(List.of(item));
        when(coordinator.tryWithWriterLock(any())).thenAnswer(invocation->{java.util.function.Supplier<Boolean> operation=invocation.getArgument(0);return new SupportTicketMaintenanceCoordinator.Attempt<>(true,operation.get());});}

    @Test void recoversGmailAcceptedMessageAndPersistsBothIdsWithoutSendingAgain(){
        when(gmail.lookupSentNotification(item.messageId())).thenReturn(new SupportGmailService.SentNotificationLookup(SupportGmailService.SentLookupStatus.FOUND,"gmail-id","thread-id"));
        when(gmail.mailbox()).thenReturn("account@gore.cl");
        assertTrue(dispatcher.dispatchOne());verify(gmail,never()).sendNotificationResult(anyString(),any(),anyString(),anyString(),any(),anyString());
        verify(repository).sent(eq(item),anyString(),eq("gmail-id"),eq("thread-id"),eq("account@gore.cl"));
        verify(repository).channelCreating(600L);
        verify(labelSync).enqueueCurrentTicketState(item.ticketId());
    }

    @Test void doesNotBlindlyResendWhenGmailLookupIsUncertain(){
        when(gmail.lookupSentNotification(item.messageId())).thenReturn(new SupportGmailService.SentNotificationLookup(SupportGmailService.SentLookupStatus.UNKNOWN,null,null));
        assertTrue(dispatcher.dispatchOne());verify(gmail,never()).sendNotificationResult(anyString(),any(),anyString(),anyString(),any(),anyString());
        verify(repository).uncertain(eq(item),anyString(),contains("no se reenvía automáticamente"));
    }

    @Test void sendsOnceWhenStableMessageIdIsConfirmedAbsentAndPersistsThread(){
        when(gmail.lookupSentNotification(item.messageId())).thenReturn(new SupportGmailService.SentNotificationLookup(SupportGmailService.SentLookupStatus.NOT_FOUND,null,null));
        when(gmail.sendNotificationResult(item.to(),item.cc(),item.subject(),item.body(),null,item.messageId())).thenReturn(new SupportGmailService.GmailSendResult("gmail-id","created-thread"));
        when(gmail.mailbox()).thenReturn("account@gore.cl");assertTrue(dispatcher.dispatchOne());
        verify(gmail).sendNotificationResult(item.to(),item.cc(),item.subject(),item.body(),null,item.messageId());
        verify(repository).sent(eq(item),anyString(),eq("gmail-id"),eq("created-thread"),eq("account@gore.cl"));
        verify(labelSync).enqueueCurrentTicketState(item.ticketId());
    }

    private static final class NoopTransactionManager extends AbstractPlatformTransactionManager {
        @Override protected Object doGetTransaction(){return new Object();}
        @Override protected void doBegin(Object transaction,TransactionDefinition definition){}
        @Override protected void doCommit(DefaultTransactionStatus status){}
        @Override protected void doRollback(DefaultTransactionStatus status){}
    }
}
