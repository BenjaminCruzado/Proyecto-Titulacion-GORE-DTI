package cl.gorearaucania.dti.modules.soporte.ticket;

import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketRepository.ClaimedMessage;
import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketRepository.ConversationLock;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class SupportTicketProcessor {
    private static final Logger LOG=LoggerFactory.getLogger(SupportTicketProcessor.class);
    private static final Pattern TICKET_CODE=Pattern.compile("\\b(TK\\d{6,}|TK-\\d{4}-\\d{4})\\b",Pattern.CASE_INSENSITIVE);
    private final SupportTicketRepository tickets;
    private final SupportTicketLabelSyncRepository labelSync;
    private final SupportTicketIngestionProperties ingestion;
    private final SupportTicketMaintenanceCoordinator coordinator;
    private final TransactionTemplate transactions;

    public SupportTicketProcessor(SupportTicketRepository tickets,SupportTicketLabelSyncRepository labelSync,SupportTicketIngestionProperties ingestion,
            SupportTicketMaintenanceCoordinator coordinator,
            PlatformTransactionManager tx) {
        this.tickets=tickets;this.labelSync=labelSync;this.ingestion=ingestion;
        this.coordinator=coordinator;this.transactions=new TransactionTemplate(tx);
    }

    public int processBatch() {
        return coordinator.tryWithWriterLock(this::processBatchLocked).valueIfAcquired().orElse(0);
    }

    private int processBatchLocked() {
        int count=0;
        for(int i=0;i<ingestion.batchSize();i++) {
            String owner=java.util.UUID.randomUUID().toString();
            List<ClaimedMessage> claimed=tickets.claimOne(owner,ingestion.leaseSeconds());
            if(claimed.isEmpty()) break;
            ClaimedMessage message=claimed.getFirst();
            try { process(message); }
            catch(Exception ex) {
                LOG.warn("No se pudo procesar un mensaje de soporte; se programará reintento ({})",ex.getClass().getSimpleName());
                if(message.attempts()>=8) {
                    transactions.executeWithoutResult(status->{
                        ConversationLock conversation=tickets.lockConversation(message.conversationId()).orElseThrow();
                        tickets.markConversation(conversation.id(),conversation.ticketId(),"REVISION_MANUAL","Se agotaron los reintentos automáticos.");
                        tickets.markMessage(message.id(),owner,"REVISION_MANUAL","Se agotaron los reintentos automáticos.");
                        labelSync.appendReviewEvent(message.id(),"REVISION_AUTOMATICA","Se agotaron los reintentos automáticos.",null,null,conversation.ticketId(),"PROCESANDO","REVISION_MANUAL");
                    });
                } else {
                    int delay=Math.min(3600,ingestion.retryDelaySeconds()*(1<<Math.min(6,message.attempts()-1)));
                    transactions.executeWithoutResult(status->{
                        tickets.retry(message.id(),owner,ex.getClass().getSimpleName(),delay);
                        labelSync.appendReviewEvent(message.id(),"ERROR_PROCESAMIENTO",ex.getClass().getSimpleName(),null,null,null,"PROCESANDO","FALLIDO");
                    });
                }
            }
            count++;
        }
        return count;
    }

    private void process(ClaimedMessage message) {
        transactions.executeWithoutResult(tx->{
            if(!tickets.lockClaimedMessage(message.id(),message.owner()))return;
            ConversationLock conversation=tickets.lockConversation(message.conversationId()).orElseThrow();
            Long ticketId=conversation.ticketId();
            if(ticketId==null) {
                List<String> refs=message.createTicketConfirmed()?List.of():existingReferencedCodes(message);
                if(refs.size()>1) { manualReview(message,conversation,"El mensaje referencia varios códigos TK existentes: "+String.join(", ",refs));return; }
                if(refs.size()==1) ticketId=tickets.findTicketId(refs.getFirst(),true);
                if(ticketId==null&&!message.createTicketConfirmed()&&requiresManualAssociation(conversation)) {
                    manualReview(message,conversation,conversation.reason()==null
                            ?"La conversación tiene antecedentes que requieren confirmar su asociación manualmente."
                            :conversation.reason());return;
                }
                // Sin una asociación conocida ni códigos TK existentes ambiguos, un mensaje
                // capturado individualmente con MesaSoporte/Pendiente inicia un ticket nuevo.
            }
            boolean isNew=ticketId==null;
            if(isNew) {
                String code=tickets.nextTicketCode();
                String sender=addressOrRaw(message.originalSender()!=null?message.originalSender():message.sender());
                ticketId=tickets.createTicket(code,sender,message.subject(),message.threadId(),requesterId(sender));
                tickets.insertInitialAudit(ticketId);
                tickets.markConversation(conversation.id(),ticketId,"ASOCIADA",null);
            } else {
                tickets.lockTicket(ticketId);
                tickets.markConversation(conversation.id(),ticketId,"ASOCIADA",null);
                tickets.touchTicket(ticketId);
                tickets.insertAdditionalAudit(ticketId,message.originalSender()!=null?message.originalSender():message.sender(),message.subject(),message.gmailId());
            }
            tickets.markMessage(message.id(),message.owner(),"PROCESADO",null);
            labelSync.enqueueMessage(message.id(),SupportTicketLabelSyncService.labelForState(tickets.ticketState(ticketId)));
            labelSync.appendProcessingResult(message.id(),ticketId);
        });
    }

    private void manualReview(ClaimedMessage message,ConversationLock conversation,String reason) {
        tickets.markConversation(conversation.id(),conversation.ticketId(),"REVISION_MANUAL",reason);
        tickets.markMessage(message.id(),message.owner(),"REVISION_MANUAL",reason);
        labelSync.appendReviewEvent(message.id(),"REVISION_AUTOMATICA",reason,null,null,conversation.ticketId(),"PROCESANDO","REVISION_MANUAL");
    }

    private List<String> existingReferencedCodes(ClaimedMessage message) {
        Matcher matcher=TICKET_CODE.matcher((message.subject()==null?"":message.subject())+"\n"+(message.body()==null?"":message.body()));
        LinkedHashSet<String> candidates=new LinkedHashSet<>();while(matcher.find()) candidates.add(matcher.group(1).toUpperCase(Locale.ROOT));
        return tickets.existingCodes(new ArrayList<>(candidates));
    }

    private Integer requesterId(String email) {
        if(email==null)return null;
        String normalized=email.trim().toLowerCase(Locale.ROOT);
        if(!normalized.matches("^[^@\\s]+@gorearaucania\\.cl$"))return null;
        return tickets.findUniqueRequesterId(normalized);
    }

    private static boolean requiresManualAssociation(ConversationLock conversation) {
        if(!"REVISION_MANUAL".equals(conversation.status()))return false;
        String reason=conversation.reason()==null?"":conversation.reason().toLowerCase(Locale.ROOT);
        return reason.contains("varios códigos tk existentes")||reason.contains("coincide con un canal");
    }
    private static String addressOrRaw(String value) {
        if(value==null||value.isBlank())return "desconocido";
        try { InternetAddress[] parsed=InternetAddress.parse(value,false);if(parsed.length>0&&parsed[0].getAddress()!=null)return parsed[0].getAddress(); }
        catch(AddressException ignored) { }
        return value.trim();
    }
}
