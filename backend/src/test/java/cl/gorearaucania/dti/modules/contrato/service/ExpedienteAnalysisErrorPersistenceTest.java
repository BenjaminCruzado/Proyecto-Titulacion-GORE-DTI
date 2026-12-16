package cl.gorearaucania.dti.modules.contrato.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import cl.gorearaucania.dti.modules.contrato.repository.JpaNativeQueryExecutor;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

class ExpedienteAnalysisErrorPersistenceTest {
    @Test void convertsInstantToExplicitUtcOffsetDateTimeWithoutUsingMachineZone() {
        var instant=Instant.parse("2026-11-27T18:19:52.786Z");
        assertEquals(java.time.OffsetDateTime.parse("2026-11-27T18:19:52.786Z"),
                ExpedienteAnalysisErrorStore.jpaTimestamp(instant));
        assertNull(ExpedienteAnalysisErrorStore.jpaTimestamp(null));
    }

    @Test void doesNotAppendTheSameProviderFailureAgainFromTheGlobalCatch() {
        assertFalse(ExpedienteAnalysisService.shouldAppendCatchError(AnalysisErrorCatalog.Stage.SOLICITUD_PROVEEDOR,1,true));
        assertTrue(ExpedienteAnalysisService.shouldAppendCatchError(AnalysisErrorCatalog.Stage.SOLICITUD_PROVEEDOR,1,false));
        assertTrue(ExpedienteAnalysisService.shouldAppendCatchError(AnalysisErrorCatalog.Stage.PERSISTENCIA,1,true));
    }

    @Test void failureToPersistAnErrorEventDoesNotReplaceTheOriginalFailureOrEscapeTheGuard() {
        var jpa=mock(JpaNativeQueryExecutor.class);
        var errorStore=mock(ExpedienteAnalysisErrorStore.class);
        doThrow(new org.springframework.dao.DataAccessResourceFailureException("fixture database unavailable"))
                .when(errorStore).append(any());
        var service=new ExpedienteAnalysisService(jpa,mock(GoogleDriveProcessingJobService.class),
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
