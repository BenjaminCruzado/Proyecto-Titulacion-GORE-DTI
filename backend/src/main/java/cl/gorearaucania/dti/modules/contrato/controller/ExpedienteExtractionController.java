package cl.gorearaucania.dti.modules.contrato.controller;

import cl.gorearaucania.dti.modules.contrato.service.ExpedienteExtractionService;
import cl.gorearaucania.dti.security.FuncionarioPrincipal;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@RestController
@RequestMapping("/api/integraciones/google-drive/expedientes")
@PreAuthorize("hasRole('PersonalDTI')")
@Validated
public class ExpedienteExtractionController {
    private final ExpedienteExtractionService service;

    public ExpedienteExtractionController(ExpedienteExtractionService service) { this.service = service; }

    @GetMapping("/{folderId}/documentos/{driveFileId}/extraccion")
    public ExpedienteExtractionService.Extraction extraction(Authentication auth,
            @PathVariable @Size(min=1,max=256) String folderId,
            @PathVariable @Size(min=1,max=256) String driveFileId,
            @RequestParam(defaultValue="0") @Min(0) @Max(100000) int pagina,
            @RequestParam(defaultValue="5") @Min(1) @Max(10) int tamanoPagina,
            @RequestParam(defaultValue="0") @Min(0) @Max(2147483647) int offsetCaracteres,
            @RequestParam(defaultValue="20000") @Min(1) @Max(20000) int limiteCaracteres) {
        if (auth == null || !(auth.getPrincipal() instanceof FuncionarioPrincipal principal))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Inicia sesión para consultar la extracción.");
        return service.get(principal.idFuncionario(), folderId, driveFileId,
                pagina, tamanoPagina, offsetCaracteres, limiteCaracteres);
    }
}
