package cl.gorearaucania.dti.modules.solicitud.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudFichaRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class SolicitudPreparacionServiceTest {
    @Mock private SolicitudFichaRepository repository;
    private SolicitudPreparacionService service;
    private final JsonMapper mapper = JsonMapper.builder().build();

    @BeforeEach void setUp() { service = new SolicitudPreparacionService(repository, mapper); }

    @Test
    void guardaUsuarioParcialYDevuelveLasOtrasSeccionesIntactas() throws Exception {
        String usuario = "{\"cargo\":\"Nuevo\",\"pisoUbicacion\":\"Piso 8\",\"codigoMethasys\":12345}";
        String completo = "{\"schemaVersion\":1,\"revision\":3,\"usuario\":" + usuario + ","
                + "\"accesos\":[{\"codigo\":\"APP-1\"}],\"gruposCorreo\":[{\"correo\":\"gore@example.cl\"}]}";
        when(repository.actualizarUsuarioPreparacion(7, 2, usuario))
                .thenReturn(Optional.of(new SolicitudFichaRepository.PreparacionGuardada(completo, "Pendiente")));

        var respuesta = service.guardarUsuario(7, 2, mapper.readTree(usuario));

        assertEquals(3, respuesta.datosJsonPreparacion().path("revision").asInt());
        assertEquals("Pendiente", respuesta.estadoSolicitud());
        assertEquals("APP-1", respuesta.datosJsonPreparacion().path("accesos").get(0).path("codigo").asString());
        assertEquals("gore@example.cl", respuesta.datosJsonPreparacion().path("gruposCorreo").get(0).path("correo").asString());
        assertEquals("Piso 8", respuesta.datosJsonPreparacion().path("usuario").path("pisoUbicacion").asString());
        assertEquals(12345, respuesta.datosJsonPreparacion().path("usuario").path("codigoMethasys").asInt());
        verify(repository).actualizarUsuarioPreparacion(7, 2, usuario);
    }

    @Test
    void informaConflictoDeVersionSinReintentarNiSobrescribir() throws Exception {
        when(repository.actualizarUsuarioPreparacion(7, 2, "{\"cargo\":\"Nuevo\"}")).thenReturn(Optional.empty());
        when(repository.estadoSolicitud(7)).thenReturn(Optional.of("Pendiente"));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.guardarUsuario(7, 2, mapper.readTree("{\"cargo\":\"Nuevo\"}")));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
    }

    @Test
    void guardadoCompletoRequiereRevisionEsperada() throws Exception {
        when(repository.actualizarPreparacion(org.mockito.ArgumentMatchers.eq(7), org.mockito.ArgumentMatchers.eq(4), anyString()))
                .thenReturn(Optional.of(new SolicitudFichaRepository.PreparacionGuardada(
                        "{\"schemaVersion\":1,\"revision\":5}", "Pendiente")));

        var respuesta = service.guardar(7, mapper.readTree("{\"schemaVersion\":1,\"revision\":4}"));

        assertEquals(5, respuesta.datosJsonPreparacion().path("revision").asInt());
        assertEquals("Pendiente", respuesta.estadoSolicitud());
        verify(repository).actualizarPreparacion(org.mockito.ArgumentMatchers.eq(7), org.mockito.ArgumentMatchers.eq(4), anyString());
    }

    @Test
    void guardadoCompletoPersisteYRecuperaDecisionesDeVariosPerfilesDeLaMismaPlataforma() throws Exception {
        String[] guardado = new String[1];
        when(repository.actualizarPreparacion(org.mockito.ArgumentMatchers.eq(7), org.mockito.ArgumentMatchers.eq(4), anyString()))
                .thenAnswer(invocacion -> {
                    String json = invocacion.getArgument(2);
                    guardado[0] = json.replace("\"revision\":4", "\"revision\":5");
                    return Optional.of(new SolicitudFichaRepository.PreparacionGuardada(guardado[0], "Pendiente"));
                });
        when(repository.buscarPreparacion(7)).thenAnswer(invocacion -> Optional.of(guardado[0]));
        when(repository.estadoSolicitud(7)).thenReturn(Optional.of("Pendiente"));
        var entrada = mapper.readTree("""
                {"schemaVersion":1,"revision":4,"plataformas":[
                  {"claveOrigen":"plataformas:0","codigo":"APP-002","idSistema":22,"perfil":"ADMINISTRADOR","decision":"HABILITAR"},
                  {"claveOrigen":"plataformas:1","codigo":"APP-002","idSistema":22,"perfil":"OFICINA DE PARTES","decision":"NO_HABILITAR"},
                  {"claveOrigen":"plataformas:2","codigo":"APP-002","idSistema":22,"perfil":"VER RESERVADOS","decision":"HABILITAR"}]}
                """);

        service.guardar(7, entrada);
        var recuperado = service.obtener(7).datosJsonPreparacion().path("plataformas");

        assertEquals(3, recuperado.size());
        assertEquals("HABILITAR", recuperado.get(0).path("decision").asString());
        assertEquals("NO_HABILITAR", recuperado.get(1).path("decision").asString());
        assertEquals("HABILITAR", recuperado.get(2).path("decision").asString());
        for (var perfil : recuperado) {
            assertEquals("APP-002", perfil.path("codigo").asString());
            assertEquals(22, perfil.path("idSistema").asInt());
        }
    }

    @Test
    void primerGuardadoGeneralDevuelvePendienteTrasRecibida() throws Exception {
        String guardado = "{\"schemaVersion\":1,\"revision\":1}";
        when(repository.actualizarPreparacion(org.mockito.ArgumentMatchers.eq(7), org.mockito.ArgumentMatchers.eq(0), anyString()))
                .thenReturn(Optional.of(new SolicitudFichaRepository.PreparacionGuardada(guardado, "Pendiente")));

        var respuesta = service.guardar(7, mapper.readTree("{\"schemaVersion\":1,\"revision\":0}"));

        assertEquals("Pendiente", respuesta.estadoSolicitud());
    }

    @Test
    void primerGuardadoSeparadoDeUsuarioDevuelvePendienteTrasRecibida() throws Exception {
        String usuario = "{\"cargo\":\"Analista\"}";
        String guardado = "{\"schemaVersion\":1,\"revision\":1,\"usuario\":{" + "\"cargo\":\"Analista\"}}";
        when(repository.actualizarUsuarioPreparacion(7, 0, usuario))
                .thenReturn(Optional.of(new SolicitudFichaRepository.PreparacionGuardada(guardado, "Pendiente")));

        var respuesta = service.guardarUsuario(7, 0, mapper.readTree(usuario));

        assertEquals("Pendiente", respuesta.estadoSolicitud());
    }

    @Test
    void guardadoPreservaEstadoLegacyEnProceso() throws Exception {
        when(repository.actualizarPreparacion(org.mockito.ArgumentMatchers.eq(7), org.mockito.ArgumentMatchers.eq(0), anyString()))
                .thenReturn(Optional.of(new SolicitudFichaRepository.PreparacionGuardada(
                        "{\"schemaVersion\":1,\"revision\":1}", "En Proceso")));

        var respuesta = service.guardar(7, mapper.readTree("{\"schemaVersion\":1,\"revision\":0}"));

        assertEquals("En Proceso", respuesta.estadoSolicitud());
    }
}
