package cl.gorearaucania.dti.modules.soporte.ticket;

import cl.gorearaucania.dti.modules.soporte.gmail.SupportGmailService;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import cl.gorearaucania.dti.common.persistence.JpaQueryExecutor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

/** Persistent desired-state worker for Gmail support labels, synchronized per ticket conversation. */
@Service
public class SupportTicketLabelSyncService {
    private static final Logger LOG=LoggerFactory.getLogger(SupportTicketLabelSyncService.class);
    private final SupportTicketLabelSyncRepository repository;
    private final SupportGmailService gmail;
    private final SupportTicketMaintenanceCoordinator coordinator;
    private final TransactionTemplate transactions;
    private final JpaQueryExecutor jpa;
    private final boolean enabled;
    private final int batchSize;
    private final int leaseSeconds;

    public SupportTicketLabelSyncService(SupportTicketLabelSyncRepository repository,SupportGmailService gmail,
            SupportTicketMaintenanceCoordinator coordinator,PlatformTransactionManager tx,JpaQueryExecutor jpa,
            @Value("${support.gmail-label-sync.enabled:false}") boolean enabled,
            @Value("${support.gmail-label-sync.batch-size:20}") int batchSize,
            @Value("${support.gmail-label-sync.lease-seconds:600}") int leaseSeconds) {
        this.repository=repository;this.gmail=gmail;this.coordinator=coordinator;this.transactions=new TransactionTemplate(tx);
        this.jpa=jpa;this.enabled=enabled;this.batchSize=Math.min(100,Math.max(1,batchSize));this.leaseSeconds=Math.max(60,leaseSeconds);
    }

    @Scheduled(fixedDelayString="${support.gmail-label-sync.fixed-delay-ms:5000}")
    public void scheduledTick(){if(enabled)tick();}

    public boolean enabled(){return enabled;}
    public SupportTicketLabelSyncRepository.SyncStatus status(){return repository.syncStatus();}

    /** Requeues the current ticket state after Gmail adds a new outgoing message to one of its threads. */
    public int enqueueCurrentTicketState(long ticketId){
        var state=repository.lockTicketState(ticketId);
        return state.map(value->repository.enqueueTicket(ticketId,labelForState(value),true)).orElse(0);
    }

    /** One bounded unit of work; never blocks application startup. */
    public boolean tick(){
        if(!enabled)return false;
        return coordinator.tryWithWriterLock(()->{
            String owner=UUID.randomUUID().toString();
            var run=repository.syncStatus().reconciliation();
            if(!"COMPLETADA".equals(run.phase()))return reconcileBatch(owner);
            return dispatchOne(owner);
        }).valueIfAcquired().orElse(false);
    }

    private boolean reconcileBatch(String owner){
        if(!repository.claimReconciliation(owner,leaseSeconds))return false;
        try {
            long cursor=repository.reconciliationCursor().ticketId();
            var ids=repository.nextTicketIds(cursor,batchSize);
            if(ids.isEmpty()){repository.completeReconciliation(owner);return true;}
            int eligible=0,omitted=0;
            for(long id:ids){
                int count=transactions.execute(status->{
                    var state=repository.lockTicketState(id);if(state.isEmpty())return 0;
                    String desired=labelForState(state.get());
                    int messages=repository.ticketMessageCount(id);
                    repository.enqueueTicketForReconciliation(id,desired);
                    return messages;
                });
                eligible+=count==0?0:count;
                if(count==0)omitted++;
            }
            repository.advanceReconciliation(owner,ids.getLast(),ids.size(),eligible,omitted);
            return true;
        } catch(Exception ex){
            repository.reconciliationError(owner,safeFailure(ex));
            LOG.warn("Falló un lote de reconciliación de etiquetas Gmail ({})",ex.getClass().getSimpleName());
            return true;
        }
    }

    private boolean dispatchOne(String owner){
        var work=repository.claimOne(owner,leaseSeconds);if(work.isEmpty())return false;
        var item=work.get();
        try {
            if(item.threadScoped()) {
                gmail.synchronizeThreadLabels(item.gmailThreadId(),item.desired());
                repository.synchronizedThreadWork(item,owner);
            } else {
                gmail.synchronizeMessageLabels(item.gmailMessageId(),item.desired());
                repository.synchronizedWork(item,owner);
            }
        } catch(SupportGmailService.GmailThreadNotFoundException ex){
            repository.notSyncableThread(item,owner,"Gmail no encuentra el hilo asociado; requiere verificación manual.");
        } catch(SupportGmailService.GmailMessageNotFoundException ex){
            repository.notSyncable(item,owner,"Gmail no encuentra el Message ID asociado; requiere verificación manual.");
        } catch(Exception ex){
            boolean config=isConfigurationFailure(ex);
            int delay=Math.min(3600,30*(1<<Math.min(6,Math.max(0,item.attempts()-1))));
            if(item.threadScoped())repository.retryThread(item,owner,safeFailure(ex),delay,config);
            else repository.retry(item,owner,safeFailure(ex),delay,config);
            LOG.warn("No se sincronizó una etiqueta Gmail de soporte; se conserva el último destino pendiente ({})",ex.getClass().getSimpleName());
        }
        return true;
    }

    static String labelForState(String state){
        return switch(state){case "Nuevo","En Progreso"->"PROCESADO";case "Resuelto"->"RESUELTO";case "Descartado"->"DESCARTADO";
            default->throw new IllegalArgumentException("Estado de ticket sin etiqueta Gmail asignada.");};
    }
    private static boolean isConfigurationFailure(Exception ex){
        if(ex instanceof ResponseStatusException status)return status.getStatusCode().value()==403||status.getStatusCode().value()==404;
        return ex instanceof RestClientResponseException response&&(response.getStatusCode().value()==403||response.getStatusCode().value()==404);
    }
    private static String safeFailure(Exception ex){
        if(ex instanceof ResponseStatusException status&&status.getReason()!=null)return status.getReason();
        if(ex instanceof RestClientResponseException response)return "Gmail API respondió HTTP "+response.getStatusCode().value()+".";
        return "Error de sincronización: "+ex.getClass().getSimpleName()+".";
    }
}
