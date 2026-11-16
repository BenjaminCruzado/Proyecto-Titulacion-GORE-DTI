package cl.gorearaucania.dti.modules.solicitud.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import tools.jackson.databind.JsonNode;

public record SolicitudUsuarioPreparacionRequest(@Min(0) int revision, @NotNull JsonNode usuario) {}
