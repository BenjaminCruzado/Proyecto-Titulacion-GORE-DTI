package cl.gorearaucania.dti.modules.contrato.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import cl.gorearaucania.dti.modules.contrato.service.ExpedienteAnalysisService;
import cl.gorearaucania.dti.security.FuncionarioPrincipal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

class ExpedienteAnalysisControllerTest {
    @Test void jefeDtiCanStartAnalysisAndOtherRolesAreDenied(){
        var service=mock(ExpedienteAnalysisService.class);var controller=new ExpedienteAnalysisController(service);
        var personal=new FuncionarioPrincipal(12,"p@example.invalid","Jefe","JefeDTI","hash");
        var result=new ExpedienteAnalysisService.AnalysisStarted(UUID.randomUUID(),"COMPLETADO",1,1,0,0,0,0);
        when(service.analyze(12,"job-1")).thenReturn(result);
        var auth=new UsernamePasswordAuthenticationToken(personal,null,personal.getAuthorities());
        assertSame(result,controller.analizar(auth,new ExpedienteAnalysisController.StartRequest("job-1")));
        var practitioner=new FuncionarioPrincipal(13,"i@example.invalid","Practicante","PracticanteDTI","hash");
        var denied=assertThrows(ResponseStatusException.class,()->controller.analizar(
                new UsernamePasswordAuthenticationToken(practitioner,null,practitioner.getAuthorities()),
                new ExpedienteAnalysisController.StartRequest("job-1")));
        assertEquals(403,denied.getStatusCode().value());verify(service,never()).analyze(13,"job-1");
        var staff=new FuncionarioPrincipal(14,"staff@example.invalid","Personal","PersonalDTI","hash");
        assertEquals(403,assertThrows(ResponseStatusException.class,()->controller.analizar(
                new UsernamePasswordAuthenticationToken(staff,null,staff.getAuthorities()),
                new ExpedienteAnalysisController.StartRequest("job-1"))).getStatusCode().value());
    }

    @Test void persistentRunStatusAndRetryAreOwnerRoleProtected(){
        var service=mock(ExpedienteAnalysisService.class);var controller=new ExpedienteAnalysisController(service);
        UUID id=UUID.randomUUID();var personal=new FuncionarioPrincipal(12,"j@example.invalid","Jefe","JefeDTI","hash");
        var auth=new UsernamePasswordAuthenticationToken(personal,null,personal.getAuthorities());
        var progress=new ExpedienteAnalysisService.AnalysisProgress(id,"EN_PROCESO",4,2,"bases.pdf",1,0,1,0,0);
        var retry=new ExpedienteAnalysisService.AnalysisStarted(id,"EN_PROCESO",4,0,0,0,0,0);
        when(service.status(12,id)).thenReturn(progress);when(service.retry(12,id)).thenReturn(retry);
        assertSame(progress,controller.estado(auth,id));assertSame(retry,controller.reintentar(auth,id));
        var practitioner=new FuncionarioPrincipal(13,"i@example.invalid","Practicante","PracticanteDTI","hash");
        var denied=assertThrows(ResponseStatusException.class,()->controller.estado(
                new UsernamePasswordAuthenticationToken(practitioner,null,practitioner.getAuthorities()),id));
        assertEquals(403,denied.getStatusCode().value());verify(service,never()).retry(13,id);
    }

    @Test void documentInventoryAndManualAssociationRemainJefeDtiOnly(){
        var service=mock(ExpedienteAnalysisService.class);var controller=new ExpedienteAnalysisController(service);
        UUID run=UUID.randomUUID();var staff=new FuncionarioPrincipal(12,"j@example.invalid","Jefe","JefeDTI","hash");
        var auth=new UsernamePasswordAuthenticationToken(staff,null,staff.getAuthorities());
        controller.documentos(auth,run);verify(service).analysisDocuments(12,run);
        controller.asociar(auth,4,"drive-file",new ExpedienteAnalysisController.AssociateRequest(9));verify(service).associate(12,4,"drive-file",9);
        var apprentice=new FuncionarioPrincipal(13,"i@example.invalid","Practicante","PracticanteDTI","hash");var deniedAuth=new UsernamePasswordAuthenticationToken(apprentice,null,apprentice.getAuthorities());
        assertEquals(403,assertThrows(ResponseStatusException.class,()->controller.documentos(deniedAuth,run)).getStatusCode().value());
        assertEquals(403,assertThrows(ResponseStatusException.class,()->controller.asociar(deniedAuth,4,"drive-file",new ExpedienteAnalysisController.AssociateRequest(9))).getStatusCode().value());
        verify(service,never()).associate(13,4,"drive-file",9);
    }

    @Test void errorHistoryUsesJefeDtiAccessAndDelegatesResourceScopeToService(){
        var service=mock(ExpedienteAnalysisService.class);var controller=new ExpedienteAnalysisController(service);
        UUID run=UUID.randomUUID();var staff=new FuncionarioPrincipal(12,"j@example.invalid","Jefe","JefeDTI","hash");
        var auth=new UsernamePasswordAuthenticationToken(staff,null,staff.getAuthorities());
        when(service.errors(12,run)).thenReturn(java.util.List.of());
        assertTrue(controller.errores(auth,run).isEmpty());verify(service).errors(12,run);
        var apprentice=new FuncionarioPrincipal(13,"i@example.invalid","Practicante","PracticanteDTI","hash");
        assertEquals(403,assertThrows(ResponseStatusException.class,()->controller.errores(
                new UsernamePasswordAuthenticationToken(apprentice,null,apprentice.getAuthorities()),run)).getStatusCode().value());
        verify(service,never()).errors(13,run);
    }
}
