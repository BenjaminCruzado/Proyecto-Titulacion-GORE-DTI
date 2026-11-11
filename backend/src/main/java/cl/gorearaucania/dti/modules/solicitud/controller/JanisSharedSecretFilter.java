package cl.gorearaucania.dti.modules.solicitud.controller;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class JanisSharedSecretFilter extends OncePerRequestFilter {
    private static final String PROTECTED_PATH = "/api/solicitudes-ficha";
    private static final String SECRET_HEADER = "X-Janis-Secret";

    @Value("${integrations.janis.shared-secret:}")
    private String configuredSecret;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"POST".equalsIgnoreCase(request.getMethod())
                || !PROTECTED_PATH.equals(request.getServletPath());
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (configuredSecret == null || configuredSecret.isBlank()) {
            responder(response, HttpServletResponse.SC_SERVICE_UNAVAILABLE,
                    "La recepción de solicitudes no está configurada.");
            return;
        }

        String receivedSecret = request.getHeader(SECRET_HEADER);
        if (receivedSecret == null || !MessageDigest.isEqual(
                configuredSecret.getBytes(StandardCharsets.UTF_8), receivedSecret.getBytes(StandardCharsets.UTF_8))) {
            responder(response, HttpServletResponse.SC_UNAUTHORIZED, "Credencial de integración inválida.");
            return;
        }
        chain.doFilter(request, response);
    }

    private static void responder(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"status\":%d,\"message\":\"%s\"}".formatted(status, message));
    }
}
