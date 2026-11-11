package cl.gorearaucania.dti.modules.solicitud.service;

import java.text.Normalizer;
import java.util.Locale;

public final class TipoSolicitudNormalizer {
    private TipoSolicitudNormalizer() {}

    public static String normalizar(String tipoSolicitud) {
        String clave = Normalizer.normalize(tipoSolicitud, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT);

        return switch (clave) {
            case "habilitacion" -> "Habilitacion";
            case "modificacion" -> "Modificacion";
            case "deshabilitacion" -> "Deshabilitacion";
            default -> throw new IllegalArgumentException("Tipo de solicitud no permitido.");
        };
    }
}
