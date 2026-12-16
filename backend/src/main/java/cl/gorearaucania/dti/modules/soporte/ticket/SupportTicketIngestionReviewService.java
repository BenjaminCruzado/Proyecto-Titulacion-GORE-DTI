package cl.gorearaucania.dti.modules.soporte.ticket;

import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketDtos.IngestionReviewDecision;
import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketDtos.ManualTicketCreateRequest;
import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketDtos.ManualTicketCreateResult;
import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketDtos.Page;
import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketDtos.ReviewDecisionResult;
import jakarta.mail.internet.InternetAddress;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import cl.gorearaucania.dti.common.persistence.JpaQueryExecutor;

@Service
public class SupportTicketIngestionReviewService {
    private final SupportTicketLabelSyncRepository repository;
    private final SupportTicketLabelSyncService labelSync;
    private final SupportTicketMaintenanceCoordinator coordinator;
    private final JpaQueryExecutor jpa;
    private final SupportTicketRepository tickets;

    public SupportTicketIngestionReviewService(SupportTicketLabelSyncRepository repository,SupportTicketLabelSyncService labelSync,
            SupportTicketMaintenanceCoordinator coordinator,JpaQueryExecutor jpa,SupportTicketRepository tickets) {
        this.repository=repository;this.labelSync=labelSync;this.coordinator=coordinator;this.jpa=jpa;this.tickets=tickets;
    }

    public Page<SupportTicketLabelSyncRepository.ReviewMessage> list(int page,int size) {
        if(page<0||size<1||size>50)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Paginación de revisión inválida.");
        long total=repository.reviewMessageCount();
        return new Page<>(repository.reviewMessages(page,size),page,size,total,(int)((total+size-1)/size));
    }

    public SupportTicketLabelSyncRepository.SyncStatus syncStatus(){return labelSync.status();}

    @Transactional
    public ReviewDecisionResult decide(long messageId,int actor,IngestionReviewDecision request) {
        if(!coordinator.tryWithWriterTransactionLock(jpa))throw conflict("Mesa de Soporte está en reinicio. La decisión no se guardó; vuelve a intentarlo al finalizar.");
        var message=repository.lockReviewMessage(messageId).orElseThrow(()->notFound("No existe el correo pendiente de revisión."));
        if(!"ENTRANTE".equals(message.direction()))throw conflict("Solo se pueden revisar correos entrantes.");
        String action=request.action()==null?"":request.action().trim().toUpperCase(java.util.Locale.ROOT);
        String previous=message.status();
        Long ticketId=message.ticketId();
        String motive=request.reason()==null?null:request.reason().trim();
        switch(action) {
            case "REINTENTAR" -> {
                requireReviewable(message);
                if("LEGACY_SUPPRESSED".equals(message.conversationStatus())||message.ambiguousTicketCodes())
                    throw conflict("Este correo requiere resolver su asociación o confirmar gestión histórica antes de reintentar.");
                repository.setMessagePendingForReview(message.id());
                repository.appendReviewEvent(message.id(),"REINTENTAR",eventReason(message),motive,actor,ticketId,previous,"PENDIENTE");
            }
            case "ASOCIAR_TICKET" -> {
                requireReviewable(message);
                if(!message.requiresAssociation())throw conflict("Este correo no requiere resolución manual de una asociación.");
                String code=request.ticketCode()==null?"":request.ticketCode().trim();
                if(code.isBlank())throw bad("Indica el código del ticket existente.");
                ticketId=repository.ticketIdForCode(code);
                if(ticketId==null)throw notFound("No existe un ticket con ese código.");
                repository.setConversationTicket(message.conversationId(),ticketId);
                repository.setMessagePendingForReview(message.id());
                repository.appendReviewEvent(message.id(),"ASOCIAR_TICKET",eventReason(message),motive,actor,ticketId,previous,"PENDIENTE");
            }
            case "CREAR_TICKET" -> {
                requireReviewable(message);
                if(!message.ambiguousTicketCodes()||message.ticketId()!=null)
                    throw conflict("Solo los correos con varios códigos TK existentes sin asociación previa pueden originar un ticket nuevo por decisión manual.");
                String email=senderEmail(message.originalSender());
                if(email==null)email=senderEmail(message.outerSender());
                if(email==null)throw bad("No se pudo identificar el correo del remitente. Usa la acción Crear ticket e indica una dirección válida.");
                ManualTicketCreateResult created=createTicketFromMessage(message,actor,
                        new ManualTicketCreateRequest(email,subjectOrDefault(message.subject())),motive);
                return new ReviewDecisionResult(message.id(),created.processingStatus(),created.message(),created.ticketId(),created.ticketCode());
            }
            case "DESCARTAR", "IGNORAR" -> {
                requireReviewable(message);requireReason(motive);
                repository.discardReview(message.id());
                repository.appendManualDiscardDecision(message.id(),action,eventReason(message),motive,actor,ticketId,
                        previous,"DESCARTADO","DESCARTAR".equals(action));
            }
            case "OMITIR_LEGACY" -> {
                if(!"LEGACY_SUPPRESSED".equals(message.conversationStatus()))throw conflict("Este correo no está marcado como gestión histórica de Apps Script.");
                if("IGNORADO".equals(message.status())||repository.legacyOmissionExists(message.id()))throw conflict("La gestión histórica ya fue confirmada u omitida.");
                requireReason(motive);
                repository.markLegacyOmitted(message.id(),message.conversationId());
                repository.appendReviewEvent(message.id(),"OMITIR_LEGACY",eventReason(message),motive,actor,ticketId,previous,"IGNORADO");
            }
            default -> throw bad("Acción de revisión no reconocida.");
        }
        return new ReviewDecisionResult(message.id(),"DESCARTAR".equals(action)||"IGNORAR".equals(action)?"DESCARTADO":"OMITIR_LEGACY".equals(action)?"IGNORADO":"PENDIENTE",
                "La decisión quedó registrada. El procesamiento y la sincronización Gmail continuarán de forma segura.");
    }

    @Transactional
    public ManualTicketCreateResult createTicket(long messageId,int actor,ManualTicketCreateRequest request) {
        if(!coordinator.tryWithWriterTransactionLock(jpa))throw conflict("Mesa de Soporte está en reinicio. La decisión no se guardó; vuelve a intentarlo al finalizar.");
        var message=repository.lockReviewMessage(messageId).orElseThrow(()->notFound("No existe el correo pendiente de revisión."));
        if(!"ENTRANTE".equals(message.direction()))throw conflict("Solo se pueden convertir correos entrantes en tickets.");
        if(message.ticketId()!=null)throw conflict("El correo ya está asociado a un ticket.");
        if("LEGACY_SUPPRESSED".equals(message.conversationStatus()))throw conflict("El correo está marcado como gestión histórica de Apps Script y requiere revisión de esa decisión.");
        return createTicketFromMessage(message,actor,request,"Creación manual confirmada desde Correos por revisar.");
    }

    private ManualTicketCreateResult createTicketFromMessage(SupportTicketLabelSyncRepository.ReviewLock message,int actor,
            ManualTicketCreateRequest request,String comment) {
        requireReviewable(message);
        if(message.ticketId()!=null)throw conflict("El correo ya está asociado a un ticket.");
        if(request==null)throw bad("Indica el correo del solicitante y el asunto.");
        String email=normalizeEmail(request.requesterEmail());
        if(email==null)throw bad("La dirección del solicitante no es válida.");
        String subject=request.subject()==null?"":request.subject().trim();
        if(subject.isEmpty()||subject.length()>1000)throw bad("El asunto debe tener entre 1 y 1.000 caracteres.");
        if(message.gmailThreadId()==null||message.gmailThreadId().isBlank())throw conflict("El correo no tiene un hilo Gmail válido para crear el ticket.");
        String code=tickets.nextTicketCode();
        long ticketId=tickets.createTicket(code,email,subject,message.gmailThreadId(),tickets.findUniqueRequesterId(email));
        tickets.insertManualCreationAudit(ticketId,actor,message.gmailMessageId());
        if(repository.associateManualTicket(message.id(),message.conversationId(),ticketId)!=1)
            throw conflict("El correo cambió de estado durante la creación. No se creó el ticket; actualiza la revisión.");
        repository.enqueueMessage(message.id(),"PROCESADO");
        repository.appendReviewEvent(message.id(),"CREAR_TICKET",eventReason(message),comment,actor,ticketId,message.status(),"PROCESADO");
        return new ManualTicketCreateResult(message.id(),ticketId,code,"PROCESADO","Ticket creado correctamente.");
    }

    private static String senderEmail(String raw) {
        if(raw==null||raw.isBlank())return null;
        try {InternetAddress[] parsed=InternetAddress.parse(raw,true);return parsed.length==1&&parsed[0].getAddress()!=null?normalizeEmail(parsed[0].getAddress()):null;}
        catch(Exception ignored){return null;}
    }
    private static String normalizeEmail(String raw) {
        if(raw==null)return null;
        try {InternetAddress[] parsed=InternetAddress.parse(raw.trim(),true);if(parsed.length!=1||parsed[0].getAddress()==null)return null;return parsed[0].getAddress().trim().toLowerCase(java.util.Locale.ROOT);}
        catch(Exception ignored){return null;}
    }
    private static String subjectOrDefault(String subject){return subject==null||subject.isBlank()?"(Sin asunto)":subject;}

    private static void requireReviewable(SupportTicketLabelSyncRepository.ReviewLock m) {
        if(!List.of("FALLIDO","REVISION_MANUAL").contains(m.status()))throw conflict("El mensaje ya no requiere una decisión de revisión.");
    }
    private static void requireReason(String reason){if(reason==null||reason.isBlank())throw bad("El motivo es obligatorio.");if(reason.length()>2000)throw bad("El motivo no puede superar 2.000 caracteres.");}
    private static String eventReason(SupportTicketLabelSyncRepository.ReviewLock m){
        String current="REVISION_MANUAL".equals(m.status())?m.conversationReason():m.reason();
        if(current==null||current.isBlank())current=m.reason();
        return current==null||current.isBlank()?"Mensaje enviado a revisión manual.":current;
    }
    private static ResponseStatusException bad(String m){return new ResponseStatusException(HttpStatus.BAD_REQUEST,m);}
    private static ResponseStatusException conflict(String m){return new ResponseStatusException(HttpStatus.CONFLICT,m);}
    private static ResponseStatusException notFound(String m){return new ResponseStatusException(HttpStatus.NOT_FOUND,m);}
}
