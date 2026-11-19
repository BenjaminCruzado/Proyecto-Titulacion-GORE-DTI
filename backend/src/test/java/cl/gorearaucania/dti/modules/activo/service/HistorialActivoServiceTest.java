package cl.gorearaucania.dti.modules.activo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.EventoHistorialActivoDto;
import cl.gorearaucania.dti.modules.activo.repository.HistorialActivoRepository;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class HistorialActivoServiceTest {
    @Mock private HistorialActivoRepository repository;

    @Test
    void paginaActivosMuestraElFlujoCompletoSinFiltrarTipoDeMovimiento() {
        var service = new HistorialActivoService(repository);
        var event = new EventoHistorialActivoDto(1, OffsetDateTime.parse("2026-11-17T12:00:00Z"),
                "Salida a stock", "Observación", 1, "Bodega DTI", null, null, 5, "Operador DTI",
                6, "INV-6", "Notebook", "Principal", "Dell", "Modelo", "SER-6");
        when(repository.existeActivo(6)).thenReturn(true);
        when(repository.contar(6, "todos")).thenReturn(9L);
        when(repository.listar(6, "todos", 5, 5)).thenReturn(List.of(event));

        var page = service.historial(6, 1, 5);

        assertEquals(9, page.totalElementos());
        assertEquals(2, page.totalPaginas());
        assertEquals("Salida a stock", page.contenido().getFirst().tipoMovimiento());
        verify(repository).listar(6, "todos", 5, 5);
    }

    @Test
    void validaIdentificadorYPaginacion() {
        var service = new HistorialActivoService(repository);
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> service.historial(0, 0, 20)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> service.historial(2, -1, 20)).getStatusCode());
    }
}
