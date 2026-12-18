package cl.gorearaucania.dti.modules.activo.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cl.gorearaucania.dti.modules.activo.dto.EquipamientoFuncionarioDto;
import cl.gorearaucania.dti.modules.activo.service.EquipamientoFuncionarioService;
import cl.gorearaucania.dti.modules.activo.service.HistorialEquipamientoService;
import cl.gorearaucania.dti.modules.activo.dto.HistorialEquipamientoDto;
import cl.gorearaucania.dti.modules.funcionario.dto.PaginaDto;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class EquipamientoFuncionarioControllerTest {
    @Mock private EquipamientoFuncionarioService service;
    @Mock private HistorialEquipamientoService historialService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() { mvc = MockMvcBuilders.standaloneSetup(new EquipamientoFuncionarioController(service, historialService)).build(); }

    @Test
    void endpointDevuelveEquipamientoAgrupadoIncluyendoColeccionesVacias() throws Exception {
        when(service.obtener(24)).thenReturn(new EquipamientoFuncionarioDto(24, List.of(), List.of(), 1));

        mvc.perform(get("/api/funcionarios/24/equipamiento"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.funcionarioId").value(24))
                .andExpect(jsonPath("$.equiposPrincipales").isEmpty())
                .andExpect(jsonPath("$.accesorios").isEmpty())
                .andExpect(jsonPath("$.registrosPendientesRevision").value(1));

        verify(service).obtener(24);
    }

    @Test
    void endpointPropagaFuncionarioInexistenteComo404() throws Exception {
        when(service.obtener(99)).thenThrow(new ResponseStatusException(
                org.springframework.http.HttpStatus.NOT_FOUND, "Funcionario no encontrado"));

        mvc.perform(get("/api/funcionarios/99/equipamiento")).andExpect(status().isNotFound());
    }

    @Test
    void endpointExponeFamiliaYModeloEspecificoDelProcesador() throws Exception {
        var detalle = new EquipamientoFuncionarioDto.DetalleComputadorDto(
                "Intel", "Core i7", "13700K", 16, 512, null, null, null);
        var activo = new EquipamientoFuncionarioDto.ActivoAsignadoDto(
                7, 2, null, "Notebook", true, "Principal", "Dell", "Modelo", null,
                "Asignado", null, null, null, detalle, List.of());
        when(service.obtener(24)).thenReturn(new EquipamientoFuncionarioDto(24, List.of(activo), List.of(), 0));

        mvc.perform(get("/api/funcionarios/24/equipamiento"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.equiposPrincipales[0].detalleComputador.marcaProcesador").value("Intel"))
                .andExpect(jsonPath("$.equiposPrincipales[0].detalleComputador.modeloFamiliaProcesador").value("Core i7"))
                .andExpect(jsonPath("$.equiposPrincipales[0].detalleComputador.modeloEspecificoProcesador").value("13700K"));
    }

    @Test
    void endpointConservaModeloEspecificoNuloSinTransformarlo() throws Exception {
        var detalle = new EquipamientoFuncionarioDto.DetalleComputadorDto(
                "Intel", "Core i7", null, null, null, null, null, null);
        var activo = new EquipamientoFuncionarioDto.ActivoAsignadoDto(
                7, 2, null, "Notebook", true, "Principal", "Dell", "Modelo", null,
                "Asignado", null, null, null, detalle, List.of());
        when(service.obtener(24)).thenReturn(new EquipamientoFuncionarioDto(24, List.of(activo), List.of(), 0));

        mvc.perform(get("/api/funcionarios/24/equipamiento"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.equiposPrincipales[0].detalleComputador.modeloFamiliaProcesador").value("Core i7"))
                .andExpect(jsonPath("$.equiposPrincipales[0].detalleComputador.modeloEspecificoProcesador").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void endpointHistorialDevuelvePaginaDeEventos() throws Exception {
        var activo = new HistorialEquipamientoDto.ActivoHistoricoDto(
                7, "Principal", "Notebook", "Dell", "Latitude 5440", "SER-RF04-001", "INV-RF04-001");
        var responsable = new HistorialEquipamientoDto.ResponsableMovimientoDto(8, "Tecnico DTI", "20-33333333-3");
        var evento = new HistorialEquipamientoDto(5, java.time.OffsetDateTime.parse("2026-01-01T10:00:00Z"),
                "Devolución", activo, responsable, "Devolución a bodega");
        when(historialService.historial(24, 0, 20)).thenReturn(new PaginaDto<>(List.of(evento), 0, 20, 1, 1));

        mvc.perform(get("/api/funcionarios/24/equipamiento/historial").param("page", "0").param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido[0].idHistorialActivo").value(5))
                .andExpect(jsonPath("$.contenido[0].fechaMovimiento").exists())
                .andExpect(jsonPath("$.contenido[0].tipoEvento").value("Devolución"))
                .andExpect(jsonPath("$.contenido[0].activo.categoriaEquipo").value("Principal"))
                .andExpect(jsonPath("$.contenido[0].activo.tipoEquipo").value("Notebook"))
                .andExpect(jsonPath("$.contenido[0].activo.marca").value("Dell"))
                .andExpect(jsonPath("$.contenido[0].activo.modelo").value("Latitude 5440"))
                .andExpect(jsonPath("$.contenido[0].activo.numeroSerie").value("SER-RF04-001"))
                .andExpect(jsonPath("$.contenido[0].activo.codigoInventario").value("INV-RF04-001"))
                .andExpect(jsonPath("$.contenido[0].responsable.nombreCompleto").value("Tecnico DTI"))
                .andExpect(jsonPath("$.contenido[0].responsable.rut").value("20-33333333-3"))
                .andExpect(jsonPath("$.totalElementos").value(1));

        verify(historialService).historial(24, 0, 20);
    }

    @Test
    void endpointDevuelvePaginaVaciaCuandoNoHayMovimientos() throws Exception {
        when(historialService.historial(24, 0, 20)).thenReturn(new PaginaDto<>(List.of(), 0, 20, 0, 0));

        mvc.perform(get("/api/funcionarios/24/equipamiento/historial").param("page", "0").param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido").isEmpty())
                .andExpect(jsonPath("$.totalElementos").value(0))
                .andExpect(jsonPath("$.totalPaginas").value(0));

        verify(historialService).historial(24, 0, 20);
    }
}
