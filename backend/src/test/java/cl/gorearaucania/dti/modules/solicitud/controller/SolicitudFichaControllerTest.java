package cl.gorearaucania.dti.modules.solicitud.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cl.gorearaucania.dti.modules.solicitud.dto.RecepcionSolicitudFichaResponse;
import cl.gorearaucania.dti.modules.solicitud.service.SolicitudFichaService;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class SolicitudFichaControllerTest {
    @Mock private SolicitudFichaService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() { mvc = MockMvcBuilders.standaloneSetup(new SolicitudFichaController(service)).build(); }

    @Test
    void nuevaSolicitudResponde201ConEstadoPendiente() throws Exception {
        when(service.recibir(org.mockito.ArgumentMatchers.any())).thenReturn(new SolicitudFichaService.RecepcionResultado(
                new RecepcionSolicitudFichaResponse(3, "JANIS-3", "Modificacion", "Pendiente",
                        OffsetDateTime.parse("2026-11-04T10:00:00Z")), true));

        mvc.perform(post("/api/solicitudes-ficha").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigoSolicitud\":\"JANIS-3\",\"tipoSolicitud\":\"Modificacion\",\"payload\":{\"dato\":1}}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idSolicitud").value(3))
                .andExpect(jsonPath("$.estadoSolicitud").value("Pendiente"));
    }

    @Test
    void reintentoIdempotenteResponde200() throws Exception {
        when(service.recibir(org.mockito.ArgumentMatchers.any())).thenReturn(new SolicitudFichaService.RecepcionResultado(
                new RecepcionSolicitudFichaResponse(3, "JANIS-3", "Modificacion", "Pendiente",
                        OffsetDateTime.parse("2026-11-04T10:00:00Z")), false));

        mvc.perform(post("/api/solicitudes-ficha").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigoSolicitud\":\"JANIS-3\",\"tipoSolicitud\":\"Modificacion\",\"payload\":{\"dato\":1}}"))
                .andExpect(status().isOk());
    }

    @Test
    void tipoInvalidoYCuerpoConCamposObligatoriosAusentesResponden400() throws Exception {
        mvc.perform(post("/api/solicitudes-ficha").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigoSolicitud\":\"JANIS-3\",\"tipoSolicitud\":\"Otro\",\"payload\":{}}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/solicitudes-ficha").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void aceptaMayusculasTildesYEspaciosExternosEnTipo() throws Exception {
        for (String tipo : new String[] {" HABILITACIÓN ", "  modificación", "DESHABILITACIÓN  "}) {
            when(service.recibir(any())).thenReturn(new SolicitudFichaService.RecepcionResultado(
                    new RecepcionSolicitudFichaResponse(3, "JANIS-3", tipo.trim(), "Pendiente",
                            OffsetDateTime.parse("2026-11-04T10:00:00Z")), true));

            mvc.perform(post("/api/solicitudes-ficha").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"codigoSolicitud\":\"JANIS-3\",\"tipoSolicitud\":\"" + tipo
                                    + "\",\"payload\":{\"dato\":1}}"))
                    .andExpect(status().isCreated());
        }
        verify(service, org.mockito.Mockito.times(3)).recibir(argThat(request ->
                request.tipoSolicitud().equals(request.tipoSolicitud().trim())));
    }

    @Test
    void rechazaTiposQueNoCorrespondenALaListaPermitida() throws Exception {
        for (String tipo : new String[] {"Otro", "Habilitaciones", "Solicitud de modificación", "HABILITACIÓN 1"}) {
            mvc.perform(post("/api/solicitudes-ficha").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"codigoSolicitud\":\"JANIS-3\",\"tipoSolicitud\":\"" + tipo
                                    + "\",\"payload\":{}}"))
                    .andExpect(status().isBadRequest());
        }
    }
}
