package cl.gorearaucania.dti.modules.solicitud.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudAprobacionRepository;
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
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class SolicitudAprobacionServiceTest {
    private static final int ID = 14;
    private static final String RUT = "99000001-8";
    @Mock private SolicitudFichaRepository solicitudes;
    @Mock private SolicitudAprobacionRepository repository;
    private SolicitudAprobacionService service;

    @BeforeEach void setup() { service = new SolicitudAprobacionService(solicitudes, repository, new ObjectMapper()); }

    @Test void apruebaCreaFuncionarioAccesosGruposAuditoriaYProcesaSolicitud() throws Exception {
        prepararSolicitud("Habilitacion", "Pendiente", usuario(), "[]", "[]", "[]", "[]", "[]");
        prepararBaseSinAccesos();
        when(repository.crearFuncionario(any())).thenReturn(81);
        when(repository.crearAuditoria(eq(ID), eq(81), eq(47), any()))
                .thenReturn(new AuditoriaRow(92, OffsetDateTime.parse("2026-11-10T10:00:00-03:00")));
        when(solicitudes.marcarProcesada(ID)).thenReturn(1);

        var resultado = service.aprobar(ID);

        assertEquals("Procesado", resultado.estadoSolicitud());
        assertEquals(81, resultado.idFuncionario());
        assertEquals(92, resultado.idAuditoria());
        verify(repository).crearFuncionario(any());
        verify(repository).crearAuditoria(eq(ID), eq(81), eq(47), any());
        verify(solicitudes).marcarProcesada(ID);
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
        when(solicitudes.bloquearParaProceso(ID)).thenReturn(Optional.of(row("Habilitacion", "Procesado", "{}", "{}")));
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
        String originales = "[{\"codigo\":\"DOC-1\",\"perfil\":\"Revisor\"},{\"codigo\":\"DOC-1\",\"perfil\":\"Visador\"}]";
        String preparados = "[{\"claveOrigen\":\"plataformas:0\",\"codigo\":\"DOC-1\",\"idSistema\":6,\"perfil\":\"Revisor\",\"decision\":\"HABILITAR\"},"
                + "{\"claveOrigen\":\"plataformas:1\",\"codigo\":\"DOC-1\",\"idSistema\":6,\"perfil\":\"Visador\",\"decision\":\"NO_HABILITAR\"}]";
        prepararSolicitud("Habilitacion", "Pendiente", usuario(), "[]", "[]", originales, "[]", "[]",
                "[]", "[]", preparados, "[]", "[]", "[]");
        prepararBaseSinAccesos();
        when(repository.buscarSistemas(List.of("DOC-1"))).thenReturn(List.of(sistema("DOC-1", 6, "Activo")));
        when(repository.buscarResponsable("20354384-1")).thenReturn(List.of(47));
        when(repository.crearFuncionario(any())).thenReturn(81);
        when(repository.crearAuditoria(eq(ID), eq(81), eq(47), any()))
                .thenReturn(new AuditoriaRow(92, OffsetDateTime.now()));
        when(solicitudes.marcarProcesada(ID)).thenReturn(1);

        service.aprobar(ID);

        verify(repository).crearAcceso(81, 6, 47, "Perfiles habilitados: Revisor", null);
        verify(repository, org.mockito.Mockito.times(1)).crearAcceso(any(), any(), any(), any(), any());
    }

    @Test void creaAccesoConCodigoPropioPorCadaSistemaYGuardaPermisoDeCarpeta() throws Exception {
        String carpetas = "[{\"codigo\":\"FOLDER-1\",\"permiso\":\"LECTURA\"}]";
        String plataformas = "[{\"codigo\":\"PROF-1\",\"perfil\":\"Analista\"}]";
        String prepCarpetas = "[{\"claveOrigen\":\"carpetas:0\",\"codigo\":\"FOLDER-1\",\"idSistema\":7,\"permisoSolicitado\":\"LECTURA\",\"decision\":\"HABILITAR\"}]";
        String prepPlataformas = "[{\"claveOrigen\":\"plataformas:0\",\"codigo\":\"PROF-1\",\"idSistema\":8,\"perfil\":\"Analista\",\"decision\":\"HABILITAR\"}]";
        prepararSolicitud("Habilitacion", "En Proceso", usuario(), "[]", "[]", plataformas, carpetas, "[]",
                "[]", "[]", prepPlataformas, prepCarpetas, "[]", "[]");
        prepararBaseSinAccesos();
        when(repository.buscarSistemas(List.of("FOLDER-1", "PROF-1"))).thenReturn(List.of(
                sistema("FOLDER-1", 7, "Activo"), sistema("PROF-1", 8, "Activo")));
        when(repository.buscarResponsable("20354384-1")).thenReturn(List.of(47));
        when(repository.crearFuncionario(any())).thenReturn(81);
        when(repository.crearAuditoria(eq(ID), eq(81), eq(47), any()))
                .thenReturn(new AuditoriaRow(92, OffsetDateTime.now()));
        when(solicitudes.marcarProcesada(ID)).thenReturn(1);

        service.aprobar(ID);

        verify(repository).crearAcceso(81, 7, 47, null, "LECTURA");
        verify(repository).crearAcceso(81, 8, 47, "Perfiles habilitados: Analista", null);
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

    @Test void bloqueaSiNoHayUnRegistroUnicoDelResponsable() throws Exception {
        prepararSolicitud("Habilitacion", "Pendiente", usuario(), "[]", "[]", "[]", "[]", "[]");
        when(repository.contarPorRut(RUT)).thenReturn(0);
        when(repository.contarPorCorreoInstitucional("persona@gore.cl")).thenReturn(0);
        when(repository.contarUnidad(5)).thenReturn(1);
        when(repository.buscarSistemas(List.of())).thenReturn(List.of());
        when(repository.buscarResponsable("20354384-1")).thenReturn(List.of());
        var error = assertThrows(ResponseStatusException.class, () -> service.aprobar(ID));
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verify(repository, never()).crearFuncionario(any());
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
                Optional.of(row("Habilitacion", "Procesado", raw, prep)));
        prepararBaseSinAccesos();
        when(repository.crearFuncionario(any())).thenReturn(81);
        when(repository.crearAuditoria(eq(ID), eq(81), eq(47), any())).thenReturn(new AuditoriaRow(92, OffsetDateTime.now()));
        when(solicitudes.marcarProcesada(ID)).thenReturn(1);

        service.aprobar(ID);
        var error = assertThrows(ResponseStatusException.class, () -> service.aprobar(ID));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verify(repository, org.mockito.Mockito.times(1)).crearFuncionario(any());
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
        lenient().when(repository.buscarSistemas(List.of())).thenReturn(List.of());
        lenient().when(repository.buscarGruposCorreo(List.of())).thenReturn(List.of());
        lenient().when(repository.buscarResponsable("20354384-1")).thenReturn(List.of(47));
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
