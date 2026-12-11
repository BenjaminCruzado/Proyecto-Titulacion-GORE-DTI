package cl.gorearaucania.dti.modules.soporte.ticket;

import cl.gorearaucania.dti.modules.soporte.gmail.SupportGmailRepository;
import cl.gorearaucania.dti.modules.soporte.gmail.SupportGmailService;
import cl.gorearaucania.dti.modules.soporte.gmail.SupportGmailService.HistoryPage;
import cl.gorearaucania.dti.modules.soporte.gmail.SupportGmailService.PendingMessage;
import cl.gorearaucania.dti.modules.soporte.gmail.SupportGmailService.PendingPage;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class SupportTicketIngestionService {
    private static final Logger LOG=LoggerFactory.getLogger(SupportTicketIngestionService.class);
    private final SupportGmailService gmail;
    private final SupportGmailRepository credentials;
    private final SupportTicketRepository tickets;
    private final SupportTicketIngestionProperties properties;
    private final SupportTicketMaintenanceCoordinator coordinator;
    private final TransactionTemplate transactions;

    public SupportTicketIngestionService(SupportGmailService gmail,SupportGmailRepository credentials,
            SupportTicketRepository tickets,SupportTicketIngestionProperties properties,
            SupportTicketMaintenanceCoordinator coordinator,PlatformTransactionManager tx) {
        this.gmail=gmail;this.credentials=credentials;this.tickets=tickets;this.properties=properties;
        this.coordinator=coordinator;this.transactions=new TransactionTemplate(tx);
    }

    public int pollOnce() {
        return coordinator.tryWithWriterLock(this::pollOnceLocked).valueIfAcquired().orElse(0);
    }

    private int pollOnceLocked() {
        String owner=UUID.randomUUID().toString();
        if(!credentials.acquirePollLease(owner,properties.leaseSeconds())) return 0;
        try {
            var state=credentials.find().orElseThrow();
            if(state.historyId()==null&&!state.reconciliationInProgress()) {
                credentials.beginReconciliation(gmail.profileHistoryId(),owner);
                state=credentials.find().orElseThrow();
            }
            if(state.reconciliationInProgress()) return reconcilePage(state,owner);
            state=credentials.find().orElseThrow();
            if(state.historyBatchStartId()==null) {
                credentials.beginHistoryBatch(state.historyId(),owner);
                state=credentials.find().orElseThrow();
            }
            try { return readHistoryPage(state,owner); }
            catch(SupportGmailService.HistoryExpiredException expired) {
                LOG.warn("El historyId Gmail expiró; se inicia reconciliación paginada de la etiqueta Pendiente.");
                credentials.beginReconciliation(gmail.profileHistoryId(),owner);
                return 0;
            } catch(SupportGmailService.InvalidPageTokenException invalid) {
                credentials.restartHistoryPage(owner);
                LOG.warn("Venció el cursor de historial Gmail; se repetirá la página de forma idempotente.");
                return 0;
            }
        } finally { credentials.releasePollLease(owner); }
    }

    private int reconcilePage(SupportGmailRepository.Credential state,String owner) {
        PendingPage page;
        try { page=gmail.listPendingPage(state.reconciliationPageToken(),properties.pageSize()); }
        catch(SupportGmailService.InvalidPageTokenException invalid) {
            credentials.restartReconciliationPage(owner);
            LOG.warn("Venció el cursor de reconciliación Gmail; se reinicia la página de manera idempotente.");
            return 0;
        }
        int saved=0;
        for(PendingMessage message:page.messages()) {if(message.pendingLabel()) saved+=capture(message)?1:0;credentials.renewPollLease(owner,properties.leaseSeconds());}
        if(page.nextPageToken()==null||page.nextPageToken().isBlank()) credentials.finishReconciliation(state.reconciliationStartId(),owner);
        else credentials.advanceReconciliation(page.nextPageToken(),owner);
        return saved;
    }

    private int readHistoryPage(SupportGmailRepository.Credential state,String owner) {
        HistoryPage page=gmail.listHistoryPage(state.historyBatchStartId(),state.historyPageToken(),properties.historyPageSize());
        int saved=0;
        for(String id:page.messageIds()) {
            PendingMessage message=gmail.getEligibleMessage(id);
            if(message!=null&&message.pendingLabel()) saved+=capture(message)?1:0;
            credentials.renewPollLease(owner,properties.leaseSeconds());
        }
        if(page.nextPageToken()==null||page.nextPageToken().isBlank())
            credentials.finishHistoryBatch(page.historyId()==null?state.historyBatchStartId():page.historyId(),owner);
        else credentials.advanceHistoryPage(page.nextPageToken(),owner);
        return saved;
    }

    public boolean capture(PendingMessage message) {
        if(message==null||!message.pendingLabel()||message.gmailMessageId()==null||message.gmailMessageId().isBlank()
                ||message.threadId()==null||message.threadId().isBlank()) return false;
        return coordinator.tryWithWriterLock(()->transactions.execute(status->{
            // Gmail SENT is deliberately not used here: only persisted outgoing IDs prove identity.
            if(tickets.isKnownOutgoingMessage(message.gmailMessageId(),message.rfcMessageId())) return false;
            long conversation=tickets.ensureConversation(message.threadId());
            return tickets.capture(conversation,message.gmailMessageId(),message.sender(),message.originalSender(),
                    message.to(),message.cc(),message.subject(),message.receivedAt(),message.sentAt(),message.body());
        })).valueIfAcquired().orElse(false);
    }
}
