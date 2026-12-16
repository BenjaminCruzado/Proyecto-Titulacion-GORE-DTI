package cl.gorearaucania.dti.modules.contrato.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import cl.gorearaucania.dti.modules.contrato.repository.JpaNativeQueryExecutor;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

class ExpedienteExtractionServiceTest {
    @Test void rejectsUnboundedOrInvalidSegmentsBeforeQueryingTheDatabase() {
        JpaNativeQueryExecutor jpa = mock(JpaNativeQueryExecutor.class);
        var service = new ExpedienteExtractionService(jpa, new ObjectMapper());

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.get(7, "folder", "file", 0, 11, 0, 20_001));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verifyNoInteractions(jpa);
    }
}
