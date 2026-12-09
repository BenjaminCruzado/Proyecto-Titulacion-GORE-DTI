package cl.gorearaucania.dti.modules.activo.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

public final class ActivoDtos {
    private ActivoDtos() {}

    public record TipoEquipoDto(Integer id, String nombre, boolean requiereDetallePc, String categoriaPredeterminada) {}
    public record ProcesadorDto(Integer id, String marca, String modeloFamilia, String modeloEspecifico) {}
    public record CatalogosDto(List<TipoEquipoDto> tiposEquipo, List<String> categorias,
                               List<ProcesadorDto> procesadores, List<String> estadosInterfaz,
                               OpcionesActivoDto opciones) {}
    public record OpcionesActivoDto(List<String> marcas, List<String> modelos,
                                    List<String> memoriasRam, List<String> almacenamientos,
                                    List<String> sistemasOperativos, List<String> versionesSo,
                                    List<String> antivirus) {}
    public record TipoEquipoRequest(@NotBlank @Size(max = 50) String nombre,
                                    @NotNull Boolean requiereDetallePc,
                                    @NotBlank @Pattern(regexp = "Principal|Accesorio") String categoriaPredeterminada) {}
    public record ProcesadorRequest(@NotBlank @Size(max = 20) String marca,
                                   @NotBlank @Size(max = 100) String modeloFamilia,
                                   @Size(max = 100) String modeloEspecifico) {}
    public record ConteoTipoDto(String tipoEquipo, long cantidad) {}
    public record ConteoCategoriaStockDto(String categoria, long cantidad) {}
    public record ConteoMarcaStockDto(String marca, long cantidad) {}
    public record DashboardDto(long totalStock, List<ConteoCategoriaStockDto> porCategoria,
                               List<ConteoTipoDto> porTipo, List<ConteoMarcaStockDto> porMarca) {}
    public record ActivoDto(Integer idActivo, String identificadorVisual, Integer idTipoEquipo,
                            String tipoEquipo, boolean requiereDetallePc, String categoriaEquipo,
                            String marca, String modelo, String numeroSerie, String estadoOperativo,
                            LocalDate fechaIngreso, Integer idBodega, String ubicacionBodega,
                            DetalleComputadorDto detalleComputador, List<InterfazDto> interfacesRed) {}
    public record DetalleComputadorDto(Integer idProcesador, String marcaProcesador,
                                       String modeloFamiliaProcesador, String modeloEspecificoProcesador,
                                       Integer memoriaRamGb, Integer almacenamientoDisco,
                                       String sistemaOperativo, String versionSo, String antivirus) {}
    public record InterfazDto(Integer idInterfaz, String tipoInterfaz, String direccionMac, String direccionIp) {}
    public record PaginaActivosDto(List<ActivoDto> contenido, int pagina, int tamano,
                                   long totalElementos, int totalPaginas) {}
    public record SerieDisponibleDto(boolean disponible) {}

    public record ActivoRequest(@NotNull @Positive Integer idTipoEquipo,
                                @NotBlank @Size(max = 50) String categoriaEquipo,
                                @NotBlank @Size(max = 50) String marca,
                                @NotBlank @Size(max = 100) String modelo,
                                @Size(max = 100) String numeroSerie,
                                @Size(max = 100) String identificadorVisual,
                                @NotNull LocalDate fechaIngreso,
                                @Valid DetalleRequest detalleComputador,
                                @NotNull List<@Valid InterfazRequest> interfacesRed,
                                @Size(max = 2000) String comentarioModificacion,
                                Boolean conservarDetalleComputador) {}
    public record DetalleRequest(@NotNull @Positive Integer idProcesador,
                                 @NotNull @Positive Integer memoriaRamGb,
                                 @NotNull @Positive Integer almacenamientoDisco,
                                 @Size(max = 50) String sistemaOperativo,
                                 @Size(max = 20) String versionSo,
                                 @Size(max = 100) String antivirus) {}
    public record InterfazRequest(@Positive Integer idInterfaz, @NotBlank String tipoInterfaz,
                                  @Size(max = 17) String direccionMac, @Size(max = 43) String direccionIp) {}
    public record ClasificacionRequest(@NotNull @Positive Integer idTipoEquipo,
                                       @NotBlank @Pattern(regexp = "Principal|Accesorio") String categoriaEquipo,
                                       @NotBlank @Size(max = 2000) String comentario,
                                       Boolean conservarDetalleComputador,
                                       @Valid DetalleRequest detalleComputador) {}
}
