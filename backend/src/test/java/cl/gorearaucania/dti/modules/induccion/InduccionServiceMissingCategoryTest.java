package cl.gorearaucania.dti.modules.induccion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import cl.gorearaucania.dti.modules.induccion.dto.InduccionDtos.CrearFichaRequest;
import cl.gorearaucania.dti.modules.induccion.dto.InduccionDtos.EditarFichaRequest;
import cl.gorearaucania.dti.modules.induccion.repository.InduccionRepository;
import cl.gorearaucania.dti.modules.induccion.service.InduccionService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class InduccionServiceMissingCategoryTest {
    private final InduccionRepository repository = mock(InduccionRepository.class);
    private final InduccionService service = new InduccionService(repository);

    @Test void createRejectsMissingCategoryBeforeInsertingFicha() {
        doThrow(new InduccionRepository.MissingCategoryException()).when(repository).bloquearCategorias(anyCollection());
        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.crearFicha(
                new CrearFichaRequest("Ficha", "Resumen", List.of(999), null, "Publicado"), 1));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verify(repository, never()).insertarFicha(anyString(), anyString(), any(), anyString(), anyInt());
        verify(repository, never()).insertarAsociaciones(anyInt(), anyCollection());
    }

    @Test void editRejectsMissingCategoryBeforeUpdatingFichaOrAssociations() {
        when(repository.categoriasDeFicha(7)).thenReturn(List.of());
        doThrow(new InduccionRepository.MissingCategoryException()).when(repository).bloquearCategorias(anyCollection());
        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.editarFicha(7,
                new EditarFichaRequest("Nuevo título", "Nuevo resumen", List.of(999), null, "Publicado")));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verify(repository, never()).bloquearFicha(anyInt());
        verify(repository, never()).actualizarFicha(anyInt(), anyString(), anyString(), any(), anyString());
        verify(repository, never()).reemplazarAsociaciones(anyInt(), anyCollection());
    }
}
