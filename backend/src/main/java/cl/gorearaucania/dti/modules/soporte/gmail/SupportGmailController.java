package cl.gorearaucania.dti.modules.soporte.gmail;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import jakarta.servlet.http.HttpServletResponse;

@RestController
@RequestMapping("/api/support/gmail")
@PreAuthorize("hasRole('PersonalDTI')")
public class SupportGmailController {
    private final SupportGmailService service;
    public SupportGmailController(SupportGmailService service) { this.service = service; }

    @GetMapping("/connect") public void connect(HttpServletResponse response) throws IOException {
        response.sendRedirect(service.authorizationUrl());
    }

    @GetMapping("/callback")
    @PreAuthorize("permitAll()")
    public Map<String, String> callback(@RequestParam(required = false) String code,
            @RequestParam(required = false) String state, @RequestParam(required = false) String error) {
        if (error != null) {
            service.cancelAuthorization(state);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La autorización Gmail fue cancelada o rechazada.");
        }
        if (code == null || code.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Google no devolvió un código OAuth.");
        service.acceptAuthorization(code, state);
        return Map.of("status", "connected", "message", "Cuenta Gmail de Soporte autorizada.");
    }

    @GetMapping("/status") public Map<String, Boolean> status() { return Map.of("connected", service.connected()); }

    @GetMapping("/messages")
    public List<GmailMessageParser.Message> messages(@RequestParam(defaultValue = "10") int limit) {
        if (limit < 1 || limit > 20) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "El límite de prueba debe estar entre 1 y 20 mensajes.");
        return service.readRecent(limit);
    }

    @GetMapping("/pending")
    public List<SupportGmailService.PendingMessage> pendingMessages(@RequestParam(defaultValue = "10") int limit) {
        if (limit < 1 || limit > 20) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "El límite debe estar entre 1 y 20 mensajes pendientes.");
        return service.readPending(limit);
    }

    @GetMapping("/diagnostics/message-metadata")
    public List<SupportGmailService.MessageMetadataResult> diagnosticMessageMetadata(
            @RequestParam("ids") List<String> ids) {
        return service.readDiagnosticMetadata(ids);
    }

    @PostMapping("/send") public Map<String, String> send(@Valid @RequestBody SendRequest request) {
        return Map.of("messageId", service.send(request.recipient(), request.subject(), request.body()));
    }

    public record SendRequest(@NotBlank @Email @Size(max = 320) String recipient,
            @NotBlank @Size(max = 998) String subject, @NotBlank @Size(max = 10000) String body) {}
}
