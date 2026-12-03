package cl.gorearaucania.dti.modules.activo.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import cl.gorearaucania.dti.modules.activo.dto.CorreccionDtos.*;
import cl.gorearaucania.dti.modules.activo.repository.ActivoRepository;
import cl.gorearaucania.dti.modules.activo.repository.CorreccionRepository;
import cl.gorearaucania.dti.modules.activo.repository.CorreccionRepository.*;
import cl.gorearaucania.dti.security.ActorActual;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class CorreccionServiceTest {
    @Mock CorreccionRepository repo;
    @Mock ActivoRepository activos;
    @Mock HistorialActivoService historial;
    CorreccionService service;
    @BeforeEach void init(){service=new CorreccionService(repo,activos,historial);}

    @Test void solicitaCorreccionParaAsignacionDeCualquierCategoriaSinCambiarSuVigencia(){
        when(repo.referenciaAsignacion(51)).thenReturn(new ReferenciaAsignacion(51,8,20));
        when(repo.bloquearFuncionario(20)).thenReturn("Activo");
        when(repo.bloquearAsignacion(51)).thenReturn(base(51,8,20));
        when(repo.tienePendiente(51)).thenReturn(false);when(repo.crearSolicitud(51,99,"Asignación equivocada")).thenReturn(70);
        when(repo.obtener(70)).thenReturn(dto(70,51,8,"Pendiente",99,null));
        try(MockedStatic<ActorActual> actor=mockStatic(ActorActual.class)){
            actor.when(ActorActual::idFuncionario).thenReturn(99);
            assertEquals("Pendiente",service.solicitar(new SolicitudRequest(51," Asignación equivocada ")).estado());
        }
        verify(repo).bloquearFuncionario(20);verify(repo).bloquearActivo(8);
        verify(repo).crearSolicitud(51,99,"Asignación equivocada");verifyNoInteractions(historial);
        verify(repo,never()).cerrarAdministrativamente(anyInt());verify(repo,never()).devolverActivoAStock(anyInt());
    }

    @Test void impideSolicitudDuplicadaPendiente(){
        when(repo.referenciaAsignacion(51)).thenReturn(new ReferenciaAsignacion(51,8,20));
        when(repo.bloquearFuncionario(20)).thenReturn("Activo");
        when(repo.bloquearAsignacion(51)).thenReturn(base(51,8,20));when(repo.tienePendiente(51)).thenReturn(true);
        assertEquals(HttpStatus.CONFLICT,assertThrows(ResponseStatusException.class,()->service.solicitar(new SolicitudRequest(51,"Motivo"))).getStatusCode());
        verify(repo,never()).crearSolicitud(anyInt(),anyInt(),anyString());
    }

    @Test void rechazaSolicitudDeCorreccionSiElFuncionarioYaFueDesactivado(){
        when(repo.referenciaAsignacion(51)).thenReturn(new ReferenciaAsignacion(51,8,20));
        when(repo.bloquearFuncionario(20)).thenReturn("Desactivado");

        assertEquals(HttpStatus.CONFLICT,assertThrows(ResponseStatusException.class,
                ()->service.solicitar(new SolicitudRequest(51,"Motivo"))).getStatusCode());

        verify(repo,never()).bloquearActivo(anyInt());
        verify(repo,never()).bloquearAsignacion(anyInt());
        verify(repo,never()).crearSolicitud(anyInt(),anyInt(),anyString());
    }

    @Test void impideQueSolicitanteResuelvaSuPropiaSolicitud(){
        when(repo.funcionarioDeCorreccion(70)).thenReturn(20);when(repo.bloquearFuncionario(20)).thenReturn("Activo");
        when(repo.bloquearSolicitud(70)).thenReturn(lock(70,"Pendiente"));
        try(MockedStatic<ActorActual> actor=mockStatic(ActorActual.class)){
            actor.when(ActorActual::idFuncionario).thenReturn(99);
            assertEquals(HttpStatus.CONFLICT,assertThrows(ResponseStatusException.class,()->service.resolver(70,new ResolucionRequest("APROBAR",null))).getStatusCode());
        }
        verify(repo,never()).bloquearActivo(anyInt());verifyNoInteractions(historial);
    }

    @Test void aprobacionCierraLaAsignacionActualYRegistraSoloCorreccionAdmin(){
        when(repo.funcionarioDeCorreccion(70)).thenReturn(20);when(repo.bloquearFuncionario(20)).thenReturn("Activo");
        when(repo.bloquearSolicitud(70)).thenReturn(lock(70,"Pendiente"));when(repo.asignacionesVigentes(8)).thenReturn(List.of(new AsignacionActual(51,20)));
        when(repo.bloquearAsignacion(51)).thenReturn(base(51,8,20));when(repo.cerrarAdministrativamente(51)).thenReturn(1);
        when(repo.devolverActivoAStock(8)).thenReturn(1);when(repo.resolver(70,"Aprobada",101)).thenReturn(1);
        try(MockedStatic<ActorActual> actor=mockStatic(ActorActual.class)){
            actor.when(ActorActual::idFuncionario).thenReturn(101);
            assertEquals("Aprobada",service.resolver(70,new ResolucionRequest("APROBAR",null)).estado());
        }
        verify(repo).cerrarAdministrativamente(51);verify(repo).devolverActivoAStock(8);
        verify(historial).registrarCorreccion(eq(8),eq(101),eq(20),eq(51),eq(70),contains("aprobada"));
        verifyNoMoreInteractions(historial);
    }

    @Test void rechazoMantieneLaAsignacionYGuardaMotivoEnEventoAdministrativo(){
        when(repo.funcionarioDeCorreccion(70)).thenReturn(20);when(repo.bloquearFuncionario(20)).thenReturn("Activo");
        when(repo.bloquearSolicitud(70)).thenReturn(lock(70,"Pendiente"));when(repo.asignacionesVigentes(8)).thenReturn(List.of(new AsignacionActual(51,20)));
        when(repo.bloquearAsignacion(51)).thenReturn(base(51,8,20));when(repo.resolver(70,"Rechazada",101)).thenReturn(1);
        try(MockedStatic<ActorActual> actor=mockStatic(ActorActual.class)){
            actor.when(ActorActual::idFuncionario).thenReturn(101);
            assertEquals("Rechazada",service.resolver(70,new ResolucionRequest("RECHAZAR","No se acredita el error")).estado());
        }
        verify(repo,never()).cerrarAdministrativamente(anyInt());verify(repo,never()).devolverActivoAStock(anyInt());
        verify(historial).registrarCorreccion(eq(8),eq(101),eq(20),eq(51),eq(70),contains("Motivo de rechazo: No se acredita el error"));
    }

    @Test void rechazaSolicitudParaAsignacionInconsistente(){
        when(repo.referenciaAsignacion(51)).thenReturn(new ReferenciaAsignacion(51,8,20));
        when(repo.bloquearFuncionario(20)).thenReturn("Activo");
        when(repo.bloquearAsignacion(51)).thenReturn(new SolicitudBase(51,8,20,"Vigente","Disponible",null));
        assertEquals(HttpStatus.CONFLICT,assertThrows(ResponseStatusException.class,()->service.solicitar(new SolicitudRequest(51,"Motivo"))).getStatusCode());
        verifyNoInteractions(historial);
    }

    @Test void operacionesDeSolicitudYResolucionSonTransaccionales() throws Exception {
        assertTrue(CorreccionService.class.getMethod("solicitar",SolicitudRequest.class).isAnnotationPresent(Transactional.class));
        assertTrue(CorreccionService.class.getMethod("resolver",Integer.class,ResolucionRequest.class).isAnnotationPresent(Transactional.class));
    }

    @Test void intentoDeResolverUnaSolicitudYaProcesadaDevuelveConflicto(){
        when(repo.funcionarioDeCorreccion(70)).thenReturn(20);when(repo.bloquearFuncionario(20)).thenReturn("Activo");
        when(repo.bloquearSolicitud(70)).thenReturn(lock(70,"Aprobada"));
        try(MockedStatic<ActorActual> actor=mockStatic(ActorActual.class)){
            actor.when(ActorActual::idFuncionario).thenReturn(101);
            assertEquals(HttpStatus.CONFLICT,assertThrows(ResponseStatusException.class,()->service.resolver(70,new ResolucionRequest("APROBAR",null))).getStatusCode());
        }
        verify(repo,never()).bloquearActivo(anyInt());verifyNoInteractions(historial);
    }

    @Test void errorAlRegistrarAuditoriaRevierteTodaLaCorreccion(){
        when(repo.funcionarioDeCorreccion(70)).thenReturn(20);when(repo.bloquearFuncionario(20)).thenReturn("Activo");
        when(repo.bloquearSolicitud(70)).thenReturn(lock(70,"Pendiente"));when(repo.asignacionesVigentes(8)).thenReturn(List.of(new AsignacionActual(51,20)));
        when(repo.bloquearAsignacion(51)).thenReturn(base(51,8,20));when(repo.cerrarAdministrativamente(51)).thenReturn(1);
        when(repo.devolverActivoAStock(8)).thenReturn(1);when(repo.resolver(70,"Aprobada",101)).thenReturn(1);
        doThrow(new IllegalStateException("falló la auditoría")).when(historial).registrarCorreccion(eq(8),eq(101),eq(20),eq(51),eq(70),anyString());
        RecordingTransactionManager manager=new RecordingTransactionManager();ProxyFactory proxy=new ProxyFactory(service);
        proxy.addAdvice(new TransactionInterceptor(manager,new AnnotationTransactionAttributeSource()));CorreccionService tx=(CorreccionService)proxy.getProxy();
        try(MockedStatic<ActorActual> actor=mockStatic(ActorActual.class)){
            actor.when(ActorActual::idFuncionario).thenReturn(101);
            assertThrows(IllegalStateException.class,()->tx.resolver(70,new ResolucionRequest("APROBAR",null)));
        }
        assertEquals(1,manager.rollbackCount);
    }

    private static SolicitudBase base(int assignment,int asset,int employee){return new SolicitudBase(assignment,asset,employee,"Vigente","Asignado",null);}
    private static SolicitudLock lock(int id,String status){return new SolicitudLock(id,51,8,20,99,status,"Asignación incorrecta");}
    private static SolicitudDto dto(int id,int assignment,int asset,String status,int requester,String reject){return new SolicitudDto(id,assignment,asset,"Teclado","Accesorio","Marca","Modelo","S-1",null,20,"Funcionario","1-1",requester,"Solicitante",null,"Motivo",status,status.equals("Pendiente")?null:101,"Resolver",null,reject);}
    private static final class RecordingTransactionManager extends AbstractPlatformTransactionManager {
        private int rollbackCount;
        @Override protected Object doGetTransaction(){return new Object();}
        @Override protected void doBegin(Object transaction,TransactionDefinition definition){}
        @Override protected void doCommit(DefaultTransactionStatus status){}
        @Override protected void doRollback(DefaultTransactionStatus status){rollbackCount++;}
    }
}
