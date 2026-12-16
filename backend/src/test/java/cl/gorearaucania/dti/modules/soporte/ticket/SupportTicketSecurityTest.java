package cl.gorearaucania.dti.modules.soporte.ticket;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import java.time.LocalDate;

class SupportTicketSecurityTest {
    private AnnotationConfigWebApplicationContext context;private MockMvc mvc;
    @BeforeEach void setup(){context=new AnnotationConfigWebApplicationContext();context.setServletContext(new MockServletContext());context.register(TestConfiguration.class);context.refresh();mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();}
    @AfterEach void close(){if(context!=null)context.close();}
    @Test void ticketReadsAllowPractitionerButMutationEndpointsRejectThem() throws Exception {
        mvc.perform(get("/api/support/tickets")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/support/tickets").with(user("practicante").roles("Practicante"))).andExpect(status().isOk());
        mvc.perform(get("/api/support/tickets").with(user("dti").roles("PersonalDTI"))).andExpect(status().isOk());
        mvc.perform(get("/api/support/tickets").with(user("jefe").roles("JefeDTI"))).andExpect(status().isOk());
        mvc.perform(patch("/api/support/tickets/10/priority").with(user("practicante").roles("Practicante")).with(csrf()).contentType("application/json").content("{\"priority\":\"Alta\"}")).andExpect(status().isForbidden());
    }
    @Test void dashboardAllowsPractitionerReadOnly() throws Exception {
        var empty=new SupportTicketDashboardDtos.Dashboard(LocalDate.parse("2026-10-01"),LocalDate.parse("2026-10-31"),
                new SupportTicketDashboardDtos.Kpis(0,0,0,0,0,0,null,0),
                new SupportTicketDashboardDtos.Comparison(LocalDate.parse("2026-08-31"),LocalDate.parse("2026-09-30"),false,new SupportTicketDashboardDtos.Kpis(0,0,0,0,0,0,null,0)),
                List.of(),List.of(),List.of(),List.of(),List.of(),List.of(),List.of());
        when(dashboard.dashboard(LocalDate.parse("2026-10-01"),LocalDate.parse("2026-10-31"))).thenReturn(empty);
        mvc.perform(get("/api/support/dashboard").param("fechaDesde","2026-10-01").param("fechaHasta","2026-10-31")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/support/dashboard").with(user("practicante").roles("Practicante")).param("fechaDesde","2026-10-01").param("fechaHasta","2026-10-31")).andExpect(status().isOk());
        mvc.perform(get("/api/support/dashboard").with(user("dti").roles("PersonalDTI")).param("fechaDesde","2026-10-01").param("fechaHasta","2026-10-31")).andExpect(status().isOk());
        mvc.perform(get("/api/support/dashboard").with(user("jefe").roles("JefeDTI")).param("fechaDesde","2026-10-01").param("fechaHasta","2026-10-31")).andExpect(status().isOk());
    }
    @Test void reconciliationRequiresPersonalDtiAndCsrf() throws Exception {
        String body="{\"messages\":[],\"apply\":false}";
        mvc.perform(post("/api/support/tickets/ingestion/reconciliation").contentType("application/json").content(body)).andExpect(status().isForbidden());
        mvc.perform(post("/api/support/tickets/ingestion/reconciliation").with(user("practicante").roles("Practicante")).with(csrf()).contentType("application/json").content(body)).andExpect(status().isForbidden());
        mvc.perform(post("/api/support/tickets/ingestion/reconciliation").with(user("dti").roles("PersonalDTI")).contentType("application/json").content(body)).andExpect(status().isForbidden());
        mvc.perform(post("/api/support/tickets/ingestion/reconciliation").with(user("dti").roles("PersonalDTI")).with(csrf()).contentType("application/json").content(body)).andExpect(status().isOk());
    }
    @Test void manualIngestionReviewIsRestrictedAndDecisionRequiresCsrf() throws Exception {
        when(reviewService.list(0,20)).thenReturn(new SupportTicketDtos.Page<>(List.of(),0,20,0,0));
        mvc.perform(get("/api/support/tickets/ingestion/review")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/support/tickets/ingestion/review").with(user("practicante").roles("Practicante"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/support/tickets/ingestion/review").with(user("jefe").roles("JefeDTI"))).andExpect(status().isOk());
        String body="{\"action\":\"IGNORAR\",\"reason\":\"No corresponde\"}";
        mvc.perform(post("/api/support/tickets/ingestion/review/7/decision").with(user("dti").roles("PersonalDTI")).contentType("application/json").content(body)).andExpect(status().isForbidden());
        mvc.perform(post("/api/support/tickets/ingestion/review/7/decision").with(user("practicante").roles("Practicante")).with(csrf()).contentType("application/json").content(body)).andExpect(status().isForbidden());
        String createBody="{\"requesterEmail\":\"persona@example.org\",\"subject\":\"Solicitud\"}";
        mvc.perform(post("/api/support/tickets/ingestion/review/7/ticket").contentType("application/json").content(createBody)).andExpect(status().isForbidden());
        mvc.perform(post("/api/support/tickets/ingestion/review/7/ticket").with(user("practicante").roles("Practicante")).with(csrf()).contentType("application/json").content(createBody)).andExpect(status().isForbidden());
        mvc.perform(post("/api/support/tickets/ingestion/review/7/ticket").with(user("dti").roles("PersonalDTI")).contentType("application/json").content(createBody)).andExpect(status().isForbidden());
    }
    @Test void managementReadsAllowJefeAndMutationsRequireCsrfAndUseSessionActor() throws Exception {
        mvc.perform(get("/api/support/tickets/management/categories")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/support/tickets/management/categories").with(user("interno").roles("Practicante"))).andExpect(status().isOk());
        mvc.perform(get("/api/support/tickets/management/categories").with(user("jefe").roles("JefeDTI"))).andExpect(status().isOk());
        mvc.perform(patch("/api/support/tickets/10/category").with(user("jefe").roles("JefeDTI")).contentType("application/json").content("{\"categoryId\":1}")).andExpect(status().isForbidden());
    }
    @Test void channelMessagesRequireDtiAndNotificationReconciliationRequiresCsrf() throws Exception {
        when(management.channels(10)).thenReturn(List.of());
        when(management.channelMessages(10,"INTERNO",0,20)).thenReturn(new SupportTicketDtos.Page<>(List.of(),0,20,0,0));
        when(management.timeline(10,0,20)).thenReturn(new SupportTicketDtos.Page<>(List.of(),0,20,0,0));
        String body="{\"confirmNotFound\":true}";
        mvc.perform(get("/api/support/tickets/10/channels").with(user("practicante").roles("Practicante"))).andExpect(status().isOk());
        mvc.perform(get("/api/support/tickets/10/channels").with(user("jefe").roles("JefeDTI"))).andExpect(status().isOk());
        mvc.perform(get("/api/support/tickets/10/channels/INTERNO/messages").with(user("dti").roles("PersonalDTI"))).andExpect(status().isOk());
        mvc.perform(get("/api/support/tickets/10/timeline").with(user("practicante").roles("Practicante"))).andExpect(status().isOk());
        mvc.perform(get("/api/support/tickets/10/timeline").with(user("dti").roles("PersonalDTI"))).andExpect(status().isOk());
        mvc.perform(get("/api/support/tickets/10/timeline").with(user("jefe").roles("JefeDTI"))).andExpect(status().isOk());
        mvc.perform(post("/api/support/tickets/10/notifications/5/reconcile").with(user("practicante").roles("Practicante")).with(csrf()).contentType("application/json").content(body)).andExpect(status().isForbidden());
        mvc.perform(patch("/api/support/tickets/10/state").with(user("practicante").roles("Practicante")).with(csrf()).contentType("application/json").content("{\"state\":\"Resuelto\",\"solution\":\"ok\"}")).andExpect(status().isForbidden());
        mvc.perform(post("/api/support/tickets/10/notifications/5/reconcile").with(user("dti").roles("PersonalDTI")).contentType("application/json").content(body)).andExpect(status().isForbidden());
        when(channelRecovery.recoverNotification(10,5,new SupportTicketDtos.ChannelRecoveryRequest(true))).thenReturn(new SupportTicketDtos.ChannelRecoveryResult("ACTIVO","ok"));
        mvc.perform(post("/api/support/tickets/10/notifications/5/reconcile").with(user("dti").roles("PersonalDTI")).with(csrf()).contentType("application/json").content(body)).andExpect(status().isOk());
    }
    @Test void resetAvailabilityAndMutationRequirePersonalDtiAndCsrf() throws Exception {
        when(reset.availability()).thenReturn(new SupportTicketResetService.Availability(true));
        String body="{\"confirmation\":\"REINICIAR\"}";
        mvc.perform(get("/api/support/tickets/reset/availability")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/support/tickets/reset/availability").with(user("practicante").roles("Practicante"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/support/tickets/reset/availability").with(user("dti").roles("PersonalDTI"))).andExpect(status().isOk());
        mvc.perform(post("/api/support/tickets/reset").with(user("dti").roles("PersonalDTI")).contentType("application/json").content(body)).andExpect(status().isForbidden());
        mvc.perform(post("/api/support/tickets/reset").with(user("practicante").roles("Practicante")).with(csrf()).contentType("application/json").content(body)).andExpect(status().isForbidden());
        mvc.perform(post("/api/support/tickets/reset").with(user("dti").roles("PersonalDTI")).with(csrf()).contentType("application/json").content("{\"confirmation\":\"reiniciar\"}")).andExpect(status().isBadRequest());
        when(reset.reset("REINICIAR")).thenReturn(new SupportTicketResetService.ResetResult(0,0,0,0,0,0,0));
        mvc.perform(post("/api/support/tickets/reset").with(user("dti").roles("PersonalDTI")).with(csrf()).contentType("application/json").content(body)).andExpect(status().isOk());
        verify(reset).reset("REINICIAR");
    }
    @Test void slaConfigurationIsDtiOnlyAndAlertSummaryIsReadOnlyForPractitioner() throws Exception {
        when(sla.alerts()).thenReturn(new SupportSlaDtos.AlertSummary(0,List.of()));
        mvc.perform(get("/api/support/alerts").with(user("practicante").roles("Practicante"))).andExpect(status().isOk());
        mvc.perform(get("/api/support/sla-config").with(user("practicante").roles("Practicante"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/support/sla-config").with(user("jefe").roles("JefeDTI"))).andExpect(status().isOk());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/support/sla-config").with(user("practicante").roles("Practicante")).with(csrf()).contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
    }
    private static SupportTicketResetService reset;private static SupportTicketManagementService management;private static SupportTicketChannelRecoveryService channelRecovery;private static SupportTicketIngestionReviewService reviewService;private static SupportTicketDashboardService dashboard;private static SupportSlaService sla;
    @Configuration(proxyBeanMethods=false) @EnableWebMvc @Import({SecurityConfiguration.class,SupportTicketController.class,SupportTicketDashboardController.class,SupportTicketManagementController.class,SupportTicketResetController.class,SupportTicketIngestionReviewController.class,SupportSlaController.class,SupportSlaAlertController.class})
    static class TestConfiguration {
        @Bean FuncionarioUserDetailsService users(){return org.mockito.Mockito.mock(FuncionarioUserDetailsService.class);}
        @Bean CurrentRoleFilter currentRoleFilter(){return new CurrentRoleFilter(org.mockito.Mockito.mock(cl.gorearaucania.dti.security.CurrentFuncionarioRoleService.class));}
        @Bean SupportTicketQueryService queries(){var mock=org.mockito.Mockito.mock(SupportTicketQueryService.class);org.mockito.Mockito.when(mock.list(org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.anyInt(),org.mockito.ArgumentMatchers.anyInt(),org.mockito.ArgumentMatchers.any())).thenReturn(new SupportTicketDtos.Page<>(List.of(),0,20,0,0));org.mockito.Mockito.when(mock.list("","",0,20)).thenReturn(new SupportTicketDtos.Page<>(List.of(),0,20,0,0));return mock;}
        @Bean SupportTicketDashboardService dashboardService(){dashboard=org.mockito.Mockito.mock(SupportTicketDashboardService.class);return dashboard;}
        @Bean SupportTicketReconciliationService reconciliation(){var mock=org.mockito.Mockito.mock(SupportTicketReconciliationService.class);org.mockito.Mockito.when(mock.reconcile(org.mockito.ArgumentMatchers.any())).thenReturn(new SupportTicketDtos.ReconciliationResult(0,0,0,0,0,false));return mock;}
        @Bean SupportTicketManagementService management(){management=org.mockito.Mockito.mock(SupportTicketManagementService.class);return management;}
        @Bean SupportTicketChannelRecoveryService channelRecovery(){channelRecovery=org.mockito.Mockito.mock(SupportTicketChannelRecoveryService.class);return channelRecovery;}
        @Bean SupportTicketResetService resetService(){reset=org.mockito.Mockito.mock(SupportTicketResetService.class);return reset;}
        @Bean SupportTicketIngestionReviewService reviewService(){reviewService=org.mockito.Mockito.mock(SupportTicketIngestionReviewService.class);return reviewService;}
        @Bean SupportTicketLabelSyncService labelSyncService(){return org.mockito.Mockito.mock(SupportTicketLabelSyncService.class);}
        @Bean SupportSlaService slaService(){sla=org.mockito.Mockito.mock(SupportSlaService.class);org.mockito.Mockito.when(sla.ticketIdsForFilter(org.mockito.ArgumentMatchers.isNull())).thenReturn(null);return sla;}
    }
}
