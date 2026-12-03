package cl.gorearaucania.dti.modules.acceso.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.time.OffsetDateTime;
import java.util.List;

public final class AccesoDtos {
    private AccesoDtos() {}

    public record AccesosFuncionarioDto(Integer funcionarioId, List<GrupoSistemaDto> grupos,
                                        List<GrupoCorreoFuncionarioDto> gruposCorreo) {
        public AccesosFuncionarioDto(Integer funcionarioId, List<GrupoSistemaDto> grupos) {
            this(funcionarioId, grupos, List.of());
        }
    }

    public record GrupoCorreoFuncionarioDto(Integer idGrupoCorreo, String nombre, String correo,
                                            String estadoAcceso) {}

    public record MethasysPerfilAsignadoDto(Integer idSistema, String codigoCatalogo, String subgrupo,
                                             String nombreSistema, String estadoSistema) {}

    public record GrupoSistemaDto(String nombre, List<SistemaDto> sistemas, List<SubgrupoSistemaDto> subgrupos) {}

    public record SubgrupoSistemaDto(String nombre, List<SistemaDto> sistemas) {}

    public record SistemaDto(
            Integer idAcceso,
            Integer idSistema,
            String codigoCatalogo,
            String nombre,
            String descripcion,
            String estadoSistema,
            String estadoAcceso,
            List<String> perfilesHabilitados,
            String permisoCarpeta,
            boolean esCarpetaCompartida) {
        public SistemaDto(Integer idSistema, String codigoCatalogo, String nombre, String descripcion,
                String estadoSistema, String estadoAcceso, List<String> perfilesHabilitados, String permisoCarpeta) {
            this(null, idSistema, codigoCatalogo, nombre, descripcion, estadoSistema, estadoAcceso,
                    perfilesHabilitados, permisoCarpeta, permisoCarpeta != null);
        }
    }

    public record ActualizarAccesosRequest(
            List<@Valid CambioSolicitadoDto> cambios,
            List<@Valid CambioPerfilesDto> perfiles,
            List<@Valid CambioPermisoCarpetaDto> permisosCarpeta,
            List<@Valid CambioGrupoCorreoDto> gruposCorreo) {
        public ActualizarAccesosRequest(List<CambioSolicitadoDto> cambios) {
            this(cambios, null, null, null);
        }
        public ActualizarAccesosRequest(List<CambioSolicitadoDto> cambios, List<CambioPerfilesDto> perfiles) {
            this(cambios, perfiles, null, null);
        }
        public ActualizarAccesosRequest(List<CambioSolicitadoDto> cambios, List<CambioPerfilesDto> perfiles,
                                        List<CambioPermisoCarpetaDto> permisosCarpeta) {
            this(cambios, perfiles, permisosCarpeta, null);
        }
    }

    public record CambioGrupoCorreoDto(
            @NotNull @Positive Integer idGrupoCorreo,
            @NotNull @Pattern(regexp = "Habilitado|Deshabilitado") String estadoAnterior,
            @NotNull @Pattern(regexp = "Habilitado|Deshabilitado") String estadoNuevo) {}

    public record CambioGrupoCorreoHistorialDto(Integer idGrupoCorreo, String nombre, String correo,
                                                String estadoAnterior, String estadoNuevo) {}

    public record CambioPermisoCarpetaDto(
            @NotNull @Positive Integer idAcceso,
            @NotNull @Pattern(regexp = "LECTURA|LECTURA Y ESCRITURA") String permisoAnterior,
            @NotNull @Pattern(regexp = "LECTURA|LECTURA Y ESCRITURA") String permisoNuevo) {}

    public record CambioPerfilesDto(
            @NotNull @Positive Integer idSistema,
            @NotNull List<@jakarta.validation.constraints.NotBlank String> perfilesAnteriores,
            @NotNull List<@jakarta.validation.constraints.NotBlank String> perfilesNuevos) {}

    public record CambioSolicitadoDto(
            @NotNull @Positive Integer idSistema,
            @NotNull @Pattern(regexp = "Habilitado|Deshabilitado") String estadoAnterior,
            @NotNull @Pattern(regexp = "Habilitado|Deshabilitado") String estadoNuevo,
            @Pattern(regexp = "LECTURA|LECTURA Y ESCRITURA") String permisoCarpetaNuevo) {
        public CambioSolicitadoDto(Integer idSistema, String estadoAnterior, String estadoNuevo) {
            this(idSistema, estadoAnterior, estadoNuevo, null);
        }
    }

    public record CambioAccesoDto(
            Integer idSistema,
            String nombreSistema,
            String estadoAnterior,
            String estadoNuevo) {}

    public record ActualizacionAccesosDto(
            Integer funcionarioId,
            Integer idAuditoria,
            OffsetDateTime fecha,
            List<CambioAccesoDto> cambios,
            List<CambioPermisoCarpetaHistorialDto> permisosCarpeta) {
        public ActualizacionAccesosDto(Integer funcionarioId, Integer idAuditoria, OffsetDateTime fecha,
                List<CambioAccesoDto> cambios) {
            this(funcionarioId, idAuditoria, fecha, cambios, List.of());
        }
    }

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
            List<CambioPerfilesHistorialDto> perfiles,
            List<CambioPermisoCarpetaHistorialDto> permisosCarpeta,
            List<SistemaAprobadoDto> sistemasAprobados,
            List<GrupoCorreoAprobadoDto> gruposCorreo,
            List<CambioGrupoCorreoHistorialDto> cambiosGruposCorreo) {}

    public record CambioPerfilesHistorialDto(
            Integer idSistema,
            String nombreSistema,
            List<String> perfilesAgregados,
            List<String> perfilesEliminados) {}

    public record CambioPermisoCarpetaHistorialDto(
            Integer idAcceso,
            Integer idSistema,
            String nombreSistema,
            String permisoAnterior,
            String permisoNuevo) {}

    public record SistemaAprobadoDto(
            Integer idSistema,
            String codigoCatalogo,
            String nombreSistema,
            List<String> perfilesHabilitados,
            String permisoCarpeta,
            String observaciones) {}

    public record GrupoCorreoAprobadoDto(Integer idGrupoCorreo, String nombre, String correo) {}
}
