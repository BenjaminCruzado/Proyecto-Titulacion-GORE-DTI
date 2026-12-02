package cl.gorearaucania.dti.modules.contrato.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

class ExpedienteAnalysisErrorPersistenceTest {
    @Test void convertsInstantToExplicitUtcJdbcTimestampWithoutUsingMachineZone() {
        var instant=Instant.parse("2026-11-27T18:19:52.786Z");
        assertEquals(java.time.OffsetDateTime.parse("2026-11-27T18:19:52.786Z"),
                ExpedienteAnalysisErrorStore.jdbcTimestamp(instant));
        assertNull(ExpedienteAnalysisErrorStore.jdbcTimestamp(null));
    }

    @Test void doesNotAppendTheSameProviderFailureAgainFromTheGlobalCatch() {
        assertFalse(ExpedienteAnalysisService.shouldAppendCatchError(AnalysisErrorCatalog.Stage.SOLICITUD_PROVEEDOR,1,true));
        assertTrue(ExpedienteAnalysisService.shouldAppendCatchError(AnalysisErrorCatalog.Stage.SOLICITUD_PROVEEDOR,1,false));
        assertTrue(ExpedienteAnalysisService.shouldAppendCatchError(AnalysisErrorCatalog.Stage.PERSISTENCIA,1,true));
    }

    @Test void failureToPersistAnErrorEventDoesNotReplaceTheOriginalFailureOrEscapeTheGuard() {
        var jdbc=mock(JdbcTemplate.class);
        var errorStore=mock(ExpedienteAnalysisErrorStore.class);
        doThrow(new org.springframework.dao.DataAccessResourceFailureException("fixture database unavailable"))
                .when(errorStore).append(any());
        var service=new ExpedienteAnalysisService(jdbc,mock(GoogleDriveProcessingJobService.class),
                mock(ExpedienteDocumentStore.class),mock(DocumentAiProvider.class),new ObjectMapper(),
                mock(Modulo3Service.class),mock(TransactionTemplate.class),errorStore);
        var failure=AnalysisErrorCatalog.classify(AnalysisErrorCatalog.Stage.SOLICITUD_PROVEEDOR,
                new java.net.SocketTimeoutException("provider timeout"));
        var event=new ExpedienteAnalysisErrorStore.ErrorEvent(UUID.randomUUID(),null,null,null,failure,1,2,3,Instant.now());
        assertFalse(service.appendErrorSafely(event));
        verify(errorStore).append(event);
        service.stopAnalysisExecutor();
    }
}
