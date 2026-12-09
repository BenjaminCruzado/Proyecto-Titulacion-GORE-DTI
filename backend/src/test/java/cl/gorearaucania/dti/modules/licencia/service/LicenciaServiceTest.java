package cl.gorearaucania.dti.modules.licencia.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import cl.gorearaucania.dti.modules.licencia.dto.LicenciaDtos.*;
import cl.gorearaucania.dti.modules.licencia.repository.LicenciaRepository;
import cl.gorearaucania.dti.modules.licencia.repository.LicenciaRepository.LicenciaLock;
import cl.gorearaucania.dti.security.ActorActual;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class LicenciaServiceTest {
    @Mock private LicenciaRepository repository;
    private LicenciaService service;
    private static final LocalDate TODAY=LocalDate.of(2026,1,1);
    @BeforeEach void setup(){service=new LicenciaService(repository,Clock.fixed(Instant.parse("2026-01-01T12:00:00Z"),ZoneId.of("America/Santiago")));}

    @Test void creaLicenciaConEstadoCalculadoYRegistraCreacionYAlertaEnUmbralInclusivo(){
        when(repository.existeProveedor(4)).thenReturn(true);when(repository.crear("Microsoft 365","Suscripción",4,20,TODAY,TODAY.plusDays(30),30,"Por Vencer")).thenReturn(9);
        when(repository.obtener(9,TODAY)).thenReturn(licencia(9,"Por Vencer",30));
        try(MockedStatic<ActorActual> actor=mockStatic(ActorActual.class)){actor.when(ActorActual::idFuncionario).thenReturn(7);
            assertEquals("Por Vencer",service.crear(new CrearLicenciaRequest("Microsoft 365","Suscripción",4,null,20,TODAY,TODAY.plusDays(30),30)).estadoVigencia());}
        verify(repository).historial(eq(9),eq(7),eq("Creacion"),contains("Por Vencer"));verify(repository).historial(eq(9),eq(7),eq("Alerta_Generada"),contains("umbral de alerta"));
    }

    @ParameterizedTest
    @CsvSource({"-1,30,Vencida","0,0,Por Vencer","1,0,Vigente","30,30,Por Vencer","31,30,Vigente"})
    void calculaEstadoConLimitesInclusivos(int remaining,int threshold,String expected){
        LocalDate due=TODAY.plusDays(remaining);when(repository.existeProveedor(4)).thenReturn(true);
        when(repository.crear("Software","Tipo",4,1,TODAY.minusDays(5),due,threshold,expected)).thenReturn(9);
        when(repository.obtener(9,TODAY)).thenReturn(licencia(9,expected,threshold));
        try(MockedStatic<ActorActual> actor=mockStatic(ActorActual.class)){actor.when(ActorActual::idFuncionario).thenReturn(7);
            assertEquals(expected,service.crear(new CrearLicenciaRequest("Software","Tipo",4,null,1,TODAY.minusDays(5),due,threshold)).estadoVigencia());}
    }

    @Test void usaTreintaDiasPredeterminadosCuandoElAltaOmiteElCampo(){
        when(repository.existeProveedor(4)).thenReturn(true);when(repository.crear("Software","Perpetua",4,1,TODAY,TODAY.plusDays(90),30,"Vigente")).thenReturn(3);
        when(repository.obtener(3,TODAY)).thenReturn(licencia(3,"Vigente",30));
        try(MockedStatic<ActorActual> actor=mockStatic(ActorActual.class)){actor.when(ActorActual::idFuncionario).thenReturn(7);
            assertEquals(30,service.crear(new CrearLicenciaRequest("Software","Perpetua",4,null,1,TODAY,TODAY.plusDays(90),null)).diasAlertaPrevia());}
        verify(repository).crear("Software","Perpetua",4,1,TODAY,TODAY.plusDays(90),30,"Vigente");
    }

    @Test void rechazaRutDuplicadoAntesDeCrearLicencia(){
        when(repository.rutExisteNormalizado("12345678-9")).thenReturn(true);
        var proveedor=new ProveedorNuevoRequest("12.345.678-9","Proveedor",null);
        assertEquals(HttpStatus.CONFLICT,assertThrows(ResponseStatusException.class,()->service.crear(new CrearLicenciaRequest("Software","Suscripción",null,proveedor,1,TODAY,TODAY.plusDays(90),30))).getStatusCode());
        verify(repository).rutExisteNormalizado("12345678-9");verify(repository,never()).crear(anyString(),anyString(),anyInt(),anyInt(),any(),any(),anyInt(),anyString());
    }

    @Test void rechazaDiasNegativosSinEscribir(){
        var error=assertThrows(ResponseStatusException.class,()->service.cambiarDiasMasivos(-1));
        assertEquals(HttpStatus.BAD_REQUEST,error.getStatusCode());verifyNoInteractions(repository);
    }

    @Test void cambioMasivoActualizaCadaLicenciaDistintaYRegistraCambioMasAlertaAlEntrarEnUmbral(){
        when(repository.bloquearTodas()).thenReturn(List.of(lock(1,10,TODAY.plusDays(20),"Vigente"),lock(2,30,TODAY.plusDays(15),"Por Vencer")));
        try(MockedStatic<ActorActual> actor=mockStatic(ActorActual.class)){actor.when(ActorActual::idFuncionario).thenReturn(7);
            var result=service.cambiarDiasMasivos(30);assertEquals(1,result.licenciasActualizadas());}
        verify(repository).actualizarDiasEstado(1,30,"Por Vencer");verify(repository).historial(eq(1),eq(7),eq("Modificacion_Parametros"),contains("10 → 30"));
        verify(repository).historial(eq(1),eq(7),eq("Alerta_Generada"),contains("rango de alerta"));verifyNoMoreInteractions(repository);
    }

    @Test void cambioMasivoEsNoOpCuandoTodosYaTienenEseUmbral(){
        when(repository.bloquearTodas()).thenReturn(List.of(lock(1,30,TODAY.plusDays(70),"Vigente")));
        try(MockedStatic<ActorActual> actor=mockStatic(ActorActual.class)){actor.when(ActorActual::idFuncionario).thenReturn(7);assertEquals(0,service.cambiarDiasMasivos(30).licenciasActualizadas());}
        verify(repository).bloquearTodas();verifyNoMoreInteractions(repository);
    }

    @Test void tareaDiariaRegistraUnaTransicionDeVencimientoYNoRegistraSiYaEstaSincronizada(){
        when(repository.bloquear(1)).thenReturn(lock(1,30,TODAY.minusDays(1),"Por Vencer"),lock(1,30,TODAY.minusDays(1),"Vencida"));
        service.sincronizarEstado(1);service.sincronizarEstado(1);
        verify(repository,times(1)).actualizarEstado(1,"Vencida");verify(repository,times(1)).historial(eq(1),isNull(),eq("Vencimiento_Automatico"),contains("Vencida"));
    }

    @Test void edicionSinCambiosNoRegistraHistorial(){
        when(repository.bloquear(4)).thenReturn(new LicenciaLock(4,2,"Software","Suscripción",5,TODAY,TODAY.plusDays(90),30,"Vigente",true));
        when(repository.existeProveedor(2)).thenReturn(true);when(repository.obtener(4,TODAY)).thenReturn(licencia(4,"Vigente",30));
        var request=new EditarLicenciaRequest("Software","Suscripción",2,5,TODAY,TODAY.plusDays(90),30,null);
        assertEquals(4,service.editar(4,request).idLicencia());verify(repository,never()).historial(anyInt(),anyInt(),anyString(),anyString());
    }

    @Test void edicionDeUmbralConservaValoresAnterioresYNuevosEnElHistorial(){
        when(repository.bloquear(4)).thenReturn(new LicenciaLock(4,2,"Software","Suscripción",5,TODAY,TODAY.plusDays(20),10,"Vigente",true));
        when(repository.existeProveedor(2)).thenReturn(true);when(repository.obtener(4,TODAY)).thenReturn(licencia(4,"Por Vencer",20));
        try(MockedStatic<ActorActual> actor=mockStatic(ActorActual.class)){actor.when(ActorActual::idFuncionario).thenReturn(7);
            service.editar(4,new EditarLicenciaRequest("Software","Suscripción",2,5,TODAY,TODAY.plusDays(20),30,"Ampliación del umbral"));}
        verify(repository).actualizar(4,"Software","Suscripción",2,5,TODAY,TODAY.plusDays(20),30,"Por Vencer");
        verify(repository).historial(eq(4),eq(7),eq("Modificacion_Parametros"),contains("10 → 30"));
        verify(repository).historial(eq(4),eq(7),eq("Alerta_Generada"),contains("rango de alerta"));
    }

    @Test void renovacionGuardaNuevoVencimientoYEventoRenovacion(){
        when(repository.bloquear(4)).thenReturn(new LicenciaLock(4,2,"Software","Suscripción",5,TODAY,TODAY.plusDays(20),10,"Vigente",true));
        when(repository.obtener(4,TODAY)).thenReturn(licencia(4,"Vigente",10));
        try(MockedStatic<ActorActual> actor=mockStatic(ActorActual.class)){actor.when(ActorActual::idFuncionario).thenReturn(7);
            service.renovar(4,new RenovarLicenciaRequest(TODAY,TODAY.plusDays(365),null,null,"Renovación anual"));}
        verify(repository).actualizar(4,"Software","Suscripción",2,5,TODAY,TODAY.plusDays(365),10,"Vigente");
        verify(repository).historial(eq(4),eq(7),eq("Renovacion"),contains("nuevo: "+TODAY.plusDays(365)));
    }

    @Test void escriturasMasivasYRenovacionesSonTransaccionales(){
        assertTrue(method("cambiarDiasMasivos",int.class).isAnnotationPresent(Transactional.class));
        assertTrue(method("renovar",Integer.class,RenovarLicenciaRequest.class).isAnnotationPresent(Transactional.class));
    }

    @Test void falloAlGuardarHistorialDeCambioMasivoRevierteLaTransaccionCompleta(){
        when(repository.bloquearTodas()).thenReturn(List.of(lock(1,10,TODAY.plusDays(20),"Vigente")));
        doThrow(new IllegalStateException("historial no disponible")).when(repository).historial(eq(1),eq(7),eq("Modificacion_Parametros"),anyString());
        RecordingTransactionManager manager=new RecordingTransactionManager();ProxyFactory proxy=new ProxyFactory(service);
        proxy.addAdvice(new TransactionInterceptor(manager,new AnnotationTransactionAttributeSource()));LicenciaService tx=(LicenciaService)proxy.getProxy();
        try(MockedStatic<ActorActual> actor=mockStatic(ActorActual.class)){actor.when(ActorActual::idFuncionario).thenReturn(7);assertThrows(IllegalStateException.class,()->tx.cambiarDiasMasivos(30));}
        assertEquals(1,manager.rollbackCount);verify(repository).actualizarDiasEstado(1,30,"Por Vencer");
    }
    private static java.lang.reflect.Method method(String name,Class<?>...types){try{return LicenciaService.class.getMethod(name,types);}catch(NoSuchMethodException ex){throw new AssertionError(ex);}}
    private static LicenciaLock lock(int id,int days,LocalDate due,String state){return new LicenciaLock(id,2,"Software","Suscripción",5,TODAY,due,days,state,true);}
    private static LicenciaDto licencia(int id,String state,int days){return new LicenciaDto(id,"Software","Suscripción",1,TODAY,TODAY.plusDays(90),days,90,state,true,new ProveedorDto(2,"12345678-9","Proveedor",null));}
    private static final class RecordingTransactionManager extends AbstractPlatformTransactionManager {
        private int rollbackCount;
        @Override protected Object doGetTransaction(){return new Object();}
        @Override protected void doBegin(Object transaction,TransactionDefinition definition){}
        @Override protected void doCommit(DefaultTransactionStatus status){}
        @Override protected void doRollback(DefaultTransactionStatus status){rollbackCount++;}
    }
}
