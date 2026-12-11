package cl.gorearaucania.dti.modules.soporte.ticket;

import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketDtos.IngestionReviewDecision;
import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketDtos.ManualTicketCreateRequest;
import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketDtos.ManualTicketCreateResult;
import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketDtos.Page;
import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketDtos.ReviewDecisionResult;
import cl.gorearaucania.dti.security.FuncionarioPrincipal;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/support/tickets/ingestion")
@PreAuthorize("hasAnyRole('PersonalDTI','JefeDTI')")
public class SupportTicketIngestionReviewController {
    private final SupportTicketIngestionReviewService service;
    private final SupportTicketLabelSyncService labelSync;

    public SupportTicketIngestionReviewController(SupportTicketIngestionReviewService service,SupportTicketLabelSyncService labelSync) {
        this.service=service;this.labelSync=labelSync;
    }

    @GetMapping("/review")
    public Page<SupportTicketLabelSyncRepository.ReviewMessage> review(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return service.list(page,size);
    }

    @GetMapping("/label-sync")
    public Map<String,Object> labelSyncStatus() {
        return Map.of("enabled",labelSync.enabled(),"status",labelSync.status());
    }

    @PostMapping("/review/{messageId}/decision")
    public ReviewDecisionResult decide(@PathVariable long messageId,@Valid @RequestBody IngestionReviewDecision request,
            @AuthenticationPrincipal FuncionarioPrincipal actor) {
        return service.decide(messageId,actor.idFuncionario(),request);
    }

    @PostMapping("/review/{messageId}/ticket")
    public ManualTicketCreateResult createTicket(@PathVariable long messageId,@Valid @RequestBody ManualTicketCreateRequest request,
            @AuthenticationPrincipal FuncionarioPrincipal actor) {
        return service.createTicket(messageId,actor.idFuncionario(),request);
    }

}
