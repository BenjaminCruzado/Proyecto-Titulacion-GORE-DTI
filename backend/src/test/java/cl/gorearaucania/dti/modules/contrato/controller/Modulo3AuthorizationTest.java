package cl.gorearaucania.dti.modules.contrato.controller;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cl.gorearaucania.dti.security.CurrentRoleFilter;
import cl.gorearaucania.dti.security.FuncionarioUserDetailsService;
import cl.gorearaucania.dti.security.SecurityConfiguration;
import java.util.Map;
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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

class Modulo3AuthorizationTest {
    private AnnotationConfigWebApplicationContext context;private MockMvc mvc;
    @BeforeEach void setup(){context=new AnnotationConfigWebApplicationContext();context.setServletContext(new MockServletContext());context.register(Config.class);context.refresh();mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();}
    @AfterEach void close(){context.close();}
    @Test void personalDtiYPracticanteNoPuedenLeerNiEscribirElModulo3()throws Exception{
        mvc.perform(get("/api/licitaciones").with(user("personal").roles("PersonalDTI"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/alertas").with(user("personal").roles("PersonalDTI"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/licitaciones").with(user("practicante").roles("Practicante"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/contratos").with(user("practicante").roles("Practicante"))).andExpect(status().isForbidden());
        mvc.perform(post("/api/contratos").with(user("practicante").roles("Practicante")).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(get("/api/alertas").with(user("practicante").roles("Practicante"))).andExpect(status().isForbidden());
    }
    @Test void soloJefeDtiPuedeConsultarYEscribirElModulo3()throws Exception{
        mvc.perform(get("/api/licitaciones").with(user("jefe").roles("JefeDTI"))).andExpect(status().isOk());
        mvc.perform(post("/api/contratos").with(user("jefe").roles("JefeDTI")).with(csrf())).andExpect(status().isOk());
        mvc.perform(get("/api/alertas").with(user("jefe").roles("JefeDTI"))).andExpect(status().isOk());
    }
    @Configuration(proxyBeanMethods=false) @EnableWebMvc @Import(SecurityConfiguration.class)
    static class Config{
        @Bean FuncionarioUserDetailsService users(){return org.mockito.Mockito.mock(FuncionarioUserDetailsService.class);}
        @Bean CurrentRoleFilter currentRoleFilter(){return new CurrentRoleFilter(org.mockito.Mockito.mock(cl.gorearaucania.dti.security.CurrentFuncionarioRoleService.class));}
        @Bean Endpoint endpoint(){return new Endpoint();}
    }
    @RestController static class Endpoint{
        @GetMapping("/api/licitaciones") Map<String,String> licitaciones(){return Map.of("ok","1");}
        @GetMapping("/api/contratos") Map<String,String> contratos(){return Map.of("ok","1");}
        @PostMapping("/api/contratos") Map<String,String> crear(){return Map.of("ok","1");}
        @GetMapping("/api/alertas") Map<String,String> alertas(){return Map.of("ok","1");}
    }
}
