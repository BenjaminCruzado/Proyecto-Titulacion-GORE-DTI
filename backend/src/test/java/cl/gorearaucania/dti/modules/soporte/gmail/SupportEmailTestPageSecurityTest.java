package cl.gorearaucania.dti.modules.soporte.gmail;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;

import cl.gorearaucania.dti.security.CurrentRoleFilter;
import cl.gorearaucania.dti.security.FuncionarioUserDetailsService;
import cl.gorearaucania.dti.security.SecurityConfiguration;
import java.util.Base64;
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
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

class SupportEmailTestPageSecurityTest {
    private AnnotationConfigWebApplicationContext context;
    private MockMvc mvc;

    @BeforeEach void setupLocal() { setup("local"); }
    @AfterEach void close() { if (context != null) context.close(); }

    @Test void pageOpensDirectlyForPersonalDtiAndShowsConfiguredMailbox() throws Exception {
        mvc.perform(get("/dev/soporte/email-test").with(user("dti").roles("PersonalDTI")))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/html"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Prueba de correo - Mesa de Soporte")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("practicainformatica1@gorearaucania.cl")));
    }

    @Test void pageRequiresAuthenticatedPersonalDtiAndSendEndpointRequiresAuthenticationAndCsrf() throws Exception {
        mvc.perform(get("/dev/soporte/email-test")).andExpect(status().isUnauthorized());
        mvc.perform(get("/dev/soporte/email-test").with(user("practicante").roles("Practicante")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/support/gmail/send").contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/support/gmail/send").with(csrf()).contentType("application/json").content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/support/gmail/send").with(user("dti").roles("PersonalDTI"))
                .contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/support/gmail/send").with(user("practicante").roles("Practicante")).with(csrf())
                .contentType("application/json").content("{\"recipient\":\"test@example.org\",\"subject\":\"Test\",\"body\":\"Body\"}"))
                .andExpect(status().isForbidden());
        SupportGmailService service = context.getBean(SupportGmailService.class);
        when(service.send("test@example.org", "Test", "Body")).thenReturn("test-message-id");
        mvc.perform(post("/api/support/gmail/send").with(user("dti").roles("PersonalDTI")).with(csrf())
                .contentType("application/json").content("{\"recipient\":\"test@example.org\",\"subject\":\"Test\",\"body\":\"Body\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.messageId").value("test-message-id"));
        verify(service).send("test@example.org", "Test", "Body");
    }

    @Test void pageControllerIsNotRegisteredOutsideLocalProfile() throws Exception {
        context.close();
        setup("prod");
        mvc.perform(get("/dev/soporte/email-test").with(user("dti").roles("PersonalDTI")))
                .andExpect(status().isNotFound());
    }

    private void setup(String profile) {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.getEnvironment().setActiveProfiles(profile);
        context.register(TestConfiguration.class);
        context.refresh();
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    @Import({SecurityConfiguration.class, SupportEmailTestPageController.class, SupportGmailController.class})
    static class TestConfiguration {
        @Bean FuncionarioUserDetailsService users() { return org.mockito.Mockito.mock(FuncionarioUserDetailsService.class); }
        @Bean CurrentRoleFilter currentRoleFilter() { return new CurrentRoleFilter(org.mockito.Mockito.mock(cl.gorearaucania.dti.security.CurrentFuncionarioRoleService.class)); }
        @Bean SupportGmailProperties supportGmailProperties() {
            return new SupportGmailProperties(true, "client", "secret", "http://localhost/callback",
                    "practicainformatica1@gorearaucania.cl", Base64.getEncoder().encodeToString(new byte[32]));
        }
        @Bean SupportGmailService supportGmailService() { return org.mockito.Mockito.mock(SupportGmailService.class); }
    }
}
