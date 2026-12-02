package cl.gorearaucania.dti.modules.solicitud.service;

import cl.gorearaucania.dti.modules.solicitud.dto.SolicitudPreparacionResponse;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudFichaRepository;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class SolicitudPreparacionService {
    private final SolicitudFichaRepository repository;
    private final ObjectMapper objectMapper;

    public SolicitudPreparacionService(SolicitudFichaRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public SolicitudPreparacionResponse obtener(Integer id) {
        validarId(id);
        var progreso = repository.buscarPreparacion(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "La solicitud no tiene progreso guardado."));
        try {
            String estado = repository.estadoSolicitud(id).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.NOT_FOUND, "No existe la solicitud indicada."));
            return new SolicitudPreparacionResponse(id, objectMapper.readTree(progreso), estado);
        } catch (tools.jackson.core.JacksonException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "No se pudo leer el progreso guardado.", exception);
        }
    }

    @Transactional
    public SolicitudPreparacionResponse guardar(Integer id, JsonNode progreso) {
        validarId(id);
        if (progreso == null || !progreso.isObject()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "datosJsonPreparacion debe ser un objeto JSON.");
        }
        int revision = progreso.path("revision").asInt(-1);
        if (revision < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "El progreso no incluye una revisión válida.");
        try {
            var guardado = repository.actualizarPreparacion(id, revision, progreso.toString()).orElse(null);
            if (guardado == null) {
                String estado = repository.estadoSolicitud(id).orElse(null);
                if (estado == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No existe la solicitud indicada.");
                if ("Procesada".equals(estado) || "Rechazado".equals(estado)) throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "No se puede modificar el progreso de una solicitud " + estado + ".");
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "El progreso fue modificado por otra operación. Recarga la solicitud antes de guardar.");
            }
            return new SolicitudPreparacionResponse(id, objectMapper.readTree(guardado.datosJsonPreparacion()),
                    guardado.estadoSolicitud());
        } catch (DataAccessException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "No se pudo guardar el progreso de preparación.", exception);
        } catch (tools.jackson.core.JacksonException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "No se pudo confirmar el progreso guardado.", exception);
        }
    }

    @Transactional
    public SolicitudPreparacionResponse guardarUsuario(Integer id, int revision, JsonNode usuario) {
        validarId(id);
        if (revision < 0 || usuario == null || !usuario.isObject()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La revisión o los datos del funcionario no son válidos.");
        }
        try {
            var guardado = repository.actualizarUsuarioPreparacion(id, revision, usuario.toString()).orElse(null);
            if (guardado == null) {
                String estado = repository.estadoSolicitud(id).orElse(null);
                if (estado == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No existe la solicitud indicada.");
                if ("Procesada".equals(estado) || "Rechazado".equals(estado)) throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "No se puede modificar el progreso de una solicitud " + estado + ".");
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "El progreso fue modificado por otra operación. Recarga la solicitud antes de guardar.");
            }
            return new SolicitudPreparacionResponse(id, objectMapper.readTree(guardado.datosJsonPreparacion()),
                    guardado.estadoSolicitud());
        } catch (DataAccessException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "No se pudo guardar la información del funcionario.", exception);
        } catch (tools.jackson.core.JacksonException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "No se pudo confirmar la información guardada.", exception);
        }
    }

    private static void validarId(Integer id) {
        if (id == null || id < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "id debe ser positivo.");
        }
    }
}
