package cl.gorearaucania.dti.modules.soporte.ticket;

import static cl.gorearaucania.dti.modules.soporte.ticket.SupportSlaDtos.*;

import cl.gorearaucania.dti.security.FuncionarioPrincipal;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/support/sla-config")
@PreAuthorize("hasAnyRole('PersonalDTI','JefeDTI')")
public class SupportSlaController {
    private final SupportSlaService service;
    public SupportSlaController(SupportSlaService service){this.service=service;}
    @GetMapping public Configuration configuration(){return service.configuration();}
    @GetMapping("/history") public List<Audit> history(){return service.audit();}
    @PutMapping public Configuration update(@Valid @RequestBody ConfigurationUpdate request,@AuthenticationPrincipal FuncionarioPrincipal actor){return service.update(request,actor.idFuncionario());}
}
