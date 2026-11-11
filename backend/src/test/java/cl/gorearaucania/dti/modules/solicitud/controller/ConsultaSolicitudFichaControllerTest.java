package cl.gorearaucania.dti.modules.solicitud.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cl.gorearaucania.dti.modules.solicitud.dto.SolicitudFichaDetalleDto;
import cl.gorearaucania.dti.modules.solicitud.dto.SolicitudFichaPaginaDto;
import cl.gorearaucania.dti.modules.solicitud.dto.SolicitudFichaResumenDto;
import cl.gorearaucania.dti.modules.solicitud.service.SolicitudFichaService;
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
class ConsultaSolicitudFichaControllerTest {
    @Mock private SolicitudFichaService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() { mvc = MockMvcBuilders.standaloneSetup(new ConsultaSolicitudFichaController(service)).build(); }

    @Test
    void listaIncluyeLosEstadosYTiposRealesDeLaPagina() throws Exception {
        when(service.listar("ACC", null, 0, 20)).thenReturn(new SolicitudFichaPaginaDto(List.of(
                new SolicitudFichaResumenDto(8, "ACC-8", "Deshabilitacion", "11-1", "Nombre real",
                        "En Proceso", OffsetDateTime.parse("2026-11-04T10:00:00Z"))), 0, 20, 1, 1));

        mvc.perform(get("/api/solicitudes-ficha").param("q", "ACC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido[0].tipoSolicitud").value("Deshabilitacion"))
                .andExpect(jsonPath("$.contenido[0].estadoSolicitud").value("En Proceso"))
                .andExpect(jsonPath("$.totalElementos").value(1));
        verify(service).listar("ACC", null, 0, 20);
    }

    @Test
    void detalleDevuelveJsonRecibidoEstructurado() throws Exception {
        when(service.obtener(4)).thenReturn(new SolicitudFichaDetalleDto(4, "ACC-4", "Modificacion", "Pendiente",
                OffsetDateTime.parse("2026-11-04T10:00:00Z"),
                tools.jackson.databind.json.JsonMapper.builder().build().readTree("{\"seccionExtra\":[]}")));

        mvc.perform(get("/api/solicitudes-ficha/4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.datosJsonRecibidos.seccionExtra").isArray())
                .andExpect(jsonPath("$.datosJsonRecibidos.seccionExtra.length()").value(0));
    }
}
