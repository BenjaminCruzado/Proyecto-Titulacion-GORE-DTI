package cl.gorearaucania.dti.modules.solicitud.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cl.gorearaucania.dti.modules.solicitud.dto.SolicitudAprobacionResponse;
import cl.gorearaucania.dti.modules.solicitud.service.SolicitudAprobacionService;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class SolicitudAprobacionControllerTest {
    @Mock private SolicitudAprobacionService service;
    private MockMvc mvc;

    @BeforeEach void setUp() { mvc = MockMvcBuilders.standaloneSetup(new SolicitudAprobacionController(service)).build(); }

    @Test void aprobarNoRequiereCuerpoYDevuelveFuncionarioCreado() throws Exception {
        when(service.aprobar(8)).thenReturn(new SolicitudAprobacionResponse(8, "ACC-20261109-0002",
                "Procesado", 41, 77, OffsetDateTime.parse("2026-11-10T12:00:00-03:00")));

        mvc.perform(post("/api/solicitudes-ficha/8/aprobar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idSolicitud").value(8))
                .andExpect(jsonPath("$.estadoSolicitud").value("Procesado"))
                .andExpect(jsonPath("$.idFuncionario").value(41))
                .andExpect(jsonPath("$.idAuditoria").value(77));

        verify(service).aprobar(8);
    }
}
