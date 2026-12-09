package cl.gorearaucania.dti.modules.licencia.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public final class LicenciaDtos {
    private LicenciaDtos() {}

    public record ProveedorDto(Integer idProveedor, String rut, String razonSocial, String correoContacto) {}
    public record ProveedorNuevoRequest(
            @NotBlank @Size(max=30) String rut,
            @NotBlank @Size(max=150) String razonSocial,
            @Email @Size(max=100) String correoContacto) {}
    public record CrearLicenciaRequest(
            @NotBlank @Size(max=150) String nombreSoftware,
            @NotBlank @Size(max=50) String tipoLicencia,
            @Positive Integer idProveedor,
            @Valid ProveedorNuevoRequest proveedorNuevo,
            @NotNull @Positive Integer cantidadTotal,
            @NotNull LocalDate fechaInicio,
            @NotNull LocalDate fechaVencimiento,
            @Min(0) Integer diasAlertaPrevia) {}
    public record EditarLicenciaRequest(
            @NotBlank @Size(max=150) String nombreSoftware,
            @NotBlank @Size(max=50) String tipoLicencia,
            @NotNull @Positive Integer idProveedor,
            @NotNull @Positive Integer cantidadTotal,
            @NotNull LocalDate fechaInicio,
            @NotNull LocalDate fechaVencimiento,
            @NotNull @Min(0) Integer diasAlertaPrevia,
            @Size(max=2000) String observacion) {}
    public record RenovarLicenciaRequest(
            @NotNull LocalDate fechaInicio,
            @NotNull LocalDate fechaVencimiento,
            @Positive Integer cantidadTotal,
            @Min(0) Integer diasAlertaPrevia,
            @Size(max=2000) String observacion) {}
    public record InactivarLicenciaRequest(
            @NotBlank @Size(max=2000) String observacion) {}
    public record CambioMasivoDiasRequest(@NotNull @Min(0) Integer diasAlertaPrevia) {}
    public record LicenciaDto(Integer idLicencia, String nombreSoftware, String tipoLicencia,
                              Integer cantidadTotal, LocalDate fechaInicio, LocalDate fechaVencimiento,
                              int diasAlertaPrevia, int diasRestantes, String estadoVigencia, boolean activa,
                              ProveedorDto proveedor) {}
    public record EventoHistorialDto(Integer idHistorialLicencia, OffsetDateTime fechaEvento,
                                     String tipoEvento, String detalleObservacion,
                                     Integer idFuncionario, String funcionario) {}
    public record PaginaDto<T>(List<T> contenido, int pagina, int tamano,
                               long totalElementos, int totalPaginas) {}
    public record CambioMasivoResultadoDto(int diasAlertaPrevia, long licenciasActualizadas) {}
}
