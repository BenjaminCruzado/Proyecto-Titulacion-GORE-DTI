package cl.gorearaucania.dti.modules.soporte.ticket;

import java.time.Instant;
import java.util.List;

public final class SupportTicketDtos {
    private SupportTicketDtos() {}
    public record Page<T>(List<T> contenido, int pagina, int tamano, long totalElementos, int totalPaginas) {}
    public record Summary(long idTicket, String codigoTicket, String emailRemitente, String asunto,
            String estadoTicket, Instant fechaEnvioCorreo, String categoria, String prioridad,
            Integer idFuncionarioTecnico, String tecnicoResponsable, RequesterFuncionario funcionarioSolicitante,
            String modoComunicacion, Integer idCategoria, String solucion, Instant fechaResolucion,
            String ultimoComentario) {
        public Summary(long idTicket,String codigoTicket,String emailRemitente,String asunto,String estadoTicket,Instant fechaEnvioCorreo,
                String categoria,String prioridad,Integer idFuncionarioTecnico,String tecnicoResponsable,RequesterFuncionario funcionarioSolicitante) {
            this(idTicket,codigoTicket,emailRemitente,asunto,estadoTicket,fechaEnvioCorreo,categoria,prioridad,idFuncionarioTecnico,tecnicoResponsable,funcionarioSolicitante,"NORMAL",null,null,null,null);
        }
        public Summary(long idTicket,String codigoTicket,String emailRemitente,String asunto,String estadoTicket,Instant fechaEnvioCorreo,
                String categoria,String prioridad,Integer idFuncionarioTecnico,String tecnicoResponsable,RequesterFuncionario funcionarioSolicitante,
                String modoComunicacion,Integer idCategoria) {
            this(idTicket,codigoTicket,emailRemitente,asunto,estadoTicket,fechaEnvioCorreo,categoria,prioridad,idFuncionarioTecnico,tecnicoResponsable,funcionarioSolicitante,modoComunicacion,idCategoria,null,null,null);
        }
        public Summary(long idTicket,String codigoTicket,String emailRemitente,String asunto,String estadoTicket,Instant fechaEnvioCorreo,
                String categoria,String prioridad,Integer idFuncionarioTecnico,String tecnicoResponsable) {
            this(idTicket,codigoTicket,emailRemitente,asunto,estadoTicket,fechaEnvioCorreo,categoria,prioridad,idFuncionarioTecnico,tecnicoResponsable,null,"NORMAL",null,null,null,null);
        }
    }
    public record RequesterFuncionario(Integer idFuncionario,String nombreCompleto,String rut,String correoInstitucional,String unidadOrganizacional,String siglaUnidadOrganizacional) {}
    public record RequesterTicketSummary(long idTicket,String codigoTicket,String asunto,String estadoTicket,String categoria,
            String prioridad,Instant fechaCreacion,Integer idFuncionarioTecnico,String tecnicoResponsable) {}
    public record RequesterAssociationCounts(long ticketsInstitucionales,long coincidenciaUnica,long sinCoincidencia,
            long coincidenciasAmbiguas,long yaAsociados) {}
    public record TicketListFilters(String q,String estado,Integer categoriaId,Integer tecnicoId,String prioridad,
            Instant creadoDesde,Instant creadoHasta,List<Long> alertTicketIds) {
        public TicketListFilters(String q,String estado,Integer categoriaId,Integer tecnicoId,String prioridad,Instant creadoDesde,Instant creadoHasta){this(q,estado,categoriaId,tecnicoId,prioridad,creadoDesde,creadoHasta,null);}
    }
    public record Conversation(long idConversacion, String gmailThreadId, Instant fechaCreacion) {}
    public record CommunicationChannel(long idCanal, String channel, String gmailThreadId,
            String status, String lastError, Instant updatedAt) {}
    public record Detail(long idTicket, String codigoTicket, String emailRemitente, String asunto,
            String estadoTicket, Instant fechaEnvioCorreo, Instant fechaCreacionTicket,
            List<Conversation> conversaciones, Integer idCategoria, String categoria,
            Integer idFuncionarioTecnico, String tecnicoResponsable, String prioridad,
            String modoComunicacion, String solucion) {}
    public record Message(long idMensaje, String gmailMessageId, String remitenteExterior,
            String remitenteOriginal, String asunto, String cuerpo, Instant fechaEnvioOriginal,
            String direccion) {}
    public record GmailChannelMessage(long idMensaje, String gmailMessageId, String sender,
            String recipientsTo, String recipientsCc, String subject, String body,
            Instant sentAt, String direction) {}
    public record TimelineItem(String id, Instant occurredAt, String kind, String actor,
            String description, String channel, String direction, String notificationStatus) {}
    public record LegacyMessage(String gmailMessageId, String gmailThreadId, String ticketCode) {}
    public record ReconciliationRequest(List<LegacyMessage> messages, boolean apply) {}
    public record ReconciliationResult(int read, int alreadyKnown, int suppressed, int linked,
            int codesReconciled, boolean applied) {}
    public record Category(int id, String name) {}
    public record Priority(String name) {}
    public record Technician(int id, String name, String email, String role) {}
    public record Audit(long id, String event, String actor, String oldValue, String newValue,
            String comment, Instant createdAt) {}
    public record Notification(long id, String event, String recipient, String cc, String channel, String status,
            int attempts, String lastError, Instant createdAt, Instant sentAt) {}
    public record HistoricalEvent(long id, String event, String actor, String oldValue, String newValue,
            Instant occurredAt, String publicDetail, String technicalOwner, Long notificationId, String notificationStatus,
            int attempts, Instant nextAttemptAt, String lastError, Instant sentAt, String eventStatus) {}
    public record HistoricalNotificationRequest(@jakarta.validation.constraints.NotEmpty
            @jakarta.validation.constraints.Size(max=20) List<@jakarta.validation.constraints.NotNull Long> eventIds,
            Boolean includeEarlierEvents) {
        public HistoricalNotificationRequest(List<Long> eventIds) { this(eventIds,null); }
    }
    public record HistoricalNotificationResult(long notificationId, String status, int eventCount, String message,
            boolean confirmationRequired, List<HistoricalEvent> earlierEvents) {
        public HistoricalNotificationResult(long notificationId,String status,int eventCount,String message) {
            this(notificationId,status,eventCount,message,false,List.of());
        }
    }
    public record HistoricalNotificationDecisionRequest(Boolean includeEarlierEvents,
            @jakarta.validation.constraints.Size(max=20) List<@jakarta.validation.constraints.NotNull Long> includedEventIds) {
        public HistoricalNotificationDecisionRequest(boolean includeEarlierEvents) { this(includeEarlierEvents,null); }
        public HistoricalNotificationDecisionRequest(List<Long> includedEventIds) { this(null,includedEventIds); }
    }
    public record ChannelRecoveryResult(String status, String message) {}
    public record ChannelRecoveryRequest(boolean confirmNotFound) {}
    public record CommunicationModeChange(@jakarta.validation.constraints.NotBlank
            @jakarta.validation.constraints.Pattern(regexp="NORMAL|INTERNO") String mode) {}
    public record CategoryChange(Integer categoryId, @jakarta.validation.constraints.Size(max=2000) String comment) {}
    public record PriorityChange(@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Pattern(regexp="Baja|Media|Alta|Critica") String priority,
            @jakarta.validation.constraints.Size(max=2000) String comment) {}
    public record Assignment(@jakarta.validation.constraints.NotNull Integer technicianId,
            @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=2000) String comment,
            @jakarta.validation.constraints.Pattern(regexp="NORMAL|INTERNO") String communicationMode,
            @jakarta.validation.constraints.Size(max=100) List<@jakarta.validation.constraints.NotNull Long> historicalEventIds,
            @jakarta.validation.constraints.Size(max=100) List<@jakarta.validation.constraints.NotNull Long> includedHistoricalEventIds,
            @jakarta.validation.constraints.NotNull Integer categoryId) {
        public Assignment(Integer technicianId,String comment,String communicationMode){this(technicianId,comment,communicationMode,null,null,null);}
        public Assignment(Integer technicianId,String comment,String communicationMode,List<Long> historicalEventIds,List<Long> includedHistoricalEventIds){this(technicianId,comment,communicationMode,historicalEventIds,includedHistoricalEventIds,null);}
    }
    public record StateChange(@jakarta.validation.constraints.NotBlank String state,
            @jakarta.validation.constraints.Size(max=10000) String solution,
            @jakarta.validation.constraints.Size(max=2000) String comment,
            @jakarta.validation.constraints.Size(max=100) List<@jakarta.validation.constraints.NotNull Long> historicalEventIds,
            @jakarta.validation.constraints.Size(max=100) List<@jakarta.validation.constraints.NotNull Long> includedHistoricalEventIds) {
        public StateChange(String state,String solution,String comment){this(state,solution,comment,null,null);}
    }
    public record InternalComment(@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=4000) String comment) {}
    public record ManagementResult(long ticketId, String state, String message) {}
    public record IngestionReviewDecision(@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Pattern(regexp="REINTENTAR|ASOCIAR_TICKET|CREAR_TICKET|DESCARTAR|IGNORAR|OMITIR_LEGACY") String action,
            @jakarta.validation.constraints.Size(max=2000) String reason,@jakarta.validation.constraints.Size(max=32) String ticketCode) {}
    public record ManualTicketCreateRequest(@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Email @jakarta.validation.constraints.Size(max=320) String requesterEmail,
            @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=1000) String subject) {}
    public record ManualTicketCreateResult(long messageId,long ticketId,String ticketCode,String processingStatus,String message) {}
    public record ReviewDecisionResult(long messageId,String processingStatus,String message,Long ticketId,String ticketCode) {
        public ReviewDecisionResult(long messageId,String processingStatus,String message){this(messageId,processingStatus,message,null,null);}
    }
}
