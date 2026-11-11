package cl.gorearaucania.dti.modules.funcionario.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cl.gorearaucania.dti.modules.funcionario.dto.UnidadOrganizacionalDto;
import cl.gorearaucania.dti.modules.funcionario.service.UnidadCategoria;
import cl.gorearaucania.dti.modules.funcionario.service.UnidadOrganizacionalService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class UnidadOrganizacionalControllerTest {
    @Mock private UnidadOrganizacionalService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new UnidadOrganizacionalController(service)).build();
    }

    @Test
    void endpointCategoriaDevuelveOpcionesDeUnidades() throws Exception {
        when(service.listar(UnidadCategoria.DIVISIONES)).thenReturn(List.of(
                new UnidadOrganizacionalDto(11, "División de ejemplo", "División", "DAF", 7)));

        mvc.perform(get("/api/unidades-organizacionales").param("categoria", "DIVISIONES"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idUnidad").value(11))
                .andExpect(jsonPath("$[0].tipoNivel").value("División"));

        verify(service).listar(UnidadCategoria.DIVISIONES);
    }

    @Test
    void endpointHijasPasaIdPadreYTipoNivel() throws Exception {
        when(service.listarHijas(3, "Sección")).thenReturn(List.of());

        mvc.perform(get("/api/unidades-organizacionales/3/hijas").param("tipoNivel", "Sección"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        verify(service).listarHijas(3, "Sección");
    }
}
