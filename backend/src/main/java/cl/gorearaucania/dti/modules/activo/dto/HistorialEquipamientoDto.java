package cl.gorearaucania.dti.modules.activo.dto;

import java.time.OffsetDateTime;

public record HistorialEquipamientoDto(
        Integer idHistorialActivo,
        OffsetDateTime fechaMovimiento,
        String tipoEvento,
        ActivoHistoricoDto activo,
        ResponsableMovimientoDto responsable,
        String observacion) {

    public record ActivoHistoricoDto(
            Integer idActivo,
            String categoriaEquipo,
            String tipoEquipo,
            String marca,
            String modelo,
            String numeroSerie,
            String codigoInventario) {}

    public record ResponsableMovimientoDto(
            Integer idFuncionario,
            String nombreCompleto,
            String rut) {}
}
