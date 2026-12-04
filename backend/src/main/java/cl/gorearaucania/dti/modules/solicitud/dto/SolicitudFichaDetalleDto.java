package cl.gorearaucania.dti.modules.solicitud.dto;

import java.time.OffsetDateTime;
import tools.jackson.databind.JsonNode;

public record SolicitudFichaDetalleDto(
        Integer idSolicitud,
        String codigoSolicitud,
        String tipoSolicitud,
        String estadoSolicitud,
        OffsetDateTime fechaRecepcion,
        JsonNode datosJsonRecibidos,
        JsonNode resultadoProcesado,
        SolicitudAprobacionMetadataDto aprobacion) {
    public SolicitudFichaDetalleDto(Integer idSolicitud, String codigoSolicitud, String tipoSolicitud,
            String estadoSolicitud, OffsetDateTime fechaRecepcion, JsonNode datosJsonRecibidos) {
        this(idSolicitud, codigoSolicitud, tipoSolicitud, estadoSolicitud, fechaRecepcion,
                datosJsonRecibidos, null, null);
    }

    public SolicitudFichaDetalleDto(Integer idSolicitud, String codigoSolicitud, String tipoSolicitud,
            String estadoSolicitud, OffsetDateTime fechaRecepcion, JsonNode datosJsonRecibidos,
            JsonNode resultadoProcesado) {
        this(idSolicitud, codigoSolicitud, tipoSolicitud, estadoSolicitud, fechaRecepcion,
                datosJsonRecibidos, resultadoProcesado, null);
    }
}
