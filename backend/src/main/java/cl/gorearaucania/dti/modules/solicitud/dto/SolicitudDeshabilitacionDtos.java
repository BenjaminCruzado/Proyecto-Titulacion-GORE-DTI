package cl.gorearaucania.dti.modules.solicitud.dto;

import tools.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotNull;
import java.time.OffsetDateTime;
import java.util.List;

public final class SolicitudDeshabilitacionDtos {
    private SolicitudDeshabilitacionDtos() {}

    public record EjecucionRequest(String snapshotToken, Long revisionChecklist, String snapshotChecklist) {
        public EjecucionRequest(String snapshotToken) { this(snapshotToken, null, null); }
    }

    public record TareaChecklistDto(long idTarea, String clave, String tipoRelacion, int idRelacion,
            String categoria, String titulo, String detalle, boolean vigente, boolean completada,
            long version,Integer idFuncionarioUltimaMarca,String ultimaMarcaNombre,OffsetDateTime fechaUltimaMarca,
            String tipoActivo, String modeloActivo, String numeroSerie) {}

    public record ChecklistDto(int idSolicitud, long revision, String snapshotHash, int tareasVigentes,
            int tareasCompletadas, boolean permiteAprobar, List<TareaChecklistDto> tareas) {}

    public record MarcarTareaRequest(@NotNull Long version, boolean completada) {}

    public record SolicitudDeshabilitacionPreviewDto(
            Integer idSolicitud, String codigoSolicitud, String estadoSolicitud, OffsetDateTime fechaRecepcion,
            JsonNode datosJsonRecibidos, IdentidadDto identidad, List<ActivoDto> activos,
            List<AccesoDto> accesos, List<GrupoCorreoDto> gruposCorreo,
            List<SubordinadoDto> subordinados,List<CorreccionPendienteDto> correccionesPendientes,List<String> solicitudesRelacionadas,
            List<String> bloqueos, boolean identidadVerificada, boolean puedeEjecutar, String snapshotToken) {}

    public record IdentidadDto(
            String rutRecibido, String nombreRecibido, String correoInstitucionalRecibido,
            Integer idFuncionario, String rutRegistrado, String nombreRegistrado,
            String correoInstitucionalRegistrado, String unidad, String cargo,
            String estadoOperativo, String resultado) {}

    public record ActivoDto(Integer idAsignacion, Integer idActivo, String identificador,
            String tipo, String marca, String modelo, String numeroSerie, String estadoActivo,
            Integer idBodega, String estadoCustodia, boolean puedeDevolver, String bloqueo) {}

    public record AccesoDto(Integer idAcceso, Integer idSistema, String codigo, String categoria,
            String subcategoria, String nombre, String estado, String permisoCarpeta,
            String perfiles, String accion) {}

    public record GrupoCorreoDto(Integer idGrupoCorreo, String nombre, String correo, String estado) {}
    public record SubordinadoDto(Integer idFuncionario, String rut, String nombre, String cargo) {}
    public record CorreccionPendienteDto(Integer idCorreccion,Integer idAsignacion,Integer idActivo,
            Integer idSolicitante,String motivo) {}

    public record EjecucionResponse(Integer idSolicitud, String codigoSolicitud, String estadoSolicitud,
            Integer idFuncionario, Integer idAuditoria, OffsetDateTime fechaProcesamiento,
            int activosDevueltos, int accesosDeshabilitados, int gruposDeshabilitados,
            String estadoAnterior, String estadoNuevo, JsonNode auditoria) {}
}
