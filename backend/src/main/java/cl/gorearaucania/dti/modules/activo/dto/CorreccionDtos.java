package cl.gorearaucania.dti.modules.activo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;

public final class CorreccionDtos {
    private CorreccionDtos() {}

    public record SolicitudRequest(@NotNull @Positive Integer idAsignacion,
                                   @NotBlank @Size(max = 2000) String motivo) {}
    public record ResolucionRequest(@NotBlank String decision,
                                    @Size(max = 2000) String motivoRechazo) {}
    public record SolicitudDto(Integer idCorreccion, Integer idAsignacion, Integer idActivo,
                               String tipoEquipo, String categoriaEquipo, String marca, String modelo,
                               String numeroSerie, String identificadorVisual, Integer idFuncionario,
                               String funcionario, String rut, Integer idSolicitante, String solicitante,
                               OffsetDateTime fechaSolicitud, String motivo, String estado,
                               Integer idResolutor, String resolutor, OffsetDateTime fechaRespuesta,
                               String motivoRechazo) {}
    public record PaginaSolicitudesDto(List<SolicitudDto> contenido, int pagina, int tamano,
                                       long totalElementos, int totalPaginas) {}
    public record PeriodoCustodiaDto(Integer idAsignacion, Integer idActivo, String funcionario,
                                     String rut, OffsetDateTime fechaAsignacion,
                                     OffsetDateTime fechaTermino, boolean vigente) {}
    public record HojaVidaDto(Integer idActivo, String tipoEquipo, List<PeriodoCustodiaDto> periodos) {}
    public record ResolucionDto(Integer idCorreccion, String estado, Integer idActivo, Integer idAsignacion) {}
}
