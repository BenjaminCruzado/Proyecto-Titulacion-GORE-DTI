package cl.gorearaucania.dti.modules.funcionario.controller;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cl.gorearaucania.dti.modules.funcionario.dto.PaginaDto;
import cl.gorearaucania.dti.modules.funcionario.service.FuncionarioService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class FuncionarioControllerTest {
    @Mock private FuncionarioService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new FuncionarioController(service)).build();
    }

    @Test
    void endpointDirectorioPasaBusquedaUnidadYPaginacionAlServicio() throws Exception {
        when(service.buscar(eq("Gonz"), eq(11), eq(0), eq(20), eq("primerApellido,asc")))
                .thenReturn(new PaginaDto<>(List.of(), 0, 20, 0, 0));

        mvc.perform(get("/api/funcionarios")
                        .param("q", "Gonz")
                        .param("unidadId", "11")
                        .param("page", "0")
                        .param("size", "20")
                        .param("sort", "primerApellido,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido").isArray())
                .andExpect(jsonPath("$.totalElementos").value(0));

        verify(service).buscar("Gonz", 11, 0, 20, "primerApellido,asc");
    }

    @Test
    void endpointBusquedaJefaturaEsGetPaginado() throws Exception {
        when(service.buscarCoincidenciasJefatura(eq("María González"), eq(0), eq(10)))
                .thenReturn(new PaginaDto<>(List.of(), 0, 10, 0, 0));

        mvc.perform(get("/api/funcionarios/busqueda-jefatura")
                        .param("q", "María González"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido").isArray())
                .andExpect(jsonPath("$.pagina").value(0));

        verify(service).buscarCoincidenciasJefatura("María González", 0, 10);
    }
}
