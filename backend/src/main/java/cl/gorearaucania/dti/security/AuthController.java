package cl.gorearaucania.dti.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.web.csrf.CsrfToken;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository contextRepository;
    private final AutenticacionService service;
    private final GmailApiService gmail;
    @Value("${auth.local-password-setup.enabled:false}") private boolean localPasswordSetupEnabled;
    @Value("${auth.email-verification.enabled:false}") private boolean emailVerificationEnabled;
    @Value("${auth.google.enabled:false}") private boolean googleOAuthEnabled;
    public AuthController(AuthenticationManager authenticationManager, SecurityContextRepository contextRepository,
                          AutenticacionService service, GmailApiService gmail) {
        this.authenticationManager = authenticationManager; this.contextRepository = contextRepository;
        this.service = service; this.gmail = gmail;
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest, HttpServletResponse response) {
        Authentication authentication = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(request.correo().trim(), request.password()));
        SecurityContext context = SecurityContextHolder.createEmptyContext(); context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context); contextRepository.saveContext(context, httpRequest, response);
        return authResponse((FuncionarioPrincipal) authentication.getPrincipal());
    }

    @PostMapping("/logout") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest request, HttpServletResponse response) {
        request.getSession(false);
        SecurityContextHolder.clearContext();
        new org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler().logout(request, response, null);
    }

    @GetMapping("/me") public AuthResponse me(Authentication auth) { return authResponse((FuncionarioPrincipal) auth.getPrincipal()); }

    @GetMapping("/csrf") public Map<String, String> csrf(CsrfToken token) {
        return Map.of("headerName", token.getHeaderName(), "parameterName", token.getParameterName());
    }

    @PostMapping("/verification/request") @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, String> requestCode(@Valid @RequestBody EmailRequest request) {
        requireEmailVerificationEnabled();
        try { service.solicitarCodigo(request.correo()); } catch (RuntimeException ignored) { /* respuesta no enumerable */ }
        return Map.of("mensaje", "Si la cuenta cumple las condiciones, recibirás un código en tu correo institucional.");
    }

    @PostMapping("/password/initial") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void setInitialPassword(@Valid @RequestBody LocalInitialPasswordRequest request) {
        if (!localPasswordSetupEnabled) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.FORBIDDEN,
                    "La creación directa de contraseña solo está habilitada en el prototipo local.");
        }
        service.establecerPasswordLocal(request.correo(), request.password(), request.confirmacion());
    }

    @PostMapping("/password/initial/verified") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void setInitialPasswordVerified(@Valid @RequestBody InitialPasswordRequest request) {
        requireEmailVerificationEnabled();
        service.establecerPassword(request.correo(), request.codigo(), request.password());
    }

    @PostMapping("/verification/verify") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void verifyCode(@Valid @RequestBody EmailCodeRequest request) {
        requireEmailVerificationEnabled();
        service.verificarCodigo(request.correo(), request.codigo());
    }

    @GetMapping("/google/authorize")
    public void googleAuthorize(@RequestHeader(value = "X-Google-OAuth-Setup-Key", required = false) String key,
                               HttpServletResponse response) throws IOException {
        requireGoogleOAuthEnabled();
        response.sendRedirect(gmail.authorizationUrl(key));
    }

    @GetMapping("/google/callback")
    public Map<String, String> googleCallback(@RequestParam(required = false) String code,
                                             @RequestParam(required = false) String state,
                                             @RequestParam(required = false) String error) {
        requireGoogleOAuthEnabled();
        if (error != null) {
            gmail.discardFailedAuthorization(state);
            if ("access_denied".equals(error)) {
                return Map.of("mensaje", "Autorización cancelada. No se modificó la credencial Gmail previamente configurada.");
            }
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Google no pudo completar la autorización. La credencial Gmail previa permanece sin cambios.");
        }
        if (code == null || code.isBlank()) {
            gmail.discardFailedAuthorization(state);
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Google no devolvió un código de autorización. La credencial previa permanece sin cambios.");
        }
        gmail.acceptAuthorization(code, state);
        return Map.of("mensaje", "Gmail API quedó autorizada. Puedes cerrar esta ventana.");
    }

    private void requireEmailVerificationEnabled() {
        if (!emailVerificationEnabled) throw new org.springframework.web.server.ResponseStatusException(
                HttpStatus.NOT_FOUND, "La verificación de correo está deshabilitada en este entorno.");
    }

    private void requireGoogleOAuthEnabled() {
        if (!googleOAuthEnabled) throw new org.springframework.web.server.ResponseStatusException(
                HttpStatus.NOT_FOUND, "La autorización de Google está deshabilitada en este entorno.");
    }

    private static AuthResponse authResponse(FuncionarioPrincipal p) {
        return new AuthResponse(p.idFuncionario(), p.correo(), p.nombre(), p.rol());
    }
    public record LoginRequest(@Email @NotBlank String correo, @NotBlank String password) {}
    public record EmailRequest(@Email @NotBlank String correo) {}
    public record EmailCodeRequest(@Email @NotBlank String correo, @NotBlank @Size(min=6,max=6) String codigo) {}
    public record InitialPasswordRequest(@Email @NotBlank String correo, @NotBlank @Size(min=6,max=6) String codigo,
                                         @NotBlank @Size(min=12,max=72) String password) {}
    public record LocalInitialPasswordRequest(@Email @NotBlank String correo,
                                              @NotBlank @Size(min=12,max=72) String password,
                                              @NotBlank @Size(min=12,max=72) String confirmacion) {}
    public record AuthResponse(Integer idFuncionario, String correoInstitucional, String nombre, String rol) {}
}
