package cl.gorearaucania.dti.modules.contrato.controller;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import cl.gorearaucania.dti.modules.contrato.service.ExpedienteFolderLockService;
import cl.gorearaucania.dti.modules.contrato.service.ExpedienteRegistryService;
import cl.gorearaucania.dti.security.FuncionarioPrincipal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

class ExpedienteRegistryControllerTest {
    private final ExpedienteRegistryService registry=mock(ExpedienteRegistryService.class);
    private final ExpedienteFolderLockService locks=mock(ExpedienteFolderLockService.class);
    private final ExpedienteRegistryController controller=new ExpedienteRegistryController(registry,locks);
    private final UsernamePasswordAuthenticationToken auth=new UsernamePasswordAuthenticationToken(
            new FuncionarioPrincipal(7,"dti@example.test","DTI","PersonalDTI",""),null,List.of());

    @Test void liberaBloqueoSoloDespuesDeGuardarExitosamente(){
        var request=new ExpedienteRegistryService.SaveRequest(5L, UUID.randomUUID(),"lease",2,null,List.of());
        when(registry.save(7,request)).thenReturn(new ExpedienteRegistryService.SaveResult(1,null,List.of()));
        when(locks.folderId(7,5)).thenReturn("folder");
        controller.save(auth,5,request);
        verify(locks).release(7,"folder","lease",2);
    }

    @Test void conservaBloqueoCuandoElGuardadoFallaParaPermitirCorregirYReintentar(){
        var request=new ExpedienteRegistryService.SaveRequest(5L, UUID.randomUUID(),"lease",2,null,List.of());
        when(registry.save(7,request)).thenThrow(new IllegalStateException("fixture"));
        assertThrows(IllegalStateException.class,()->controller.save(auth,5,request));
        verify(locks,never()).release(anyInt(),anyString(),anyString(),anyLong());
    }
}
