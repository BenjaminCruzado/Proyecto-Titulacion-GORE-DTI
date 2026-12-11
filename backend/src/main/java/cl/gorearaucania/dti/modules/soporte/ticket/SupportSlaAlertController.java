package cl.gorearaucania.dti.modules.soporte.ticket;

import static cl.gorearaucania.dti.modules.soporte.ticket.SupportSlaDtos.AlertSummary;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/support/alerts")
@PreAuthorize("hasAnyRole('PersonalDTI','JefeDTI','Practicante')")
public class SupportSlaAlertController {
    private final SupportSlaService service;
    public SupportSlaAlertController(SupportSlaService service){this.service=service;}
    @GetMapping public AlertSummary alerts(){return service.alerts();}
}
