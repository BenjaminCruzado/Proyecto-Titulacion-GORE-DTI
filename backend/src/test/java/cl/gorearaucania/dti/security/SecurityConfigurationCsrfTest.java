package cl.gorearaucania.dti.security;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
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
            return new CurrentRoleFilter(org.mockito.Mockito.mock(JdbcTemplate.class));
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
    }
}
