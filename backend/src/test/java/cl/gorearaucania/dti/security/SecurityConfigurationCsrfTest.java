package cl.gorearaucania.dti.security;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

class SecurityConfigurationCsrfTest {
    private AnnotationConfigWebApplicationContext context;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.register(TestConfiguration.class);
        context.refresh();
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @AfterEach
    void tearDown() {
        context.close();
    }

    @Test
    void csrfEndpointGeneraCookieAngularYElHeaderConElValorPlanoEsAceptado() throws Exception {
        MvcResult csrfResponse = mvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.headerName").value("X-XSRF-TOKEN"))
                .andExpect(jsonPath("$.parameterName").value("_csrf"))
                .andReturn();

        var cookie = csrfResponse.getResponse().getCookie("XSRF-TOKEN");
        assertNotNull(cookie);
        assertFalse(cookie.isHttpOnly(), "Angular debe poder leer la cookie CSRF");

        mvc.perform(post("/api/auth/password/initial")
                        .cookie(cookie)
                        .header("X-XSRF-TOKEN", cookie.getValue()))
                .andExpect(status().isOk());
    }

    @Test
    void rechazaElPostDeCreacionInicialCuandoFaltaElTokenCsrf() throws Exception {
        mvc.perform(post("/api/auth/password/initial"))
                .andExpect(status().isForbidden());
    }

    @Test
    void rechazaElPostDeCreacionInicialCuandoElTokenCsrfEsInvalido() throws Exception {
        var cookie = mvc.perform(get("/api/auth/csrf"))
                .andReturn().getResponse().getCookie("XSRF-TOKEN");
        assertNotNull(cookie);

        mvc.perform(post("/api/auth/password/initial")
                        .cookie(cookie)
                        .header("X-XSRF-TOKEN", "valor-invalido"))
                .andExpect(status().isForbidden());
    }

    @Test
    void conservaLaExcepcionCsrfSoloParaLaRecepcionDeJanis() throws Exception {
        mvc.perform(post("/api/solicitudes-ficha").servletPath("/api/solicitudes-ficha"))
                .andExpect(status().isOk());
    }

    @Test
    void practicantePuedeConsultarAsignacionesVigentesPeroNoPuedeEscribir() throws Exception {
        mvc.perform(get("/api/asignaciones/vigentes").with(user("practicante").roles("Practicante")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/funcionarios/10/equipamiento").with(user("practicante").roles("Practicante")))
                .andExpect(status().isOk());
        mvc.perform(post("/api/funcionarios/10/equipamiento/asignaciones").with(user("practicante").roles("Practicante")).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/asignaciones/20/devolucion").with(user("practicante").roles("Practicante")).with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    void personalDtiPuedeEjecutarEscriturasDeAsignacion() throws Exception {
        mvc.perform(post("/api/funcionarios/10/equipamiento/asignaciones").with(user("dti").roles("PersonalDTI")).with(csrf()))
                .andExpect(status().isOk());
        mvc.perform(post("/api/asignaciones/20/devolucion").with(user("dti").roles("PersonalDTI")).with(csrf()))
                .andExpect(status().isOk());
    }

    @Test
    void protegeConsultaEdicionEHistorialDeAccesosPorRol() throws Exception {
        mvc.perform(get("/api/funcionarios/42/accesos").with(user("practicante").roles("Practicante")))
                .andExpect(status().isOk());
        mvc.perform(patch("/api/funcionarios/42/accesos").with(user("personal").roles("PersonalDTI")).with(csrf()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/funcionarios/42/accesos/historial").with(user("personal").roles("PersonalDTI")))
                .andExpect(status().isOk());

        mvc.perform(patch("/api/funcionarios/42/accesos")
                        .with(user("jefatura").roles("JefeDTI", "PersonalDTI")).with(csrf()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/funcionarios/42/accesos/historial")
                        .with(user("jefatura").roles("JefeDTI", "PersonalDTI")))
                .andExpect(status().isOk());

        mvc.perform(patch("/api/funcionarios/42/accesos").with(user("practicante").roles("Practicante")).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/funcionarios/42/accesos/historial").with(user("practicante").roles("Practicante")))
                .andExpect(status().isForbidden());
    }

    @Test
    void practicanteSoloConsultaParqueHojaVidaYBandejasDeCorreccion() throws Exception {
        mvc.perform(get("/api/asignaciones/vigentes").param("soloComputadores","true").with(user("practicante").roles("Practicante")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/activos/4/hoja-vida").with(user("practicante").roles("Practicante")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/correcciones-asignacion/pendientes").with(user("practicante").roles("Practicante")))
                .andExpect(status().isOk());
        mvc.perform(post("/api/correcciones-asignacion").with(user("practicante").roles("Practicante")).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/correcciones-asignacion/70/resolver").with(user("practicante").roles("Practicante")).with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    void personalDtiPuedeSolicitarYResolverCorrecciones() throws Exception {
        mvc.perform(post("/api/correcciones-asignacion").with(user("dti").roles("PersonalDTI")).with(csrf()))
                .andExpect(status().isOk());
        mvc.perform(post("/api/correcciones-asignacion/70/resolver").with(user("dti").roles("PersonalDTI")).with(csrf()))
                .andExpect(status().isOk());
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    @Import(SecurityConfiguration.class)
    static class TestConfiguration {
        @Bean
        FuncionarioUserDetailsService funcionarioUserDetailsService() {
            return org.mockito.Mockito.mock(FuncionarioUserDetailsService.class);
        }

        @Bean
        CurrentRoleFilter currentRoleFilter() {
            return new CurrentRoleFilter(org.mockito.Mockito.mock(cl.gorearaucania.dti.security.CurrentFuncionarioRoleService.class));
        }

        @Bean
        CsrfTestController csrfTestController() {
            return new CsrfTestController();
        }
    }

    @RestController
    static class CsrfTestController {
        @GetMapping("/api/auth/csrf")
        Map<String, String> csrf(CsrfToken token) {
            return Map.of("headerName", token.getHeaderName(), "parameterName", token.getParameterName());
        }

        @PostMapping("/api/auth/password/initial")
        void initialPassword() {
        }

        @PostMapping("/api/solicitudes-ficha")
        void janis() {
        }

        @GetMapping("/api/asignaciones/vigentes")
        void asignacionesVigentes() {}

        @GetMapping("/api/activos/{id}/hoja-vida") void hojaVida() {}
        @GetMapping("/api/correcciones-asignacion/pendientes") void correccionesPendientes() {}
        @PostMapping("/api/correcciones-asignacion") void solicitarCorreccion() {}
        @PostMapping("/api/correcciones-asignacion/{id}/resolver") void resolverCorreccion() {}

        @GetMapping("/api/funcionarios/{id}/equipamiento")
        void equipamientoFuncionario() {}

        @GetMapping("/api/funcionarios/{id}/accesos")
        void consultarAccesos() {}

        @PatchMapping("/api/funcionarios/{id}/accesos")
        void actualizarAccesos() {}

        @GetMapping("/api/funcionarios/{id}/accesos/historial")
        void historialAccesos() {}

        @PostMapping("/api/funcionarios/{id}/equipamiento/asignaciones")
        void asignar() {}

        @PostMapping("/api/asignaciones/{id}/devolucion")
        void devolver() {}
    }
}
