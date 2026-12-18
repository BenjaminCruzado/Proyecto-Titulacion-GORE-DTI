package cl.gorearaucania.dti.modules.contrato.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import cl.gorearaucania.dti.modules.contrato.service.ExpedienteFolderLockService;
import cl.gorearaucania.dti.security.FuncionarioPrincipal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

class ExpedienteFolderLockControllerTest {
    @Test void onlyJefeDtiCanAcquireAndRenewFolderLock(){
        var locks=mock(ExpedienteFolderLockService.class);var controller=new ExpedienteFolderLockController(locks);
        var staff=new FuncionarioPrincipal(21,"staff@example.invalid","Jefe","JefeDTI","hash");
        var auth=new UsernamePasswordAuthenticationToken(staff,null,staff.getAuthorities());
        var lease=new ExpedienteFolderLockService.LockState("drive-folder",true,true,"Staff",Instant.now().plusSeconds(300),"opaque-token",1);
        when(locks.acquire(21,9)).thenReturn(lease);when(locks.renew(21,"drive-folder","opaque-token",1)).thenReturn(lease);when(locks.folderId(21,9)).thenReturn("drive-folder");
        assertSame(lease,controller.acquire(auth,9));
        assertSame(lease,controller.renew(auth,9,new ExpedienteFolderLockController.LeaseRequest("opaque-token",1)));
        verify(locks).renew(21,"drive-folder","opaque-token",1);

        var intern=new FuncionarioPrincipal(22,"intern@example.invalid","Intern","PracticanteDTI","hash");
        var denied=assertThrows(ResponseStatusException.class,()->controller.acquire(new UsernamePasswordAuthenticationToken(intern,null,intern.getAuthorities()),9));
        assertEquals(403,denied.getStatusCode().value());verify(locks,never()).acquire(22,9);
        var personal=new FuncionarioPrincipal(23,"personal@example.invalid","Personal","PersonalDTI","hash");
        assertEquals(403,assertThrows(ResponseStatusException.class,()->controller.acquire(
                new UsernamePasswordAuthenticationToken(personal,null,personal.getAuthorities()),9)).getStatusCode().value());
    }
}
