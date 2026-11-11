package cl.gorearaucania.dti.modules.solicitud.dto;

import java.util.List;

public record SolicitudFichaPaginaDto(
        List<SolicitudFichaResumenDto> contenido,
        int pagina,
        int tamano,
        long totalElementos,
        int totalPaginas) {}
