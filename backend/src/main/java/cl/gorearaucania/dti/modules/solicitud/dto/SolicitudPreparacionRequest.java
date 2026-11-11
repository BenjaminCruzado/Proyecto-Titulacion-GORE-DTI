package cl.gorearaucania.dti.modules.solicitud.dto;

import jakarta.validation.constraints.NotNull;
import tools.jackson.databind.JsonNode;

public record SolicitudPreparacionRequest(@NotNull JsonNode datosJsonPreparacion) {}
