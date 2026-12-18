package cl.gorearaucania.dti.modules.activo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import cl.gorearaucania.dti.modules.activo.repository.HistorialEquipamientoRepository;
import cl.gorearaucania.dti.modules.activo.repository.HistorialEquipamientoRepository.EventoRow;
import cl.gorearaucania.dti.modules.funcionario.repository.FuncionarioRepository;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class HistorialEquipamientoServiceTest {
    private static final int FUNCIONARIO_ID = 35;
    @Mock private FuncionarioRepository funcionarioRepository;
    @Mock private HistorialEquipamientoRepository historialRepository;
    private HistorialEquipamientoService service;

    @BeforeEach
    void setUp() { service = new HistorialEquipamientoService(funcionarioRepository, historialRepository); }

    @Test
    void conservaAsignacionesDevolucionesYEventosRepetidosDelMismoActivo() {
        when(funcionarioRepository.existsById(FUNCIONARIO_ID)).thenReturn(true);
        when(historialRepository.contarEventos(FUNCIONARIO_ID)).thenReturn(3L);
        when(historialRepository.listarEventos(FUNCIONARIO_ID, 20, 0)).thenReturn(List.of(
                evento(9, "Devolucion", "Serie", "INV9", "Tec DTI", "20-33333333-3", "Devuelto"),
                evento(8, "Asignacion", "Serie", "INV9", "Tec DTI", "20-33333333-3", null),
                evento(7, "Asignacion", null, null, null, null, null)));

        var page = service.historial(FUNCIONARIO_ID, 0, 20);

        assertEquals(3, page.contenido().size());
        assertEquals("Devolución", page.contenido().getFirst().tipoEvento());
        assertEquals("Asignación", page.contenido().get(1).tipoEvento());
        assertEquals(4, page.contenido().getFirst().activo().idActivo());
        assertEquals(OffsetDateTime.parse("2026-04-01T12:00:00-03:00"), page.contenido().getFirst().fechaMovimiento());
        assertEquals("Principal", page.contenido().getFirst().activo().categoriaEquipo());
        assertEquals("Notebook", page.contenido().getFirst().activo().tipoEquipo());
        assertEquals("Marca", page.contenido().getFirst().activo().marca());
        assertEquals("Modelo", page.contenido().getFirst().activo().modelo());
        assertEquals("Serie", page.contenido().getFirst().activo().numeroSerie());
        assertEquals("INV9", page.contenido().getFirst().activo().codigoInventario());
        assertEquals("Tec DTI", page.contenido().getFirst().responsable().nombreCompleto());
        assertEquals("20-33333333-3", page.contenido().getFirst().responsable().rut());
        assertEquals("Responsable no disponible", page.contenido().get(2).responsable().nombreCompleto());
        assertNull(page.contenido().get(2).observacion());
        assertNull(page.contenido().get(2).activo().numeroSerie());
        assertNull(page.contenido().get(2).activo().codigoInventario());
    }

    @Test
    void devuelvePaginaVaciaParaFuncionarioSinEventos() {
        when(funcionarioRepository.existsById(FUNCIONARIO_ID)).thenReturn(true);
        when(historialRepository.contarEventos(FUNCIONARIO_ID)).thenReturn(0L);
        when(historialRepository.listarEventos(FUNCIONARIO_ID, 20, 0)).thenReturn(List.of());

        var page = service.historial(FUNCIONARIO_ID, 0, 20);

        assertEquals(List.of(), page.contenido());
        assertEquals(0, page.totalElementos());
        assertEquals(0, page.totalPaginas());
    }

    @Test
    void presentaElIngresoUnicoComoDevolucionABodegaEnElHistorialDelFuncionario() {
        when(funcionarioRepository.existsById(FUNCIONARIO_ID)).thenReturn(true);
        when(historialRepository.contarEventos(FUNCIONARIO_ID)).thenReturn(1L);
        when(historialRepository.listarEventos(FUNCIONARIO_ID, 20, 0)).thenReturn(List.of(
                evento(10, "Ingreso_Bodega", "SER-9", "INV9", "Técnico DTI", "20-33333333-3",
                        "Devolución a Bodega desde asignación vigente\nBodega de destino: Bodega DTI")));

        var page = service.historial(FUNCIONARIO_ID, 0, 20);

        assertEquals(1, page.contenido().size());
        assertEquals("Devolución a Bodega", page.contenido().getFirst().tipoEvento());
        assertEquals("Devolución a Bodega desde asignación vigente\nBodega de destino: Bodega DTI",
                page.contenido().getFirst().observacion());
    }

    @Test
    void funcionarioInexistenteDevuelve404() {
        when(funcionarioRepository.existsById(999)).thenReturn(false);
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.historial(999, 0, 20));
        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
        verifyNoInteractions(historialRepository);
    }

    @Test
    void idYPaginacionInvalidosDevuelven400() {
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> service.historial(0, 0, 20)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> service.historial(FUNCIONARIO_ID, -1, 20)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> service.historial(FUNCIONARIO_ID, 0, 101)).getStatusCode());
        verifyNoInteractions(funcionarioRepository, historialRepository);
    }

    @Test
    void paginaSiguienteUsaOffsetYConservaTotal() {
        when(funcionarioRepository.existsById(FUNCIONARIO_ID)).thenReturn(true);
        when(historialRepository.contarEventos(FUNCIONARIO_ID)).thenReturn(45L);
        when(historialRepository.listarEventos(FUNCIONARIO_ID, 20, 20)).thenReturn(List.of());

        var page = service.historial(FUNCIONARIO_ID, 1, 20);

        assertEquals(1, page.pagina());
        assertEquals(3, page.totalPaginas());
        verify(historialRepository).listarEventos(FUNCIONARIO_ID, 20, 20);
    }

    private static EventoRow evento(int id, String tipo, String serie, String codigo,
                                    String responsable, String rut, String observacion) {
        return new EventoRow(id, OffsetDateTime.parse("2026-04-01T12:00:00-03:00"), tipo, observacion,
                4, "Principal", "Notebook", "Marca", "Modelo", serie, codigo,
                responsable == null ? null : 6, responsable, rut);
    }
}
