package cl.gorearaucania.dti.modules.acceso.service;

import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Catálogo compartido de perfiles de las plataformas institucionales. */
public final class PlataformaPerfilCatalogo {
    private static final Map<String, List<String>> PERFILES_POR_CODIGO = Map.of(
            "APP-001", List.of("Sujeto pasivo", "Sujeto activo", "Administrador", "Asistente técnico"),
            "APP-002", List.of("Administrador", "Oficina de Partes", "Ver reservados"),
            "APP-004", List.of("Administrador", "Usuario"),
            "APP-005", List.of("Encargado Transparencia", "Generador", "Revisor"),
            "APP-006", List.of("Administrador", "Analista ejecutor", "Encargado otorgante",
                    "Ministro de fe", "Analista otorgante", "Encargado ejecutor", "Perfil Lectura"));

    private PlataformaPerfilCatalogo() {}

    public static List<String> perfiles(String codigoCatalogo) {
        return PERFILES_POR_CODIGO.get(codigoCatalogo);
    }

    public static Map<String, List<String>> todos() {
        return PERFILES_POR_CODIGO;
    }

    /** Devuelve los nombres oficiales que corresponden inequívocamente a la entrada. */
    public static Optional<List<String>> buscarCanonicos(String codigoCatalogo, String perfil) {
        List<String> perfiles = perfiles(codigoCatalogo);
        if (perfiles == null || perfil == null) return Optional.empty();

        String clave = normalizarClave(perfil);
        if (clave.isEmpty()) return Optional.empty();

        if ("APP-005".equals(codigoCatalogo)
                && clave.equals(normalizarClave("ENCARGADO TRANSPARENCIA / GENERADOR / REVISOR"))) {
            return Optional.of(perfiles);
        }

        Map<String, String> coincidencias = new LinkedHashMap<>();
        for (String nombreOficial : perfiles) {
            if (normalizarClave(nombreOficial).equals(clave)) coincidencias.put(nombreOficial, nombreOficial);
        }
        return coincidencias.size() == 1
                ? Optional.of(List.of(coincidencias.values().iterator().next()))
                : Optional.empty();
    }

    private static String normalizarClave(String valor) {
        String colapsado = valor.trim().replaceAll("\\s+", " ");
        String sinDiacriticos = Normalizer.normalize(colapsado, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
        return sinDiacriticos.toLowerCase(Locale.ROOT);
    }
}
