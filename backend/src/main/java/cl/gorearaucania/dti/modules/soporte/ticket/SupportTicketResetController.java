package cl.gorearaucania.dti.modules.soporte.ticket;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/support/tickets/reset")
@PreAuthorize("hasRole('PersonalDTI')")
@Validated
public class SupportTicketResetController {
    private final SupportTicketResetService reset;

    public SupportTicketResetController(SupportTicketResetService reset) {
        this.reset = reset;
    }

    @GetMapping("/availability")
    public SupportTicketResetService.Availability availability() {
        return reset.availability();
    }

    @PostMapping
    public SupportTicketResetService.ResetResult reset(@Valid @RequestBody ResetRequest request) {
        if (request == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Falta la confirmación del reinicio.");
        return reset.reset(request.confirmation());
    }

    public record ResetRequest(@NotNull @Pattern(regexp = "REINICIAR") String confirmation) { }
}
