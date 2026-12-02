package cl.gorearaucania.dti.modules.acceso.controller;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cl.gorearaucania.dti.modules.acceso.dto.SistemaCatalogoDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.GrupoSistemaDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.SistemaDto;
import cl.gorearaucania.dti.modules.acceso.service.AccesoService;
import cl.gorearaucania.dti.modules.acceso.service.SistemaCatalogoService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class SistemaCatalogoControllerTest {
    @Mock private SistemaCatalogoService service;
    @Mock private AccesoService accesoService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() { mvc = MockMvcBuilders.standaloneSetup(new SistemaCatalogoController(service, accesoService)).build(); }

    @Test
    void exponeElCatalogoCompletoAgrupadoPorElServicioDeAccesosCompartido() throws Exception {
        when(accesoService.obtenerCatalogoCompleto()).thenReturn(new cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.AccesosFuncionarioDto(
                null, List.of(new GrupoSistemaDto("Carpetas compartidas en Drive", List.of(new SistemaDto(null, 9,
                        "FOL-009", "Carpeta", null, "Activo", "Deshabilitado", List.of(), null, true)), List.of()))));

        mvc.perform(get("/api/sistemas-institucionales/catalogo-completo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].codigoCatalogo").value("FOL-009"))
                .andExpect(jsonPath("$[0].grupo").value("Carpetas compartidas en Drive"))
                .andExpect(jsonPath("$[0].esCarpetaCompartida").value(true));

        verify(accesoService).obtenerCatalogoCompleto();
    }

    @Test
    void consultaSoloLosCodigosSolicitadosMedianteGet() throws Exception {
        when(service.buscarPorCodigos(List.of("GEN-004", "OP-005"))).thenReturn(List.of(
                new SistemaCatalogoDto(12, "GEN-004", "Intranet institucional", null,
                        "Acceso a Intranet 1", null, "Activo")));

        mvc.perform(get("/api/sistemas-institucionales").param("codigos", "GEN-004", "OP-005"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idSistema").value(12))
                .andExpect(jsonPath("$[0].codigoCatalogo").value("GEN-004"))
                .andExpect(jsonPath("$[0].grupo").value("Intranet institucional"));

        verify(service).buscarPorCodigos(eq(List.of("GEN-004", "OP-005")));
    }

    @Test
    void consultaLosSistemasDelGrupoMethasysMedianteGet() throws Exception {
        when(service.listarMethasys()).thenReturn(List.of(new SistemaCatalogoDto(35, "EP-001", "Methasys",
                "Módulo Seguimiento de Estados de Pagos", "Perfil Gestión Marco Presupuestario", null, "Activo")));

        mvc.perform(get("/api/sistemas-institucionales/methasys"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].grupo").value("Methasys"))
                .andExpect(jsonPath("$[0].subgrupo").value("Módulo Seguimiento de Estados de Pagos"));

        verify(service).listarMethasys();
    }

    @Test
    void exponeElCatalogoCanónicoDePerfilesSinDuplicarloEnElFrontend() throws Exception {
        mvc.perform(get("/api/sistemas-institucionales/perfiles-plataformas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$['APP-001'][0]").value("Sujeto pasivo"))
                .andExpect(jsonPath("$['APP-005'][0]").value("Encargado Transparencia"))
                .andExpect(jsonPath("$['APP-007']").doesNotExist());
    }
}
