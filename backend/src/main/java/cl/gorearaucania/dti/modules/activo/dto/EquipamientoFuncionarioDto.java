package cl.gorearaucania.dti.modules.activo.dto;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public record EquipamientoFuncionarioDto(
        Integer funcionarioId,
        List<ActivoAsignadoDto> equiposPrincipales,
        List<ActivoAsignadoDto> accesorios,
        long registrosPendientesRevision) {

    public record ActivoAsignadoDto(
            Integer idActivo,
            Integer idAsignacion,
            String identificadorVisual,
            String tipoEquipo,
            boolean requiereDetalleComputador,
            String categoria,
            String marca,
            String modelo,
            String numeroSerie,
            String estadoOperativo,
            LocalDate fechaIngreso,
            OffsetDateTime fechaEntrega,
            String ubicacionBodega,
            DetalleComputadorDto detalleComputador,
            List<InterfazRedDto> interfacesRed) {}

    public record DetalleComputadorDto(
            String marcaProcesador,
            String modeloFamiliaProcesador,
            String modeloEspecificoProcesador,
            Integer memoriaRamGb,
            Integer almacenamientoDisco,
            String sistemaOperativo,
            String versionSo,
            String antivirus) {}

    public record InterfazRedDto(String tipoInterfaz, String direccionMac, String direccionIp) {}
}
