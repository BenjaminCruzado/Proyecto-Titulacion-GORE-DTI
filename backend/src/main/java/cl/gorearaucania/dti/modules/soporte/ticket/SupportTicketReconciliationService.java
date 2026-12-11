package cl.gorearaucania.dti.modules.soporte.ticket;

import cl.gorearaucania.dti.modules.soporte.gmail.SupportGmailProperties;
import cl.gorearaucania.dti.modules.soporte.gmail.SupportGmailService;
import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketDtos.*;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@Service
public class SupportTicketReconciliationService {
    private final SupportTicketRepository repository;
    private final SupportGmailProperties gmail;
    private final SupportGmailService gmailService;
    private final SupportTicketIngestionProperties ingestion;
    private final SupportTicketMaintenanceCoordinator coordinator;
    private final TransactionTemplate transactions;
    public SupportTicketReconciliationService(SupportTicketRepository repository,SupportGmailProperties gmail,
            SupportGmailService gmailService,SupportTicketIngestionProperties ingestion,
            SupportTicketMaintenanceCoordinator coordinator,PlatformTransactionManager tx){
        this.repository=repository;this.gmail=gmail;this.gmailService=gmailService;this.ingestion=ingestion;
        this.coordinator=coordinator;this.transactions=new TransactionTemplate(tx);
    }

    public ReconciliationResult reconcile(ReconciliationRequest request) {
        if(request.messages()==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Debe enviar la lista de IDs de Apps Script.");
        if(request.apply()&&ingestion.enabled())throw new ResponseStatusException(HttpStatus.CONFLICT,"Deshabilita la ingesta automática antes de aplicar la conciliación.");
        if(!request.apply())return reconcileLocked(request);
        var attempt=coordinator.tryWithWriterLock(()->reconcileLocked(request));
        return attempt.valueIfAcquired().orElseThrow(()->new ResponseStatusException(HttpStatus.CONFLICT,
                "Mesa de Soporte está en mantenimiento. No se aplicó la conciliación; vuelve a intentarlo después."));
    }

    private ReconciliationResult reconcileLocked(ReconciliationRequest request) {
        Set<String> unique=new HashSet<>();int already=0;int linked=0;int codes=0;
        for(LegacyMessage row:request.messages()) {
            if(row==null||blank(row.gmailMessageId()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Cada registro requiere Gmail Message ID.");
            unique.add(row.gmailMessageId());if(repository.messageExists(row.gmailMessageId()))already++;
            if(!blank(row.ticketCode())) {linked++;if(row.ticketCode().matches("TK[0-9]{6,}"))codes++;}
        }
        if(!request.apply())return new ReconciliationResult(unique.size(),already,unique.size()-already,linked,codes,false);
        List<LegacyMessage> rows=request.messages().stream().filter(r->r!=null).map(r->blank(r.gmailThreadId())
                ?new LegacyMessage(r.gmailMessageId(),gmailService.lookupThreadId(r.gmailMessageId()),r.ticketCode()):r).toList();
        for(int offset=0;offset<rows.size();offset+=250) {
            List<LegacyMessage> chunk=rows.subList(offset,Math.min(rows.size(),offset+250));
            transactions.executeWithoutResult(status->{for(LegacyMessage row:chunk)repository.reconcileLegacy(row.gmailMessageId(),row.gmailThreadId(),row.ticketCode());});
        }
        return new ReconciliationResult(unique.size(),already,unique.size()-already,linked,codes,true);
    }
    public java.util.Map<String,Object> status() {
        return java.util.Map.of("schedulerEnabled",ingestion.enabled(),"gmailEnabled",gmail.enabled(),
                "oauthConnected",gmailService.connected(),"checkpointPresent",repository.checkpoint()!=null,
                "mailboxConfigured",gmail.mailbox()!=null&&!gmail.mailbox().isBlank(),"tickets",repository.countTickets());
    }
    private static boolean blank(String x){return x==null||x.isBlank();}
}
