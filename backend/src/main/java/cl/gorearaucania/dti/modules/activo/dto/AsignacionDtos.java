package cl.gorearaucania.dti.modules.activo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;

public final class AsignacionDtos {
    private AsignacionDtos() {}

    public record CrearAsignacionRequest(@NotNull @Positive Integer idActivo) {}

    public record DevolucionRequest(
            @NotBlank @Size(max = 1000) String motivo,
            @NotBlank String destino,
            @Size(max = 2000) String observacion) {}

    public record AsignacionVigenteDto(
            Integer idAsignacion, Integer idActivo, String identificadorVisual, String tipoEquipo,
            String categoriaEquipo, String marca, String modelo, String numeroSerie,
            Integer idFuncionario, String funcionario, String rut, String estadoOperativo,
            OffsetDateTime fechaEntrega) {}

    public record OperacionAsignacionDto(Integer idAsignacion, Integer idActivo, Integer idFuncionario,
                                         String estadoOperativo, String estadoCustodia, String tipoMovimiento) {}

    public record PaginaAsignacionesDto(List<AsignacionVigenteDto> contenido, int pagina, int tamano,
                                        long totalElementos, int totalPaginas) {}
}
