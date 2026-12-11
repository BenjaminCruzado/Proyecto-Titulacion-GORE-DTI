package cl.gorearaucania.dti.modules.soporte.ticket;

import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketDtos.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/support/tickets")
@PreAuthorize("hasAnyRole('PersonalDTI','JefeDTI','Practicante')")
@Validated
public class SupportTicketController {
    private final SupportTicketQueryService queries;
    private final SupportTicketReconciliationService reconciliation;
    private final SupportSlaService sla;
    public SupportTicketController(SupportTicketQueryService queries,SupportTicketReconciliationService reconciliation,SupportSlaService sla){this.queries=queries;this.reconciliation=reconciliation;this.sla=sla;}

    @GetMapping public Page<Summary> list(@RequestParam(defaultValue="") @Size(max=120) String q,
            @RequestParam(defaultValue="") String estado,@RequestParam(defaultValue="0") int page,
            @RequestParam(required=false) Integer categoriaId,@RequestParam(required=false) Integer tecnicoId,
            @RequestParam(required=false) String prioridad,
            @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate fechaDesde,
            @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate fechaHasta,
            @RequestParam(required=false) String alerta,
            @RequestParam(defaultValue="20") int size) {
        if(page<0||size<1||size>100)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Paginación inválida.");
        return queries.list(q,estado,categoriaId,tecnicoId,prioridad,fechaDesde,fechaHasta,page,size,sla.ticketIdsForFilter(alerta));
    }
    @GetMapping("/requester-association/summary") public RequesterAssociationCounts requesterAssociationSummary(){return queries.requesterAssociationCounts();}
    @GetMapping("/requester/{requesterId}") public Page<RequesterTicketSummary> requesterTickets(@PathVariable @jakarta.validation.constraints.Positive int requesterId,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){return queries.requesterTickets(requesterId,page,size);}
    @GetMapping("/{id}") public Detail detail(@PathVariable long id){return queries.detail(id);}
    @GetMapping("/ingestion/status") @PreAuthorize("hasAnyRole('PersonalDTI','JefeDTI')") public Map<String,Object> ingestionStatus(){return reconciliation.status();}
    @PostMapping("/ingestion/reconciliation") @PreAuthorize("hasAnyRole('PersonalDTI','JefeDTI')") public ReconciliationResult reconcile(@Valid @RequestBody ReconciliationRequest request){
        if(request.messages()==null||request.messages().size()>5000)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"La conciliación admite hasta 5.000 identificadores por solicitud.");
        return reconciliation.reconcile(request);
    }
}
