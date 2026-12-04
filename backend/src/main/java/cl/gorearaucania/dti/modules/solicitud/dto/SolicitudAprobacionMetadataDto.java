package cl.gorearaucania.dti.modules.solicitud.dto;

import java.time.OffsetDateTime;

public record SolicitudAprobacionMetadataDto(
        Integer idFuncionarioResponsable,
        String nombreResponsable,
        OffsetDateTime fechaProcesamiento) {}
