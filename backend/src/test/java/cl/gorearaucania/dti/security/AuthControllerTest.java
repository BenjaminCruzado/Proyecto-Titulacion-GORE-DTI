package cl.gorearaucania.dti.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

class AuthControllerTest {
    @Test void cancelacionOAuthEntregaMensajeClaroYConsumeStateSinProcesarCodigo() {
        GmailApiService gmail = mock(GmailApiService.class);
        AutenticacionService auth = mock(AutenticacionService.class);
        AuthController controller = controller(auth, gmail);
        ReflectionTestUtils.setField(controller, "googleOAuthEnabled", true);

        Map<String, String> response = controller.googleCallback(null, "oauth-state", "access_denied");

        assertEquals("Autorización cancelada. No se modificó la credencial Gmail previamente configurada.", response.get("mensaje"));
        verify(gmail).discardFailedAuthorization("oauth-state");
        verify(gmail, never()).acceptAuthorization(anyString(), anyString());
    }

    @Test void falloAlEnviarConservaRespuestaGenericaDeSolicitudDeCodigo() {
        GmailApiService gmail = mock(GmailApiService.class);
        AutenticacionService auth = mock(AutenticacionService.class);
        AuthController controller = controller(auth, gmail);
        ReflectionTestUtils.setField(controller, "emailVerificationEnabled", true);
        doThrow(new IllegalStateException("detalle técnico que no debe mostrarse"))
                .when(auth).solicitarCodigo("persona@gore.cl");

        Map<String, String> response = controller.requestCode(new AuthController.EmailRequest("persona@gore.cl"));

        assertEquals("Si la cuenta cumple las condiciones, recibirás un código en tu correo institucional.", response.get("mensaje"));
        verify(auth).solicitarCodigo("persona@gore.cl");
    }

    @Test void creacionDirectaRequiereModoLocalPeroNoRestringeLaDireccionIP() {
        AutenticacionService auth = mock(AutenticacionService.class);
        AuthController controller = controller(auth, mock(GmailApiService.class));
        ReflectionTestUtils.setField(controller, "localPasswordSetupEnabled", true);
        AuthController.LocalInitialPasswordRequest body = new AuthController.LocalInitialPasswordRequest(
                "persona@gore.cl", "ClaveLocalSegura123", "ClaveLocalSegura123");

        controller.setInitialPassword(body);
        verify(auth).establecerPasswordLocal("persona@gore.cl", "ClaveLocalSegura123", "ClaveLocalSegura123");
    }

    @Test void creacionDirectaPermaneceDeshabilitadaFueraDelPerfilLocal() {
        AutenticacionService auth = mock(AutenticacionService.class);
        AuthController controller = controller(auth, mock(GmailApiService.class));
        AuthController.LocalInitialPasswordRequest body = new AuthController.LocalInitialPasswordRequest(
                "persona@gore.cl", "ClaveLocalSegura123", "ClaveLocalSegura123");

        assertForbidden(() -> controller.setInitialPassword(body));
        verifyNoInteractions(auth);
    }

    @Test void modoLocalDeshabilitaLosEndpointsDeVerificacionYOAuth() {
        AuthController controller = controller(mock(AutenticacionService.class), mock(GmailApiService.class));
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> controller.requestCode(new AuthController.EmailRequest("persona@gore.cl"))).getStatusCode().value());
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> controller.googleAuthorize("cualquiera", null)).getStatusCode().value());
    }

    private AuthController controller(AutenticacionService auth, GmailApiService gmail) {
        return new AuthController(mock(AuthenticationManager.class), mock(SecurityContextRepository.class), auth, gmail);
    }

    private void assertForbidden(org.junit.jupiter.api.function.Executable call) {
        assertEquals(403, org.junit.jupiter.api.Assertions.assertThrows(ResponseStatusException.class, call)
                .getStatusCode().value());
    }
}
