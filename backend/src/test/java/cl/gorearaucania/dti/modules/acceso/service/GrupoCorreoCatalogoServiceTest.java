package cl.gorearaucania.dti.modules.acceso.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cl.gorearaucania.dti.modules.acceso.dto.GrupoCorreoCatalogoDto;
import cl.gorearaucania.dti.modules.acceso.repository.GrupoCorreoCatalogoRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class GrupoCorreoCatalogoServiceTest {
    @Mock private GrupoCorreoCatalogoRepository repository;
    private GrupoCorreoCatalogoService service;

    @BeforeEach
    void setUp() { service = new GrupoCorreoCatalogoService(repository); }

    @Test
    void deduplicaCorreosRepetidosSinAlterarLaCoincidenciaExacta() {
        String correo = "equipo@gorearaucania.cl";
        var grupo = new GrupoCorreoCatalogoDto(7, "Equipo", correo);
        when(repository.buscarPorCorreosExactos(List.of(correo))).thenReturn(List.of(grupo));

        var resultado = service.buscarPorCorreosExactos(List.of(correo, correo));

        assertEquals(List.of(grupo), resultado);
        verify(repository).buscarPorCorreosExactos(List.of(correo));
    }

    @Test
    void preservaMayusculasYEspaciosAlEnviarLaBusquedaExacta() {
        String correo = " Equipo@GoreAraucania.cl ";
        when(repository.buscarPorCorreosExactos(List.of(correo))).thenReturn(List.of());

        assertEquals(List.of(), service.buscarPorCorreosExactos(List.of(correo)));
        verify(repository).buscarPorCorreosExactos(List.of(correo));
    }

    @Test
    void rechazaListaVaciaYCorreosInvalidosPorLongitud() {
        assertThrows(ResponseStatusException.class, () -> service.buscarPorCorreosExactos(List.of()));
        assertThrows(ResponseStatusException.class, () -> service.buscarPorCorreosExactos(List.of(" ")));
        assertThrows(ResponseStatusException.class, () -> service.buscarPorCorreosExactos(List.of("a".repeat(256))));
    }

    @Test
    void delegaElCatalogoCompletoAlRepositorioSinFiltrarCorreosSolicitados() {
        var todos = List.of(new GrupoCorreoCatalogoDto(1, "gore", "gore@gore.cl"),
                new GrupoCorreoCatalogoDto(2, "planta", "planta@gore.cl"));
        when(repository.listarCatalogoCompleto()).thenReturn(todos);

        assertEquals(todos, service.listarCatalogoCompleto());
        verify(repository).listarCatalogoCompleto();
    }
}
