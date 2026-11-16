package cl.gorearaucania.dti.security;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class GmailApiServiceTest {
    @Test void solicitaSoloGmailSendYUtilizaCallbackConfigurado() {
        GmailApiService service = new GmailApiService(mock(AuthRepository.class));
        ReflectionTestUtils.setField(service,"clientId","client-id");
        ReflectionTestUtils.setField(service,"clientSecret","client-secret");
        ReflectionTestUtils.setField(service,"redirectUri","http://localhost:8080/api/auth/google/callback");
        ReflectionTestUtils.setField(service,"encryptionKey",java.util.Base64.getEncoder().encodeToString(new byte[32]));
        ReflectionTestUtils.setField(service,"setupKey","setup-secret");
        String url = service.authorizationUrl("setup-secret");
        assertTrue(url.contains("scope=https%3A%2F%2Fwww.googleapis.com%2Fauth%2Fgmail.send"));
        assertTrue(url.contains("access_type=offline"));
        assertTrue(url.contains("prompt=consent"));
        assertTrue(url.contains("redirect_uri=http%3A%2F%2Flocalhost%3A8080%2Fapi%2Fauth%2Fgoogle%2Fcallback"));
        assertFalse(url.contains("gmail.readonly"));
    }

    @Test void consumeEstadoDeCancelacionSinReemplazarCredencialExistente() throws Exception {
        AuthRepository repository = mock(AuthRepository.class);
        GmailApiService service = new GmailApiService(repository);
        ReflectionTestUtils.setField(service,"clientId","client-id");
        ReflectionTestUtils.setField(service,"clientSecret","client-secret");
        ReflectionTestUtils.setField(service,"redirectUri","http://localhost:8080/api/auth/google/callback");
        ReflectionTestUtils.setField(service,"encryptionKey",java.util.Base64.getEncoder().encodeToString(new byte[32]));
        ReflectionTestUtils.setField(service,"setupKey","setup-secret");
        String url = service.authorizationUrl("setup-secret");
        String state = java.net.URLDecoder.decode(url.substring(url.indexOf("state=") + 6), java.nio.charset.StandardCharsets.UTF_8);

        service.discardFailedAuthorization(state);

        verify(repository, never()).saveGoogleRefreshToken(any());
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> service.discardFailedAuthorization(state), "el state se consume una sola vez");
    }
}
