package cl.gorearaucania.dti.modules.soporte.ticket;

import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketDtos.*;
import cl.gorearaucania.dti.security.FuncionarioPrincipal;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/support/tickets")
@PreAuthorize("hasAnyRole('PersonalDTI','JefeDTI','Practicante')")
public class SupportTicketManagementController {
    private final SupportTicketManagementService service;
    private final SupportTicketChannelRecoveryService channelRecovery;
    public SupportTicketManagementController(SupportTicketManagementService service,SupportTicketChannelRecoveryService channelRecovery){this.service=service;this.channelRecovery=channelRecovery;}
    @GetMapping("/management/categories") public List<Category> categories(){return service.categories();}
    @GetMapping("/management/priorities") public List<Priority> priorities(){return service.priorities();}
    @GetMapping("/management/technicians") public List<Technician> technicians(){return service.technicians();}
    @GetMapping("/{id}/audit") public List<Audit> audit(@PathVariable long id){return service.audit(id);}
    @GetMapping("/{id}/timeline") public Page<TimelineItem> timeline(@PathVariable long id,
            @org.springframework.web.bind.annotation.RequestParam(defaultValue="0") int page,
            @org.springframework.web.bind.annotation.RequestParam(defaultValue="20") int size){return service.timeline(id,page,size);}
    @GetMapping("/{id}/notifications") public List<Notification> notifications(@PathVariable long id){return service.notifications(id);}
    @GetMapping("/{id}/historical-events") public List<HistoricalEvent> historicalEvents(@PathVariable long id){return service.historicalEvents(id);}
    @GetMapping("/{id}/channels") public List<CommunicationChannel> channels(@PathVariable long id){return service.channels(id);}
    @GetMapping("/{id}/original-message") public GmailChannelMessage originalMessage(@PathVariable long id){return service.originalMessage(id);}
    @GetMapping("/{id}/channels/{channel}/messages") public Page<GmailChannelMessage> channelMessages(@PathVariable long id,@PathVariable String channel,
            @org.springframework.web.bind.annotation.RequestParam(defaultValue="0") int page,@org.springframework.web.bind.annotation.RequestParam(defaultValue="20") int size){return service.channelMessages(id,channel,page,size);}
    @PostMapping("/{id}/notifications/{notificationId}/reconcile") @PreAuthorize("hasAnyRole('PersonalDTI','JefeDTI')") public ChannelRecoveryResult reconcileNotification(@PathVariable long id,@PathVariable long notificationId,@Valid @RequestBody ChannelRecoveryRequest request){return channelRecovery.recoverNotification(id,notificationId,request);}
    @PatchMapping("/{id}/category") @PreAuthorize("hasAnyRole('PersonalDTI','JefeDTI')") public ManagementResult category(@PathVariable long id,@Valid @RequestBody CategoryChange request,@AuthenticationPrincipal FuncionarioPrincipal actor){return service.category(id,actor.idFuncionario(),request);}
    @PatchMapping("/{id}/priority") @PreAuthorize("hasAnyRole('PersonalDTI','JefeDTI')") public ManagementResult priority(@PathVariable long id,@Valid @RequestBody PriorityChange request,@AuthenticationPrincipal FuncionarioPrincipal actor){return service.priority(id,actor.idFuncionario(),request);}
    @PatchMapping("/{id}/assignment") @PreAuthorize("hasAnyRole('PersonalDTI','JefeDTI')") public ManagementResult assignment(@PathVariable long id,@Valid @RequestBody Assignment request,@AuthenticationPrincipal FuncionarioPrincipal actor){return service.assign(id,actor.idFuncionario(),request);}
    @PatchMapping("/{id}/communication-mode") @PreAuthorize("hasAnyRole('PersonalDTI','JefeDTI')") public ManagementResult communicationMode(@PathVariable long id,@Valid @RequestBody CommunicationModeChange request,@AuthenticationPrincipal FuncionarioPrincipal actor){return service.communicationMode(id,actor.idFuncionario(),request);}
    @PostMapping("/{id}/historical-notifications") @PreAuthorize("hasAnyRole('PersonalDTI','JefeDTI')") public HistoricalNotificationResult historicalNotifications(@PathVariable long id,@Valid @RequestBody HistoricalNotificationRequest request,@AuthenticationPrincipal FuncionarioPrincipal actor){return service.informHistoricalEvents(id,actor.idFuncionario(),request);}
    @PostMapping("/{id}/historical-notifications/{notificationId}/decision") @PreAuthorize("hasAnyRole('PersonalDTI','JefeDTI')") public HistoricalNotificationResult historicalNotificationDecision(@PathVariable long id,@PathVariable long notificationId,@Valid @RequestBody HistoricalNotificationDecisionRequest request,@AuthenticationPrincipal FuncionarioPrincipal actor){return service.resolveAutomaticHistoricalDecision(id,notificationId,actor.idFuncionario(),request);}
    @PostMapping("/{id}/historical-notifications/{notificationId}/retry") @PreAuthorize("hasAnyRole('PersonalDTI','JefeDTI')") public HistoricalNotificationResult retryHistoricalNotification(@PathVariable long id,@PathVariable long notificationId,@AuthenticationPrincipal FuncionarioPrincipal actor){return service.retryHistoricalNotification(id,notificationId,actor.idFuncionario());}
    @PatchMapping("/{id}/state") @PreAuthorize("hasAnyRole('PersonalDTI','JefeDTI')") public ManagementResult state(@PathVariable long id,@Valid @RequestBody StateChange request,@AuthenticationPrincipal FuncionarioPrincipal actor){return service.transition(id,actor.idFuncionario(),request);}
    @PostMapping("/{id}/comments") @PreAuthorize("hasAnyRole('PersonalDTI','JefeDTI')") public ManagementResult comment(@PathVariable long id,@Valid @RequestBody InternalComment request,@AuthenticationPrincipal FuncionarioPrincipal actor){return service.comment(id,actor.idFuncionario(),request);}
}
