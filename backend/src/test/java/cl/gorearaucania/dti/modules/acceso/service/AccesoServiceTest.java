package cl.gorearaucania.dti.modules.acceso.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.ActualizarAccesosRequest;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.CambioSolicitadoDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.CambioPerfilesDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.CambioPermisoCarpetaDto;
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
    void setUp() {
        var p = new cl.gorearaucania.dti.security.FuncionarioPrincipal(RESPONSABLE_ID, "actor@gore.cl", "Actor", "PersonalDTI", "hash");
        var context = org.springframework.security.core.context.SecurityContextHolder.createEmptyContext();
        context.setAuthentication(org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated(p, null, p.getAuthorities()));
        org.springframework.security.core.context.SecurityContextHolder.setContext(context);
        lenient().when(repository.bloquearEstadoFuncionario(FUNCIONARIO_ID)).thenReturn("Activo");
        service = new AccesoService(repository);
    }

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
    void dtoDeAccesosExponeComoCarpetaUnRecursoSinFilaNiPermiso() {
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.listarSistemas(FUNCIONARIO_ID, true)).thenReturn(List.of(
                new SistemaAccesoRow(null, 41, "RESOURCE-41", "Carpetas compartidas en Drive", null,
                        "Comunicaciones", null, "Activo", "Deshabilitado", null, null, true)));

        var result = service.obtenerAccesos(FUNCIONARIO_ID, true);

        var carpeta = result.grupos().stream().flatMap(grupo -> grupo.sistemas().stream()).findFirst().orElseThrow();
        assertEquals(null, carpeta.idAcceso());
        assertEquals(null, carpeta.permisoCarpeta());
        assertTrue(carpeta.esCarpetaCompartida());
    }

    @Test
    void catalogoCompletoUsaLaConsultaDeEdicionYConservaClasificacionYJerarquia() {
        when(repository.listarSistemas(null, true)).thenReturn(List.of(
                new SistemaAccesoRow(null, 41, "FOL-001", "Carpetas compartidas en Drive", "Comunicaciones",
                        "Carpeta", null, "Activo", "Deshabilitado", null, null, true),
                new SistemaAccesoRow(null, 42, "APP-002", "Otras plataformas institucionales", null,
                        "DocDigital", null, "Activo", "Deshabilitado", null, null, false)));

        var result = service.obtenerCatalogoCompleto();

        verify(repository).listarSistemas(null, true);
        assertEquals(List.of("Otras plataformas institucionales", "Carpetas compartidas en Drive"),
                result.grupos().stream().map(grupo -> grupo.nombre()).toList());
        var carpeta = result.grupos().stream().flatMap(grupo -> java.util.stream.Stream.concat(
                        grupo.sistemas().stream(), grupo.subgrupos().stream().flatMap(subgrupo -> subgrupo.sistemas().stream())))
                .filter(sistema -> sistema.codigoCatalogo().equals("FOL-001")).findFirst().orElseThrow();
        assertTrue(carpeta.esCarpetaCompartida());
    }

    @Test
    void ordenaLosGruposConLaPrioridadDtiYEntregaPerfilesYPermiso() {
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.listarSistemas(FUNCIONARIO_ID, false)).thenReturn(List.of(
                new SistemaAccesoRow(102, "APP-006", "Otras plataformas institucionales", null,
                        "SISREC", null, "Activo", "Habilitado", "Perfiles habilitados: Administrador", null),
                new SistemaAccesoRow(10, "FOL-001", "Accesos generales", null,
                        "Carpeta", null, "Activo", "Habilitado", null, "LECTURA Y ESCRITURA"),
                sistema(20, "Plataformas institucionales", null, "Portal", "Activo", "Habilitado"),
                sistema(30, "Methasys", null, "Módulo", "Activo", "Habilitado"),
                sistema(40, "Intranet institucional", null, "Intranet", "Activo", "Habilitado"),
                new SistemaAccesoRow(98, "APP-002", "Otras plataformas institucionales", null,
                        "DocDigital", null, "Activo", "Habilitado", "Perfiles habilitados: Oficina de Partes", null)));

        var result = service.obtenerAccesos(FUNCIONARIO_ID, false);

        assertEquals(List.of("Accesos generales", "Intranet institucional", "Methasys",
                        "Plataformas institucionales", "Otras plataformas institucionales"),
                result.grupos().stream().map(grupo -> grupo.nombre()).toList());
        assertEquals(List.of("Oficina de Partes"), result.grupos().get(4).sistemas().stream()
                .filter(sistema -> sistema.codigoCatalogo().equals("APP-002")).findFirst().orElseThrow().perfilesHabilitados());
        assertEquals("LECTURA Y ESCRITURA", result.grupos().get(0).sistemas().get(0).permisoCarpeta());
    }

    @Test
    void actualizaPerfilesSinCambiarUnAccesoYaHabilitado() throws Exception {
        String antes = "Perfiles habilitados: Administrador";
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.listarSistemas(FUNCIONARIO_ID, true)).thenReturn(List.of(
                new SistemaAccesoRow(98, "APP-002", "Otras plataformas institucionales", null,
                        "DocDigital", null, "Activo", "Habilitado", antes, null)));
        when(repository.actualizarPerfiles(FUNCIONARIO_ID, 98, RESPONSABLE_ID, antes,
                "Perfiles habilitados: Administrador; Oficina de Partes")).thenReturn(1);
        when(repository.insertarAuditoria(eq(FUNCIONARIO_ID), eq(RESPONSABLE_ID), any()))
                .thenReturn(new AuditoriaInsertada(103, OffsetDateTime.parse("2026-11-04T12:00:00-03:00")));
        service.actualizar(FUNCIONARIO_ID, new ActualizarAccesosRequest(List.of(), List.of(
                new CambioPerfilesDto(98, List.of("Administrador"), List.of("Administrador", "Oficina de Partes")))));

        verify(repository).actualizarPerfiles(FUNCIONARIO_ID, 98, RESPONSABLE_ID, antes,
                "Perfiles habilitados: Administrador; Oficina de Partes");
        ArgumentCaptor<String> auditoria = ArgumentCaptor.forClass(String.class);
        verify(repository).insertarAuditoria(eq(FUNCIONARIO_ID), eq(RESPONSABLE_ID), auditoria.capture());
        JsonNode resumen = new ObjectMapper().readTree(auditoria.getValue());
        assertEquals(0, resumen.path("cambios").size());
        assertEquals(List.of("Administrador"), new ObjectMapper().convertValue(
                resumen.path("perfiles").get(0).path("perfilesAnteriores"),
                new com.fasterxml.jackson.core.type.TypeReference<List<String>>() {}));
        assertEquals(List.of("Administrador", "Oficina de Partes"), new ObjectMapper().convertValue(
                resumen.path("perfiles").get(0).path("perfilesNuevos"),
                new com.fasterxml.jackson.core.type.TypeReference<List<String>>() {}));
        verify(repository, never()).actualizar(any(), any(), any());
        verify(repository, never()).crear(any(), any(), any(), any());
    }

    @Test
    void quitarPerfilEscribeLaListaRestanteYAuditaPerfilesEliminados() throws Exception {
        String antes = "Perfiles habilitados: Administrador; Oficina de Partes";
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.listarSistemas(FUNCIONARIO_ID, true)).thenReturn(List.of(
                new SistemaAccesoRow(98, "APP-002", "Otras plataformas institucionales", null,
                        "DocDigital", null, "Activo", "Habilitado", antes, null)));
        when(repository.actualizarPerfiles(FUNCIONARIO_ID, 98, RESPONSABLE_ID, antes,
                "Perfiles habilitados: Administrador")).thenReturn(1);
        when(repository.insertarAuditoria(eq(FUNCIONARIO_ID), eq(RESPONSABLE_ID), any()))
                .thenReturn(new AuditoriaInsertada(104, OffsetDateTime.now()));

        service.actualizar(FUNCIONARIO_ID, new ActualizarAccesosRequest(List.of(), List.of(
                new CambioPerfilesDto(98, List.of("Administrador", "Oficina de Partes"), List.of("Administrador")))));

        verify(repository).actualizarPerfiles(FUNCIONARIO_ID, 98, RESPONSABLE_ID, antes,
                "Perfiles habilitados: Administrador");
        ArgumentCaptor<String> auditoria = ArgumentCaptor.forClass(String.class);
        verify(repository).insertarAuditoria(eq(FUNCIONARIO_ID), eq(RESPONSABLE_ID), auditoria.capture());
        JsonNode resumen = new ObjectMapper().readTree(auditoria.getValue());
        assertEquals(List.of("Administrador", "Oficina de Partes"), new ObjectMapper().convertValue(
                resumen.path("perfiles").get(0).path("perfilesAnteriores"),
                new com.fasterxml.jackson.core.type.TypeReference<List<String>>() {}));
        assertEquals(List.of("Administrador"), new ObjectMapper().convertValue(
                resumen.path("perfiles").get(0).path("perfilesNuevos"),
                new com.fasterxml.jackson.core.type.TypeReference<List<String>>() {}));
        verify(repository, never()).actualizar(any(), any(), any());
        verify(repository, never()).crear(any(), any(), any(), any());
    }

    @Test
    void rechazaPerfilesFueraDelCatalogoSinSobrescribirObservaciones() {
        String antes = "Perfiles habilitados: Perfil heredado";
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.listarSistemas(FUNCIONARIO_ID, true)).thenReturn(List.of(
                new SistemaAccesoRow(98, "APP-002", "Otras plataformas institucionales", null,
                        "DocDigital", null, "Activo", "Habilitado", antes, null)));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.actualizar(FUNCIONARIO_ID, new ActualizarAccesosRequest(List.of(), List.of(
                        new CambioPerfilesDto(98, List.of("Perfil heredado"), List.of("Administrador"))))));

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(repository, never()).actualizarPerfiles(any(), any(), any(), any(), any());
    }

    @Test
    void rechazaHabilitarPlataformaSinPerfiles() {
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.listarSistemas(FUNCIONARIO_ID, true)).thenReturn(List.of(
                new SistemaAccesoRow(98, "APP-002", "Otras plataformas institucionales", null,
                        "DocDigital", null, "Activo", "Deshabilitado", null, null)));
        when(repository.obtenerAccesos(FUNCIONARIO_ID, List.of(98))).thenReturn(Map.of());

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.actualizar(FUNCIONARIO_ID, request(98, "Deshabilitado", "Habilitado")));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        verify(repository, never()).crear(any(), any(), any(), any());
    }

    @Test
    void rechazaDeshabilitarSiNoSeEliminanLosPerfiles() {
        String observaciones = "Perfiles habilitados: Administrador";
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.listarSistemas(FUNCIONARIO_ID, true)).thenReturn(List.of(
                new SistemaAccesoRow(98, "APP-002", "Otras plataformas institucionales", null,
                        "DocDigital", null, "Activo", "Habilitado", observaciones, null)));
        when(repository.obtenerAccesos(FUNCIONARIO_ID, List.of(98)))
                .thenReturn(Map.of(98, new AccesoActualRow(321, "Habilitado")));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.actualizar(FUNCIONARIO_ID, request(98, "Habilitado", "Deshabilitado")));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        verify(repository, never()).actualizar(any(), any(), any());
    }

    @Test
    void rechazaAgregarPerfilSinSolicitarHabilitacionDelAcceso() {
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.listarSistemas(FUNCIONARIO_ID, true)).thenReturn(List.of(
                new SistemaAccesoRow(98, "APP-002", "Otras plataformas institucionales", null,
                        "DocDigital", null, "Activo", "Deshabilitado", null, null)));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.actualizar(FUNCIONARIO_ID, new ActualizarAccesosRequest(List.of(), List.of(
                        new CambioPerfilesDto(98, List.of(), List.of("Administrador"))))));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        verify(repository, never()).actualizarPerfiles(any(), any(), any(), any(), any());
    }

    @Test
    void deshabilitarUltimoPerfilAuditaEstadoYPerfilesEnUnSoloEvento() throws Exception {
        String antes = "Perfiles habilitados: Administrador";
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.listarSistemas(FUNCIONARIO_ID, true)).thenReturn(List.of(
                new SistemaAccesoRow(98, "APP-002", "Otras plataformas institucionales", null,
                        "DocDigital", null, "Activo", "Habilitado", antes, null)));
        when(repository.obtenerAccesos(FUNCIONARIO_ID, List.of(98)))
                .thenReturn(Map.of(98, new AccesoActualRow(321, "Habilitado")));
        when(repository.actualizar(321, RESPONSABLE_ID, "Deshabilitado")).thenReturn(1);
        when(repository.actualizarPerfiles(FUNCIONARIO_ID, 98, RESPONSABLE_ID, antes, null)).thenReturn(1);
        when(repository.insertarAuditoria(eq(FUNCIONARIO_ID), eq(RESPONSABLE_ID), any()))
                .thenReturn(new AuditoriaInsertada(102, OffsetDateTime.now()));

        service.actualizar(FUNCIONARIO_ID, new ActualizarAccesosRequest(
                List.of(new CambioSolicitadoDto(98, "Habilitado", "Deshabilitado")),
                List.of(new CambioPerfilesDto(98, List.of("Administrador"), List.of()))));

        verify(repository).actualizar(321, RESPONSABLE_ID, "Deshabilitado");
        verify(repository).actualizarPerfiles(FUNCIONARIO_ID, 98, RESPONSABLE_ID, antes, null);
        ArgumentCaptor<String> auditoria = ArgumentCaptor.forClass(String.class);
        verify(repository, org.mockito.Mockito.times(1))
                .insertarAuditoria(eq(FUNCIONARIO_ID), eq(RESPONSABLE_ID), auditoria.capture());
        JsonNode resumen = new ObjectMapper().readTree(auditoria.getValue());
        assertEquals(1, resumen.path("cambios").size());
        assertEquals("Habilitado", resumen.path("cambios").get(0).path("estadoAnterior").asText());
        assertEquals("Deshabilitado", resumen.path("cambios").get(0).path("estadoNuevo").asText());
        assertEquals(1, resumen.path("perfiles").size());
        assertEquals(0, resumen.path("perfiles").get(0).path("perfilesNuevos").size());
    }

    @Test
    void noRegistraAuditoriaCuandoEstadoYPerfilesNoCambian() {
        String observaciones = "Perfiles habilitados: Administrador";
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.listarSistemas(FUNCIONARIO_ID, true)).thenReturn(List.of(
                new SistemaAccesoRow(98, "APP-002", "Otras plataformas institucionales", null,
                        "DocDigital", null, "Activo", "Habilitado", observaciones, null)));
        when(repository.obtenerAccesos(FUNCIONARIO_ID, List.of(98)))
                .thenReturn(Map.of(98, new AccesoActualRow(321, "Habilitado")));

        var resultado = service.actualizar(FUNCIONARIO_ID, new ActualizarAccesosRequest(
                List.of(new CambioSolicitadoDto(98, "Habilitado", "Habilitado")),
                List.of(new CambioPerfilesDto(98, List.of("Administrador"), List.of("Administrador")))));

        assertEquals(null, resultado.idAuditoria());
        verify(repository, never()).actualizarPerfiles(any(), any(), any(), any(), any());
        verify(repository, never()).insertarAuditoria(any(), any(), any());
    }

    @Test
    void alHabilitarPorPrimeraVezUsaActorAutenticadoEnAccesoYAuditoria() throws Exception {
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.listarSistemas(FUNCIONARIO_ID, true)).thenReturn(List.of(
                sistema(5, "Grupo", null, "Sistema", "Activo", "Deshabilitado")));
        when(repository.obtenerAccesos(FUNCIONARIO_ID, List.of(5))).thenReturn(Map.of());
        when(repository.crear(FUNCIONARIO_ID, 5, RESPONSABLE_ID, "Habilitado")).thenReturn(1);
        when(repository.insertarAuditoria(eq(FUNCIONARIO_ID), eq(RESPONSABLE_ID), any()))
                .thenReturn(new AuditoriaInsertada(99, OffsetDateTime.parse("2026-11-04T12:00:00-03:00")));

        var result = service.actualizar(FUNCIONARIO_ID, request(5, "Deshabilitado", "Habilitado"));

        verify(repository).crear(FUNCIONARIO_ID, 5, RESPONSABLE_ID, "Habilitado");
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
        verify(repository, never()).crear(any(), any(), any(), any());
        verify(repository, never()).insertarAuditoria(any(), any(), any());
    }

    @Test
    void traduceConflictoDeUnicidadA409YNoInsertaAuditoria() {
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.listarSistemas(FUNCIONARIO_ID, true)).thenReturn(List.of(
                sistema(11, "Grupo", null, "Sistema", "Activo", "Deshabilitado")));
        when(repository.obtenerAccesos(FUNCIONARIO_ID, List.of(11))).thenReturn(Map.of());
        when(repository.crear(FUNCIONARIO_ID, 11, RESPONSABLE_ID, "Habilitado"))
                .thenThrow(new DuplicateKeyException("uq_acceso_funcionario_sistema"));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.actualizar(FUNCIONARIO_ID, request(11, "Deshabilitado", "Habilitado")));

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(repository, never()).insertarAuditoria(any(), any(), any());
    }

    @Test
    void auditoriaUsaAlFuncionarioAutenticadoComoResponsable() {
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.listarSistemas(FUNCIONARIO_ID, true)).thenReturn(List.of(
                sistema(12, "Grupo", null, "Sistema", "Activo", "Deshabilitado")));
        when(repository.obtenerAccesos(FUNCIONARIO_ID, List.of(12))).thenReturn(Map.of());
        when(repository.crear(FUNCIONARIO_ID, 12, RESPONSABLE_ID, "Habilitado")).thenReturn(1);
        when(repository.insertarAuditoria(eq(FUNCIONARIO_ID), eq(RESPONSABLE_ID), any()))
                .thenReturn(new AuditoriaInsertada(91, OffsetDateTime.now()));

        service.actualizar(FUNCIONARIO_ID, request(12, "Deshabilitado", "Habilitado"));

        verify(repository).crear(FUNCIONARIO_ID, 12, RESPONSABLE_ID, "Habilitado");
        verify(repository).insertarAuditoria(eq(FUNCIONARIO_ID), eq(RESPONSABLE_ID), any());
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
        assertEquals(List.of(), result.contenido().getFirst().perfiles());
    }

    @Test
    void historialCalculaPerfilesAgregadosYEliminadosConNombreDelSistema() {
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.contarEventosHistorial(FUNCIONARIO_ID)).thenReturn(1L);
        when(repository.buscarNombresSistemas(List.of(98))).thenReturn(Map.of(98, "DocDigital"));
        when(repository.listarHistorial(FUNCIONARIO_ID, 10, 0)).thenReturn(List.of(new HistorialRawRow(
                23, OffsetDateTime.parse("2026-11-06T12:00:00-03:00"), RESPONSABLE_ID, "Vanesa Adriazola",
                "Edicion_Directa", null, null,
                "{\"tipo\":\"ActualizacionAccesos\",\"cambios\":[],\"perfiles\":[{\"idSistema\":98,"
                        + "\"perfilesAnteriores\":[\"Administrador\",\"Oficina de Partes\"],"
                        + "\"perfilesNuevos\":[\"Administrador\",\"Ver reservados\"]}]}", "[]")));

        var evento = service.historial(FUNCIONARIO_ID, 0, 10).contenido().getFirst();

        assertEquals(0, evento.cambios().size());
        assertEquals(1, evento.perfiles().size());
        assertEquals(98, evento.perfiles().getFirst().idSistema());
        assertEquals("DocDigital", evento.perfiles().getFirst().nombreSistema());
        assertEquals(List.of("Ver reservados"), evento.perfiles().getFirst().perfilesAgregados());
        assertEquals(List.of("Oficina de Partes"), evento.perfiles().getFirst().perfilesEliminados());
    }

    @Test
    void historialLeeCambiosDePermisoYConservaCompatibilidadConEventosAntiguos() {
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.contarEventosHistorial(FUNCIONARIO_ID)).thenReturn(2L);
        when(repository.buscarNombresSistemas(List.of(10))).thenReturn(Map.of(10, "Comunicaciones"));
        when(repository.listarHistorial(FUNCIONARIO_ID, 10, 0)).thenReturn(List.of(
                new HistorialRawRow(31, OffsetDateTime.now(), RESPONSABLE_ID, "Responsable",
                        "Edicion_Directa", null, null,
                        "{\"tipo\":\"ActualizacionAccesos\",\"permisosCarpeta\":[{\"idAcceso\":900,"
                                + "\"idSistema\":10,\"nombreSistema\":\"Comunicaciones\","
                                + "\"permisoAnterior\":\"LECTURA\",\"permisoNuevo\":\"LECTURA Y ESCRITURA\"}]}", "[]"),
                new HistorialRawRow(30, OffsetDateTime.now(), RESPONSABLE_ID, "Responsable",
                        "Edicion_Directa", null, null,
                        "{\"tipo\":\"ActualizacionAccesos\",\"cambios\":[]}", "[]")));

        var eventos = service.historial(FUNCIONARIO_ID, 0, 10).contenido();

        assertEquals("Comunicaciones", eventos.getFirst().permisosCarpeta().getFirst().nombreSistema());
        assertEquals("LECTURA", eventos.getFirst().permisosCarpeta().getFirst().permisoAnterior());
        assertEquals("LECTURA Y ESCRITURA", eventos.getFirst().permisosCarpeta().getFirst().permisoNuevo());
        assertEquals(List.of(), eventos.get(1).permisosCarpeta());
    }

    @Test
    void cambiaPermisoDeCarpetaDeLecturaAEscrituraSinModificarEstadoNiObservaciones() throws Exception {
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.listarSistemas(FUNCIONARIO_ID, true)).thenReturn(List.of(
                new SistemaAccesoRow(900, 10, "FOLDER-X", "Accesos generales", null,
                        "Comunicaciones", null, "Activo", "Habilitado", "Nota intacta", "LECTURA")));
        when(repository.actualizarPermisoCarpeta(FUNCIONARIO_ID, 900, "LECTURA", "LECTURA Y ESCRITURA"))
                .thenReturn(1);
        when(repository.insertarAuditoria(eq(FUNCIONARIO_ID), eq(RESPONSABLE_ID), any()))
                .thenReturn(new AuditoriaInsertada(150, OffsetDateTime.now()));

        service.actualizar(FUNCIONARIO_ID, new ActualizarAccesosRequest(List.of(), List.of(), List.of(
                new CambioPermisoCarpetaDto(900, "LECTURA", "LECTURA Y ESCRITURA"))));

        verify(repository).actualizarPermisoCarpeta(FUNCIONARIO_ID, 900, "LECTURA", "LECTURA Y ESCRITURA");
        verify(repository, never()).actualizar(any(), any(), any());
        verify(repository, never()).actualizarPerfiles(any(), any(), any(), any(), any());
        verify(repository, never()).crear(any(), any(), any(), any());
        ArgumentCaptor<String> auditoria = ArgumentCaptor.forClass(String.class);
        verify(repository).insertarAuditoria(eq(FUNCIONARIO_ID), eq(RESPONSABLE_ID), auditoria.capture());
        JsonNode resumen = new ObjectMapper().readTree(auditoria.getValue());
        assertEquals(1, resumen.path("permisosCarpeta").size());
        assertEquals(900, resumen.path("permisosCarpeta").get(0).path("idAcceso").asInt());
        assertEquals(10, resumen.path("permisosCarpeta").get(0).path("idSistema").asInt());
        assertEquals("Comunicaciones", resumen.path("permisosCarpeta").get(0).path("nombreSistema").asText());
        assertEquals("LECTURA", resumen.path("permisosCarpeta").get(0).path("permisoAnterior").asText());
        assertEquals("LECTURA Y ESCRITURA", resumen.path("permisosCarpeta").get(0).path("permisoNuevo").asText());
    }

    @Test
    void permiteCambiarPermisoDeLecturaYEscrituraALectura() throws Exception {
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.listarSistemas(FUNCIONARIO_ID, true)).thenReturn(List.of(
                new SistemaAccesoRow(901, 11, "FOLDER-Y", "Accesos generales", null,
                        "Carpeta Finanzas", null, "Activo", "Habilitado", null, "LECTURA Y ESCRITURA")));
        when(repository.actualizarPermisoCarpeta(FUNCIONARIO_ID, 901, "LECTURA Y ESCRITURA", "LECTURA"))
                .thenReturn(1);
        when(repository.insertarAuditoria(eq(FUNCIONARIO_ID), eq(RESPONSABLE_ID), any()))
                .thenReturn(new AuditoriaInsertada(151, OffsetDateTime.now()));

        service.actualizar(FUNCIONARIO_ID, new ActualizarAccesosRequest(List.of(), List.of(), List.of(
                new CambioPermisoCarpetaDto(901, "LECTURA Y ESCRITURA", "LECTURA"))));

        verify(repository).actualizarPermisoCarpeta(FUNCIONARIO_ID, 901, "LECTURA Y ESCRITURA", "LECTURA");
    }

    @Test
    void rechazaEdicionSiElPermisoNoEstaDeclaradoEsInvalidoOCambioDesdeLaCarga() {
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.listarSistemas(FUNCIONARIO_ID, true)).thenReturn(List.of(
                new SistemaAccesoRow(910, 12, "RESOURCE-X", "Accesos generales", null,
                        "Recurso sin permiso", null, "Activo", "Habilitado", null, null)));
        var sinPermiso = assertThrows(ResponseStatusException.class, () -> service.actualizar(FUNCIONARIO_ID,
                new ActualizarAccesosRequest(List.of(), List.of(), List.of(
                        new CambioPermisoCarpetaDto(910, "LECTURA", "LECTURA Y ESCRITURA")))));
        assertEquals(HttpStatus.CONFLICT, sinPermiso.getStatusCode());

        when(repository.listarSistemas(FUNCIONARIO_ID, true)).thenReturn(List.of(
                new SistemaAccesoRow(911, 13, "RESOURCE-Y", "Accesos generales", null,
                        "Carpeta", null, "Activo", "Habilitado", null, "LECTURA Y ESCRITURA")));
        var invalido = assertThrows(ResponseStatusException.class, () -> service.actualizar(FUNCIONARIO_ID,
                new ActualizarAccesosRequest(List.of(), List.of(), List.of(
                        new CambioPermisoCarpetaDto(911, "LECTURA", "ADMIN")))));
        assertEquals(HttpStatus.BAD_REQUEST, invalido.getStatusCode());

        var obsoleto = assertThrows(ResponseStatusException.class, () -> service.actualizar(FUNCIONARIO_ID,
                new ActualizarAccesosRequest(List.of(), List.of(), List.of(
                        new CambioPermisoCarpetaDto(911, "LECTURA", "LECTURA Y ESCRITURA")))));
        assertEquals(HttpStatus.CONFLICT, obsoleto.getStatusCode());
        verify(repository, never()).actualizarPermisoCarpeta(any(), any(), any(), any());
        verify(repository, never()).insertarAuditoria(any(), any(), any());
    }

    @Test
    void noPermiteModificarUnAccesoDeOtroFuncionario() {
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.listarSistemas(FUNCIONARIO_ID, true)).thenReturn(List.of(
                new SistemaAccesoRow(920, 14, "RESOURCE-Z", "Accesos generales", null,
                        "Carpeta", null, "Activo", "Habilitado", null, "LECTURA")));

        var error = assertThrows(ResponseStatusException.class, () -> service.actualizar(FUNCIONARIO_ID,
                new ActualizarAccesosRequest(List.of(), List.of(), List.of(
                        new CambioPermisoCarpetaDto(921, "LECTURA", "LECTURA Y ESCRITURA")))));

        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
        verify(repository, never()).actualizarPermisoCarpeta(any(), any(), any(), any());
        verify(repository, never()).insertarAuditoria(any(), any(), any());
    }

    @Test
    void deshabilitarCarpetaEliminaElPermisoYAuditaEstadoYPermisoEnUnSoloEvento() throws Exception {
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.listarSistemas(FUNCIONARIO_ID, true)).thenReturn(List.of(
                new SistemaAccesoRow(930, 15, "FOLDER-MIX", "Accesos generales", null,
                        "Comunicaciones", null, "Activo", "Habilitado", null, "LECTURA", true)));
        when(repository.obtenerAccesos(FUNCIONARIO_ID, List.of(15)))
                .thenReturn(Map.of(15, new AccesoActualRow(930, "Habilitado")));
        when(repository.actualizarEstadoPermisoCarpeta(FUNCIONARIO_ID, 930, RESPONSABLE_ID,
                "Habilitado", "Deshabilitado", "LECTURA", null))
                .thenReturn(1);
        when(repository.insertarAuditoria(eq(FUNCIONARIO_ID), eq(RESPONSABLE_ID), any()))
                .thenReturn(new AuditoriaInsertada(152, OffsetDateTime.now()));

        service.actualizar(FUNCIONARIO_ID, new ActualizarAccesosRequest(
                List.of(new CambioSolicitadoDto(15, "Habilitado", "Deshabilitado", null))));

        ArgumentCaptor<String> auditoria = ArgumentCaptor.forClass(String.class);
        verify(repository, org.mockito.Mockito.times(1))
                .insertarAuditoria(eq(FUNCIONARIO_ID), eq(RESPONSABLE_ID), auditoria.capture());
        JsonNode resumen = new ObjectMapper().readTree(auditoria.getValue());
        assertEquals(1, resumen.path("cambios").size());
        assertEquals(1, resumen.path("permisosCarpeta").size());
        assertEquals("LECTURA", resumen.path("permisosCarpeta").get(0).path("permisoAnterior").asText());
        assertTrue(resumen.path("permisosCarpeta").get(0).path("permisoNuevo").isNull());
        verify(repository).actualizarEstadoPermisoCarpeta(FUNCIONARIO_ID, 930, RESPONSABLE_ID,
                "Habilitado", "Deshabilitado", "LECTURA", null);
        verify(repository, never()).actualizar(930, RESPONSABLE_ID, "Deshabilitado");
        verify(repository, never()).actualizarPermisoCarpeta(any(), any(), any(), any());
    }

    @Test
    void deshabilitarCarpetaConLecturaYEscrituraEliminaElPermiso() {
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.listarSistemas(FUNCIONARIO_ID, true)).thenReturn(List.of(
                new SistemaAccesoRow(935, 21, "FOLDER-RW", "Accesos generales", null,
                        "Documentos", null, "Activo", "Habilitado", null, "LECTURA Y ESCRITURA", true)));
        when(repository.obtenerAccesos(FUNCIONARIO_ID, List.of(21)))
                .thenReturn(Map.of(21, new AccesoActualRow(935, "Habilitado")));
        when(repository.actualizarEstadoPermisoCarpeta(FUNCIONARIO_ID, 935, RESPONSABLE_ID,
                "Habilitado", "Deshabilitado", "LECTURA Y ESCRITURA", null)).thenReturn(1);
        when(repository.insertarAuditoria(eq(FUNCIONARIO_ID), eq(RESPONSABLE_ID), any()))
                .thenReturn(new AuditoriaInsertada(155, OffsetDateTime.now()));

        service.actualizar(FUNCIONARIO_ID, new ActualizarAccesosRequest(List.of(
                new CambioSolicitadoDto(21, "Habilitado", "Deshabilitado", null))));

        verify(repository).actualizarEstadoPermisoCarpeta(FUNCIONARIO_ID, 935, RESPONSABLE_ID,
                "Habilitado", "Deshabilitado", "LECTURA Y ESCRITURA", null);
    }

    @Test
    void habilitaCarpetaConPermisoElegidoYRequiereUnPermisoValido() throws Exception {
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.listarSistemas(FUNCIONARIO_ID, true)).thenReturn(List.of(
                new SistemaAccesoRow(931, 16, "RESOURCE-16", "Accesos generales", null,
                        "Finanzas", null, "Activo", "Deshabilitado", null, null, true)));
        when(repository.obtenerAccesos(FUNCIONARIO_ID, List.of(16)))
                .thenReturn(Map.of(16, new AccesoActualRow(931, "Deshabilitado")));
        when(repository.actualizarEstadoPermisoCarpeta(FUNCIONARIO_ID, 931, RESPONSABLE_ID,
                "Deshabilitado", "Habilitado", null, "LECTURA Y ESCRITURA")).thenReturn(1);
        when(repository.insertarAuditoria(eq(FUNCIONARIO_ID), eq(RESPONSABLE_ID), any()))
                .thenReturn(new AuditoriaInsertada(153, OffsetDateTime.now()));

        service.actualizar(FUNCIONARIO_ID, new ActualizarAccesosRequest(List.of(
                new CambioSolicitadoDto(16, "Deshabilitado", "Habilitado", "LECTURA Y ESCRITURA"))));

        verify(repository).actualizarEstadoPermisoCarpeta(FUNCIONARIO_ID, 931, RESPONSABLE_ID,
                "Deshabilitado", "Habilitado", null, "LECTURA Y ESCRITURA");
        ArgumentCaptor<String> auditoria = ArgumentCaptor.forClass(String.class);
        verify(repository).insertarAuditoria(eq(FUNCIONARIO_ID), eq(RESPONSABLE_ID), auditoria.capture());
        JsonNode resumen = new ObjectMapper().readTree(auditoria.getValue());
        assertEquals("LECTURA Y ESCRITURA", resumen.path("permisosCarpeta").get(0).path("permisoNuevo").asText());
    }

    @Test
    void habilitaCarpetaSinAccesoPrevioCreandoFilaConPermisoYAuditandoElAccesoNuevo() throws Exception {
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.listarSistemas(FUNCIONARIO_ID, true)).thenReturn(List.of(
                new SistemaAccesoRow(null, 44, "RESOURCE-44", "Carpetas compartidas en Drive", null,
                        "Comunicaciones", null, "Activo", "Deshabilitado", null, null, true)));
        when(repository.obtenerAccesos(FUNCIONARIO_ID, List.of(44))).thenReturn(Map.of());
        when(repository.crearCarpetaCompartida(FUNCIONARIO_ID, 44, RESPONSABLE_ID, "LECTURA Y ESCRITURA"))
                .thenReturn(944);
        when(repository.insertarAuditoria(eq(FUNCIONARIO_ID), eq(RESPONSABLE_ID), any()))
                .thenReturn(new AuditoriaInsertada(156, OffsetDateTime.now()));

        service.actualizar(FUNCIONARIO_ID, new ActualizarAccesosRequest(List.of(
                new CambioSolicitadoDto(44, "Deshabilitado", "Habilitado", "LECTURA Y ESCRITURA"))));

        verify(repository).crearCarpetaCompartida(FUNCIONARIO_ID, 44, RESPONSABLE_ID, "LECTURA Y ESCRITURA");
        verify(repository, never()).actualizarEstadoPermisoCarpeta(any(), any(), any(), any(), any(), any(), any());
        ArgumentCaptor<String> auditoria = ArgumentCaptor.forClass(String.class);
        verify(repository).insertarAuditoria(eq(FUNCIONARIO_ID), eq(RESPONSABLE_ID), auditoria.capture());
        JsonNode resumen = new ObjectMapper().readTree(auditoria.getValue());
        assertEquals(1, resumen.path("cambios").size());
        assertEquals(944, resumen.path("permisosCarpeta").get(0).path("idAcceso").asInt());
        assertTrue(resumen.path("permisosCarpeta").get(0).path("permisoAnterior").isNull());
        assertEquals("LECTURA Y ESCRITURA", resumen.path("permisosCarpeta").get(0).path("permisoNuevo").asText());
    }

    @Test
    void noPermiteHabilitarCarpetaSinPermisoYNoEscribeNiAudita() {
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.listarSistemas(FUNCIONARIO_ID, true)).thenReturn(List.of(
                new SistemaAccesoRow(932, 17, "RESOURCE-17", "Accesos generales", null,
                        "Archivo", null, "Activo", "Deshabilitado", null, null, true)));

        var error = assertThrows(ResponseStatusException.class, () -> service.actualizar(FUNCIONARIO_ID,
                new ActualizarAccesosRequest(List.of(new CambioSolicitadoDto(17,
                        "Deshabilitado", "Habilitado", null)))));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verify(repository, never()).actualizarEstadoPermisoCarpeta(any(), any(), any(), any(), any(), any(), any());
        verify(repository, never()).insertarAuditoria(any(), any(), any());
    }

    @Test
    void cambiosNormalesDeAplicacionNoTocanElPermisoDeCarpeta() {
        when(repository.existeFuncionario(FUNCIONARIO_ID)).thenReturn(true);
        when(repository.listarSistemas(FUNCIONARIO_ID, true)).thenReturn(List.of(
                sistema(18, "Plataformas institucionales", null, "Aplicación", "Activo", "Deshabilitado")));
        when(repository.obtenerAccesos(FUNCIONARIO_ID, List.of(18))).thenReturn(Map.of());
        when(repository.crear(FUNCIONARIO_ID, 18, RESPONSABLE_ID, "Habilitado")).thenReturn(1);
        when(repository.insertarAuditoria(eq(FUNCIONARIO_ID), eq(RESPONSABLE_ID), any()))
                .thenReturn(new AuditoriaInsertada(154, OffsetDateTime.now()));

        service.actualizar(FUNCIONARIO_ID, request(18, "Deshabilitado", "Habilitado"));

        verify(repository).crear(FUNCIONARIO_ID, 18, RESPONSABLE_ID, "Habilitado");
        verify(repository, never()).actualizarEstadoPermisoCarpeta(any(), any(), any(), any(), any(), any(), any());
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
