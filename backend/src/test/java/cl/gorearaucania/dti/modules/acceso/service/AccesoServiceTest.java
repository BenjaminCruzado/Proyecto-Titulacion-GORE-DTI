package cl.gorearaucania.dti.modules.acceso.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.ActualizarAccesosRequest;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.CambioSolicitadoDto;
import cl.gorearaucania.dti.modules.acceso.repository.AccesoRepository;
import cl.gorearaucania.dti.modules.acceso.repository.AccesoRepository.AccesoActualRow;
import cl.gorearaucania.dti.modules.acceso.repository.AccesoRepository.AuditoriaInsertada;
import cl.gorearaucania.dti.modules.acceso.repository.AccesoRepository.HistorialRawRow;
import cl.gorearaucania.dti.modules.acceso.repository.AccesoRepository.SistemaAccesoRow;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class AccesoServiceTest {
    private static final int FUNCIONARIO_ID = 42;
    private static final int RESPONSABLE_ID = 7;
    @Mock private AccesoRepository repository;
    private AccesoService service;

    @BeforeEach
    void setUp() { service = new AccesoService(repository); }

    @Test
    void agrupaRecursosDirectosYSubgruposSinInventarNivelParaSubgrupoNulo() {
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.listarSistemas(FUNCIONARIO_ID, false)).thenReturn(List.of(
                sistema(1, "Grupo Z", null, "Portal directo", "Activo", "Habilitado"),
                sistema(2, "Grupo Z", "Operaciones", "Recurso de subgrupo", "Activo", "Habilitado")));

        var result = service.obtenerAccesos(FUNCIONARIO_ID, false);

        assertEquals(1, result.grupos().size());
        assertEquals("Portal directo", result.grupos().getFirst().sistemas().getFirst().nombre());
        assertEquals("Operaciones", result.grupos().getFirst().subgrupos().getFirst().nombre());
    }

    @Test
    void alHabilitarPorPrimeraVezInsertaAccesoYUnEventoConElResponsableResueltoPorRut() throws Exception {
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.listarSistemas(FUNCIONARIO_ID, true)).thenReturn(List.of(
                sistema(5, "Grupo", null, "Sistema", "Activo", "Deshabilitado")));
        when(repository.obtenerAccesos(FUNCIONARIO_ID, List.of(5))).thenReturn(Map.of());
        when(repository.resolverFuncionarioTecnico("20354384-1")).thenReturn(RESPONSABLE_ID);
        when(repository.crear(FUNCIONARIO_ID, 5, RESPONSABLE_ID, "Habilitado")).thenReturn(1);
        when(repository.insertarAuditoria(eq(FUNCIONARIO_ID), eq(RESPONSABLE_ID), any()))
                .thenReturn(new AuditoriaInsertada(99, OffsetDateTime.parse("2026-11-04T12:00:00-03:00")));

        var result = service.actualizar(FUNCIONARIO_ID, request(5, "Deshabilitado", "Habilitado"));

        verify(repository).crear(FUNCIONARIO_ID, 5, RESPONSABLE_ID, "Habilitado");
        verify(repository).resolverFuncionarioTecnico("20354384-1");
        ArgumentCaptor<String> jsonCaptor = ArgumentCaptor.forClass(String.class);
        verify(repository).insertarAuditoria(eq(FUNCIONARIO_ID), eq(RESPONSABLE_ID), jsonCaptor.capture());
        JsonNode json = new ObjectMapper().readTree(jsonCaptor.getValue());
        assertEquals("ActualizacionAccesos", json.path("tipo").asText());
        assertEquals(5, json.path("cambios").get(0).path("idSistema").asInt());
        assertEquals("Deshabilitado", json.path("cambios").get(0).path("estadoAnterior").asText());
        assertEquals("Habilitado", json.path("cambios").get(0).path("estadoNuevo").asText());
        assertEquals(99, result.idAuditoria());
    }

    @Test
    void alActualizarAccesoExistenteActualizaEstadoYResponsable() {
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.listarSistemas(FUNCIONARIO_ID, true)).thenReturn(List.of(
                sistema(8, "Grupo", "Subgrupo", "Sistema", "Activo", "Habilitado")));
        when(repository.obtenerAccesos(FUNCIONARIO_ID, List.of(8)))
                .thenReturn(Map.of(8, new AccesoActualRow(123, "Habilitado")));
        when(repository.resolverFuncionarioTecnico("20354384-1")).thenReturn(RESPONSABLE_ID);
        when(repository.actualizar(123, RESPONSABLE_ID, "Deshabilitado")).thenReturn(1);
        when(repository.insertarAuditoria(eq(FUNCIONARIO_ID), eq(RESPONSABLE_ID), any()))
                .thenReturn(new AuditoriaInsertada(100, OffsetDateTime.now()));

        service.actualizar(FUNCIONARIO_ID, request(8, "Habilitado", "Deshabilitado"));

        verify(repository).actualizar(123, RESPONSABLE_ID, "Deshabilitado");
        verify(repository, never()).crear(any(), any(), any(), any());
        verify(repository).insertarAuditoria(eq(FUNCIONARIO_ID), eq(RESPONSABLE_ID), any());
    }

    @Test
    void rechazaCambiosSobreSistemasInactivosSinEscribir() {
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.listarSistemas(FUNCIONARIO_ID, true)).thenReturn(List.of(
                sistema(10, "Grupo", null, "Archivado", "Inactivo", "Deshabilitado")));
        when(repository.obtenerAccesos(FUNCIONARIO_ID, List.of(10))).thenReturn(Map.of());

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.actualizar(FUNCIONARIO_ID, request(10, "Deshabilitado", "Habilitado")));

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(repository, never()).resolverFuncionarioTecnico(any());
        verify(repository, never()).crear(any(), any(), any(), any());
        verify(repository, never()).insertarAuditoria(any(), any(), any());
    }

    @Test
    void traduceConflictoDeUnicidadA409YNoInsertaAuditoria() {
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.listarSistemas(FUNCIONARIO_ID, true)).thenReturn(List.of(
                sistema(11, "Grupo", null, "Sistema", "Activo", "Deshabilitado")));
        when(repository.obtenerAccesos(FUNCIONARIO_ID, List.of(11))).thenReturn(Map.of());
        when(repository.resolverFuncionarioTecnico("20354384-1")).thenReturn(RESPONSABLE_ID);
        when(repository.crear(FUNCIONARIO_ID, 11, RESPONSABLE_ID, "Habilitado"))
                .thenThrow(new DuplicateKeyException("uq_acceso_funcionario_sistema"));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.actualizar(FUNCIONARIO_ID, request(11, "Deshabilitado", "Habilitado")));

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(repository, never()).insertarAuditoria(any(), any(), any());
    }

    @Test
    void siNoExisteElResponsableNoPersisteAccesoNiAuditoria() {
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.listarSistemas(FUNCIONARIO_ID, true)).thenReturn(List.of(
                sistema(12, "Grupo", null, "Sistema", "Activo", "Deshabilitado")));
        when(repository.obtenerAccesos(FUNCIONARIO_ID, List.of(12))).thenReturn(Map.of());
        when(repository.resolverFuncionarioTecnico("20354384-1")).thenReturn(null);

        assertThrows(ResponseStatusException.class,
                () -> service.actualizar(FUNCIONARIO_ID, request(12, "Deshabilitado", "Habilitado")));

        verify(repository, never()).crear(any(), any(), any(), any());
        verify(repository, never()).insertarAuditoria(any(), any(), any());
    }

    @Test
    void historialDeserializaCambiosPorEventoYUsaPaginacion() {
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.contarEventosHistorial(FUNCIONARIO_ID)).thenReturn(1L);
        when(repository.buscarNombresSistemas(List.of())).thenReturn(Map.of());
        when(repository.listarHistorial(FUNCIONARIO_ID, 10, 0)).thenReturn(List.of(new HistorialRawRow(
                21, OffsetDateTime.parse("2026-11-04T12:00:00-03:00"), RESPONSABLE_ID, "Vanesa Adriazola",
                "Edicion_Directa", null, null,
                "{\"tipo\":\"ActualizacionAccesos\",\"cambios\":[{\"idSistema\":6,\"nombreSistema\":\"Portal\",\"estadoAnterior\":\"Deshabilitado\",\"estadoNuevo\":\"Habilitado\"}]}", "[]")));

        var result = service.historial(FUNCIONARIO_ID, 0, 10);

        assertEquals(1, result.totalElementos());
        assertEquals(1, result.contenido().size());
        assertEquals("EDICION_DIRECTA", result.contenido().getFirst().tipoEvento());
        assertEquals("Portal", result.contenido().getFirst().cambios().getFirst().nombreSistema());
        assertEquals("Habilitado", result.contenido().getFirst().cambios().getFirst().estadoNuevo());
    }

    @Test
    void historialDeserializaAprobacionConSolicitudSistemasPerfilesPermisosYGruposAunqueNoExistaEnCatalogo() {
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.contarEventosHistorial(FUNCIONARIO_ID)).thenReturn(1L);
        when(repository.buscarNombresSistemas(List.of(9))).thenReturn(Map.of(9, "Perfil V°B° Estados de Pagos"));
        when(repository.listarHistorial(FUNCIONARIO_ID, 10, 0)).thenReturn(List.of(new HistorialRawRow(
                22, OffsetDateTime.parse("2026-11-05T12:00:00-03:00"), RESPONSABLE_ID, "Vanesa Adriazola",
                "Aprobacion_Habilitacion", "ACC-20261109-0002", "Habilitacion",
                "{\"codigoSolicitud\":\"ACC-20261109-0002\",\"accesos\":[{\"idSistema\":9,\"codigoCatalogo\":\"MET-001\",\"permisoCarpeta\":\"LECTURA\",\"observaciones\":\"Perfiles habilitados: Perfil Contabilidad; Perfil Tesorería\"}],\"gruposCorreoIds\":[77]}",
                "[{\"idGrupoCorreo\":77,\"nombre\":null,\"correo\":null}]")));

        var evento = service.historial(FUNCIONARIO_ID, 0, 10).contenido().getFirst();

        assertEquals("APROBACION_SOLICITUD", evento.tipoEvento());
        assertEquals("ACC-20261109-0002", evento.codigoSolicitud());
        assertEquals("Habilitacion", evento.tipoSolicitud());
        assertEquals("MET-001", evento.sistemasAprobados().getFirst().codigoCatalogo());
        assertEquals("Perfil V°B° Estados de Pagos", evento.sistemasAprobados().getFirst().nombreSistema());
        assertEquals(List.of("Perfil Contabilidad", "Perfil Tesorería"),
                evento.sistemasAprobados().getFirst().perfilesHabilitados());
        assertEquals("LECTURA", evento.sistemasAprobados().getFirst().permisoCarpeta());
        assertEquals(77, evento.gruposCorreo().getFirst().idGrupoCorreo());
        assertEquals(null, evento.gruposCorreo().getFirst().correo());
        assertEquals(0, evento.cambios().size());
    }

    private static ActualizarAccesosRequest request(int id, String anterior, String nuevo) {
        return new ActualizarAccesosRequest(List.of(new CambioSolicitadoDto(id, anterior, nuevo)));
    }

    private static SistemaAccesoRow sistema(int id, String grupo, String subgrupo, String nombre,
                                            String estadoSistema, String estadoAcceso) {
        return new SistemaAccesoRow(id, "CAT-" + id, grupo, subgrupo, nombre, null, estadoSistema, estadoAcceso);
    }
}
