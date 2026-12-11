package cl.gorearaucania.dti.modules.soporte.ticket;

import cl.gorearaucania.dti.modules.soporte.gmail.SupportGmailService;
import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketDtos.ChannelRecoveryRequest;
import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketDtos.ChannelRecoveryResult;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

/** Reconciles an ambiguous internal-channel bootstrap using its stable RFC Message-ID. */
@Service
public class SupportTicketChannelRecoveryService {
    private final SupportTicketManagementRepository repository;
    private final SupportTicketLabelSyncService labelSync;
    private final SupportGmailService gmail;
    private final TransactionTemplate transactions;
    private final SupportTicketMaintenanceCoordinator coordinator;

    public SupportTicketChannelRecoveryService(SupportTicketManagementRepository repository,SupportTicketLabelSyncService labelSync,SupportGmailService gmail,
            PlatformTransactionManager transactionManager,SupportTicketMaintenanceCoordinator coordinator) {
        this.repository=repository;this.labelSync=labelSync;this.gmail=gmail;this.transactions=new TransactionTemplate(transactionManager);this.coordinator=coordinator;
    }

    public ChannelRecoveryResult recoverNotification(long ticketId,long notificationId,ChannelRecoveryRequest request) {
        var attempt=coordinator.tryWithWriterLock(()->recoverWhileLocked(ticketId,notificationId,request));
        return attempt.valueIfAcquired().orElseThrow(()->new ResponseStatusException(HttpStatus.CONFLICT,
                "El reinicio de Mesa de Soporte está en curso. No se modificó el envío; vuelve a intentarlo."));
    }

    private ChannelRecoveryResult recoverWhileLocked(long ticketId,long notificationId,ChannelRecoveryRequest request) {
        String owner=UUID.randomUUID().toString();
        var item=transactions.execute(status->repository.claimOutboxRecovery(ticketId,notificationId,owner));
        if(item==null)throw new ResponseStatusException(HttpStatus.CONFLICT,"El envío ya no está en estado fallido o incierto, o está siendo procesado por otro worker.");
        SupportGmailService.SentNotificationLookup lookup;
        try { lookup=gmail.lookupSentNotification(item.messageId()); }
        catch(RuntimeException ex) {
            transactions.executeWithoutResult(status->repository.uncertain(item,owner,"No se pudo consultar el resultado en Gmail; el canal permanece bloqueado para evitar duplicados."));
            return new ChannelRecoveryResult("RESULTADO_INCIERTO","No se pudo confirmar el resultado. No se reenviará automáticamente.");
        }
        if(lookup.status()==SupportGmailService.SentLookupStatus.FOUND) {
            try {
                transactions.executeWithoutResult(status->{repository.sent(item,owner,lookup.gmailMessageId(),lookup.gmailThreadId(),gmail.mailbox());
                    labelSync.enqueueCurrentTicketState(item.ticketId());});
                return new ChannelRecoveryResult("ENVIADA","Gmail ya había aceptado el correo; se recuperaron sus identificadores sin volver a enviarlo.");
            } catch(RuntimeException ex) {
                transactions.executeWithoutResult(status->repository.uncertain(item,owner,"Gmail confirma el envío, pero la asociación del hilo requiere revisión manual."));
                return new ChannelRecoveryResult("RESULTADO_INCIERTO","Gmail confirma que se envió, pero no se pudo asociar al canal esperado. No se reenviará; requiere revisión manual.");
            }
        }
        if(lookup.status()==SupportGmailService.SentLookupStatus.UNKNOWN) {
            transactions.executeWithoutResult(status->repository.uncertain(item,owner,"Gmail no permitió confirmar si el mensaje inicial fue aceptado."));
            return new ChannelRecoveryResult("RESULTADO_INCIERTO","Gmail no permitió confirmar el resultado. El envío permanece bloqueado para revisión.");
        }
        if(!request.confirmNotFound()) {
            transactions.executeWithoutResult(status->repository.uncertain(item,owner,"La búsqueda no encontró el Message-ID; se requiere confirmación explícita para reintentar."));
            return new ChannelRecoveryResult("RESULTADO_INCIERTO","No se encontró el mensaje en Gmail. Confirma expresamente su ausencia antes de reintentar.");
        }
        transactions.executeWithoutResult(status->repository.failed(item.id(),owner,"Ausencia confirmada en Gmail por personal autorizado; se permite reintentar el mismo envío.",30));
        return new ChannelRecoveryResult("FALLIDO","Se confirmó que Gmail no tiene el mensaje. Se reintentará el mismo registro sin crear un hilo adicional.");
    }
}
