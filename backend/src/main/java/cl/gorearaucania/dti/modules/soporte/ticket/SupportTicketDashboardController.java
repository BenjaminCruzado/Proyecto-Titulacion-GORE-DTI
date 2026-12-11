package cl.gorearaucania.dti.modules.soporte.ticket;

import static cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketDashboardDtos.Dashboard;

import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/support/dashboard")
@PreAuthorize("hasAnyRole('PersonalDTI','JefeDTI','Practicante')")
public class SupportTicketDashboardController {
    private final SupportTicketDashboardService service;
    public SupportTicketDashboardController(SupportTicketDashboardService service){this.service=service;}

    @GetMapping
    public Dashboard dashboard(@RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate fechaDesde,
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate fechaHasta) {
        return service.dashboard(fechaDesde,fechaHasta);
    }
}
