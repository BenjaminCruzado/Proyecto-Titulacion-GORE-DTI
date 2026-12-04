package cl.gorearaucania.dti.modules.solicitud.service;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import cl.gorearaucania.dti.modules.solicitud.dto.RecepcionSolicitudFichaRequest;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudFichaRepository;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SolicitudFichaServiceTest {
    @Mock private SolicitudFichaRepository repository;
    @InjectMocks private SolicitudFichaService service;

    @Test
    void enviaTipoCanonicoAlRepositorioAntesDeInsertar() throws Exception {
        when(repository.insertarSiNoExiste(anyString(), anyString(), anyString())).thenReturn(Optional.of(
                new SolicitudFichaRepository.SolicitudPersistida(1, "JANIS-1", "Habilitacion", "Recibida",
                        OffsetDateTime.parse("2026-11-04T10:00:00Z"))));
        var request = new RecepcionSolicitudFichaRequest(
                "JANIS-1", " HABILITACIÓN ", tools.jackson.databind.json.JsonMapper.builder().build()
                        .readTree("{\"dato\":1}"));

        service.recibir(request);

        verify(repository).insertarSiNoExiste("JANIS-1", "Habilitacion", "{\"dato\":1}");
    }

    @Test
    void consultaTodosLosTiposCuandoNoSeIndicaFiltro() {
        when(repository.contarSolicitudes(null, null)).thenReturn(1L);
        when(repository.listarSolicitudes(null, null, 20, 0)).thenReturn(List.of(
                new SolicitudFichaRepository.SolicitudResumenRow(5, "JANIS-5", "Deshabilitacion",
                        null, null, "Pendiente", OffsetDateTime.parse("2026-11-04T10:00:00Z"))));
        var consulta = new SolicitudFichaService(repository, tools.jackson.databind.json.JsonMapper.builder().build());

        var page = consulta.listar(null, null, 0, 20);

        assertEquals("Deshabilitacion", page.contenido().getFirst().tipoSolicitud());
        verify(repository).contarSolicitudes(null, null);
    }

    @Test
    void normalizaFiltroYRechazaTipoDesconocido() {
        when(repository.contarSolicitudes("ana", "Modificacion")).thenReturn(0L);
        when(repository.listarSolicitudes("ana", "Modificacion", 10, 20)).thenReturn(List.of());
        var consulta = new SolicitudFichaService(repository, tools.jackson.databind.json.JsonMapper.builder().build());
        consulta.listar(" ana ", "MODIFICACIÓN", 2, 10);
        verify(repository).contarSolicitudes("ana", "Modificacion");
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> consulta.listar(null, "Otro", 0, 20));
    }

    @Test
    void detalleDeserializaElJsonOriginalSinProyectarlo() {
        String original = "{\"usuario\":{\"rut\":\"11-1\"},\"camposExtra\":[1,2]}";
        when(repository.buscarPorId(7)).thenReturn(Optional.of(new SolicitudFichaRepository.SolicitudDetalleRow(
                7, "JANIS-7", "Habilitacion", "Pendiente", OffsetDateTime.parse("2026-11-04T10:00:00Z"), original)));
        var consulta = new SolicitudFichaService(repository, tools.jackson.databind.json.JsonMapper.builder().build());

        var detalle = consulta.obtener(7);

        assertEquals("11-1", detalle.datosJsonRecibidos().get("usuario").get("rut").asString());
        assertEquals(2, detalle.datosJsonRecibidos().get("camposExtra").size());
    }

    @Test
    void detalleProcesadaIncluyeSnapshotHistoricoSinConsultarFuncionarioActual() {
        String original = "{\"usuario\":{\"rut\":\"11-1\"}}";
        when(repository.buscarPorId(9)).thenReturn(Optional.of(new SolicitudFichaRepository.SolicitudDetalleRow(
                9, "JANIS-9", "Habilitacion", "Procesada", OffsetDateTime.parse("2026-11-04T10:00:00Z"), original)));
        when(repository.buscarSnapshotAprobacion(9)).thenReturn(Optional.of(
                new SolicitudFichaRepository.SnapshotAprobacionRow(
                        "{\"snapshotVersion\":1,\"funcionario\":{\"cargo\":\"Analista\"}}",
                        21, "Técnico Histórico", OffsetDateTime.parse("2026-11-04T10:15:00Z"))));
        var consulta = new SolicitudFichaService(repository, tools.jackson.databind.json.JsonMapper.builder().build());

        var detalle = consulta.obtener(9);

        assertEquals("11-1", detalle.datosJsonRecibidos().get("usuario").get("rut").asString());
        assertEquals("Analista", detalle.resultadoProcesado().get("funcionario").get("cargo").asString());
        assertEquals(21, detalle.aprobacion().idFuncionarioResponsable());
        assertEquals("Técnico Histórico", detalle.aprobacion().nombreResponsable());
        assertEquals(OffsetDateTime.parse("2026-11-04T10:15:00Z"), detalle.aprobacion().fechaProcesamiento());
        verify(repository).buscarSnapshotAprobacion(9);
    }

    @Test
    void detalleProcesadaIncluyeMetadatosDeAprobacionNuevaDesdeAuditoria() {
        when(repository.buscarPorId(11)).thenReturn(Optional.of(new SolicitudFichaRepository.SolicitudDetalleRow(
                11, "JANIS-11", "Habilitacion", "Procesada", OffsetDateTime.parse("2026-12-04T10:00:00Z"), "{}")));
        when(repository.buscarSnapshotAprobacion(11)).thenReturn(Optional.of(
                new SolicitudFichaRepository.SnapshotAprobacionRow(
                        "{\"snapshotVersion\":2,\"funcionario\":{\"cargo\":\"Profesional\"}}",
                        22, "Técnica Actual", OffsetDateTime.parse("2026-12-04T10:05:00Z"))));
        var consulta = new SolicitudFichaService(repository, tools.jackson.databind.json.JsonMapper.builder().build());

        var detalle = consulta.obtener(11);

        assertEquals(2, detalle.resultadoProcesado().get("snapshotVersion").asInt());
        assertEquals("Técnica Actual", detalle.aprobacion().nombreResponsable());
        assertEquals(OffsetDateTime.parse("2026-12-04T10:05:00Z"), detalle.aprobacion().fechaProcesamiento());
    }

    @Test
    void detalleDeshabilitacionProcesadaExponeResponsableYFechaDesdeAuditoria() {
        when(repository.buscarPorId(12)).thenReturn(Optional.of(new SolicitudFichaRepository.SolicitudDetalleRow(
                12, "DESHAB-12", "Deshabilitacion", "Procesada", OffsetDateTime.parse("2026-12-04T10:00:00Z"), "{}")));
        when(repository.buscarSnapshotDeshabilitacion(12)).thenReturn(Optional.of("{\"resultado\":\"desactivado\"}"));
        when(repository.buscarSnapshotAprobacion(12)).thenReturn(Optional.of(
                new SolicitudFichaRepository.SnapshotAprobacionRow(
                        "{}", 23, "Responsable de Deshabilitación", OffsetDateTime.parse("2026-12-04T10:12:00Z"))));
        var consulta = new SolicitudFichaService(repository, tools.jackson.databind.json.JsonMapper.builder().build());

        var detalle = consulta.obtener(12);

        assertEquals("desactivado", detalle.resultadoProcesado().get("resultado").asString());
        assertEquals(23, detalle.aprobacion().idFuncionarioResponsable());
        assertEquals("Responsable de Deshabilitación", detalle.aprobacion().nombreResponsable());
        assertEquals(OffsetDateTime.parse("2026-12-04T10:12:00Z"), detalle.aprobacion().fechaProcesamiento());
    }

    @Test
    void detallesSinProcesarNoSolicitanSnapshotDeAuditoria() {
        when(repository.buscarPorId(10)).thenReturn(Optional.of(new SolicitudFichaRepository.SolicitudDetalleRow(
                10, "JANIS-10", "Modificacion", "Pendiente", OffsetDateTime.parse("2026-11-04T10:00:00Z"), "{}")));
        var consulta = new SolicitudFichaService(repository, tools.jackson.databind.json.JsonMapper.builder().build());

        var detalle = consulta.obtener(10);

        org.junit.jupiter.api.Assertions.assertNull(detalle.resultadoProcesado());
        org.mockito.Mockito.verify(repository, org.mockito.Mockito.never()).buscarSnapshotAprobacion(10);
    }
}
