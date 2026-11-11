package cl.gorearaucania.dti.modules.acceso.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.time.OffsetDateTime;
import java.util.List;

public final class AccesoDtos {
    private AccesoDtos() {}

    public record AccesosFuncionarioDto(Integer funcionarioId, List<GrupoSistemaDto> grupos) {}

    public record GrupoSistemaDto(String nombre, List<SistemaDto> sistemas, List<SubgrupoSistemaDto> subgrupos) {}

    public record SubgrupoSistemaDto(String nombre, List<SistemaDto> sistemas) {}

    public record SistemaDto(
            Integer idSistema,
            String codigoCatalogo,
            String nombre,
            String descripcion,
            String estadoSistema,
            String estadoAcceso) {}

    public record ActualizarAccesosRequest(@NotEmpty List<@Valid CambioSolicitadoDto> cambios) {}

    public record CambioSolicitadoDto(
            @NotNull @Positive Integer idSistema,
            @NotNull @Pattern(regexp = "Habilitado|Deshabilitado") String estadoAnterior,
            @NotNull @Pattern(regexp = "Habilitado|Deshabilitado") String estadoNuevo) {}

    public record CambioAccesoDto(
            Integer idSistema,
            String nombreSistema,
            String estadoAnterior,
            String estadoNuevo) {}

    public record ActualizacionAccesosDto(
            Integer funcionarioId,
            Integer idAuditoria,
            OffsetDateTime fecha,
            List<CambioAccesoDto> cambios) {}

    public record EventoHistorialAccesoDto(
            Integer idAuditoria,
            OffsetDateTime fecha,
            Integer idFuncionarioTecnico,
            String funcionarioTecnico,
            String tipoEvento,
            String accion,
            String codigoSolicitud,
            String tipoSolicitud,
            List<CambioAccesoDto> cambios,
            List<SistemaAprobadoDto> sistemasAprobados,
            List<GrupoCorreoAprobadoDto> gruposCorreo) {}

    public record SistemaAprobadoDto(
            Integer idSistema,
            String codigoCatalogo,
            String nombreSistema,
            List<String> perfilesHabilitados,
            String permisoCarpeta,
            String observaciones) {}

    public record GrupoCorreoAprobadoDto(Integer idGrupoCorreo, String nombre, String correo) {}
}
