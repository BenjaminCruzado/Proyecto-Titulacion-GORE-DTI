package cl.gorearaucania.dti.modules.solicitud.service;

import cl.gorearaucania.dti.modules.solicitud.dto.RecepcionSolicitudFichaRequest;
import cl.gorearaucania.dti.modules.solicitud.dto.RecepcionSolicitudFichaResponse;
import cl.gorearaucania.dti.modules.solicitud.dto.SolicitudFichaDetalleDto;
import cl.gorearaucania.dti.modules.solicitud.dto.SolicitudFichaPaginaDto;
import cl.gorearaucania.dti.modules.solicitud.dto.SolicitudFichaResumenDto;
import cl.gorearaucania.dti.modules.solicitud.dto.SolicitudEstadosResumenDto;
import cl.gorearaucania.dti.modules.solicitud.dto.SolicitudAprobacionMetadataDto;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudFichaRepository;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudFichaRepository.SolicitudPersistida;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class SolicitudFichaService {
    private final SolicitudFichaRepository repository;
    private final ObjectMapper objectMapper;

    public SolicitudFichaService(SolicitudFichaRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    public SolicitudFichaPaginaDto listar(String q, String tipo, boolean incluirProcesadas, int page, int size) {
        String busqueda = q == null || q.isBlank() ? null : q.trim();
        if (busqueda != null && busqueda.length() > 120) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La búsqueda no puede superar 120 caracteres.");
        }
        String tipoNormalizado = normalizarFiltroTipo(tipo);
        long total = repository.contarSolicitudes(busqueda, tipoNormalizado, incluirProcesadas);
        long offset = (long) page * size;
        List<SolicitudFichaResumenDto> contenido = repository.listarSolicitudes(busqueda,
                        tipoNormalizado, incluirProcesadas, size, offset).stream()
                .map(row -> new SolicitudFichaResumenDto(row.idSolicitud(), row.codigoSolicitud(),
                        row.tipoSolicitud(), row.rutFuncionario(), row.nombreFuncionario(),
                        row.estadoSolicitud(), row.fechaRecepcion()))
                .toList();
        int totalPaginas = total == 0 ? 0 : (int) ((total + size - 1) / size);
        return new SolicitudFichaPaginaDto(contenido, page, size, total, totalPaginas);
    }

    public SolicitudFichaPaginaDto listar(String q, String tipo, int page, int size) {
        String busqueda = q == null || q.isBlank() ? null : q.trim();
        String tipoNormalizado = normalizarFiltroTipo(tipo);
        long total = repository.contarSolicitudes(busqueda, tipoNormalizado);
        long offset = (long) page * size;
        List<SolicitudFichaResumenDto> contenido = repository.listarSolicitudes(busqueda, tipoNormalizado, size, offset)
                .stream().map(row -> new SolicitudFichaResumenDto(row.idSolicitud(), row.codigoSolicitud(),
                        row.tipoSolicitud(), row.rutFuncionario(), row.nombreFuncionario(),
                        row.estadoSolicitud(), row.fechaRecepcion())).toList();
        int totalPaginas = total == 0 ? 0 : (int) ((total + size - 1) / size);
        return new SolicitudFichaPaginaDto(contenido, page, size, total, totalPaginas);
    }

    public SolicitudEstadosResumenDto resumenEstadosActivos() {
        var resumen = repository.contarEstadosActivos();
        return new SolicitudEstadosResumenDto(resumen.recibidas(), resumen.pendientes());
    }

    public SolicitudFichaDetalleDto obtener(Integer id) {
        var row = repository.buscarPorId(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "No existe la solicitud solicitada."));
        try {
            tools.jackson.databind.JsonNode resultado = null;
            SolicitudAprobacionMetadataDto aprobacion = null;
            if ("Habilitacion".equals(row.tipoSolicitud()) && "Procesada".equals(row.estadoSolicitud())) {
                var snapshot = repository.buscarSnapshotAprobacion(id).orElse(null);
                if (snapshot != null) {
                    try { resultado = objectMapper.readTree(snapshot.resumenJson()); }
                    catch (JacksonException exception) { throw new SnapshotInvalidoException(exception); }
                    aprobacion = metadataAprobacion(snapshot);
                }
            } else if ("Deshabilitacion".equals(row.tipoSolicitud()) && "Procesada".equals(row.estadoSolicitud())) {
                resultado = repository.buscarSnapshotDeshabilitacion(id)
                        .map(json -> {
                            try { return objectMapper.readTree(json); }
                            catch (JacksonException exception) { throw new SnapshotInvalidoException(exception); }
                        }).orElse(null);
                aprobacion = repository.buscarSnapshotAprobacion(id)
                        .map(this::metadataAprobacion).orElse(null);
            }
            return new SolicitudFichaDetalleDto(row.idSolicitud(), row.codigoSolicitud(), row.tipoSolicitud(),
                    row.estadoSolicitud(), row.fechaRecepcion(), objectMapper.readTree(row.datosJsonRecibidos()),
                    resultado, aprobacion);
        } catch (SnapshotInvalidoException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "No se pudo leer el snapshot de aprobación.", exception.getCause());
        } catch (JacksonException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "No se pudo leer el contenido original de la solicitud.", exception);
        }
    }

    private SolicitudAprobacionMetadataDto metadataAprobacion(
            SolicitudFichaRepository.SnapshotAprobacionRow snapshot) {
        return new SolicitudAprobacionMetadataDto(snapshot.idFuncionarioResponsable(),
                snapshot.nombreResponsable(), snapshot.fechaProcesamiento());
    }

    private static final class SnapshotInvalidoException extends RuntimeException {
        private SnapshotInvalidoException(Throwable cause) { super(cause); }
    }

    static String normalizarFiltroTipo(String tipo) {
        if (tipo == null || tipo.isBlank()) return null;
        String normalizado = Normalizer.normalize(tipo.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        return switch (normalizado) {
            case "habilitacion" -> "Habilitacion";
            case "modificacion" -> "Modificacion";
            case "deshabilitacion" -> "Deshabilitacion";
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tipo de solicitud inválido.");
        };
    }

    @Transactional
    public RecepcionResultado recibir(RecepcionSolicitudFichaRequest request) {
        if (request.payload().isNull()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "payload no puede ser null");
        }

        try {
            String tipoSolicitud = TipoSolicitudNormalizer.normalizar(request.tipoSolicitud());
            String payloadJson = request.payload().toString();
            var insertada = repository.insertarSiNoExiste(
                    request.codigoSolicitud(), tipoSolicitud, payloadJson);
            if (insertada.isPresent()) {
                return new RecepcionResultado(aResponse(insertada.get()), true);
            }

            var existente = repository.buscarPorCodigo(
                    request.codigoSolicitud(), tipoSolicitud, payloadJson)
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.INTERNAL_SERVER_ERROR, "No se pudo confirmar la solicitud recibida."));
            if (!existente.mismoContenido()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "El código de solicitud ya fue utilizado con contenido diferente.");
            }
            return new RecepcionResultado(aResponse(existente.solicitud()), false);
        } catch (DataAccessException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "No se pudo persistir la solicitud recibida.", exception);
        }
    }

    private static RecepcionSolicitudFichaResponse aResponse(SolicitudPersistida solicitud) {
        return new RecepcionSolicitudFichaResponse(
                solicitud.idSolicitud(), solicitud.codigoSolicitud(), solicitud.tipoSolicitud(),
                solicitud.estadoSolicitud(), solicitud.fechaRecepcion());
    }

    public record RecepcionResultado(RecepcionSolicitudFichaResponse solicitud, boolean creada) {}
}
