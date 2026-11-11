package cl.gorearaucania.dti.modules.funcionario.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cl.gorearaucania.dti.modules.funcionario.repository.UnidadOrganizacionalProjection;
import cl.gorearaucania.dti.modules.funcionario.repository.UnidadOrganizacionalRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class UnidadOrganizacionalServiceTest {
    @Mock private UnidadOrganizacionalRepository repository;
    @InjectMocks private UnidadOrganizacionalService service;

    @Test
    void categoriaControlBuscaElNivelRealSinUsarIdsNiNombresDeUnidades() {
        UnidadOrganizacionalProjection control = Mockito.mock(UnidadOrganizacionalProjection.class);
        when(control.getIdUnidad()).thenReturn(3);
        when(control.getNombre()).thenReturn("Unidad de Control");
        when(control.getTipoNivel()).thenReturn("Unidad de Control");
        when(repository.findAllByTipoNivel("Unidad de Control")).thenReturn(List.of(control));

        var result = service.listar(UnidadCategoria.UNIDAD_CONTROL);

        assertEquals(1, result.size());
        assertEquals(3, result.getFirst().idUnidad());
        verify(repository).findAllByTipoNivel("Unidad de Control");
    }

    @Test
    void hijosSeConsultanDirectamentePorIdDePadre() {
        when(repository.existsById(3)).thenReturn(true);
        when(repository.findHijas(3)).thenReturn(List.of());

        var result = service.listarHijas(3, null);

        assertEquals(List.of(), result);
        verify(repository).findHijas(3);
    }
}
