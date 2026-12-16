package cl.gorearaucania.dti.modules.soporte.gmail;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cl.gorearaucania.dti.security.CurrentRoleFilter;
import cl.gorearaucania.dti.security.FuncionarioUserDetailsService;
import cl.gorearaucania.dti.security.SecurityConfiguration;
import java.util.List;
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

class SupportGmailControllerSecurityTest {
    private static final String MESSAGE_ID = "1a26174610a47143";
    private AnnotationConfigWebApplicationContext context;
    private MockMvc mvc;
    private static SupportGmailService gmail;

    @BeforeEach void setUp() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.register(TestConfiguration.class);
        context.refresh();
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        when(gmail.readDiagnosticMetadata(List.of(MESSAGE_ID))).thenReturn(List.of(
                new SupportGmailService.MessageMetadataResult(MESSAGE_ID, true, MESSAGE_ID, "thread-1",
                        List.of("INBOX"), 123L, "from@example.org", "to@example.org", List.of("INBOX"),
                        List.of(), false, null)));
    }

    @AfterEach void tearDown() { if (context != null) context.close(); }

    @Test void endpointRequiresPersonalDti() throws Exception {
        mvc.perform(get("/api/support/gmail/diagnostics/message-metadata").param("ids", MESSAGE_ID))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/support/gmail/diagnostics/message-metadata").param("ids", MESSAGE_ID)
                        .with(user("practicante").roles("Practicante")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/support/gmail/diagnostics/message-metadata").param("ids", MESSAGE_ID)
                        .with(user("dti").roles("PersonalDTI")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(MESSAGE_ID))
                .andExpect(jsonPath("$[0].labelIds[0]").value("INBOX"));
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    @Import({SecurityConfiguration.class, SupportGmailController.class})
    static class TestConfiguration {
        @Bean FuncionarioUserDetailsService users() { return mock(FuncionarioUserDetailsService.class); }
        @Bean CurrentRoleFilter currentRoleFilter() { return new CurrentRoleFilter(mock(cl.gorearaucania.dti.security.CurrentFuncionarioRoleService.class)); }
        @Bean SupportGmailService supportGmailService() { gmail = mock(SupportGmailService.class); return gmail; }
    }
}
