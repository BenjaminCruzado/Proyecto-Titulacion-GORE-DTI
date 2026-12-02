package cl.gorearaucania.dti.modules.contrato.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

class ExpedienteTestDataResetServiceTest {
    private final JdbcTemplate jdbc=mock(JdbcTemplate.class);
    private final Environment environment=mock(Environment.class);
    private final GoogleDriveProcessingJobService jobs=mock(GoogleDriveProcessingJobService.class);
    private final ExpedienteMaintenanceGate gate=new ExpedienteMaintenanceGate();
    private final TransactionTemplate transactions=mock(TransactionTemplate.class);

    private ExpedienteTestDataResetService service(boolean enabled,String... profiles){
        when(environment.getActiveProfiles()).thenReturn(profiles);
        when(jobs.hasActiveJobs()).thenReturn(false);
        when(jdbc.queryForObject(anyString(),eq(Boolean.class))).thenReturn(false);
        when(jdbc.queryForObject(anyString(),eq(Integer.class))).thenReturn(0);
        when(jdbc.update(anyString())).thenReturn(0);
        doAnswer(invocation->{
            @SuppressWarnings("unchecked") TransactionCallback<ExpedienteTestDataResetService.ResetResult> callback=invocation.getArgument(0);
            return callback.doInTransaction(mock(TransactionStatus.class));
        }).when(transactions).execute(any(TransactionCallback.class));
        return new ExpedienteTestDataResetService(jdbc,environment,jobs,gate,transactions,enabled);
    }

    @Test void isAvailableOnlyWhenEnabledInLocalDevelopmentOrTestProfileAndNeverInProduction(){
        assertTrue(service(true,"local").available());
        assertTrue(service(true,"test").available());
        assertFalse(service(false,"local").available());
        assertFalse(service(true,"default").available());
        assertFalse(service(true,"local","production").available());
    }

    @Test void refusesToResetWhileAnExtractionJobIsActiveAndDoesNotIssueDeletes(){
        var reset=service(true,"local");when(jobs.hasActiveJobs()).thenReturn(true);
        var error=assertThrows(ResponseStatusException.class,reset::reset);
        assertEquals(HttpStatus.CONFLICT,error.getStatusCode());
        verify(jdbc,never()).update(anyString());
        verify(jobs,never()).clearCompletedJobs();
    }

    @Test void refusesAnalysisAndFolderLocksBeforeDeletingAnything(){
        var reset=service(true,"local");
        when(jdbc.queryForObject(anyString(),eq(Boolean.class))).thenReturn(true);
        var error=assertThrows(ResponseStatusException.class,reset::reset);
        assertEquals(HttpStatus.CONFLICT,error.getStatusCode());
        verify(jdbc,never()).update(anyString());
    }

    @Test void performsCleanupInTransactionAndDoesNotDeleteOrUnlinkOfficialTables(){
        var reset=service(true,"local");
        var result=reset.reset();
        assertTrue(result.expedientesEliminados()>=0);
        assertTrue(result.expedientesConRegistrosOficialesConservados()>=0);
        verify(transactions).execute(any());
        verify(jobs).clearCompletedJobs();
        var statements=mockingDetails(jdbc).getInvocations().stream().filter(i->i.getMethod().getName().equals("update"))
                .map(i->String.valueOf((Object)i.getArgument(0))).toList();
        assertFalse(statements.stream().anyMatch(sql->sql.matches("(?is).*\\bDELETE\\s+FROM\\s+(licitacion|contrato|proveedor|cat_estado_licitacion|cat_tipo_contrato)\\b.*")));
        assertFalse(statements.stream().anyMatch(sql->sql.matches("(?is).*\\bUPDATE\\s+(licitacion|contrato)\\b.*")));
        assertTrue(statements.stream().anyMatch(sql->sql.contains("UPDATE expediente_licitacion")));
    }

    @Test void activeManualResetBlocksNewExpeditionWriters(){
        try(var reset=gate.beginReset()){
            assertThrows(ResponseStatusException.class,gate::enterWrite);
        }
        assertDoesNotThrow(()->gate.enterWrite().close());
    }
}
