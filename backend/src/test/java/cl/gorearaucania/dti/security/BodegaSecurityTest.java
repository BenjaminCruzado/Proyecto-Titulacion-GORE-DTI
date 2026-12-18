package cl.gorearaucania.dti.security;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

class BodegaSecurityTest {
    private AnnotationConfigWebApplicationContext context;
    private MockMvc mvc;

    @BeforeEach void setUp() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.register(TestConfiguration.class);
        context.refresh();
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }
    @AfterEach void tearDown() { context.close(); }

    @Test void perfilesDtiPuedenConsultarHistorialYDevolverAStock() throws Exception {
        for (String role : java.util.List.of("PersonalDTI", "JefeDTI")) {
            mvc.perform(get("/api/funcionarios/7/equipamiento/historial").with(user("lector").roles(role)))
                    .andExpect(status().isOk());
            mvc.perform(post("/api/funcionarios/7/equipamiento/asignaciones")
                    .with(user("lector").roles(role)).with(csrf())).andExpect(status().isOk());
            mvc.perform(post("/api/asignaciones/51/devolucion").with(user("lector").roles(role)).with(csrf()))
                    .andExpect(status().isOk());
        }
        mvc.perform(get("/api/funcionarios/7/equipamiento/historial")
                .with(user("lector").roles("Practicante"))).andExpect(status().isForbidden());
        mvc.perform(post("/api/asignaciones/51/devolucion").with(user("lector").roles("Practicante")).with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test void personalDtiPuedeConsultarBodega() throws Exception {
        mvc.perform(get("/api/bodega/test").with(user("operador").roles("PersonalDTI"))).andExpect(status().isOk());
        mvc.perform(get("/api/activos/stock").with(user("operador").roles("PersonalDTI"))).andExpect(status().isOk());
        mvc.perform(get("/api/activos/6/historial").with(user("operador").roles("PersonalDTI"))).andExpect(status().isOk());
    }

    @Test void practicantePuedeConsultarStockDashboardFichaInterfacesEHistorial() throws Exception {
        mvc.perform(get("/api/activos/stock").with(user("practicante").roles("Practicante"))).andExpect(status().isOk());
        mvc.perform(get("/api/activos/dashboard").with(user("practicante").roles("Practicante"))).andExpect(status().isOk());
        mvc.perform(get("/api/activos/catalogos").with(user("practicante").roles("Practicante"))).andExpect(status().isOk());
        mvc.perform(get("/api/activos/6").with(user("practicante").roles("Practicante"))).andExpect(status().isOk());
        mvc.perform(get("/api/activos/6/historial").with(user("practicante").roles("Practicante"))).andExpect(status().isOk());
        mvc.perform(get("/api/bodega/activos").with(user("practicante").roles("Practicante"))).andExpect(status().isOk());
        mvc.perform(get("/api/bodega/activos/6").with(user("practicante").roles("Practicante"))).andExpect(status().isOk());
        mvc.perform(get("/api/bodega/catalogos").with(user("practicante").roles("Practicante"))).andExpect(status().isOk());
        mvc.perform(get("/api/bodega/metricas").with(user("practicante").roles("Practicante"))).andExpect(status().isOk());
    }

    @Test void consultasOperativasDeIngresoABodegaSiguenRestringidasAPersonalDti() throws Exception {
        mvc.perform(get("/api/bodega/activos/candidatos-ingreso").with(user("practicante").roles("Practicante"))).andExpect(status().isForbidden());
    }

    @Test void validacionDeSerieNoEstaDisponibleParaPracticante() throws Exception {
        mvc.perform(get("/api/activos/validar-serie").param("marca","Lenovo").param("numeroSerie","ABC123")
                .with(user("operador").roles("PersonalDTI"))).andExpect(status().isOk());
        mvc.perform(get("/api/activos/validar-serie").param("marca","Lenovo").param("numeroSerie","ABC123")
                .with(user("practicante").roles("Practicante"))).andExpect(status().isForbidden());
    }

    @Test void practicanteNoPuedeEjecutarEscriturasDeActivosNiBodega() throws Exception {
        mvc.perform(post("/api/activos").with(user("practicante").roles("Practicante")).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(put("/api/activos/6").with(user("practicante").roles("Practicante")).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(patch("/api/activos/6/clasificacion").with(user("practicante").roles("Practicante")).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post("/api/bodega/ingresos").with(user("practicante").roles("Practicante")).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post("/api/funcionarios/7/equipamiento/asignaciones").with(user("practicante").roles("Practicante")).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post("/api/asignaciones/51/devolucion").with(user("practicante").roles("Practicante")).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post("/api/activos/tipos-equipo").with(user("practicante").roles("Practicante")).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post("/api/activos/procesadores").with(user("practicante").roles("Practicante")).with(csrf())).andExpect(status().isForbidden());
    }

    @Test void personalDtiConservaEscriturasEnActivosYBodega() throws Exception {
        mvc.perform(post("/api/activos").with(user("operador").roles("PersonalDTI")).with(csrf())).andExpect(status().isOk());
        mvc.perform(put("/api/activos/6").with(user("operador").roles("PersonalDTI")).with(csrf())).andExpect(status().isOk());
        mvc.perform(patch("/api/activos/6/clasificacion").with(user("operador").roles("PersonalDTI")).with(csrf())).andExpect(status().isOk());
        mvc.perform(post("/api/bodega/ingresos").with(user("operador").roles("PersonalDTI")).with(csrf())).andExpect(status().isOk());
        mvc.perform(post("/api/activos/tipos-equipo").with(user("operador").roles("PersonalDTI")).with(csrf())).andExpect(status().isOk());
        mvc.perform(post("/api/activos/procesadores").with(user("operador").roles("PersonalDTI")).with(csrf())).andExpect(status().isOk());
    }

    @Test void jefeDtiPuedeConsultarYGestionarOperacionesDeBodega() throws Exception {
        var jefe = user("jefe").roles("JefeDTI");
        mvc.perform(get("/api/bodega/activos").with(jefe)).andExpect(status().isOk());
        mvc.perform(get("/api/bodega/activos/candidatos-ingreso").with(jefe)).andExpect(status().isOk());
        mvc.perform(get("/api/bodega/metricas").with(jefe)).andExpect(status().isOk());
        mvc.perform(post("/api/bodega/ingresos").with(jefe).with(csrf())).andExpect(status().isOk());
        mvc.perform(post("/api/bodega/activos/6/traslados").with(jefe).with(csrf())).andExpect(status().isOk());
        mvc.perform(post("/api/bodega/activos/6/baja").with(jefe).with(csrf())).andExpect(status().isOk());
        mvc.perform(post("/api/bodega/activos/6/salida-stock").with(jefe).with(csrf())).andExpect(status().isOk());
    }

    @Test void jefeDtiPuedeConsultarYGestionarElStockOperativo() throws Exception {
        var jefe = user("jefe").roles("JefeDTI");
        mvc.perform(get("/api/activos/stock").with(jefe)).andExpect(status().isOk());
        mvc.perform(get("/api/activos/dashboard").with(jefe)).andExpect(status().isOk());
        mvc.perform(get("/api/activos/catalogos").with(jefe)).andExpect(status().isOk());
        mvc.perform(get("/api/activos/validar-serie").param("marca", "Dell").param("numeroSerie", "SN-1")
                .with(jefe)).andExpect(status().isOk());
        mvc.perform(get("/api/asignaciones/vigentes").with(jefe)).andExpect(status().isOk());
        mvc.perform(post("/api/activos").with(jefe).with(csrf())).andExpect(status().isOk());
        mvc.perform(put("/api/activos/6").with(jefe).with(csrf())).andExpect(status().isOk());
        mvc.perform(post("/api/activos/tipos-equipo").with(jefe).with(csrf())).andExpect(status().isOk());
        mvc.perform(post("/api/activos/procesadores").with(jefe).with(csrf())).andExpect(status().isOk());
        mvc.perform(post("/api/funcionarios/7/equipamiento/asignaciones").with(jefe).with(csrf())).andExpect(status().isOk());
        mvc.perform(post("/api/asignaciones/51/devolucion").with(jefe).with(csrf())).andExpect(status().isOk());
    }

    @Test void practicanteNoRecibeAccesoAConsultasDeOtrosModulos() throws Exception {
        mvc.perform(get("/api/solicitudes-ficha/test").with(user("practicante").roles("Practicante"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/sistemas-institucionales/test").with(user("practicante").roles("Practicante"))).andExpect(status().isForbidden());
    }

    @Test void ambosPerfilesDtiPuedenConsultarLicenciasProveedoresHistorialYAlertas() throws Exception {
        for(String role:java.util.List.of("PersonalDTI","Practicante")) {
            mvc.perform(get("/api/licencias").with(user("lector").roles(role))).andExpect(status().isOk());
            mvc.perform(get("/api/licencias/1").with(user("lector").roles(role))).andExpect(status().isOk());
            mvc.perform(get("/api/licencias/1/historial").with(user("lector").roles(role))).andExpect(status().isOk());
            mvc.perform(get("/api/licencias/alertas").with(user("lector").roles(role))).andExpect(status().isOk());
            mvc.perform(get("/api/proveedores").with(user("lector").roles(role))).andExpect(status().isOk());
        }
    }

    @Test void soloPersonalDtiPuedeEscribirEnScl() throws Exception {
        mvc.perform(post("/api/licencias").with(user("practicante").roles("Practicante")).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(put("/api/licencias/1").with(user("practicante").roles("Practicante")).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post("/api/licencias/1/renovacion").with(user("practicante").roles("Practicante")).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(put("/api/licencias/alertas/dias").with(user("practicante").roles("Practicante")).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post("/api/licencias").with(user("operador").roles("PersonalDTI")).with(csrf())).andExpect(status().isOk());
        mvc.perform(put("/api/licencias/alertas/dias").with(user("operador").roles("PersonalDTI")).with(csrf())).andExpect(status().isOk());
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    @Import(SecurityConfiguration.class)
    static class TestConfiguration {
        @Bean FuncionarioUserDetailsService funcionarioUserDetailsService() { return org.mockito.Mockito.mock(FuncionarioUserDetailsService.class); }
        @Bean CurrentRoleFilter currentRoleFilter() { return new CurrentRoleFilter(org.mockito.Mockito.mock(cl.gorearaucania.dti.security.CurrentFuncionarioRoleService.class)); }
        @Bean TestController testController() { return new TestController(); }
    }

    @RestController
    static class TestController {
        @GetMapping("/api/bodega/test") String bodega() { return "ok"; }
        @GetMapping("/api/activos/stock") String stock() { return "ok"; }
        @GetMapping("/api/activos/validar-serie") String validarSerie() { return "true"; }
        @GetMapping("/api/activos/dashboard") String dashboard() { return "ok"; }
        @GetMapping("/api/activos/catalogos") String catalogosActivos() { return "ok"; }
        @GetMapping("/api/asignaciones/vigentes") String asignacionesVigentes() { return "ok"; }
        @GetMapping("/api/funcionarios/{id}/equipamiento/historial") String historialEquipamiento() { return "ok"; }
        @GetMapping("/api/activos/{id}") String activo() { return "ok"; }
        @GetMapping("/api/activos/{id}/historial") String historial() { return "ok"; }
        @GetMapping("/api/bodega/activos") String activosBodega() { return "ok"; }
        @GetMapping("/api/bodega/activos/{id}") String detalleBodega() { return "ok"; }
        @GetMapping("/api/bodega/catalogos") String catalogosBodega() { return "ok"; }
        @GetMapping("/api/bodega/metricas") String metricasBodega() { return "ok"; }
        @GetMapping("/api/bodega/activos/candidatos-ingreso") String candidatosIngreso() { return "ok"; }
        @PostMapping("/api/activos") String crearActivo() { return "ok"; }
        @PostMapping("/api/activos/tipos-equipo") String crearTipo() { return "ok"; }
        @PostMapping("/api/activos/procesadores") String crearProcesador() { return "ok"; }
        @PostMapping("/api/funcionarios/{id}/equipamiento/asignaciones") String crearAsignacion() { return "ok"; }
        @PostMapping("/api/asignaciones/{id}/devolucion") String devolverAsignacion() { return "ok"; }
        @PutMapping("/api/activos/{id}") String editarActivo() { return "ok"; }
        @PatchMapping("/api/activos/{id}/clasificacion") String clasificacion() { return "ok"; }
        @PostMapping("/api/bodega/ingresos") String ingresoBodega() { return "ok"; }
        @PostMapping("/api/bodega/activos/{id}/traslados") String trasladoBodega() { return "ok"; }
        @PostMapping("/api/bodega/activos/{id}/baja") String bajaBodega() { return "ok"; }
        @PostMapping("/api/bodega/activos/{id}/salida-stock") String salidaStockBodega() { return "ok"; }
        @GetMapping("/api/solicitudes-ficha/test") String solicitud() { return "ok"; }
        @GetMapping("/api/sistemas-institucionales/test") String sistema() { return "ok"; }
        @GetMapping("/api/licencias") String licencias() { return "ok"; }
        @GetMapping("/api/licencias/1") String licencia() { return "ok"; }
        @GetMapping("/api/licencias/1/historial") String historialLicencia() { return "ok"; }
        @GetMapping("/api/licencias/alertas") String alertasLicencias() { return "ok"; }
        @GetMapping("/api/proveedores") String proveedores() { return "ok"; }
        @PostMapping("/api/licencias") String crearLicencia() { return "ok"; }
        @PutMapping("/api/licencias/1") String editarLicencia() { return "ok"; }
        @PostMapping("/api/licencias/1/renovacion") String renovarLicencia() { return "ok"; }
        @PutMapping("/api/licencias/alertas/dias") String cambiarDiasMasivo() { return "ok"; }
    }
}
