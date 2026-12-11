package cl.gorearaucania.dti.modules.soporte.ticket;

import cl.gorearaucania.dti.modules.soporte.gmail.SupportGmailService;
import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketManagementRepository.DispatchItem;
import cl.gorearaucania.dti.modules.soporte.gmail.SupportGmailService.GmailSendResult;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
public class SupportTicketNotificationDispatcher {
    private static final Logger LOG=LoggerFactory.getLogger(SupportTicketNotificationDispatcher.class);
    private final SupportTicketManagementRepository repository;
    private final SupportTicketLabelSyncService labelSync;
    private final SupportGmailService gmail;
    private final TransactionTemplate transactions;
    private final SupportTicketMaintenanceCoordinator coordinator;
    @Value("${support.ticket-notifications.enabled:false}") private boolean enabled;
    public SupportTicketNotificationDispatcher(SupportTicketManagementRepository repository,SupportTicketLabelSyncService labelSync,SupportGmailService gmail,
            org.springframework.transaction.PlatformTransactionManager manager,SupportTicketMaintenanceCoordinator coordinator) {
        this.repository=repository;this.labelSync=labelSync;this.gmail=gmail;this.transactions=new TransactionTemplate(manager);this.coordinator=coordinator;
    }
    @Scheduled(fixedDelayString="${support.ticket-notifications.fixed-delay:15000}")
    public void dispatchNext(){if(enabled)dispatchOne();}
    public boolean dispatchOne(){
        return coordinator.tryWithWriterLock(this::dispatchOneLocked).valueIfAcquired().orElse(false);
    }
    private boolean dispatchOneLocked(){
        String owner=UUID.randomUUID().toString();
        DispatchItem item=transactions.execute(status->{var items=repository.claimNext(owner);return items.isEmpty()?null:items.getFirst();});
        if(item==null)return false;
        if("INICIALIZACION_INTERNA".equals(item.event())&&item.channelId()!=null)
            transactions.executeWithoutResult(status->repository.channelCreating(item.channelId()));
        try {
            var lookup=gmail.lookupSentNotification(item.messageId());
            if(lookup.status()==SupportGmailService.SentLookupStatus.UNKNOWN) {
                transactions.executeWithoutResult(status->repository.uncertain(item,owner,"No se pudo determinar el resultado del envío en Gmail; no se reenvía automáticamente."));
                return true;
            }
            if(lookup.status()==SupportGmailService.SentLookupStatus.FOUND) {
                transactions.executeWithoutResult(status->{repository.sent(item,owner,lookup.gmailMessageId(),lookup.gmailThreadId(),gmail.mailbox());
                    labelSync.enqueueCurrentTicketState(item.ticketId());});
                return true;
            }
            GmailSendResult sent=gmail.sendNotificationResult(item.to(),item.cc(),item.subject(),item.body(),item.threadId(),item.messageId());
            transactions.executeWithoutResult(status->{repository.sent(item,owner,sent.gmailMessageId(),sent.gmailThreadId(),gmail.mailbox());
                labelSync.enqueueCurrentTicketState(item.ticketId());});
        } catch(Exception ex) {
            LOG.warn("El envío de Mesa de Soporte requiere conciliación Gmail ({}); no se reenvía a ciegas.",ex.getClass().getSimpleName());
            String reason=ex instanceof org.springframework.web.server.ResponseStatusException response&&response.getReason()!=null?response.getReason():ex.getClass().getSimpleName();
            transactions.executeWithoutResult(status->repository.uncertain(item,owner,reason));
        }
        return true;
    }
}
