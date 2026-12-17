package cl.gorearaucania.dti.modules.activo.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.EventoHistorialActivoDto;
import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.PaginaDto;
import cl.gorearaucania.dti.modules.activo.service.HistorialActivoService;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class HistorialActivoControllerTest {
    @Mock private HistorialActivoService service;
    private MockMvc mvc;

    @BeforeEach void setUp() { mvc = MockMvcBuilders.standaloneSetup(new HistorialActivoController(service)).build(); }

    @Test
    void endpointDevuelveEventosTransversalesDelActivo() throws Exception {
        var event = new EventoHistorialActivoDto(12, OffsetDateTime.parse("2026-11-17T12:00:00Z"),
                "Salida a stock", "Observación", 1, "Bodega DTI", null, null, 8, "Operador DTI",
                6, "INV-6", "Notebook", "Principal", "Dell", "Modelo", "SER-6");
        when(service.historial(6, "todos", 0, 20)).thenReturn(new PaginaDto<>(List.of(event), 0, 20, 1, 1));

        mvc.perform(get("/api/activos/6/historial"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido[0].tipoMovimiento").value("Salida a stock"))
                .andExpect(jsonPath("$.contenido[0].observacion").value("Observación"))
                .andExpect(jsonPath("$.contenido[0].ubicacionBodega").value("Bodega DTI"));
    }

    @Test
    void endpointPermiteConsultarSoloModificacionesTecnicas() throws Exception {
        when(service.historial(6, "tecnicas", 0, 20)).thenReturn(new PaginaDto<>(List.of(), 0, 20, 0, 0));
        mvc.perform(get("/api/activos/6/historial").param("clase", "tecnicas"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(0));
    }

    @Test
    void historialNoExponeOperacionesHttpDeEdicionNiEliminacion() throws Exception {
        mvc.perform(put("/api/activos/6/historial"))
                .andExpect(status().isMethodNotAllowed());
        mvc.perform(delete("/api/activos/6/historial"))
                .andExpect(status().isMethodNotAllowed());
    }
}
