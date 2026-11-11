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
            return new SolicitudPreparacionResponse(id, objectMapper.readTree(progreso));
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
        try {
            String guardado = repository.actualizarPreparacion(id, progreso.toString()).orElse(null);
            if (guardado == null) {
                String estado = repository.estadoSolicitud(id).orElse(null);
                if (estado == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No existe la solicitud indicada.");
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "No se puede modificar el progreso de una solicitud " + estado + ".");
            }
            return new SolicitudPreparacionResponse(id, objectMapper.readTree(guardado));
        } catch (DataAccessException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "No se pudo guardar el progreso de preparación.", exception);
        } catch (tools.jackson.core.JacksonException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "No se pudo confirmar el progreso guardado.", exception);
        }
    }

    private static void validarId(Integer id) {
        if (id == null || id < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "id debe ser positivo.");
        }
    }
}
