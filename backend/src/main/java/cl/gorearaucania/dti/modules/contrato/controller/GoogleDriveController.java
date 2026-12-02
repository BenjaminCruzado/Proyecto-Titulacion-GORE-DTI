package cl.gorearaucania.dti.modules.contrato.controller;

import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.Carpetas;
import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.Estado;
import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.Seleccion;
import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.PaginaContenido;
import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.EstadoTrabajo;
import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.PaginaResultadosTrabajo;
import cl.gorearaucania.dti.modules.contrato.service.GoogleDriveService;
import cl.gorearaucania.dti.modules.contrato.service.GoogleDriveProcessingJobService;
import cl.gorearaucania.dti.security.FuncionarioPrincipal;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.validation.annotation.Validated;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/integraciones/google-drive")
@PreAuthorize("hasRole('PersonalDTI')")
@Validated
public class GoogleDriveController {
    private final GoogleDriveService service;
    private final GoogleDriveProcessingJobService processingJobs;
    @Value("${google.drive.redirect-uri}") private String redirectUri;
    public GoogleDriveController(GoogleDriveService service, GoogleDriveProcessingJobService processingJobs) {
        this.service = service;
        this.processingJobs = processingJobs;
    }

    @GetMapping("/estado") public Estado estado(Authentication auth) { return service.status(principal(auth).idFuncionario()); }

    @GetMapping("/conectar") public void conectar(Authentication auth, HttpSession session, HttpServletResponse response) throws IOException {
        response.sendRedirect(service.startAuthorization(principal(auth).idFuncionario(), session));
    }

    @GetMapping("/callback") public void callback(Authentication auth, HttpSession session,
            @RequestParam(required = false) String code, @RequestParam(required = false) String state,
            @RequestParam(required = false) String error, HttpServletResponse response) throws IOException {
        Integer employeeId = principal(auth).idFuncionario();
        String result;
        try {
            if (error != null) {
                service.cancelAuthorization(employeeId, session, state);
                result = "cancelled";
            } else {
                service.completeAuthorization(employeeId, session, state, code);
                result = "connected";
            }
        } catch (ResponseStatusException e) {
            result = e.getStatusCode().value() == 403 ? "account-rejected"
                    : e.getStatusCode().value() == 503 ? "configuration-error" : "error";
        }
        URI callback = URI.create(redirectUri);
        String base = callback.getScheme() + "://" + callback.getAuthority();
        response.sendRedirect(base + "/contratos-licitaciones?drive=" + URLEncoder.encode(result, StandardCharsets.UTF_8));
    }

    @DeleteMapping("/conexion") public void desconectar(Authentication auth) { service.disconnect(principal(auth).idFuncionario()); }

    @GetMapping("/carpetas")
    public Carpetas carpetas(Authentication auth,
            @RequestParam(defaultValue = "100") @Min(1) @Max(1000) int pageSize,
            @RequestParam(required = false) @Size(max = 4096) String pageToken) {
        return service.folders(principal(auth).idFuncionario(), pageSize, pageToken);
    }

    @GetMapping("/contenido")
    public PaginaContenido contenidoRaiz(Authentication auth,
            @RequestParam(defaultValue = "100") @Min(1) @Max(1000) int pageSize,
            @RequestParam(required = false) @Size(max = 4096) String pageToken) {
        return service.content(principal(auth).idFuncionario(), null, pageSize, pageToken);
    }

    @GetMapping("/contenido/{folderId}")
    public PaginaContenido contenidoCarpeta(Authentication auth, @PathVariable @Size(min = 1, max = 256) String folderId,
            @RequestParam(defaultValue = "100") @Min(1) @Max(1000) int pageSize,
            @RequestParam(required = false) @Size(max = 4096) String pageToken) {
        return service.content(principal(auth).idFuncionario(), folderId, pageSize, pageToken);
    }

    @PostMapping("/seleccion") public Seleccion validarSeleccion(Authentication auth, @RequestBody SelectionRequest request) {
        return service.validateSelection(principal(auth).idFuncionario(), request.id());
    }

    @PostMapping("/procesamientos")
    public ResponseEntity<EstadoTrabajo> iniciarProcesamiento(Authentication auth, @RequestBody ProcessingRequest request) {
        if (request == null || request.folderId() == null || request.folderId().isBlank() || request.folderId().length() > 256)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selecciona una carpeta válida.");
        return ResponseEntity.accepted().body(processingJobs.start(principal(auth).idFuncionario(), request.folderId()));
    }

    @GetMapping("/procesamientos/{jobId}")
    public EstadoTrabajo estadoProcesamiento(Authentication auth, @PathVariable @Size(min = 36, max = 36) String jobId) {
        return processingJobs.status(principal(auth).idFuncionario(), jobId);
    }

    @GetMapping("/procesamientos/{jobId}/documentos")
    public PaginaResultadosTrabajo documentosProcesados(Authentication auth, @PathVariable @Size(min = 36, max = 36) String jobId,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100000) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return processingJobs.documents(principal(auth).idFuncionario(), jobId, page, size);
    }

    @PostMapping("/procesamientos/{jobId}/reanudar")
    public EstadoTrabajo reanudarProcesamiento(Authentication auth, @PathVariable @Size(min = 36, max = 36) String jobId) {
        return processingJobs.resume(principal(auth).idFuncionario(), jobId);
    }

    @PostMapping("/procesamientos/{jobId}/cancelar")
    public EstadoTrabajo cancelarProcesamiento(Authentication auth, @PathVariable @Size(min = 36, max = 36) String jobId) {
        return processingJobs.cancel(principal(auth).idFuncionario(), jobId);
    }

    private static FuncionarioPrincipal principal(Authentication auth) {
        if (auth == null || !(auth.getPrincipal() instanceof FuncionarioPrincipal principal))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Inicia sesión para usar Google Drive.");
        return principal;
    }
    public record SelectionRequest(String id) {}
    public record ProcessingRequest(String folderId) {}
}
