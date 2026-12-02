package cl.gorearaucania.dti.modules.solicitud.dto;

import tools.jackson.databind.JsonNode;

public record SolicitudPreparacionResponse(Integer idSolicitud, JsonNode datosJsonPreparacion,
                                           String estadoSolicitud) {
    public SolicitudPreparacionResponse(Integer idSolicitud, JsonNode datosJsonPreparacion) {
        this(idSolicitud, datosJsonPreparacion, null);
    }
}
