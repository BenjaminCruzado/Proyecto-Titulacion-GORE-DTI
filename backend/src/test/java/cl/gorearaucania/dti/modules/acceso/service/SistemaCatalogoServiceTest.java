package cl.gorearaucania.dti.modules.acceso.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cl.gorearaucania.dti.modules.acceso.dto.SistemaCatalogoDto;
import cl.gorearaucania.dti.modules.acceso.repository.SistemaCatalogoRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class SistemaCatalogoServiceTest {
    @Mock private SistemaCatalogoRepository repository;
    private SistemaCatalogoService service;

    @BeforeEach
    void setUp() { service = new SistemaCatalogoService(repository); }

    @Test
    void recortaYDesduplicaCodigosAntesDeConsultarElCatalogo() {
        var sistema = new SistemaCatalogoDto(12, "GEN-004", "Intranet institucional", null,
                "Acceso a Intranet 1", null, "Activo");
        when(repository.buscarPorCodigos(List.of("GEN-004"))).thenReturn(List.of(sistema));

        var resultado = service.buscarPorCodigos(List.of(" GEN-004 ", "GEN-004"));

        assertEquals(List.of(sistema), resultado);
        verify(repository).buscarPorCodigos(List.of("GEN-004"));
    }

    @Test
    void rechazaListaVaciaYCodigosFueraDeLongitud() {
        assertThrows(ResponseStatusException.class, () -> service.buscarPorCodigos(List.of()));
        assertThrows(ResponseStatusException.class, () -> service.buscarPorCodigos(List.of(" ")));
        assertThrows(ResponseStatusException.class, () -> service.buscarPorCodigos(List.of("X".repeat(21))));
    }

    @Test
    void listaPerfilesMethasysDesdeElCatalogoSinTransformarlos() {
        var sistema = new SistemaCatalogoDto(35, "EP-001", "Methasys", "Módulo Seguimiento de Estados de Pagos",
                "Perfil Gestión Marco Presupuestario", null, "Activo");
        when(repository.listarMethasys()).thenReturn(List.of(sistema));

        assertEquals(List.of(sistema), service.listarMethasys());
        verify(repository).listarMethasys();
    }
}
