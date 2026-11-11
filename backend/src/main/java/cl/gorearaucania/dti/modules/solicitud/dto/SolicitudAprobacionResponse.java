package cl.gorearaucania.dti.modules.solicitud.dto;

import java.time.OffsetDateTime;

public record SolicitudAprobacionResponse(Integer idSolicitud, String codigoSolicitud,
        String estadoSolicitud, Integer idFuncionario, Integer idAuditoria,
        OffsetDateTime fechaProcesamiento) {}
