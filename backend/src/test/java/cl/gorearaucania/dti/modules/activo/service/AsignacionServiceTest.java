package cl.gorearaucania.dti.modules.activo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.lenient;
import static org.mockito.ArgumentMatchers.anyInt;

import cl.gorearaucania.dti.modules.activo.dto.AsignacionDtos.CrearAsignacionRequest;
import cl.gorearaucania.dti.modules.activo.dto.AsignacionDtos.DevolucionRequest;
import cl.gorearaucania.dti.modules.activo.repository.AsignacionRepository;
import cl.gorearaucania.dti.modules.activo.repository.AsignacionRepository.AsignacionLock;
import cl.gorearaucania.dti.modules.activo.repository.AsignacionRepository.RegistroActivo;
import cl.gorearaucania.dti.security.ActorActual;
import java.lang.reflect.Method;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class AsignacionServiceTest {
    @Mock private AsignacionRepository repository;
    @Mock private HistorialActivoService historial;
    private AsignacionService service;

    @BeforeEach void setUp() {
        lenient().when(repository.bloquearEstadoFuncionario(anyInt())).thenReturn("Activo");
        service = new AsignacionService(repository, historial);
    }

    @Test void asignaActivoPrincipalYRegistraUnEvento() {
        when(repository.bloquearEstadoFuncionario(10)).thenReturn("Activo");
        when(repository.bloquearActivo(4)).thenReturn(new RegistroActivo(4, "Disponible", null));
        when(repository.bloquearAsignaciones(4)).thenReturn(List.of());
        when(repository.crearAsignacion(10, 4, 99)).thenReturn(51);
        when(repository.actualizarActivo(4, "Asignado", null)).thenReturn(1);
        try (MockedStatic<ActorActual> actor = mockStatic(ActorActual.class)) {
            actor.when(ActorActual::idFuncionario).thenReturn(99);
            var result = service.asignar(10, new CrearAsignacionRequest(4));
            assertEquals("Asignado", result.estadoOperativo());
            verify(historial).registrarMovimiento(4, 99, 10, null, 51, "Asignacion", "Asignación de activo al funcionario.");
        }
    }

    @Test void asignaAccesorioSinExigirDetalleDeComputador() {
        when(repository.bloquearEstadoFuncionario(10)).thenReturn("Activo");
        when(repository.bloquearActivo(5)).thenReturn(new RegistroActivo(5, "Disponible", null));
        when(repository.bloquearAsignaciones(5)).thenReturn(List.of());
        when(repository.crearAsignacion(10, 5, 99)).thenReturn(52);
        when(repository.actualizarActivo(5, "Asignado", null)).thenReturn(1);
        try (MockedStatic<ActorActual> actor = mockStatic(ActorActual.class)) {
            actor.when(ActorActual::idFuncionario).thenReturn(99);
            assertEquals("Vigente", service.asignar(10, new CrearAsignacionRequest(5)).estadoCustodia());
            verify(historial).registrarMovimiento(5, 99, 10, null, 52, "Asignacion", "Asignación de activo al funcionario.");
        }
    }

    @Test void rechazaFuncionarioPendienteYDesactivadoAntesDeCambiarElActivo() {
        for (String estado : List.of("Pendiente", "Desactivado")) {
            when(repository.bloquearEstadoFuncionario(10)).thenReturn(estado);
            assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                    () -> service.asignar(10, new CrearAsignacionRequest(4))).getStatusCode());
        }
        verifyNoInteractions(historial);
        org.mockito.Mockito.verify(repository, org.mockito.Mockito.never()).bloquearActivo(org.mockito.ArgumentMatchers.anyInt());
    }

    @Test void rechazaActivoEnBodegaYaAsignadoOConUbicacion() {
        when(repository.bloquearEstadoFuncionario(10)).thenReturn("Activo");
        when(repository.bloquearActivo(4)).thenReturn(new RegistroActivo(4, "En Bodega", 1));
        when(repository.bloquearActivo(5)).thenReturn(new RegistroActivo(5, "Disponible", null));
        when(repository.bloquearAsignaciones(4)).thenReturn(List.of());
        when(repository.bloquearAsignaciones(5)).thenReturn(List.of(new AsignacionLock(8, 20)));
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> service.asignar(10, new CrearAsignacionRequest(4))).getStatusCode());
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> service.asignar(10, new CrearAsignacionRequest(5))).getStatusCode());
        verifyNoInteractions(historial);
    }

    @Test void reintentoConcurrenteTrasElBloqueoNoCreaUnaSegundaCustodia() {
        java.util.concurrent.atomic.AtomicBoolean asignado = new java.util.concurrent.atomic.AtomicBoolean();
        when(repository.bloquearEstadoFuncionario(10)).thenReturn("Activo");
        when(repository.bloquearActivo(4)).thenAnswer(invocation -> new RegistroActivo(4,
                asignado.get() ? "Asignado" : "Disponible", null));
        when(repository.bloquearAsignaciones(4)).thenAnswer(invocation -> asignado.get()
                ? List.of(new AsignacionLock(51, 10)) : List.of());
        when(repository.crearAsignacion(10, 4, 99)).thenAnswer(invocation -> { asignado.set(true); return 51; });
        when(repository.actualizarActivo(4, "Asignado", null)).thenReturn(1);
        try (MockedStatic<ActorActual> actor = mockStatic(ActorActual.class)) {
            actor.when(ActorActual::idFuncionario).thenReturn(99);
            service.asignar(10, new CrearAsignacionRequest(4));
            assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                    () -> service.asignar(10, new CrearAsignacionRequest(4))).getStatusCode());
        }
        org.mockito.Mockito.verify(repository, org.mockito.Mockito.times(1)).crearAsignacion(10, 4, 99);
    }

    @Test void devuelveAStockCierraLaCustodiaYRegistraUnUnicoEventoConMotivoLibre() {
        when(repository.buscarAsignacion(70)).thenReturn(new AsignacionLock(70, 10));
        when(repository.activoIdDeAsignacion(70)).thenReturn(4);
        when(repository.bloquearActivo(4)).thenReturn(new RegistroActivo(4, "Asignado", null));
        when(repository.bloquearAsignaciones(4)).thenReturn(List.of(new AsignacionLock(70, 10)));
        when(repository.cerrarAsignacion(70)).thenReturn(1);
        when(repository.actualizarActivo(4, "Disponible", null)).thenReturn(1);
        try (MockedStatic<ActorActual> actor = mockStatic(ActorActual.class)) {
            actor.when(ActorActual::idFuncionario).thenReturn(99);
            var result = service.devolverAStock(70, new DevolucionRequest("Cambio de dependencia", "STOCK", "Conservar en stock"));
            assertEquals("Disponible", result.estadoOperativo());
            verify(historial).registrarMovimiento(4, 99, 10, null, 70, "Devolucion",
                    "Devolución a stock operativo\nMotivo: Cambio de dependencia\nDestino: Stock operativo\nObservación: Conservar en stock");
            org.mockito.Mockito.verifyNoMoreInteractions(historial);
        }
    }

    @Test void rechazaInconsistenciaDeCustodiaSinEscribirHistorial() {
        when(repository.buscarAsignacion(70)).thenReturn(new AsignacionLock(70, 10));
        when(repository.activoIdDeAsignacion(70)).thenReturn(4);
        when(repository.bloquearActivo(4)).thenReturn(new RegistroActivo(4, "Disponible", null));
        when(repository.bloquearAsignaciones(4)).thenReturn(List.of());
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> service.devolverAStock(70, new DevolucionRequest("Motivo", "STOCK", null))).getStatusCode());
        verifyNoInteractions(historial);
    }

    @Test void noDevuelveAlStockUnaAsignacionConCorreccionPendiente() {
        when(repository.buscarAsignacion(70)).thenReturn(new AsignacionLock(70,10));
        when(repository.activoIdDeAsignacion(70)).thenReturn(4);
        when(repository.bloquearActivo(4)).thenReturn(new RegistroActivo(4,"Asignado",null));
        when(repository.bloquearAsignaciones(4)).thenReturn(List.of(new AsignacionLock(70,10)));
        when(repository.tieneCorreccionPendiente(70)).thenReturn(true);

        assertEquals(HttpStatus.CONFLICT,assertThrows(ResponseStatusException.class,
                ()->service.devolverAStock(70,new DevolucionRequest("Motivo","STOCK",null))).getStatusCode());

        verify(repository).tieneCorreccionPendiente(70);
        org.mockito.Mockito.verify(repository,org.mockito.Mockito.never()).cerrarAsignacion(anyInt());
        org.mockito.Mockito.verify(repository,org.mockito.Mockito.never()).actualizarActivo(anyInt(),org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.isNull());
        verifyNoInteractions(historial);
    }

    @Test void lasEscriturasSonTransaccionalesParaQueErroresDeHistorialHaganRollback() throws Exception {
        Method asignar = AsignacionService.class.getMethod("asignar", Integer.class, CrearAsignacionRequest.class);
        Method devolver = AsignacionService.class.getMethod("devolverAStock", Integer.class, DevolucionRequest.class);
        assertTrue(asignar.isAnnotationPresent(Transactional.class));
        assertTrue(devolver.isAnnotationPresent(Transactional.class));
    }

    @Test void parqueComputacionalActivaElFiltroPorRequiereDetallePcSinCambiarLaConsultaGeneral(){
        when(repository.contarVigentes("serie",true)).thenReturn(1L);
        when(repository.listarVigentes("serie",true,20,20)).thenReturn(List.of());
        var page=service.listarVigentes("serie",1,20,true);
        assertEquals(1,page.totalElementos());
        verify(repository).contarVigentes("serie",true);
        verify(repository).listarVigentes("serie",true,20,20);
    }

    @Test void unErrorAlRegistrarElHistorialMarcaRollbackDeLaAsignacion() {
        when(repository.bloquearEstadoFuncionario(10)).thenReturn("Activo");
        when(repository.bloquearActivo(4)).thenReturn(new RegistroActivo(4, "Disponible", null));
        when(repository.bloquearAsignaciones(4)).thenReturn(List.of());
        when(repository.crearAsignacion(10, 4, 99)).thenReturn(51);
        when(repository.actualizarActivo(4, "Asignado", null)).thenReturn(1);
        doThrow(new IllegalStateException("falló historial"))
                .when(historial).registrarMovimiento(4, 99, 10, null, 51, "Asignacion", "Asignación de activo al funcionario.");
        RecordingTransactionManager txManager = new RecordingTransactionManager();
        ProxyFactory proxy = new ProxyFactory(service);
        proxy.addAdvice(new TransactionInterceptor(txManager, new AnnotationTransactionAttributeSource()));
        AsignacionService transactionalService = (AsignacionService) proxy.getProxy();
        try (MockedStatic<ActorActual> actor = mockStatic(ActorActual.class)) {
            actor.when(ActorActual::idFuncionario).thenReturn(99);
            assertThrows(IllegalStateException.class,
                    () -> transactionalService.asignar(10, new CrearAsignacionRequest(4)));
        }
        assertEquals(1, txManager.rollbackCount);
    }

    private static final class RecordingTransactionManager extends AbstractPlatformTransactionManager {
        private int rollbackCount;
        @Override protected Object doGetTransaction() { return new Object(); }
        @Override protected void doBegin(Object transaction, TransactionDefinition definition) { }
        @Override protected void doCommit(DefaultTransactionStatus status) { }
        @Override protected void doRollback(DefaultTransactionStatus status) { rollbackCount++; }
    }
}
