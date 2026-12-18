package cl.gorearaucania.dti.modules.contrato.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.Estado;
import cl.gorearaucania.dti.modules.contrato.service.GoogleDriveService;
import cl.gorearaucania.dti.modules.contrato.service.GoogleDriveProcessingJobService;
import cl.gorearaucania.dti.security.FuncionarioPrincipal;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.MapPropertySource;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;

class GoogleDriveControllerAuthorizationTest {
    private AnnotationConfigApplicationContext context;
    private GoogleDriveService service;
    private GoogleDriveProcessingJobService processingJobs;
    private GoogleDriveController controller;

    @BeforeEach void setUp() {
        context = new AnnotationConfigApplicationContext();
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test", Map.of(
                "google.drive.redirect-uri", "http://localhost:4200/api/integraciones/google-drive/callback")));
        context.register(TestConfiguration.class); context.refresh();
        controller = context.getBean(GoogleDriveController.class); service = context.getBean(GoogleDriveService.class);
        processingJobs = context.getBean(GoogleDriveProcessingJobService.class);
    }
    @AfterEach void tearDown() { SecurityContextHolder.clearContext(); context.close(); }

    @Test void jefeDtiCanCheckOnlyTheirOwnConnection() {
        authenticate(41, "JefeDTI");
        when(service.status(41)).thenReturn(new Estado(false, null, "NO_CONECTADO"));
        assertEquals("NO_CONECTADO", controller.estado(SecurityContextHolder.getContext().getAuthentication()).estado());
        verify(service).status(41);
    }

    @Test void PracticanteIsRejectedBeforeCallingTheService() {
        authenticate(42, "Practicante");
        assertThrows(AccessDeniedException.class,
                () -> controller.estado(SecurityContextHolder.getContext().getAuthentication()));
        verifyNoInteractions(service, processingJobs);
    }

    @Test void UnauthenticatedCallIsRejected() {
        assertThrows(AuthenticationCredentialsNotFoundException.class, () -> controller.estado(null));
        verifyNoInteractions(service, processingJobs);
    }

    @Test void ProcessingUsesTheAuthenticatedEmployeeAndIsRestrictedToJefeDti() {
        authenticate(43, "JefeDTI");
        when(processingJobs.start(43, "authorized-folder")).thenReturn(
                new cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.EstadoTrabajo(
                        "12345678-1234-1234-1234-123456789012", "EN_COLA", "authorized-folder", null,
                        0, 0, 0, 0, false, false, false, false, "queued", "now"));
        var result = controller.iniciarProcesamiento(SecurityContextHolder.getContext().getAuthentication(),
                new GoogleDriveController.ProcessingRequest("authorized-folder"));
        assertEquals(202, result.getStatusCode().value());
        assertEquals("12345678-1234-1234-1234-123456789012", result.getBody().jobId());
        verify(processingJobs).start(43, "authorized-folder");

        authenticate(45, "PersonalDTI");
        assertThrows(AccessDeniedException.class, () -> controller.iniciarProcesamiento(
                SecurityContextHolder.getContext().getAuthentication(), new GoogleDriveController.ProcessingRequest("authorized-folder")));

        authenticate(44, "Practicante");
        assertThrows(AccessDeniedException.class, () -> controller.iniciarProcesamiento(
                SecurityContextHolder.getContext().getAuthentication(), new GoogleDriveController.ProcessingRequest("authorized-folder")));
        verifyNoMoreInteractions(service, processingJobs);
    }

    private static void authenticate(int id, String role) {
        var principal = new FuncionarioPrincipal(id, "dti@gorearaucania.cl", "Funcionario", role, "unused");
        var auth = UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities());
        var context = SecurityContextHolder.createEmptyContext(); context.setAuthentication(auth); SecurityContextHolder.setContext(context);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableMethodSecurity
    static class TestConfiguration {
        @Bean GoogleDriveService googleDriveService() { return mock(GoogleDriveService.class); }
        @Bean GoogleDriveProcessingJobService googleDriveProcessingJobService() { return mock(GoogleDriveProcessingJobService.class); }
        @Bean GoogleDriveController googleDriveController(GoogleDriveService service, GoogleDriveProcessingJobService jobs) {
            return new GoogleDriveController(service, jobs);
        }
    }
}
