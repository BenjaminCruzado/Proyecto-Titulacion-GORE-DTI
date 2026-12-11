package cl.gorearaucania.dti.modules.soporte.ticket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class SupportTicketQueryServiceTest {
    @Test void missingTicketReturnsNotFound() {
        SupportTicketRepository repository = mock(SupportTicketRepository.class);
        when(repository.detail(987654L)).thenReturn(Optional.empty());
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> new SupportTicketQueryService(repository).detail(987654L));
        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
    }
}
