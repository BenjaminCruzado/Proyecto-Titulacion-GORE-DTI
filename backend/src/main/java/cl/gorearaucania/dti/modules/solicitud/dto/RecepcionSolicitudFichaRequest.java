package cl.gorearaucania.dti.modules.solicitud.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

public record RecepcionSolicitudFichaRequest(
        @NotBlank @Size(max = 50) String codigoSolicitud,
        @NotBlank @Pattern(regexp = "(?iu)(Habilitaci[oó]n|Modificaci[oó]n|Deshabilitaci[oó]n)") String tipoSolicitud,
        @NotNull JsonNode payload) {

    public RecepcionSolicitudFichaRequest {
        if (tipoSolicitud != null) {
            tipoSolicitud = tipoSolicitud.trim();
        }
    }
}
