package cl.gorearaucania.dti.modules.contrato.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import cl.gorearaucania.dti.modules.contrato.repository.GoogleDriveCredentialRepository;
import jakarta.servlet.http.HttpSession;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

class GoogleDriveOAuthStateTest {
    private GoogleDriveService service;
    private GoogleDriveCredentialRepository repository;

    @BeforeEach void setUp() {
        repository = mock(GoogleDriveCredentialRepository.class);
        when(repository.find(anyInt())).thenReturn(Optional.empty());
        service = new GoogleDriveService(repository, mock(GoogleDriveTokenCipher.class));
        ReflectionTestUtils.setField(service, "clientId", "test-client");
        ReflectionTestUtils.setField(service, "clientSecret", "test-secret");
        ReflectionTestUtils.setField(service, "redirectUri", "http://localhost:4200/api/integraciones/google-drive/callback");
    }

    @Test void generatesIndependentStatesForConcurrentAttemptsInSameSession() {
        HttpSession session = new MockHttpSession();
        String first = state(service.startAuthorization(7, session));
        String second = state(service.startAuthorization(7, session));
        assertNotEquals(first, second);
        assertThrows(ResponseStatusException.class, () -> service.completeAuthorization(7, session, first, ""));
        assertThrows(ResponseStatusException.class, () -> service.completeAuthorization(7, session, second, ""));
    }

    @Test void rejectsAlteredCrossSessionAndReplayedStates() {
        HttpSession original = new MockHttpSession();
        String state = state(service.startAuthorization(7, original));
        assertThrows(ResponseStatusException.class, () -> service.completeAuthorization(7, original, state + "x", "code"));
        assertThrows(ResponseStatusException.class, () -> service.completeAuthorization(7, new MockHttpSession(), state, "code"));
        assertThrows(ResponseStatusException.class, () -> service.completeAuthorization(8, original, state, "code"));
        assertThrows(ResponseStatusException.class, () -> service.completeAuthorization(7, original, state, ""));
        assertThrows(ResponseStatusException.class, () -> service.completeAuthorization(7, original, state, "code"));
    }

    @Test void consumesOAuthCancellationStateOnlyOnce() {
        HttpSession session = new MockHttpSession();
        String state = state(service.startAuthorization(7, session));
        assertDoesNotThrow(() -> service.cancelAuthorization(7, session, state));
        assertThrows(ResponseStatusException.class, () -> service.cancelAuthorization(7, session, state));
    }

    private static String state(String authorizationUrl) {
        return UriComponentsBuilder.fromUriString(authorizationUrl).build().getQueryParams().getFirst("state");
    }
}
