package cl.gorearaucania.dti.modules.solicitud.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudAprobacionRepository;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudAprobacionRepository.FuncionarioNuevo;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudAprobacionRepository.AuditoriaRow;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudAprobacionRepository.GrupoCorreoRow;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudAprobacionRepository.SistemaRow;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudFichaRepository;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudFichaRepository.SolicitudProcesoRow;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.JsonNode;

@ExtendWith(MockitoExtension.class)
class SolicitudAprobacionServiceTest {
    private static final int ID = 14;
    private static final String RUT = "99000001-8";
    @Mock private SolicitudFichaRepository solicitudes;
    @Mock private SolicitudAprobacionRepository repository;
    private SolicitudAprobacionService service;

    @BeforeEach void setup() {
        var p = new cl.gorearaucania.dti.security.FuncionarioPrincipal(47, "actor@gore.cl", "Actor", "PersonalDTI", "hash");
        var context = org.springframework.security.core.context.SecurityContextHolder.createEmptyContext();
        context.setAuthentication(org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated(p, null, p.getAuthorities()));
        org.springframework.security.core.context.SecurityContextHolder.setContext(context);
        service = new SolicitudAprobacionService(solicitudes, repository, new ObjectMapper());
    }

    @Test void apruebaCreaFuncionarioAccesosGruposAuditoriaYProcesaSolicitud() throws Exception {
        prepararSolicitud("Habilitacion", "Pendiente", usuario(), "[]", "[]", "[]", "[]", "[]");
        prepararBaseSinAccesos();
        when(repository.crearFuncionario(any())).thenReturn(81);
        when(repository.crearAuditoria(eq(ID), eq(81), eq(47), any()))
                .thenReturn(new AuditoriaRow(92, OffsetDateTime.parse("2026-11-10T10:00:00-03:00")));
        when(repository.buscarUnidadSnapshot(5)).thenReturn(new SolicitudAprobacionRepository.UnidadSnapshot("Unidad de prueba", "Unidad"));
        when(solicitudes.marcarProcesada(ID)).thenReturn(1);

        var resultado = service.aprobar(ID);

        assertEquals("Procesada", resultado.estadoSolicitud());
        assertEquals(81, resultado.idFuncionario());
        assertEquals(92, resultado.idAuditoria());
        verify(repository).crearFuncionario(any());
        verify(repository).crearAuditoria(eq(ID), eq(81), eq(47), any());
        ArgumentCaptor<String> resumen = ArgumentCaptor.forClass(String.class);
        verify(repository).crearAuditoria(eq(ID), eq(81), eq(47), resumen.capture());
        var snapshot = new ObjectMapper().readTree(resumen.getValue());
        assertEquals(2, snapshot.path("snapshotVersion").asInt());
        assertEquals("Persona", snapshot.path("funcionario").path("primerNombre").asString());
        assertEquals("Unidad de prueba", snapshot.path("funcionario").path("unidad").path("nombre").asString());
        assertEquals("Unidad", snapshot.path("funcionario").path("unidad").path("tipoNivel").asString());
        assertTrue(snapshot.path("accesos").isArray());
        assertTrue(snapshot.path("gruposCorreo").isArray());
        verify(solicitudes).marcarProcesada(ID);
    }

    @Test void creaSoloLosRecursosDirectosAprobadosYLosIncluyeEnLaAuditoria() throws Exception {
        String original = "{\"tipoSolicitud\":\"Habilitacion\",\"methasysSolicitado\":false,\"usuario\":{},"
                + "\"accesos\":[],\"intranets\":[],\"plataformas\":[],\"carpetas\":[],\"gruposCorreo\":[]}";
        String preparacion = "{\"schemaVersion\":2,\"usuario\":" + usuario()
                + ",\"accesos\":[],\"intranets\":[],\"plataformas\":[],\"carpetas\":[],\"gruposCorreo\":[],"
                + "\"accesosDirectos\":["
                + "{\"fuente\":\"accesos\",\"codigo\":\"DTI-APROBAR\",\"idSistema\":31,\"decision\":\"HABILITAR\"},"
                + "{\"fuente\":\"accesos\",\"codigo\":\"DTI-RECHAZAR\",\"idSistema\":32,\"decision\":\"NO_HABILITAR\"}],"
                + "\"gruposCorreoDirectos\":["
                + "{\"nombre\":\"Equipo DTI\",\"correo\":\"equipo@gore.cl\",\"idGrupoCorreo\":5,\"decision\":\"HABILITAR\"},"
                + "{\"nombre\":\"Archivo DTI\",\"correo\":\"archivo@gore.cl\",\"idGrupoCorreo\":6,\"decision\":\"NO_HABILITAR\"}],"
                + "\"methasysSeleccion\":{\"idFuncionarioReferencia\":null,\"referencia\":null,"
                + "\"estadoConsulta\":\"SIN_SELECCION\",\"perfiles\":[],\"decisionGlobal\":null}}";
        when(solicitudes.bloquearParaProceso(ID)).thenReturn(Optional.of(row("Habilitacion", "Pendiente", original, preparacion)));
        prepararBaseSinAccesos();
        when(repository.buscarSistemas(List.of("DTI-APROBAR", "DTI-RECHAZAR"))).thenReturn(List.of(
                sistema("DTI-APROBAR", 31, "Activo"), sistema("DTI-RECHAZAR", 32, "Activo")));
        when(repository.buscarGruposCorreo(List.of("equipo@gore.cl", "archivo@gore.cl"))).thenReturn(List.of(
                new GrupoCorreoRow(5, "Equipo DTI", "equipo@gore.cl"),
                new GrupoCorreoRow(6, "Archivo DTI", "archivo@gore.cl")));
        when(repository.buscarGruposCorreoPorIds(List.of(5))).thenReturn(List.of(
                new GrupoCorreoRow(5, "Equipo DTI", "equipo@gore.cl")));
        when(repository.crearFuncionario(any())).thenReturn(81);
        when(repository.crearAuditoria(eq(ID), eq(81), eq(47), any()))
                .thenReturn(new AuditoriaRow(92, OffsetDateTime.now()));
        when(solicitudes.marcarProcesada(ID)).thenReturn(1);

        service.aprobar(ID);

        verify(repository).crearAcceso(81, 31, 47, null, null);
        verify(repository, never()).crearAcceso(81, 32, 47, null, null);
        verify(repository).crearRelacionGrupo(81, 5);
        verify(repository, never()).crearRelacionGrupo(81, 6);
        ArgumentCaptor<String> auditoria = ArgumentCaptor.forClass(String.class);
        verify(repository).crearAuditoria(eq(ID), eq(81), eq(47), auditoria.capture());
        JsonNode snapshot = new ObjectMapper().readTree(auditoria.getValue());
        assertEquals(1, snapshot.path("accesos").size());
        assertEquals("DTI-APROBAR", snapshot.path("accesos").get(0).path("codigoCatalogo").asString());
        assertEquals(1, snapshot.path("gruposCorreo").size());
        assertEquals("equipo@gore.cl", snapshot.path("gruposCorreo").get(0).path("correo").asString());
    }

    @Test void permiteAprobarConRutValidoDistintoAlInformadoEnLaSolicitud() throws Exception {
        String usuarioPreparado = usuario().replace(RUT, "12345678-5");
        prepararSolicitud("Habilitacion", "Pendiente", usuarioPreparado, "[]", "[]", "[]", "[]", "[]");
        prepararBaseSinAccesos();
        when(repository.crearFuncionario(any())).thenReturn(81);
        when(repository.crearAuditoria(eq(ID), eq(81), eq(47), any()))
                .thenReturn(new AuditoriaRow(92, OffsetDateTime.now()));
        when(solicitudes.marcarProcesada(ID)).thenReturn(1);

        service.aprobar(ID);

        ArgumentCaptor<SolicitudAprobacionRepository.FuncionarioNuevo> funcionario =
                ArgumentCaptor.forClass(SolicitudAprobacionRepository.FuncionarioNuevo.class);
        verify(repository).crearFuncionario(funcionario.capture());
        assertEquals("12345678-5", funcionario.getValue().rut());
    }

    @Test void persistePisoYCodigoMethasysPreparadosEnFuncionarioYSnapshot() throws Exception {
        String usuario = usuario().replace("\"cargo\":\"Analista\"",
                "\"cargo\":\"Analista\",\"pisoUbicacion\":\"  Piso 8  \",\"codigoMethasys\":-2147483648");
        prepararSolicitud("Habilitacion", "Pendiente", usuario, "[]", "[]", "[]", "[]", "[]");
        prepararBaseSinAccesos();
        when(repository.crearFuncionario(any())).thenReturn(81);
        when(repository.crearAuditoria(eq(ID), eq(81), eq(47), any()))
                .thenReturn(new AuditoriaRow(92, OffsetDateTime.now()));
        when(solicitudes.marcarProcesada(ID)).thenReturn(1);

        service.aprobar(ID);

        ArgumentCaptor<FuncionarioNuevo> funcionario = ArgumentCaptor.forClass(FuncionarioNuevo.class);
        verify(repository).crearFuncionario(funcionario.capture());
        assertEquals("8", funcionario.getValue().pisoUbicacion());
        assertEquals(Integer.MIN_VALUE, funcionario.getValue().codigoMethasys());
        ArgumentCaptor<String> resumen = ArgumentCaptor.forClass(String.class);
        verify(repository).crearAuditoria(eq(ID), eq(81), eq(47), resumen.capture());
        var snapshot = new ObjectMapper().readTree(resumen.getValue());
        assertEquals("8", snapshot.path("funcionario").path("pisoUbicacion").asString());
        assertEquals(Integer.MIN_VALUE, snapshot.path("funcionario").path("codigoMethasys").asInt());
        assertEquals(2, snapshot.path("snapshotVersion").asInt());
    }

    @Test void camposFuncionarioVaciosOAntiguosSeConviertenANull() throws Exception {
        String usuarioVacio = usuario().replace("\"cargo\":\"Analista\"",
                "\"cargo\":\"Analista\",\"pisoUbicacion\":\"  \",\"codigoMethasys\":\"\"");
        prepararSolicitud("Habilitacion", "Pendiente", usuarioVacio, "[]", "[]", "[]", "[]", "[]");
        prepararBaseSinAccesos();
        when(repository.crearFuncionario(any())).thenReturn(81);
        when(repository.crearAuditoria(eq(ID), eq(81), eq(47), any()))
                .thenReturn(new AuditoriaRow(92, OffsetDateTime.now()));
        when(solicitudes.marcarProcesada(ID)).thenReturn(1);

        service.aprobar(ID);

        ArgumentCaptor<FuncionarioNuevo> funcionario = ArgumentCaptor.forClass(FuncionarioNuevo.class);
        verify(repository).crearFuncionario(funcionario.capture());
        assertEquals(null, funcionario.getValue().pisoUbicacion());
        assertEquals(null, funcionario.getValue().codigoMethasys());
    }

    @Test void persisteCeroComoOficinaDePartes() throws Exception {
        String usuario = usuario().replace("\"cargo\":\"Analista\"",
                "\"cargo\":\"Analista\",\"pisoUbicacion\":\"0\"");
        prepararSolicitud("Habilitacion", "Pendiente", usuario, "[]", "[]", "[]", "[]", "[]");
        prepararBaseSinAccesos();
        when(repository.crearFuncionario(any())).thenReturn(81);
        when(repository.crearAuditoria(eq(ID), eq(81), eq(47), any()))
                .thenReturn(new AuditoriaRow(92, OffsetDateTime.now()));
        when(solicitudes.marcarProcesada(ID)).thenReturn(1);

        service.aprobar(ID);

        ArgumentCaptor<FuncionarioNuevo> funcionario = ArgumentCaptor.forClass(FuncionarioNuevo.class);
        verify(repository).crearFuncionario(funcionario.capture());
        assertEquals("0", funcionario.getValue().pisoUbicacion());
    }

    @Test void rechazaPisoNegativoDecimalYTexto() throws Exception {
        for (String valor : List.of("-1", "1.5", "tercer piso")) {
            String usuario = usuario().replace("\"cargo\":\"Analista\"",
                    "\"cargo\":\"Analista\",\"pisoUbicacion\":\"" + valor + "\"");
            prepararSolicitud("Habilitacion", "Pendiente", usuario, "[]", "[]", "[]", "[]", "[]");
            var error = assertThrows(ResponseStatusException.class, () -> service.aprobar(ID));
            assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        }
        verify(repository, never()).crearFuncionario(any());
    }

    @Test void rechazaPisoEnteroFueraDeCapacidadDeLaColumna() throws Exception {
        String usuario = usuario().replace("\"cargo\":\"Analista\"",
                "\"cargo\":\"Analista\",\"pisoUbicacion\":\"1234567890123456789012345678901\"");
        prepararSolicitud("Habilitacion", "Pendiente", usuario, "[]", "[]", "[]", "[]", "[]");
        var error = assertThrows(ResponseStatusException.class, () -> service.aprobar(ID));
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verify(repository, never()).crearFuncionario(any());
    }

    @Test void rechazaCodigoMethasysNoEnteroOFueraDelRangoInt() throws Exception {
        String usuario = usuario().replace("\"cargo\":\"Analista\"",
                "\"cargo\":\"Analista\",\"codigoMethasys\":12.5");
        prepararSolicitud("Habilitacion", "Pendiente", usuario, "[]", "[]", "[]", "[]", "[]");
        var error = assertThrows(ResponseStatusException.class, () -> service.aprobar(ID));
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verify(repository, never()).crearFuncionario(any());
    }

    @Test void rechazaCodigoMethasysFueraDelRangoInt() throws Exception {
        String usuario = usuario().replace("\"cargo\":\"Analista\"",
                "\"cargo\":\"Analista\",\"codigoMethasys\":2147483648");
        prepararSolicitud("Habilitacion", "Pendiente", usuario, "[]", "[]", "[]", "[]", "[]");
        var error = assertThrows(ResponseStatusException.class, () -> service.aprobar(ID));
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verify(repository, never()).crearFuncionario(any());
    }

    @Test void rechazaRutDuplicadoSinCrearFuncionario() throws Exception {
        prepararSolicitud("Habilitacion", "Pendiente", usuario(), "[]", "[]", "[]", "[]", "[]");
        when(repository.contarPorRut(RUT)).thenReturn(1);
        var error = assertThrows(ResponseStatusException.class, () -> service.aprobar(ID));
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verify(repository, never()).crearFuncionario(any());
    }

    @Test void rechazaCorreoInstitucionalDuplicado() throws Exception {
        prepararSolicitud("Habilitacion", "Pendiente", usuario(), "[]", "[]", "[]", "[]", "[]");
        when(repository.contarPorRut(RUT)).thenReturn(0);
        when(repository.contarPorCorreoInstitucional("persona@gore.cl")).thenReturn(1);
        var error = assertThrows(ResponseStatusException.class, () -> service.aprobar(ID));
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verify(repository, never()).crearFuncionario(any());
    }

    @Test void rechazaTipoDistintoDeHabilitacion() {
        when(solicitudes.bloquearParaProceso(ID)).thenReturn(Optional.of(row("Modificacion", "Pendiente", "{}", "{}")));
        var error = assertThrows(ResponseStatusException.class, () -> service.aprobar(ID));
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verify(repository, never()).crearFuncionario(any());
    }

    @Test void rechazaSolicitudYaProcesada() {
        when(solicitudes.bloquearParaProceso(ID)).thenReturn(Optional.of(row("Habilitacion", "Procesada", "{}", "{}")));
        var error = assertThrows(ResponseStatusException.class, () -> service.aprobar(ID));
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
    }

    @Test void rechazaCampoObligatorioAusente() throws Exception {
        prepararSolicitud("Habilitacion", "Pendiente", "{\"rut\":\"" + RUT + "\"}", "[]", "[]", "[]", "[]", "[]");
        var error = assertThrows(ResponseStatusException.class, () -> service.aprobar(ID));
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    }

    @Test void rechazaFechaIngresoInvalida() throws Exception {
        String user = usuario().replace("2026-11-10", "10/11/2026");
        prepararSolicitud("Habilitacion", "Pendiente", user, "[]", "[]", "[]", "[]", "[]");
        prepararBaseSinAccesos();
        var error = assertThrows(ResponseStatusException.class, () -> service.aprobar(ID));
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    }

    @Test void rechazaDecisionPendienteYCodigoInexistente() throws Exception {
        String original = "[{\"codigo\":\"APP-1\",\"recurso\":\"Aplicación\"}]";
        String pending = "[{\"claveOrigen\":\"accesos:0\",\"codigo\":\"APP-1\",\"idSistema\":1,\"decision\":\"PENDIENTE\"}]";
        prepararSolicitud("Habilitacion", "Pendiente", usuario(), original, "[]", "[]", "[]", pending);
        when(repository.contarPorRut(RUT)).thenReturn(0);
        when(repository.contarPorCorreoInstitucional("persona@gore.cl")).thenReturn(0);
        when(repository.contarUnidad(5)).thenReturn(1);
        when(repository.buscarSistemas(List.of("APP-1"))).thenReturn(List.of(sistema("APP-1", 1, "Activo")));
        var error = assertThrows(ResponseStatusException.class, () -> service.aprobar(ID));
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    }

    @Test void rechazaCodigoDeCatalogoInexistenteAunqueLaDecisionSeaNoHabilitar() throws Exception {
        String original = "[{\"codigo\":\"MISSING-1\"}]";
        String preparado = "[{\"claveOrigen\":\"accesos:0\",\"codigo\":\"MISSING-1\",\"idSistema\":null,\"decision\":\"NO_HABILITAR\"}]";
        prepararSolicitud("Habilitacion", "Pendiente", usuario(), original, "[]", "[]", "[]", preparado);
        prepararBaseSinAccesos();
        when(repository.buscarSistemas(List.of("MISSING-1"))).thenReturn(List.of());
        var error = assertThrows(ResponseStatusException.class, () -> service.aprobar(ID));
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
    }

    @Test void creaUnAccesoConPerfilesSeleccionadosCuandoCompartenCodigo() throws Exception {
        String originales = "[{\"codigo\":\"APP-001\",\"perfil\":\"Sujeto pasivo\"},{\"codigo\":\"APP-001\",\"perfil\":\"Sujeto activo\"}]";
        String preparados = "[{\"claveOrigen\":\"plataformas:0\",\"codigo\":\"APP-001\",\"idSistema\":6,\"perfil\":\"Sujeto pasivo\",\"decision\":\"HABILITAR\"},"
                + "{\"claveOrigen\":\"plataformas:1\",\"codigo\":\"APP-001\",\"idSistema\":6,\"perfil\":\"Sujeto activo\",\"decision\":\"NO_HABILITAR\"}]";
        prepararSolicitud("Habilitacion", "Pendiente", usuario(), "[]", "[]", originales, "[]", "[]",
                "[]", "[]", preparados, "[]", "[]", "[]");
        prepararBaseSinAccesos();
        when(repository.buscarSistemas(List.of("APP-001"))).thenReturn(List.of(new SistemaRow("APP-001", 6, "Ley de Lobby", "Activo", "Otras plataformas", "")));
        when(repository.crearFuncionario(any())).thenReturn(81);
        when(repository.crearAuditoria(eq(ID), eq(81), eq(47), any()))
                .thenReturn(new AuditoriaRow(92, OffsetDateTime.now()));
        when(solicitudes.marcarProcesada(ID)).thenReturn(1);

        service.aprobar(ID);

        verify(repository).crearAcceso(81, 6, 47, "Perfiles habilitados: Sujeto pasivo", null);
        verify(repository, org.mockito.Mockito.times(1)).crearAcceso(any(), any(), any(), any(), any());
        verify(repository, org.mockito.Mockito.times(1)).crearAcceso(any(), any(), any(), any(), any());
    }

    @Test void consolidaSoloPerfilesHabilitadosDeLeyDeLobbyEnUnAcceso() throws Exception {
        String originales = "[{\"codigo\":\"APP-001\",\"perfil\":\"Sujeto pasivo\"},{\"codigo\":\"APP-001\",\"perfil\":\"Sujeto activo\"},{\"codigo\":\"APP-001\",\"perfil\":\"Administrador\"},{\"codigo\":\"APP-001\",\"perfil\":\"Asistente técnico\"}]";
        String preparados = "[{\"claveOrigen\":\"plataformas:0\",\"codigo\":\"APP-001\",\"idSistema\":97,\"decision\":\"HABILITAR\"},{\"claveOrigen\":\"plataformas:1\",\"codigo\":\"APP-001\",\"idSistema\":97,\"decision\":\"NO_HABILITAR\"},{\"claveOrigen\":\"plataformas:2\",\"codigo\":\"APP-001\",\"idSistema\":97,\"decision\":\"HABILITAR\"},{\"claveOrigen\":\"plataformas:3\",\"codigo\":\"APP-001\",\"idSistema\":97,\"decision\":\"NO_HABILITAR\"}]";
        prepararSolicitud("Habilitacion", "Pendiente", usuario(), "[]", "[]", originales, "[]", "[]", "[]", "[]", preparados, "[]", "[]", "[]");
        prepararBaseSinAccesos();
        when(repository.buscarSistemas(List.of("APP-001"))).thenReturn(List.of(new SistemaRow("APP-001", 97, "Ley de Lobby", "Activo", "Otras plataformas", "")));
        when(repository.crearFuncionario(any())).thenReturn(81);
        when(repository.crearAuditoria(eq(ID), eq(81), eq(47), any())).thenReturn(new AuditoriaRow(92, OffsetDateTime.now()));
        when(solicitudes.marcarProcesada(ID)).thenReturn(1);

        service.aprobar(ID);

        verify(repository).crearAcceso(81, 97, 47, "Perfiles habilitados: Sujeto pasivo; Administrador", null);
        verify(repository, org.mockito.Mockito.times(1)).crearAcceso(any(), any(), any(), any(), any());
    }

    @Test void sisrecConservaSoloPerfilesHabilitadosYNoDuplicaAcceso() throws Exception {
        String originales = "[{\"codigo\":\"APP-006\",\"perfil\":\"Administrador\"},{\"codigo\":\"APP-006\",\"perfil\":\"Analista ejecutor\"},{\"codigo\":\"APP-006\",\"perfil\":\"Perfil Lectura\"}]";
        String preparados = "[{\"claveOrigen\":\"plataformas:0\",\"codigo\":\"APP-006\",\"idSistema\":106,\"decision\":\"NO_HABILITAR\"},{\"claveOrigen\":\"plataformas:1\",\"codigo\":\"APP-006\",\"idSistema\":106,\"decision\":\"HABILITAR\"},{\"claveOrigen\":\"plataformas:2\",\"codigo\":\"APP-006\",\"idSistema\":106,\"decision\":\"HABILITAR\"}]";
        prepararSolicitud("Habilitacion", "Pendiente", usuario(), "[]", "[]", originales, "[]", "[]", "[]", "[]", preparados, "[]", "[]", "[]");
        prepararBaseSinAccesos();
        when(repository.buscarSistemas(List.of("APP-006"))).thenReturn(List.of(new SistemaRow("APP-006", 106, "SISREC", "Activo", "Otras plataformas", "")));
        when(repository.crearFuncionario(any())).thenReturn(81);
        when(repository.crearAuditoria(eq(ID), eq(81), eq(47), any())).thenReturn(new AuditoriaRow(92, OffsetDateTime.now()));
        when(solicitudes.marcarProcesada(ID)).thenReturn(1);

        service.aprobar(ID);

        verify(repository).crearAcceso(81, 106, 47, "Perfiles habilitados: Analista ejecutor; Perfil Lectura", null);
        verify(repository, org.mockito.Mockito.times(1)).crearAcceso(any(), any(), any(), any(), any());
    }

    @Test void noCreaAccesoCuandoNingunPerfilEsHabilitado() throws Exception {
        String originales = "[{\"codigo\":\"APP-001\",\"perfil\":\"Sujeto pasivo\"},{\"codigo\":\"APP-001\",\"perfil\":\"Sujeto activo\"}]";
        String preparados = "[{\"claveOrigen\":\"plataformas:0\",\"codigo\":\"APP-001\",\"idSistema\":97,\"decision\":\"NO_HABILITAR\"},{\"claveOrigen\":\"plataformas:1\",\"codigo\":\"APP-001\",\"idSistema\":97,\"decision\":\"NO_HABILITAR\"}]";
        prepararSolicitud("Habilitacion", "Pendiente", usuario(), "[]", "[]", originales, "[]", "[]", "[]", "[]", preparados, "[]", "[]", "[]");
        prepararBaseSinAccesos();
        when(repository.buscarSistemas(List.of("APP-001"))).thenReturn(List.of(new SistemaRow("APP-001", 97, "Ley de Lobby", "Activo", "Otras plataformas", "")));
        when(repository.crearFuncionario(any())).thenReturn(81);
        when(repository.crearAuditoria(eq(ID), eq(81), eq(47), any())).thenReturn(new AuditoriaRow(92, OffsetDateTime.now()));
        when(solicitudes.marcarProcesada(ID)).thenReturn(1);

        service.aprobar(ID);

        verify(repository, never()).crearAcceso(any(), any(), any(), any(), any());
    }

    @Test void canonizaPerfilesDePlataformasDeduplicaYConservaFormatoDeObservaciones() throws Exception {
        String originales = "[{\"codigo\":\"APP-002\",\"perfil\":\"ADMINISTRADOR\"},"
                + "{\"codigo\":\"APP-002\",\"perfil\":\" administrador  \"},"
                + "{\"codigo\":\"APP-002\",\"perfil\":\"OFICINA   DE PARTES\"},"
                + "{\"codigo\":\"APP-002\",\"perfil\":\"VER RESERVADOS\"},"
                + "{\"codigo\":\"APP-001\",\"perfil\":\"SUJETO PASIVO\"},"
                + "{\"codigo\":\"APP-001\",\"perfil\":\"ASISTENTE TECNICO\"}]";
        String preparados = "[{\"claveOrigen\":\"plataformas:0\",\"codigo\":\"APP-002\",\"idSistema\":98,\"decision\":\"HABILITAR\"},"
                + "{\"claveOrigen\":\"plataformas:1\",\"codigo\":\"APP-002\",\"idSistema\":98,\"decision\":\"HABILITAR\"},"
                + "{\"claveOrigen\":\"plataformas:2\",\"codigo\":\"APP-002\",\"idSistema\":98,\"decision\":\"HABILITAR\"},"
                + "{\"claveOrigen\":\"plataformas:3\",\"codigo\":\"APP-002\",\"idSistema\":98,\"decision\":\"HABILITAR\"},"
                + "{\"claveOrigen\":\"plataformas:4\",\"codigo\":\"APP-001\",\"idSistema\":97,\"decision\":\"HABILITAR\"},"
                + "{\"claveOrigen\":\"plataformas:5\",\"codigo\":\"APP-001\",\"idSistema\":97,\"decision\":\"HABILITAR\"}]";
        prepararSolicitud("Habilitacion", "Pendiente", usuario(), "[]", "[]", originales, "[]", "[]",
                "[]", "[]", preparados, "[]", "[]", "[]");
        prepararBaseSinAccesos();
        when(repository.buscarSistemas(List.of("APP-002", "APP-001"))).thenReturn(List.of(
                new SistemaRow("APP-002", 98, "DocDigital", "Activo", "Otras plataformas", ""),
                new SistemaRow("APP-001", 97, "Ley de Lobby", "Activo", "Otras plataformas", "")));
        when(repository.crearFuncionario(any())).thenReturn(81);
        when(repository.crearAuditoria(eq(ID), eq(81), eq(47), any()))
                .thenReturn(new AuditoriaRow(92, OffsetDateTime.now()));
        when(solicitudes.marcarProcesada(ID)).thenReturn(1);

        service.aprobar(ID);

        verify(repository).crearAcceso(81, 98, 47,
                "Perfiles habilitados: Administrador; Oficina de Partes; Ver reservados", null);
        verify(repository).crearAcceso(81, 97, 47,
                "Perfiles habilitados: Sujeto pasivo; Asistente técnico", null);
    }

    @Test void combinaPerfilesSolicitadosYDirectosSoloAlAprobarLosPerfilesSeleccionados() throws Exception {
        String original = "{\"tipoSolicitud\":\"Habilitacion\",\"methasysSolicitado\":false,"
                + "\"usuario\":{},\"accesos\":[],\"intranets\":[],"
                + "\"plataformas\":[{\"codigo\":\"APP-001\",\"perfil\":\"SUJETO ACTIVO\"},"
                + "{\"codigo\":\"APP-001\",\"perfil\":\"Sujeto pasivo\"}],"
                + "\"carpetas\":[],\"gruposCorreo\":[]}";
        String preparacion = "{\"schemaVersion\":1,\"usuario\":" + usuario()
                + ",\"accesos\":[],\"intranets\":[],\"plataformas\":["
                + "{\"claveOrigen\":\"plataformas:0\",\"codigo\":\"APP-001\",\"idSistema\":97,\"perfil\":\"SUJETO ACTIVO\",\"decision\":\"HABILITAR\"},"
                + "{\"claveOrigen\":\"plataformas:1\",\"codigo\":\"APP-001\",\"idSistema\":97,\"perfil\":\"Sujeto pasivo\",\"decision\":\"NO_HABILITAR\"}],"
                + "\"accesosDirectos\":[{\"fuente\":\"plataformas\",\"codigo\":\"APP-001\","
                + "\"idSistema\":97,\"perfil\":\"Administrador\",\"decision\":\"HABILITAR\"}],"
                + "\"carpetas\":[],\"gruposCorreo\":[],\"methasys\":[]}";
        when(solicitudes.bloquearParaProceso(ID)).thenReturn(Optional.of(row("Habilitacion", "Pendiente", original, preparacion)));
        prepararBaseSinAccesos();
        when(repository.buscarSistemas(List.of("APP-001"))).thenReturn(List.of(
                new SistemaRow("APP-001", 97, "Ley de Lobby", "Activo", "Otras plataformas institucionales", "")));
        when(repository.crearFuncionario(any())).thenReturn(81);
        when(repository.crearAuditoria(eq(ID), eq(81), eq(47), any()))
                .thenReturn(new AuditoriaRow(92, OffsetDateTime.now()));
        when(solicitudes.marcarProcesada(ID)).thenReturn(1);

        service.aprobar(ID);

        verify(repository).crearAcceso(81, 97, 47, "Perfiles habilitados: Sujeto activo; Administrador", null);
    }

    @Test void rechazaUnPerfilDirectoQueYaFueSolicitadoAunqueCambienMayusculasEspaciosYTildes() throws Exception {
        String original = "{\"tipoSolicitud\":\"Habilitacion\",\"methasysSolicitado\":false,"
                + "\"usuario\":{},\"accesos\":[],\"intranets\":[],"
                + "\"plataformas\":[{\"codigo\":\"APP-001\",\"perfil\":\"ASISTENTE TECNICO\"}],"
                + "\"carpetas\":[],\"gruposCorreo\":[]}";
        String preparacion = "{\"schemaVersion\":1,\"usuario\":" + usuario()
                + ",\"accesos\":[],\"intranets\":[],\"plataformas\":["
                + "{\"claveOrigen\":\"plataformas:0\",\"codigo\":\"APP-001\",\"idSistema\":97,\"perfil\":\"ASISTENTE TECNICO\",\"decision\":\"HABILITAR\"}],"
                + "\"accesosDirectos\":[{\"fuente\":\"plataformas\",\"codigo\":\"APP-001\","
                + "\"idSistema\":97,\"perfil\":\"  Asistente   técnico  \",\"decision\":\"NO_HABILITAR\"}],"
                + "\"carpetas\":[],\"gruposCorreo\":[],\"methasys\":[]}";
        when(solicitudes.bloquearParaProceso(ID)).thenReturn(Optional.of(row("Habilitacion", "Pendiente", original, preparacion)));
        prepararBaseSinAccesos();

        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.aprobar(ID));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verify(repository, never()).crearFuncionario(any());
        verify(repository, never()).crearAcceso(any(), any(), any(), any(), any());
    }

    @Test void rechazaUnPerfilDirectoFueraDelCatalogoAutorizado() throws Exception {
        String original = "{\"tipoSolicitud\":\"Habilitacion\",\"methasysSolicitado\":false,"
                + "\"usuario\":{},\"accesos\":[],\"intranets\":[],\"plataformas\":[],"
                + "\"carpetas\":[],\"gruposCorreo\":[]}";
        String preparacion = "{\"schemaVersion\":1,\"usuario\":" + usuario()
                + ",\"accesos\":[],\"intranets\":[],\"plataformas\":[],"
                + "\"accesosDirectos\":[{\"fuente\":\"plataformas\",\"codigo\":\"APP-001\","
                + "\"idSistema\":97,\"perfil\":\"Perfil no autorizado\",\"decision\":\"HABILITAR\"}],"
                + "\"carpetas\":[],\"gruposCorreo\":[],\"methasys\":[]}";
        when(solicitudes.bloquearParaProceso(ID)).thenReturn(Optional.of(row("Habilitacion", "Pendiente", original, preparacion)));
        prepararBaseSinAccesos();

        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.aprobar(ID));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertTrue(error.getReason().contains("catálogo autorizado"));
        verify(repository, never()).crearFuncionario(any());
        verify(repository, never()).crearAcceso(any(), any(), any(), any(), any());
    }

    @Test void rechazaUnPerfilDirectoDeUnaCategoriaDistintaAOtrasPlataformas() throws Exception {
        String original = "{\"tipoSolicitud\":\"Habilitacion\",\"methasysSolicitado\":false,"
                + "\"usuario\":{},\"accesos\":[],\"intranets\":[],\"plataformas\":[],"
                + "\"carpetas\":[],\"gruposCorreo\":[]}";
        String preparacion = "{\"schemaVersion\":1,\"usuario\":" + usuario()
                + ",\"accesos\":[],\"intranets\":[],\"plataformas\":[],"
                + "\"accesosDirectos\":[{\"fuente\":\"plataformas\",\"codigo\":\"APP-001\","
                + "\"idSistema\":97,\"perfil\":\"Sujeto activo\",\"decision\":\"HABILITAR\"}],"
                + "\"carpetas\":[],\"gruposCorreo\":[],\"methasys\":[]}";
        when(solicitudes.bloquearParaProceso(ID)).thenReturn(Optional.of(row("Habilitacion", "Pendiente", original, preparacion)));
        prepararBaseSinAccesos();
        when(repository.buscarSistemas(List.of("APP-001"))).thenReturn(List.of(
                new SistemaRow("APP-001", 97, "Ley de Lobby", "Activo", "Plataformas institucionales", "")));

        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.aprobar(ID));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertTrue(error.getReason().contains("Otras plataformas institucionales"));
        verify(repository, never()).crearFuncionario(any());
    }

    @Test void perfilDesconocidoBloqueaAprobacionSinCrearAccesosNiCambiarEstado() throws Exception {
        String originales = "[{\"codigo\":\"APP-002\",\"perfil\":\"ACCESO DOCDIGITAL\"}]";
        String preparados = "[{\"claveOrigen\":\"plataformas:0\",\"codigo\":\"APP-002\",\"idSistema\":98,\"decision\":\"HABILITAR\"}]";
        prepararSolicitud("Habilitacion", "Pendiente", usuario(), "[]", "[]", originales, "[]", "[]",
                "[]", "[]", preparados, "[]", "[]", "[]");
        prepararBaseSinAccesos();
        when(repository.buscarSistemas(List.of("APP-002"))).thenReturn(List.of(
                new SistemaRow("APP-002", 98, "DocDigital", "Activo", "Otras plataformas", "")));

        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.aprobar(ID));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertTrue(error.getReason().contains("APP-002"));
        assertTrue(error.getReason().contains("DocDigital"));
        assertTrue(error.getReason().contains("ACCESO DOCDIGITAL"));
        verify(repository, never()).crearFuncionario(any());
        verify(repository, never()).crearAcceso(any(), any(), any(), any(), any());
        verify(solicitudes, never()).marcarProcesada(ID);
    }

    @Test void rechazaPerfilDesconocidoAunqueSeHayaMarcadoNoHabilitar() throws Exception {
        String originales = "[{\"codigo\":\"APP-002\",\"perfil\":\"Administrador aproximado\"}]";
        String preparados = "[{\"claveOrigen\":\"plataformas:0\",\"codigo\":\"APP-002\",\"idSistema\":98,\"decision\":\"NO_HABILITAR\"}]";
        prepararSolicitud("Habilitacion", "Pendiente", usuario(), "[]", "[]", originales, "[]", "[]", "[]", "[]", preparados, "[]", "[]", "[]");
        prepararBaseSinAccesos();
        when(repository.buscarSistemas(List.of("APP-002"))).thenReturn(List.of(new SistemaRow("APP-002", 98, "DocDigital", "Activo", "Otras plataformas", "")));

        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.aprobar(ID));

        assertTrue(error.getReason().contains("Administrador aproximado"));
        verify(repository, never()).crearFuncionario(any());
        verify(repository, never()).crearAcceso(any(), any(), any(), any(), any());
        verify(solicitudes, never()).marcarProcesada(ID);
    }

    @Test void rechazaPerfilVacioEnPlataformaQueExigePerfil() throws Exception {
        String originales = "[{\"codigo\":\"APP-001\",\"perfil\":\"   \"}]";
        String preparados = "[{\"claveOrigen\":\"plataformas:0\",\"codigo\":\"APP-001\",\"idSistema\":97,\"decision\":\"HABILITAR\"}]";
        prepararSolicitud("Habilitacion", "Pendiente", usuario(), "[]", "[]", originales, "[]", "[]", "[]", "[]", preparados, "[]", "[]", "[]");
        prepararBaseSinAccesos();
        when(repository.buscarSistemas(List.of("APP-001"))).thenReturn(List.of(new SistemaRow("APP-001", 97, "Ley de Lobby", "Activo", "Otras plataformas", "")));

        assertThrows(ResponseStatusException.class, () -> service.aprobar(ID));
        verify(repository, never()).crearFuncionario(any());
    }

    @Test void noCreaAccesoFirmaGobSiDecisionEsNoHabilitar() throws Exception {
        String originales = "[{\"codigo\":\"APP-007\",\"recurso\":\"FirmaGob\",\"perfil\":\"FIRMAGOB\"}]";
        String preparados = "[{\"claveOrigen\":\"plataformas:0\",\"codigo\":\"APP-007\",\"idSistema\":107,\"decision\":\"NO_HABILITAR\"}]";
        prepararSolicitud("Habilitacion", "Pendiente", usuario(), "[]", "[]", originales, "[]", "[]", "[]", "[]", preparados, "[]", "[]", "[]");
        prepararBaseSinAccesos();
        when(repository.buscarSistemas(List.of("APP-007"))).thenReturn(List.of(new SistemaRow("APP-007", 107, "FirmaGob", "Activo", "Otras plataformas", "")));
        when(repository.crearFuncionario(any())).thenReturn(81);
        when(repository.crearAuditoria(eq(ID), eq(81), eq(47), any())).thenReturn(new AuditoriaRow(92, OffsetDateTime.now()));
        when(solicitudes.marcarProcesada(ID)).thenReturn(1);

        service.aprobar(ID);

        verify(repository, never()).crearAcceso(any(), any(), any(), any(), any());
    }

    @Test void expandePerfilCombinadoDeTransparenciaEnTresPerfilesIndividuales() throws Exception {
        String originales = "[{\"codigo\":\"APP-005\",\"perfil\":\"ENCARGADO TRANSPARENCIA / GENERADOR / REVISOR\"}]";
        String preparados = "[{\"claveOrigen\":\"plataformas:0\",\"codigo\":\"APP-005\",\"idSistema\":101,\"decision\":\"HABILITAR\"}]";
        prepararSolicitud("Habilitacion", "Pendiente", usuario(), "[]", "[]", originales, "[]", "[]",
                "[]", "[]", preparados, "[]", "[]", "[]");
        prepararBaseSinAccesos();
        when(repository.buscarSistemas(List.of("APP-005"))).thenReturn(List.of(
                new SistemaRow("APP-005", 101, "Transparencia", "Activo", "Otras plataformas", "")));
        when(repository.crearFuncionario(any())).thenReturn(81);
        when(repository.crearAuditoria(eq(ID), eq(81), eq(47), any()))
                .thenReturn(new AuditoriaRow(92, OffsetDateTime.now()));
        when(solicitudes.marcarProcesada(ID)).thenReturn(1);

        service.aprobar(ID);

        verify(repository).crearAcceso(81, 101, 47,
                "Perfiles habilitados: Encargado Transparencia; Generador; Revisor", null);
    }

    @Test void creaAccesoFirmaGobSinGuardarSuIdentificadorComoPerfil() throws Exception {
        String originales = "[{\"codigo\":\"APP-007\",\"recurso\":\"FirmaGob\",\"perfil\":\"FIRMAGOB\"}]";
        String preparados = "[{\"claveOrigen\":\"plataformas:0\",\"codigo\":\"APP-007\",\"idSistema\":107,\"decision\":\"HABILITAR\"}]";
        prepararSolicitud("Habilitacion", "Pendiente", usuario(), "[]", "[]", originales, "[]", "[]",
                "[]", "[]", preparados, "[]", "[]", "[]");
        prepararBaseSinAccesos();
        when(repository.buscarSistemas(List.of("APP-007"))).thenReturn(List.of(
                new SistemaRow("APP-007", 107, "FirmaGob", "Activo", "Otras plataformas", "")));
        when(repository.crearFuncionario(any())).thenReturn(81);
        when(repository.crearAuditoria(eq(ID), eq(81), eq(47), any()))
                .thenReturn(new AuditoriaRow(92, OffsetDateTime.now()));
        when(solicitudes.marcarProcesada(ID)).thenReturn(1);

        service.aprobar(ID);

        verify(repository).crearAcceso(81, 107, 47, null, null);
    }

    @Test void perfilValidoDeOtraPlataformaSigueSiendoRechazado() throws Exception {
        String originales = "[{\"codigo\":\"APP-002\",\"perfil\":\"Sujeto pasivo\"}]";
        String preparados = "[{\"claveOrigen\":\"plataformas:0\",\"codigo\":\"APP-002\",\"idSistema\":98,\"decision\":\"HABILITAR\"}]";
        prepararSolicitud("Habilitacion", "Pendiente", usuario(), "[]", "[]", originales, "[]", "[]",
                "[]", "[]", preparados, "[]", "[]", "[]");
        prepararBaseSinAccesos();
        when(repository.buscarSistemas(List.of("APP-002"))).thenReturn(List.of(
                new SistemaRow("APP-002", 98, "DocDigital", "Activo", "Otras plataformas", "")));

        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.aprobar(ID));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verify(repository, never()).crearFuncionario(any());
        verify(repository, never()).crearAcceso(any(), any(), any(), any(), any());
        verify(solicitudes, never()).marcarProcesada(ID);
    }

    @Test void creaAccesoConCodigoPropioPorCadaSistemaYGuardaPermisoDeCarpeta() throws Exception {
        String carpetas = "[{\"codigo\":\"FOLDER-1\",\"permiso\":\"LECTURA\"}]";
        String plataformas = "[{\"codigo\":\"APP-006\",\"perfil\":\"Analista ejecutor\"}]";
        String prepCarpetas = "[{\"claveOrigen\":\"carpetas:0\",\"codigo\":\"FOLDER-1\",\"idSistema\":7,\"permisoSolicitado\":\"LECTURA\",\"decision\":\"HABILITAR\"}]";
        String prepPlataformas = "[{\"claveOrigen\":\"plataformas:0\",\"codigo\":\"APP-006\",\"idSistema\":8,\"perfil\":\"Analista ejecutor\",\"decision\":\"HABILITAR\"}]";
        prepararSolicitud("Habilitacion", "En Proceso", usuario(), "[]", "[]", plataformas, carpetas, "[]",
                "[]", "[]", prepPlataformas, prepCarpetas, "[]", "[]");
        prepararBaseSinAccesos();
        when(repository.buscarSistemas(List.of("FOLDER-1", "APP-006"))).thenReturn(List.of(
                sistema("FOLDER-1", 7, "Activo"), new SistemaRow("APP-006", 8, "SISREC", "Activo", "Otras plataformas", "")));
        when(repository.crearFuncionario(any())).thenReturn(81);
        when(repository.crearAuditoria(eq(ID), eq(81), eq(47), any()))
                .thenReturn(new AuditoriaRow(92, OffsetDateTime.now()));
        when(solicitudes.marcarProcesada(ID)).thenReturn(1);

        service.aprobar(ID);

        verify(repository).crearAcceso(81, 7, 47, null, "LECTURA");
        verify(repository).crearAcceso(81, 8, 47, "Perfiles habilitados: Analista ejecutor", null);
    }

    @Test void aplicaPermisoPreparadoYRegistraOriginalYFinalEnSnapshot() throws Exception {
        String original = "[{\"codigo\":\"FOLDER-1\",\"permiso\":\"LECTURA\"}]";
        String preparado = "[{\"claveOrigen\":\"carpetas:0\",\"codigo\":\"FOLDER-1\",\"idSistema\":7,"
                + "\"permisoSolicitado\":\"LECTURA\",\"permisoPreparado\":\"LECTURA Y ESCRITURA\",\"decision\":\"HABILITAR\"}]";
        prepararSolicitud("Habilitacion", "Pendiente", usuario(), "[]", "[]", "[]", original,
                "[]", "[]", "[]", "[]", preparado, "[]", "[]");
        prepararBaseSinAccesos();
        when(repository.buscarSistemas(List.of("FOLDER-1"))).thenReturn(List.of(sistema("FOLDER-1", 7, "Activo")));
        when(repository.crearFuncionario(any())).thenReturn(81);
        when(repository.crearAuditoria(eq(ID), eq(81), eq(47), any())).thenReturn(new AuditoriaRow(92, OffsetDateTime.now()));
        when(solicitudes.marcarProcesada(ID)).thenReturn(1);

        service.aprobar(ID);

        verify(repository).crearAcceso(81, 7, 47, null, "LECTURA Y ESCRITURA");
        ArgumentCaptor<String> resumen = ArgumentCaptor.forClass(String.class);
        verify(repository).crearAuditoria(eq(ID), eq(81), eq(47), resumen.capture());
        var snapshot = new ObjectMapper().readTree(resumen.getValue());
        var carpeta = snapshot.path("carpetasEvaluadas").get(0);
        assertEquals("LECTURA", carpeta.path("permisoOriginal").asString());
        assertEquals("LECTURA Y ESCRITURA", carpeta.path("permisoSeleccionado").asString());
        assertEquals("LECTURA Y ESCRITURA", carpeta.path("permisoAplicado").asString());
        assertEquals("HABILITAR", carpeta.path("decision").asString());
        assertTrue(carpeta.path("permisoModificado").asBoolean());
        assertEquals("LECTURA Y ESCRITURA", snapshot.path("accesos").get(0).path("permisoCarpeta").asString());
    }

    @Test void registraCarpetaNoHabilitadaSinCrearAccesoActivo() throws Exception {
        String original = "[{\"codigo\":\"FOLDER-1\",\"permiso\":\"LECTURA\"}]";
        String preparado = "[{\"claveOrigen\":\"carpetas:0\",\"codigo\":\"FOLDER-1\",\"idSistema\":7,"
                + "\"permisoSolicitado\":\"LECTURA\",\"permisoPreparado\":\"LECTURA Y ESCRITURA\",\"decision\":\"NO_HABILITAR\"}]";
        prepararSolicitud("Habilitacion", "Pendiente", usuario(), "[]", "[]", "[]", original,
                "[]", "[]", "[]", "[]", preparado, "[]", "[]");
        prepararBaseSinAccesos();
        when(repository.buscarSistemas(List.of("FOLDER-1"))).thenReturn(List.of(sistema("FOLDER-1", 7, "Activo")));
        when(repository.crearFuncionario(any())).thenReturn(81);
        when(repository.crearAuditoria(eq(ID), eq(81), eq(47), any())).thenReturn(new AuditoriaRow(92, OffsetDateTime.now()));
        when(solicitudes.marcarProcesada(ID)).thenReturn(1);

        service.aprobar(ID);

        verify(repository, never()).crearAcceso(any(), any(), any(), any(), any());
        ArgumentCaptor<String> resumen = ArgumentCaptor.forClass(String.class);
        verify(repository).crearAuditoria(eq(ID), eq(81), eq(47), resumen.capture());
        var snapshot = new ObjectMapper().readTree(resumen.getValue());
        assertTrue(snapshot.path("accesos").isEmpty());
        var carpeta = snapshot.path("carpetasEvaluadas").get(0);
        assertEquals("LECTURA", carpeta.path("permisoOriginal").asString());
        assertEquals("LECTURA Y ESCRITURA", carpeta.path("permisoSeleccionado").asString());
        assertEquals("NO_HABILITAR", carpeta.path("decision").asString());
        assertTrue(carpeta.path("permisoAplicado").isNull());
        assertTrue(carpeta.path("permisoModificado").asBoolean());
    }

    @Test void rechazaPermisoPreparadoInvalido() throws Exception {
        String original = "[{\"codigo\":\"FOLDER-1\",\"permiso\":\"LECTURA\"}]";
        String preparadoInvalido = "[{\"claveOrigen\":\"carpetas:0\",\"codigo\":\"FOLDER-1\",\"idSistema\":7,"
                + "\"permisoSolicitado\":\"LECTURA\",\"permisoPreparado\":\"TOTAL\",\"decision\":\"NO_HABILITAR\"}]";
        prepararSolicitud("Habilitacion", "Pendiente", usuario(), "[]", "[]", "[]", original,
                "[]", "[]", "[]", "[]", preparadoInvalido, "[]", "[]");
        var invalido = assertThrows(ResponseStatusException.class, () -> service.aprobar(ID));
        assertEquals(HttpStatus.BAD_REQUEST, invalido.getStatusCode());
        verify(repository, never()).crearFuncionario(any());
    }

    @Test void rechazaSiSeAlteraElPermisoOriginalDeJanis() throws Exception {
        String original = "[{\"codigo\":\"FOLDER-1\",\"permiso\":\"LECTURA\"}]";
        String originalAlterado = "[{\"claveOrigen\":\"carpetas:0\",\"codigo\":\"FOLDER-1\",\"idSistema\":7,"
                + "\"permisoSolicitado\":\"LECTURA Y ESCRITURA\",\"permisoPreparado\":\"LECTURA\",\"decision\":\"NO_HABILITAR\"}]";
        prepararSolicitud("Habilitacion", "Pendiente", usuario(), "[]", "[]", "[]", original,
                "[]", "[]", "[]", "[]", originalAlterado, "[]", "[]");
        prepararBaseSinAccesos();
        var modificado = assertThrows(ResponseStatusException.class, () -> service.aprobar(ID));
        assertEquals(HttpStatus.CONFLICT, modificado.getStatusCode(), modificado.getReason());
        verify(repository, never()).crearFuncionario(any());
    }

    @Test void bloqueaSistemaInactivoYGrupoDeCorreoNoEncontrado() throws Exception {
        String solicitados = "[{\"codigo\":\"APP-2\"}]";
        String accesos = "[{\"claveOrigen\":\"accesos:0\",\"codigo\":\"APP-2\",\"idSistema\":2,\"decision\":\"HABILITAR\"}]";
        prepararSolicitud("Habilitacion", "Pendiente", usuario(), solicitados, "[]", "[]", "[]", accesos);
        prepararBaseSinAccesos();
        when(repository.buscarSistemas(List.of("APP-2"))).thenReturn(List.of(sistema("APP-2", 2, "Inactivo")));
        var error = assertThrows(ResponseStatusException.class, () -> service.aprobar(ID));
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verify(repository, never()).crearFuncionario(any());

        prepararSolicitud("Habilitacion", "Pendiente", usuario(), "[]", "[]", "[]", "[]",
                "[{\"nombre\":\"Grupo\",\"correo\":\"grupo@gore.cl\"}]", "[]", "[]", "[]", "[]", "[]",
                "[{\"clavesOrigen\":[\"gruposCorreo:0\"],\"nombre\":\"Grupo\",\"correo\":\"grupo@gore.cl\",\"idGrupoCorreo\":null,\"decision\":\"HABILITAR\"}]");
        prepararBaseSinAccesos();
        when(repository.buscarGruposCorreo(List.of("grupo@gore.cl"))).thenReturn(List.of());
        var errorGrupo = assertThrows(ResponseStatusException.class, () -> service.aprobar(ID));
        assertEquals(HttpStatus.CONFLICT, errorGrupo.getStatusCode());
    }

    @Test void consolidaSolicitudesRepetidasDelMismoSistemaEnUnaRelacion() throws Exception {
        String original = "[{\"codigo\":\"APP-3\"},{\"codigo\":\"APP-3\"}]";
        String preparado = "[{\"claveOrigen\":\"accesos:0\",\"codigo\":\"APP-3\",\"idSistema\":3,\"decision\":\"HABILITAR\"},"
                + "{\"claveOrigen\":\"accesos:1\",\"codigo\":\"APP-3\",\"idSistema\":3,\"decision\":\"HABILITAR\"}]";
        prepararSolicitud("Habilitacion", "Pendiente", usuario(), original, "[]", "[]", "[]", preparado);
        prepararBaseSinAccesos();
        when(repository.buscarSistemas(List.of("APP-3"))).thenReturn(List.of(sistema("APP-3", 3, "Activo")));
        when(repository.crearFuncionario(any())).thenReturn(81);
        when(repository.crearAuditoria(eq(ID), eq(81), eq(47), any())).thenReturn(new AuditoriaRow(92, OffsetDateTime.now()));
        when(solicitudes.marcarProcesada(ID)).thenReturn(1);

        service.aprobar(ID);

        verify(repository).crearAcceso(81, 3, 47, null, null);
        verify(repository, org.mockito.Mockito.times(1)).crearAcceso(any(), any(), any(), any(), any());
    }

    @Test void creaRelacionDeGrupoSoloTrasResolverCatalogo() throws Exception {
        String grupo = "[{\"clavesOrigen\":[\"gruposCorreo:0\"],\"nombre\":\"Grupo\",\"correo\":\"grupo@gore.cl\",\"idGrupoCorreo\":12,\"decision\":\"HABILITAR\"}]";
        prepararSolicitud("Habilitacion", "Pendiente", usuario(), "[]", "[]", "[]", "[]",
                "[{\"nombre\":\"Grupo\",\"correo\":\"grupo@gore.cl\"}]", "[]", "[]", "[]", "[]", "[]", grupo);
        prepararBaseSinAccesos();
        when(repository.buscarGruposCorreo(List.of("grupo@gore.cl")))
                .thenReturn(List.of(new GrupoCorreoRow(12, "Grupo", "grupo@gore.cl")));
        when(repository.crearFuncionario(any())).thenReturn(81);
        when(repository.crearAuditoria(eq(ID), eq(81), eq(47), any())).thenReturn(new AuditoriaRow(92, OffsetDateTime.now()));
        when(solicitudes.marcarProcesada(ID)).thenReturn(1);

        service.aprobar(ID);

        verify(repository).crearRelacionGrupo(81, 12);
    }

    @Test void rechazaPermisosContradictoriosParaLaMismaCarpeta() throws Exception {
        String carpetas = "[{\"codigo\":\"FOLDER-2\",\"permiso\":\"LECTURA\"},{\"codigo\":\"FOLDER-2\",\"permiso\":\"LECTURA Y ESCRITURA\"}]";
        String preparadas = "[{\"claveOrigen\":\"carpetas:0\",\"codigo\":\"FOLDER-2\",\"idSistema\":9,\"permisoSolicitado\":\"LECTURA\",\"decision\":\"HABILITAR\"},"
                + "{\"claveOrigen\":\"carpetas:1\",\"codigo\":\"FOLDER-2\",\"idSistema\":9,\"permisoSolicitado\":\"LECTURA Y ESCRITURA\",\"decision\":\"HABILITAR\"}]";
        prepararSolicitud("Habilitacion", "Pendiente", usuario(), "[]", "[]", "[]", carpetas,
                "[]", "[]", "[]", "[]", preparadas, "[]", "[]");
        prepararBaseSinAccesos();
        when(repository.buscarSistemas(List.of("FOLDER-2"))).thenReturn(List.of(sistema("FOLDER-2", 9, "Activo")));
        var error = assertThrows(ResponseStatusException.class, () -> service.aprobar(ID));
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
    }

    @Test void segundaAprobacionDeLaMismaSolicitudProcesadaNoDuplicaAlFuncionario() throws Exception {
        String raw = "{\"usuario\":{\"rut\":\"99.000.001-8\"},\"tipoSolicitud\":\"Habilitacion\","
                + "\"methasysSolicitado\":false,\"accesos\":[],\"intranets\":[],\"plataformas\":[],\"carpetas\":[],\"gruposCorreo\":[]}";
        String prep = "{\"schemaVersion\":1,\"usuario\":" + usuario()
                + ",\"accesos\":[],\"intranets\":[],\"plataformas\":[],\"carpetas\":[],\"gruposCorreo\":[],\"methasys\":[]}";
        when(solicitudes.bloquearParaProceso(ID)).thenReturn(Optional.of(row("Habilitacion", "Pendiente", raw, prep)),
                Optional.of(row("Habilitacion", "Procesada", raw, prep)));
        prepararBaseSinAccesos();
        when(repository.crearFuncionario(any())).thenReturn(81);
        when(repository.crearAuditoria(eq(ID), eq(81), eq(47), any())).thenReturn(new AuditoriaRow(92, OffsetDateTime.now()));
        when(solicitudes.marcarProcesada(ID)).thenReturn(1);

        service.aprobar(ID);
        var error = assertThrows(ResponseStatusException.class, () -> service.aprobar(ID));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verify(repository, org.mockito.Mockito.times(1)).crearFuncionario(any());
    }

    @Test void versionDosValidaSetVigentePorIdsYRegistraLaReferenciaMethasys() throws Exception {
        String raw = "{\"usuario\":{},\"tipoSolicitud\":\"Habilitacion\",\"methasysSolicitado\":true,"
                + "\"accesos\":[],\"intranets\":[],\"plataformas\":[],\"carpetas\":[],\"gruposCorreo\":[]}";
        String prep = "{\"schemaVersion\":2,\"usuario\":" + usuario()
                + ",\"accesos\":[],\"intranets\":[],\"plataformas\":[],\"carpetas\":[],\"gruposCorreo\":[],"
                + "\"methasysSeleccion\":{\"idFuncionarioReferencia\":300,\"estadoConsulta\":\"COMPLETA\","
                + "\"perfiles\":[{\"idSistema\":61,\"codigo\":\"M-61\",\"decision\":\"HABILITAR\"}]}}";
        when(solicitudes.bloquearParaProceso(ID)).thenReturn(Optional.of(row("Habilitacion", "Pendiente", raw, prep)));
        prepararBaseSinAccesos();
        when(repository.contarFuncionario(300)).thenReturn(1);
        var methasys = new SistemaRow("M-61", 61, "Perfil Methasys", "Activo", "Methasys", "RRHH");
        when(repository.buscarMethasysHabilitados(300)).thenReturn(List.of(methasys));
        when(repository.buscarSistemas(List.of("M-61"))).thenReturn(List.of(methasys));
        when(repository.crearFuncionario(any())).thenReturn(81);
        when(repository.crearAuditoria(eq(ID), eq(81), eq(47), any())).thenReturn(new AuditoriaRow(92, OffsetDateTime.now()));
        when(solicitudes.marcarProcesada(ID)).thenReturn(1);

        service.aprobar(ID);

        verify(repository).crearAcceso(81, 61, 47, null, null);
        ArgumentCaptor<String> resumen = ArgumentCaptor.forClass(String.class);
        verify(repository).crearAuditoria(eq(ID), eq(81), eq(47), resumen.capture());
        var auditoria = new ObjectMapper().readTree(resumen.getValue()).path("methasysEvaluado");
        assertEquals(300, auditoria.path("idFuncionarioReferencia").asInt());
        assertEquals(61, auditoria.path("perfilesVigentes").get(0).path("idSistema").asInt());
    }

    @Test void versionDosBloqueaAprobacionCuandoElSetVigenteDeMethasysCambio() throws Exception {
        String raw = "{\"usuario\":{},\"tipoSolicitud\":\"Habilitacion\",\"methasysSolicitado\":true,"
                + "\"accesos\":[],\"intranets\":[],\"plataformas\":[],\"carpetas\":[],\"gruposCorreo\":[]}";
        String prep = "{\"schemaVersion\":2,\"usuario\":" + usuario()
                + ",\"accesos\":[],\"intranets\":[],\"plataformas\":[],\"carpetas\":[],\"gruposCorreo\":[],"
                + "\"methasysSeleccion\":{\"idFuncionarioReferencia\":300,\"estadoConsulta\":\"SIN_PERFILES\",\"perfiles\":[]}}";
        when(solicitudes.bloquearParaProceso(ID)).thenReturn(Optional.of(row("Habilitacion", "Pendiente", raw, prep)));
        prepararBaseSinAccesos();
        when(repository.contarFuncionario(300)).thenReturn(1);
        when(repository.buscarMethasysHabilitados(300)).thenReturn(List.of(
                new SistemaRow("M-61", 61, "Perfil Methasys", "Activo", "Methasys", "RRHH")));

        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.aprobar(ID));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verify(repository, never()).crearFuncionario(any());
        verify(repository, never()).crearAcceso(any(), any(), any(), any(), any());
    }

    @Test void versionDosPermiteRechazarMethasysSinReferenciaSinCrearAccesos() throws Exception {
        String raw = "{\"usuario\":{},\"tipoSolicitud\":\"Habilitacion\",\"methasysSolicitado\":true,"
                + "\"accesos\":[],\"intranets\":[],\"plataformas\":[],\"carpetas\":[],\"gruposCorreo\":[]}";
        String prep = "{\"schemaVersion\":2,\"usuario\":" + usuario()
                + ",\"accesos\":[],\"intranets\":[],\"plataformas\":[],\"carpetas\":[],\"gruposCorreo\":[],"
                + "\"methasysSeleccion\":{\"idFuncionarioReferencia\":null,\"estadoConsulta\":\"SIN_SELECCION\","
                + "\"perfiles\":[],\"decisionGlobal\":\"NO_HABILITAR\"}}";
        when(solicitudes.bloquearParaProceso(ID)).thenReturn(Optional.of(row("Habilitacion", "Pendiente", raw, prep)));
        prepararBaseSinAccesos();
        when(repository.crearFuncionario(any())).thenReturn(81);
        when(repository.crearAuditoria(eq(ID), eq(81), eq(47), any())).thenReturn(new AuditoriaRow(92, OffsetDateTime.now()));
        when(solicitudes.marcarProcesada(ID)).thenReturn(1);

        service.aprobar(ID);

        verify(repository, never()).buscarMethasysHabilitados(any());
        verify(repository, never()).crearAcceso(any(), any(), any(), any(), any());
    }

    @Test void versionDosSinReferenciaNoPuedeAprobarMethasys() throws Exception {
        String raw = "{\"usuario\":{},\"tipoSolicitud\":\"Habilitacion\",\"methasysSolicitado\":true,"
                + "\"accesos\":[],\"intranets\":[],\"plataformas\":[],\"carpetas\":[],\"gruposCorreo\":[]}";
        String prep = "{\"schemaVersion\":2,\"usuario\":" + usuario()
                + ",\"accesos\":[],\"intranets\":[],\"plataformas\":[],\"carpetas\":[],\"gruposCorreo\":[],"
                + "\"methasysSeleccion\":{\"idFuncionarioReferencia\":null,\"estadoConsulta\":\"SIN_SELECCION\","
                + "\"perfiles\":[],\"decisionGlobal\":\"HABILITAR\"}}";
        when(solicitudes.bloquearParaProceso(ID)).thenReturn(Optional.of(row("Habilitacion", "Pendiente", raw, prep)));
        prepararBaseSinAccesos();

        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.aprobar(ID));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verify(repository, never()).crearFuncionario(any());
    }

    @Test void errorPosteriorALaCreacionDelFuncionarioNoContinuaConAuditoriaNiEstadoFinal() throws Exception {
        String original = "[{\"codigo\":\"APP-4\"}]";
        String preparado = "[{\"claveOrigen\":\"accesos:0\",\"codigo\":\"APP-4\",\"idSistema\":4,\"decision\":\"HABILITAR\"}]";
        prepararSolicitud("Habilitacion", "Pendiente", usuario(), original, "[]", "[]", "[]", preparado);
        prepararBaseSinAccesos();
        when(repository.buscarSistemas(List.of("APP-4"))).thenReturn(List.of(sistema("APP-4", 4, "Activo")));
        when(repository.crearFuncionario(any())).thenReturn(81);
        doThrow(new IllegalStateException("fallo simulado")).when(repository).crearAcceso(81, 4, 47, null, null);

        assertThrows(IllegalStateException.class, () -> service.aprobar(ID));

        verify(repository, never()).crearAuditoria(any(), any(), any(), any());
        verify(solicitudes, never()).marcarProcesada(ID);
    }

    private void prepararBaseSinAccesos() {
        lenient().when(repository.contarPorRut(RUT)).thenReturn(0);
        lenient().when(repository.contarPorCorreoInstitucional("persona@gore.cl")).thenReturn(0);
        lenient().when(repository.contarUnidad(5)).thenReturn(1);
        lenient().when(repository.buscarUnidadSnapshot(5)).thenReturn(new SolicitudAprobacionRepository.UnidadSnapshot("Unidad", "Unidad"));
        lenient().when(repository.buscarSistemas(List.of())).thenReturn(List.of());
        lenient().when(repository.buscarGruposCorreo(List.of())).thenReturn(List.of());
    }

    private void prepararSolicitud(String tipo, String estado, String usuario, String accesosOriginal,
            String intranetsOriginal, String plataformasOriginal, String carpetasOriginal, String accesosPrep) throws Exception {
        prepararSolicitud(tipo, estado, usuario, accesosOriginal, intranetsOriginal, plataformasOriginal,
                carpetasOriginal, "[]", accesosPrep, "[]", "[]", "[]", "[]", "[]");
    }

    private void prepararSolicitud(String tipo, String estado, String usuario, String accesosOriginal,
            String intranetsOriginal, String plataformasOriginal, String carpetasOriginal, String gruposOriginal,
            String accesosPrep, String intranetsPrep, String plataformasPrep, String carpetasPrep,
            String methasysPrep, String gruposPrep) throws Exception {
        String prep = "{\"schemaVersion\":1,\"usuario\":" + usuario + ",\"accesos\":" + accesosPrep
                + ",\"intranets\":" + intranetsPrep + ",\"plataformas\":" + plataformasPrep
                + ",\"gruposCorreo\":" + gruposPrep + ",\"carpetas\":" + carpetasPrep
                + ",\"methasys\":" + methasysPrep + "}";
        String raw = "{\"usuario\":{\"rut\":\"99.000.001-8\"},\"tipoSolicitud\":\"Habilitacion\","
                + "\"methasysSolicitado\":false,\"accesos\":" + accesosOriginal + ",\"intranets\":" + intranetsOriginal
                + ",\"plataformas\":" + plataformasOriginal + ",\"carpetas\":" + carpetasOriginal
                + ",\"gruposCorreo\":" + gruposOriginal + "}";
        when(solicitudes.bloquearParaProceso(ID)).thenReturn(Optional.of(row(tipo, estado, raw, prep)));
    }

    private static String usuario() {
        return "{\"rut\":\"99000001-8\",\"primerNombre\":\"Persona\",\"segundoNombre\":\"\","
                + "\"primerApellido\":\"Prueba\",\"segundoApellido\":\"\",\"telefonoPersonal\":\"\","
                + "\"correoPersonal\":\"\",\"correoInstitucional\":\"persona@gore.cl\",\"cargo\":\"Analista\","
                + "\"calidadJuridica\":\"CONTRATA\",\"fechaIngreso\":\"2026-11-10\",\"idUnidadOrg\":5,\"idJefeDirecto\":null}";
    }

    private static SolicitudProcesoRow row(String tipo, String estado, String raw, String prep) {
        return new SolicitudProcesoRow(ID, "ACC-20261109-0002", tipo, estado, raw, prep);
    }

    private static SistemaRow sistema(String codigo, int id, String estado) {
        return new SistemaRow(codigo, id, codigo, estado, "Aplicaciones", "General");
    }
}
