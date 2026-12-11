package cl.gorearaucania.dti.modules.induccion.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;

public final class InduccionDtos {
    private InduccionDtos() {}

    public record CategoriaDto(int idCategoriaInduccion, String nombreCategoria, String descripcion) {}
    public record CrearCategoriaRequest(@NotBlank @Size(max = 100) String nombreCategoria) {}
    public record RenombrarCategoriaRequest(@NotBlank @Size(max = 100) String nombreCategoria) {}
    public record CategoriaCreadaDto(CategoriaDto categoria, boolean creada) {}
    public record FichaAsociadaDto(int idFicha, String titulo, List<CategoriaDto> categorias,
                                   OffsetDateTime fechaUltimaModificacion) {}
    public record CategoriaEliminacionPreviewDto(CategoriaDto categoria, String revision,
                                                  List<FichaAsociadaDto> fichas) {}
    public record CategoriaEliminadaDto(int idCategoriaInduccion, String nombreCategoria,
                                        int asociacionesEliminadas) {}

    public record CrearFichaRequest(
            @NotBlank @Size(max = 200) String titulo,
            @NotBlank String bajadaResumen,
            @NotNull List<@Positive Integer> categoriaIds,
            @Size(max = 500) String urlManualExterno,
            @NotNull @Pattern(regexp = "Borrador|Publicado") String estadoFicha) {}

    public record EditarFichaRequest(
            @NotBlank @Size(max = 200) String titulo,
            @NotBlank String bajadaResumen,
            @NotNull List<@Positive Integer> categoriaIds,
            @Size(max = 500) String urlManualExterno,
            @NotNull @Pattern(regexp = "Borrador|Publicado") String estadoFicha) {}

    public record CambiarEstadoRequest(@NotNull @Pattern(regexp = "Borrador|Publicado") String estadoFicha) {}

    public record FichaDto(int idFicha, String titulo, String bajadaResumen,
                           List<CategoriaDto> categorias, String urlManualExterno,
                           String estadoFicha, OffsetDateTime fechaCreacion,
                           OffsetDateTime fechaUltimaModificacion) {}

    public record PaginaFichasDto(List<FichaDto> contenido, int pagina, int tamano,
                                  long totalElementos, int totalPaginas) {}

    public record PaginaRequest(@Min(0) int page, @Min(1) @Max(100) int size) {}
}
