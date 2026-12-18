package cl.gorearaucania.dti.modules.activo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public final class BodegaDtos {
    private BodegaDtos() {}

    public record ActivoResumenDto(
            Integer idActivo, String identificadorVisual, String tipoEquipo, String categoriaEquipo,
            String marca, String modelo, String numeroSerie, String estadoOperativo, String etiquetaEstado,
            LocalDate fechaIngreso, Integer idBodega, String ubicacionBodega, String ultimaObservacion) {}

    public record ActivoDetalleDto(
            ActivoResumenDto activo, BajaResolucionDto bajaResolucion,
            DetalleComputadorDto detalleComputador, List<InterfazRedDto> interfacesRed) {}

    public record BajaResolucionDto(String numeroResolucion, LocalDate fechaResolucion) {}

    public record DetalleComputadorDto(
            String marcaProcesador, String modeloFamiliaProcesador, String modeloEspecificoProcesador,
            Integer memoriaRamGb, Integer almacenamientoDisco, String sistemaOperativo,
            String versionSo, String antivirus) {}

    public record InterfazRedDto(String tipoInterfaz, String direccionMac, String direccionIp) {}

    public record ConteoDto(String nombre, long cantidad) {}

    public record MarcaPorBodegaDto(String nombre, long dti, long maquehue) {}
    public record ConteoCategoriaBodegaDto(String ubicacion, String categoria, long cantidad) {}
    public record ConteoTipoBodegaDto(String ubicacion, String nombre, long cantidad) {}
    public record ConteoMarcaCategoriaBodegaDto(String ubicacion, String categoria, String nombre, long cantidad) {}

    public record MetricasBodegaDto(
            List<ConteoDto> porUbicacion, List<ConteoDto> porCategoria, List<ConteoDto> porMarca,
            List<ConteoDto> porTipoEquipo, List<MarcaPorBodegaDto> marcasPorBodega,
            List<ConteoCategoriaBodegaDto> porUbicacionCategoria,
            List<ConteoTipoBodegaDto> porTipoUbicacion,
            List<ConteoMarcaCategoriaBodegaDto> porMarcaUbicacionCategoria,
            long enReparacion, long stockOperativo) {}

    public record CatalogosBodegaDto(List<UbicacionDto> ubicaciones, List<String> categorias, List<String> tiposEquipo) {}

    public record UbicacionDto(Integer id, String nombre, String descripcion) {}

    public record CandidatoIngresoDto(
            Integer idActivo, String identificadorVisual, String tipoEquipo, String marca,
            String modelo, String numeroSerie, String estadoOperativo,
            boolean asignado, String funcionarioActual, boolean asignacionConsistente) {}

    public record OperacionBodegaDto(
            Integer idActivo, String estadoOperativo, String etiquetaEstado,
            Integer idBodega, String ubicacionBodega) {}

    public record EventoHistorialActivoDto(
            Integer idHistorialActivo, OffsetDateTime fechaMovimiento, String tipoMovimiento,
            String observacion, Integer idBodega, String ubicacionBodega,
            Integer idFuncionario, String funcionario,
            Integer idFuncionarioTiRegistro, String responsable,
            Integer idActivo, String identificadorVisual, String tipoEquipo,
            String categoriaEquipo, String marca, String modelo, String numeroSerie) {}

    public record IngresoBodegaRequest(
            @NotNull @Positive Integer idActivo,
            @NotNull @Positive Integer idBodega,
            @Size(max = 1000) String motivo,
            @NotBlank @Size(max = 2000) String observacion) {}

    public record TrasladoBodegaRequest(
            @NotNull @Positive Integer idBodegaDestino,
            @Size(max = 1000) String motivo,
            @NotBlank @Size(max = 2000) String observacion) {}

    public record ObservacionRequest(@NotBlank @Size(max = 2000) String observacion) {}

    public record SalidaStockRequest(@NotBlank @Size(max = 2000) String observacion, boolean esReparacionMantenimiento) {}

    public record BajaActivoRequest(
            @NotBlank @Size(max = 1000) String motivoFormal,
            @Size(max = 100) String numeroResolucion,
            @NotNull LocalDate fechaResolucion,
            @Size(max = 120) String destino,
            @Size(max = 2000) String observacion) {}

    public record PaginaDto<T>(List<T> contenido, int pagina, int tamano, long totalElementos, int totalPaginas) {}
}
