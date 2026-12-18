package cl.gorearaucania.dti.modules.contrato.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import cl.gorearaucania.dti.modules.contrato.service.ExpedienteTestDataResetService;
import cl.gorearaucania.dti.security.FuncionarioPrincipal;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

class ExpedienteTestDataResetControllerTest {
    @Test void reportsAvailabilityAndAllowsResetOnlyForJefeDtiAfterExplicitPhrase(){
        var service=mock(ExpedienteTestDataResetService.class);var controller=new ExpedienteTestDataResetController(service);
        var personal=new FuncionarioPrincipal(15,"staff@example.invalid","Jefe","JefeDTI","hash");
        var auth=new UsernamePasswordAuthenticationToken(personal,null,personal.getAuthorities());
        when(service.available()).thenReturn(true);
        assertTrue(controller.availability(auth).habilitado());
        var result=new ExpedienteTestDataResetService.ResetResult(1,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0);
        when(service.reset()).thenReturn(result);
        assertSame(result,controller.reset(auth,new ExpedienteTestDataResetController.ConfirmRequest("RESTABLECER")));
        assertEquals(HttpStatus.BAD_REQUEST,assertThrows(ResponseStatusException.class,()->controller.reset(auth,
                new ExpedienteTestDataResetController.ConfirmRequest("incorrecto"))).getStatusCode());
        verify(service,times(1)).reset();
        var practitioner=new FuncionarioPrincipal(16,"student@example.invalid","Student","PracticanteDTI","hash");
        var deniedAuth=new UsernamePasswordAuthenticationToken(practitioner,null,practitioner.getAuthorities());
        assertEquals(HttpStatus.FORBIDDEN,assertThrows(ResponseStatusException.class,()->controller.reset(deniedAuth,
                new ExpedienteTestDataResetController.ConfirmRequest("RESTABLECER"))).getStatusCode());
        verify(service,times(1)).reset();
        var staff=new FuncionarioPrincipal(17,"personal@example.invalid","Personal","PersonalDTI","hash");
        assertEquals(HttpStatus.FORBIDDEN,assertThrows(ResponseStatusException.class,()->controller.reset(
                new UsernamePasswordAuthenticationToken(staff,null,staff.getAuthorities()),
                new ExpedienteTestDataResetController.ConfirmRequest("RESTABLECER"))).getStatusCode());
        verify(service,times(1)).reset();
    }

    @Test void hidesAvailabilityFromUnauthenticatedRequests(){
        var controller=new ExpedienteTestDataResetController(mock(ExpedienteTestDataResetService.class));
        assertEquals(HttpStatus.UNAUTHORIZED,assertThrows(ResponseStatusException.class,()->controller.availability(null)).getStatusCode());
    }
}
