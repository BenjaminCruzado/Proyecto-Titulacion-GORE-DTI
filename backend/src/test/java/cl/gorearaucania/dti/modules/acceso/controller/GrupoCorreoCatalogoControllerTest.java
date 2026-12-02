package cl.gorearaucania.dti.modules.acceso.controller;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cl.gorearaucania.dti.modules.acceso.dto.GrupoCorreoCatalogoDto;
import cl.gorearaucania.dti.modules.acceso.service.GrupoCorreoCatalogoService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class GrupoCorreoCatalogoControllerTest {
    @Mock private GrupoCorreoCatalogoService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() { mvc = MockMvcBuilders.standaloneSetup(new GrupoCorreoCatalogoController(service)).build(); }

    @Test
    void consultaPorLosCorreosExactosSolicitadosMedianteGet() throws Exception {
        when(service.buscarPorCorreosExactos(List.of("gore@gorearaucania.cl", "planta@gorearaucania.cl")))
                .thenReturn(List.of(new GrupoCorreoCatalogoDto(1, "gore", "gore@gorearaucania.cl")));

        mvc.perform(get("/api/grupos-correo").param("correos", "gore@gorearaucania.cl", "planta@gorearaucania.cl"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idGrupoCorreo").value(1))
                .andExpect(jsonPath("$[0].nombre").value("gore"))
                .andExpect(jsonPath("$[0].correo").value("gore@gorearaucania.cl"));

        verify(service).buscarPorCorreosExactos(eq(List.of("gore@gorearaucania.cl", "planta@gorearaucania.cl")));
    }

    @Test
    void exponeTodosLosGruposDeCorreoDelCatalogo() throws Exception {
        when(service.listarCatalogoCompleto()).thenReturn(List.of(
                new GrupoCorreoCatalogoDto(1, "gore", "gore@gorearaucania.cl"),
                new GrupoCorreoCatalogoDto(2, "planta", "planta@gorearaucania.cl")));

        mvc.perform(get("/api/grupos-correo/catalogo-completo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[1].idGrupoCorreo").value(2))
                .andExpect(jsonPath("$[1].correo").value("planta@gorearaucania.cl"));

        verify(service).listarCatalogoCompleto();
    }
}
