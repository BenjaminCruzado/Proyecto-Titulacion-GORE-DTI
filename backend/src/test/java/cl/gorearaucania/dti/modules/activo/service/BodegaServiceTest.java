package cl.gorearaucania.dti.modules.activo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.BajaActivoRequest;
import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.ObservacionRequest;
import cl.gorearaucania.dti.modules.activo.repository.BodegaRepository;
import cl.gorearaucania.dti.modules.activo.repository.BodegaRepository.ActivoLock;
import cl.gorearaucania.dti.modules.activo.repository.BodegaRepository.ActivoRow;
import cl.gorearaucania.dti.modules.activo.repository.BodegaRepository.AsignacionVigente;
import cl.gorearaucania.dti.security.ActorActual;
import java.time.LocalDate;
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
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class BodegaServiceTest {
    @Mock private BodegaRepository repository;
    @Mock private HistorialActivoService historialService;
    private BodegaService service;

    @BeforeEach void setUp() { service = new BodegaService(repository, historialService); }

    @Test
    void ingresoAsignaLaBodegaYDejaElMotivoEnLaObservacionDelEvento() {
        when(repository.existeBodega(1)).thenReturn(true);
        when(repository.bloquear(5)).thenReturn(new ActivoLock("Disponible", null));
        when(repository.bloquearAsignacionesVigentes(5)).thenReturn(java.util.List.of());
        when(repository.obtener(5)).thenReturn(activo(5, "En Bodega", 1));
        try (MockedStatic<ActorActual> actor = mockStatic(ActorActual.class)) {
            actor.when(ActorActual::idFuncionario).thenReturn(22);

            service.ingresar(new cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.IngresoBodegaRequest(
                    5, 1, "Recepción de equipo", "Equipo con falla reportada"));

            verify(repository).actualizarEstadoUbicacion(5, "En Bodega", 1);
            verify(historialService).registrarMovimiento(5, 22, null, 1, null, "Ingreso_Bodega",
                    "Ingreso a Bodega desde stock operativo\nMotivo: Recepción de equipo\nObservación: Equipo con falla reportada");
        }
    }

    @Test
    void ingresoDesdeAsignacionCierraCustodiaYRegistraUnSoloEventoAsociadoAlFuncionario() {
        when(repository.existeBodega(2)).thenReturn(true);
        when(repository.bloquear(8)).thenReturn(new ActivoLock("Asignado", null));
        when(repository.bloquearAsignacionesVigentes(8)).thenReturn(java.util.List.of(new AsignacionVigente(70, 35, "Ana Pérez")));
        when(repository.marcarAsignacionDevuelta(70)).thenReturn(1);
        when(repository.obtener(8)).thenReturn(activo(8, "En Bodega", 2));
        try (MockedStatic<ActorActual> actor = mockStatic(ActorActual.class)) {
            actor.when(ActorActual::idFuncionario).thenReturn(22);

            service.ingresar(new cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.IngresoBodegaRequest(
                    8, 2, "Falla reportada", "Retiro de la oficina del funcionario"));

            verify(repository).marcarAsignacionDevuelta(70);
            verify(repository).actualizarEstadoUbicacion(8, "En Bodega", 2);
            verify(historialService).registrarMovimiento(8, 22, 35, 2, 70, "Ingreso_Bodega",
                    "Devolución a Bodega desde asignación vigente\nFuncionario: Ana Pérez\nMotivo: Falla reportada\nObservación: Retiro de la oficina del funcionario");
            org.mockito.Mockito.verifyNoMoreInteractions(historialService);
        }
    }

    @Test
    void ingresoRechazaActivoDisponibleConAsignacionVigenteSinModificarDatos() {
        when(repository.existeBodega(1)).thenReturn(true);
        when(repository.bloquear(5)).thenReturn(new ActivoLock("Disponible", null));
        when(repository.bloquearAsignacionesVigentes(5)).thenReturn(java.util.List.of(new AsignacionVigente(70, 35, "Ana Pérez")));

        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> service.ingresar(new cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.IngresoBodegaRequest(
                        5, 1, "Motivo", "Observación"))).getStatusCode());

        verifyNoInteractions(historialService);
        org.mockito.Mockito.verify(repository, org.mockito.Mockito.never()).marcarAsignacionDevuelta(org.mockito.ArgumentMatchers.anyInt());
        org.mockito.Mockito.verify(repository, org.mockito.Mockito.never()).actualizarEstadoUbicacion(
                org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void ingresoRechazaActivoAsignadoSinAsignacionVigente() {
        when(repository.existeBodega(1)).thenReturn(true);
        when(repository.bloquear(5)).thenReturn(new ActivoLock("Asignado", null));
        when(repository.bloquearAsignacionesVigentes(5)).thenReturn(java.util.List.of());

        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> service.ingresar(new cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.IngresoBodegaRequest(
                        5, 1, "Motivo", "Observación"))).getStatusCode());
        verifyNoInteractions(historialService);
        org.mockito.Mockito.verify(repository, org.mockito.Mockito.never()).actualizarEstadoUbicacion(
                org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void ingresoRechazaMasDeUnaAsignacionVigenteSinModificarDatos() {
        when(repository.existeBodega(1)).thenReturn(true);
        when(repository.bloquear(5)).thenReturn(new ActivoLock("Asignado", null));
        when(repository.bloquearAsignacionesVigentes(5)).thenReturn(java.util.List.of(
                new AsignacionVigente(70, 35, "Ana Pérez"), new AsignacionVigente(71, 36, "Luis Soto")));

        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> service.ingresar(new cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.IngresoBodegaRequest(
                        5, 1, "Motivo", "Observación"))).getStatusCode());
        verifyNoInteractions(historialService);
        org.mockito.Mockito.verify(repository, org.mockito.Mockito.never()).marcarAsignacionDevuelta(org.mockito.ArgumentMatchers.anyInt());
        org.mockito.Mockito.verify(repository, org.mockito.Mockito.never()).actualizarEstadoUbicacion(
                org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void ingresoRechazaActivoEnMantencion() {
        when(repository.existeBodega(1)).thenReturn(true);
        when(repository.bloquear(6)).thenReturn(new ActivoLock("En Mantención", null));
        when(repository.bloquearAsignacionesVigentes(6)).thenReturn(java.util.List.of());

        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> service.ingresar(new cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.IngresoBodegaRequest(
                        6, 1, "Motivo", "Observación"))).getStatusCode());
        verifyNoInteractions(historialService);
        org.mockito.Mockito.verify(repository, org.mockito.Mockito.never()).actualizarEstadoUbicacion(
                org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void errorAlRegistrarHistorialSolicitaRollbackDeLaTransaccionCompleta() {
        when(repository.existeBodega(1)).thenReturn(true);
        when(repository.bloquear(5)).thenReturn(new ActivoLock("Disponible", null));
        when(repository.bloquearAsignacionesVigentes(5)).thenReturn(java.util.List.of());
        org.mockito.Mockito.doThrow(new IllegalStateException("falló el insert del historial"))
                .when(historialService).registrarMovimiento(5, 22, null, 1, null, "Ingreso_Bodega",
                        "Ingreso a Bodega desde stock operativo\nMotivo: Motivo\nObservación: Observación");
        RecordingTransactionManager transactionManager = new RecordingTransactionManager();
        ProxyFactory proxyFactory = new ProxyFactory(service);
        proxyFactory.addAdvice(new TransactionInterceptor(transactionManager,
                new AnnotationTransactionAttributeSource()));
        BodegaService transactionalService = (BodegaService) proxyFactory.getProxy();

        try (MockedStatic<ActorActual> actor = mockStatic(ActorActual.class)) {
            actor.when(ActorActual::idFuncionario).thenReturn(22);
            assertThrows(IllegalStateException.class, () -> transactionalService.ingresar(
                    new cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.IngresoBodegaRequest(
                            5, 1, "Motivo", "Observación")));
        }

        assertEquals(1, transactionManager.rollbackCount);
        org.mockito.Mockito.verify(repository).actualizarEstadoUbicacion(5, "En Bodega", 1);
    }

    @Test
    void trasladoConservaEstadoYRegistraOrigenYDestinoEnLaObservacion() {
        when(repository.bloquear(4)).thenReturn(new ActivoLock("En Bodega", 2));
        when(repository.tieneAsignacionVigente(4)).thenReturn(false);
        when(repository.existeBodega(1)).thenReturn(true);
        when(repository.listarUbicaciones()).thenReturn(java.util.List.of(
                new cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.UbicacionDto(1, "Bodega DTI", null),
                new cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.UbicacionDto(2, "Bodega Maquehue", null)));
        when(repository.obtener(4)).thenReturn(activo(4, "En Bodega", 1));
        try (MockedStatic<ActorActual> actor = mockStatic(ActorActual.class)) {
            actor.when(ActorActual::idFuncionario).thenReturn(22);

            service.trasladar(4, new cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.TrasladoBodegaRequest(
                    1, "Ordenamiento", "Equipo trasladado a DTI"));

            verify(repository).actualizarEstadoUbicacion(4, "En Bodega", 1);
            verify(historialService).registrarMovimiento(4, 22, 1, "Traslado_Bodega",
                    "Origen: Bodega Maquehue\nDestino: Bodega DTI\nMotivo: Ordenamiento\nObservación: Equipo trasladado a DTI");
        }
    }

    @Test
    void inicioDeReparacionConservaLaUbicacionFisica() {
        when(repository.bloquear(6)).thenReturn(new ActivoLock("En Bodega", 1));
        when(repository.tieneAsignacionVigente(6)).thenReturn(false);
        when(repository.obtener(6)).thenReturn(activo(6, "En Mantención", 1));
        try (MockedStatic<ActorActual> actor = mockStatic(ActorActual.class)) {
            actor.when(ActorActual::idFuncionario).thenReturn(22);

            service.iniciarReparacion(6, new ObservacionRequest("No inicia"));

            verify(repository).actualizarEstadoUbicacion(6, "En Mantención", 1);
            verifyNoInteractions(historialService);
        }
    }

    @Test
    void cierreDeReparacionConservaLaBodegaYNoSacaElActivoAStock() {
        when(repository.bloquear(6)).thenReturn(new ActivoLock("En Mantención", 1));
        when(repository.obtener(6)).thenReturn(activo(6, "Disponible", 1));
        try (MockedStatic<ActorActual> actor = mockStatic(ActorActual.class)) {
            actor.when(ActorActual::idFuncionario).thenReturn(22);

            var result = service.finalizarReparacion(6, new ObservacionRequest("Equipo probado"));

            assertEquals("Disponible", result.estadoOperativo());
            assertEquals(1, result.idBodega());
            verify(repository).actualizarEstadoUbicacion(6, "Disponible", 1);
            verifyNoInteractions(historialService);
        }
    }

    @Test
    void salidaStockLimpiaUbicacionYRegistraElMovimientoCorrespondiente() {
        when(repository.bloquear(4)).thenReturn(new ActivoLock("En Bodega", 2));
        when(repository.tieneAsignacionVigente(4)).thenReturn(false);
        when(repository.listarUbicaciones()).thenReturn(java.util.List.of(
                new cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.UbicacionDto(2, "Bodega Maquehue", null)));
        when(repository.obtener(4)).thenReturn(activo(4, "Disponible", null));
        try (MockedStatic<ActorActual> actor = mockStatic(ActorActual.class)) {
            actor.when(ActorActual::idFuncionario).thenReturn(22);

            var result = service.salidaStock(4, new ObservacionRequest("Revisado y operativo"));

            assertEquals("Operativo", result.etiquetaEstado());
            assertEquals(null, result.idBodega());
            verify(repository).actualizarEstadoUbicacion(4, "Disponible", null);
            verify(historialService).registrarMovimiento(4, 22, 2, "Salida_Stock",
                    "Origen: Bodega Maquehue\nDestino: Stock operativo\nObservación: Revisado y operativo");
        }
    }

    @Test
    void salidaStockRequiereObservacionYNoModificaElActivoCuandoEstaVacia() {
        when(repository.bloquear(4)).thenReturn(new ActivoLock("En Bodega", 2));
        when(repository.tieneAsignacionVigente(4)).thenReturn(false);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.salidaStock(4, new cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.SalidaStockRequest("  ", false)));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verify(repository, org.mockito.Mockito.never()).actualizarEstadoUbicacion(
                org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any());
        verifyNoInteractions(historialService);
    }

    @Test
    void bajaGuardaResolucionYUnSoloEventoConMotivoDestinoYComentario() {
        when(repository.bloquear(7)).thenReturn(new ActivoLock("En Bodega", 1));
        when(repository.tieneAsignacionVigente(7)).thenReturn(false);
        when(repository.obtener(7)).thenReturn(activo(7, "Dado de Baja", null));
        var request = new BajaActivoRequest("Obsolescencia", "RES-2026-10", LocalDate.of(2026, 11, 2),
                "Reciclaje", "Equipo sin reparación posible");
        try (MockedStatic<ActorActual> actor = mockStatic(ActorActual.class)) {
            actor.when(ActorActual::idFuncionario).thenReturn(22);

            var result = service.darDeBaja(7, request);

            assertEquals("Dado de Baja", result.estadoOperativo());
            assertEquals(null, result.idBodega());
            verify(repository).registrarResolucionBaja(7, "RES-2026-10", LocalDate.of(2026, 11, 2));
            verify(historialService).registrarMovimiento(7, 22, 1, "Baja",
                    "Motivo formal: Obsolescencia\nDestino: Reciclaje\nResolución: RES-2026-10\nFecha de resolución: 2026-11-02\nObservación: Equipo sin reparación posible");
        }
    }

    @Test
    void bajaPermiteNumeroDeResolucionOpcionalYConservaLaFecha() {
        when(repository.bloquear(9)).thenReturn(new ActivoLock("En Bodega", 1));
        when(repository.tieneAsignacionVigente(9)).thenReturn(false);
        when(repository.obtener(9)).thenReturn(activo(9, "Dado de Baja", null));
        var fecha = LocalDate.of(2026, 12, 18);

        try (MockedStatic<ActorActual> actor = mockStatic(ActorActual.class)) {
            actor.when(ActorActual::idFuncionario).thenReturn(22);
            service.darDeBaja(9, new BajaActivoRequest("Obsolescencia", "  ", fecha, null, null));
        }

        verify(repository).registrarResolucionBaja(9, null, fecha);
        verify(historialService).registrarMovimiento(9, 22, 1, "Baja",
                "Motivo formal: Obsolescencia\nFecha de resolución: 2026-12-18");
    }

    @Test
    void noPermiteEnviarAStockUnActivoEnReparacion() {
        when(repository.bloquear(6)).thenReturn(new ActivoLock("En Mantención", 1));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.salidaStock(6, new ObservacionRequest("Listo")));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verifyNoInteractions(historialService);
    }

    private static ActivoRow activo(int id, String estado, Integer bodega) {
        return new ActivoRow(id, "INV-" + id, "Notebook", true, "Principal", "Dell", "Modelo", "SER-" + id,
                estado, LocalDate.of(2025, 1, 1), bodega, bodega == null ? null : "Bodega", null, null,
                null, null, null, null, null, null, null, null, false, null);
    }

    private static final class RecordingTransactionManager extends AbstractPlatformTransactionManager {
        private int rollbackCount;

        @Override protected Object doGetTransaction() { return new Object(); }
        @Override protected void doBegin(Object transaction, TransactionDefinition definition) { }
        @Override protected void doCommit(DefaultTransactionStatus status) { }
        @Override protected void doRollback(DefaultTransactionStatus status) { rollbackCount++; }
    }
}
