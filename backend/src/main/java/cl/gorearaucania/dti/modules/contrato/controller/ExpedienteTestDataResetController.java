package cl.gorearaucania.dti.modules.contrato.controller;

import cl.gorearaucania.dti.modules.contrato.service.ExpedienteTestDataResetService;
import cl.gorearaucania.dti.security.FuncionarioPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/expedientes/restablecimiento-pruebas")
@PreAuthorize("hasRole('PersonalDTI')")
public class ExpedienteTestDataResetController {
    private final ExpedienteTestDataResetService service;

    public ExpedienteTestDataResetController(ExpedienteTestDataResetService service) { this.service=service; }

    @GetMapping("/disponible")
    public Availability availability(Authentication authentication) {
        principal(authentication);
        return new Availability(service.available());
    }

    @PostMapping
    public ExpedienteTestDataResetService.ResetResult reset(Authentication authentication,
            @Valid @RequestBody ConfirmRequest request) {
        principal(authentication);
        if (!"RESTABLECER".equals(request.confirmacion())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Escribe RESTABLECER como confirmación explícita antes de continuar.");
        return service.reset();
    }

    private static FuncionarioPrincipal principal(Authentication authentication) {
        if(authentication==null||!(authentication.getPrincipal() instanceof FuncionarioPrincipal principal))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Inicia sesión para administrar expedientes.");
        if(!"PersonalDTI".equals(principal.rol()) && !"JefeDTI".equals(principal.rol()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Esta operación requiere rol PersonalDTI o JefeDTI.");
        return principal;
    }

    public record Availability(boolean habilitado) { }
    public record ConfirmRequest(@NotBlank String confirmacion) { }
}
