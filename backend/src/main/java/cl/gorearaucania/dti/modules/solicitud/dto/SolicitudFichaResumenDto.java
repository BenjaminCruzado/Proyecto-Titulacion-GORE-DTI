package cl.gorearaucania.dti.modules.solicitud.dto;

import java.time.OffsetDateTime;

public record SolicitudFichaResumenDto(
        Integer idSolicitud,
        String codigoSolicitud,
        String tipoSolicitud,
        String rutFuncionario,
        String nombreFuncionario,
        String estadoSolicitud,
        OffsetDateTime fechaRecepcion) {}
