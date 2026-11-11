package cl.gorearaucania.dti.modules.solicitud.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class TipoSolicitudNormalizerTest {
    @Test
    void normalizaVariantesAValoresExactosDePostgresql() {
        assertEquals("Habilitacion", TipoSolicitudNormalizer.normalizar("HABILITACIÓN"));
        assertEquals("Habilitacion", TipoSolicitudNormalizer.normalizar("habilitacion"));
        assertEquals("Modificacion", TipoSolicitudNormalizer.normalizar("  modificación".trim()));
        assertEquals("Modificacion", TipoSolicitudNormalizer.normalizar("MODIFICACION"));
        assertEquals("Deshabilitacion", TipoSolicitudNormalizer.normalizar("DESHABILITACIÓN"));
        assertEquals("Deshabilitacion", TipoSolicitudNormalizer.normalizar("deshabilitacion"));
    }

    @Test
    void rechazaTiposFueraDeLaLista() {
        assertThrows(IllegalArgumentException.class, () -> TipoSolicitudNormalizer.normalizar("Otro"));
    }
}
