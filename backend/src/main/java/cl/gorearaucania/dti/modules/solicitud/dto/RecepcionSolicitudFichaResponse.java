package cl.gorearaucania.dti.modules.solicitud.dto;

import java.time.OffsetDateTime;

public record RecepcionSolicitudFichaResponse(
        Integer idSolicitud,
        String codigoSolicitud,
        String tipoSolicitud,
        String estadoSolicitud,
        OffsetDateTime fechaRecepcion) {}
