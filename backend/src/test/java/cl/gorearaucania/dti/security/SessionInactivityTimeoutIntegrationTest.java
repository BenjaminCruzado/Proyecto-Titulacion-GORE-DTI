package cl.gorearaucania.dti.security;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.web.server.autoconfigure.ServerProperties;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@SpringBootTest(
        classes = SessionInactivityTimeoutIntegrationTest.TestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SessionInactivityTimeoutIntegrationTest {
    @LocalServerPort
    int port;

    TestHttpClient http;

    @Autowired
    ServerProperties serverProperties;

    @BeforeEach
    void clearCookies() {
        http = new TestHttpClient(port);
    }

    @Test
    void authenticatedRequestRenewsInactivityAndSessionExpiresAfterIdlePeriod() throws Exception {
        Assertions.assertEquals(Duration.ofMinutes(30), serverProperties.getServlet().getSession().getTimeout(),
                "El valor predeterminado de la aplicación debe ser 30 minutos");
        HttpResponse<String> login = http.get("/api/auth/csrf");
        assertEquals(HttpStatus.OK.value(), login.statusCode());

        HttpResponse<String> firstAccess = http.get("/api/session-timeout-test");
        assertEquals(HttpStatus.OK.value(), firstAccess.statusCode());
        assertEquals("5", firstAccess.body());

        Thread.sleep(3_000);
        HttpResponse<String> renewedAccess = http.get("/api/session-timeout-test");
        assertEquals(HttpStatus.OK.value(), renewedAccess.statusCode(),
                "Una solicitud autenticada antes del vencimiento debe mantener activa la sesión");

        Thread.sleep(3_000);
        HttpResponse<String> accessAfterOriginalDeadline = http.get("/api/session-timeout-test");
        assertEquals(HttpStatus.OK.value(), accessAfterOriginalDeadline.statusCode(),
                "La solicitud anterior debe renovar el período de inactividad");

        Thread.sleep(5_500);
        HttpResponse<String> accessAfterIdleTimeout = http.get("/api/session-timeout-test");
        assertEquals(HttpStatus.UNAUTHORIZED.value(), accessAfterIdleTimeout.statusCode(),
                "La sesión debe vencer después de superar el tiempo de inactividad configurado");
    }

    @SpringBootConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration(exclude = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            FlywayAutoConfiguration.class
    })
    @Import({SecurityConfiguration.class, TestController.class})
    static class TestApplication {
        @Bean
        FuncionarioUserDetailsService funcionarioUserDetailsService() {
            return org.mockito.Mockito.mock(FuncionarioUserDetailsService.class);
        }

        @Bean
        CurrentRoleFilter currentRoleFilter() {
            return new CurrentRoleFilter(org.mockito.Mockito.mock(CurrentFuncionarioRoleService.class));
        }

    }

    @RestController
    static class TestController {
        private final SecurityContextRepository securityContextRepository;

        TestController(SecurityContextRepository securityContextRepository) {
            this.securityContextRepository = securityContextRepository;
        }

        @GetMapping("/api/auth/csrf")
        void establishTestSession(HttpServletRequest request, HttpServletResponse response) {
            request.getSession(true).setMaxInactiveInterval(5);
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                    "usuario-prueba", "N/A", AuthorityUtils.createAuthorityList("ROLE_PersonalDTI")));
            securityContextRepository.saveContext(context, request, response);
        }

        @GetMapping("/api/session-timeout-test")
        int sessionTimeout(HttpServletRequest request) {
            return request.getSession(false).getMaxInactiveInterval();
        }
    }

    static class TestHttpClient {
        private final int port;
        private final CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

        TestHttpClient(int port) {
            this.port = port;
        }

        HttpResponse<String> get(String path) throws Exception {
            HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET().build();
            return client.send(request, HttpResponse.BodyHandlers.ofString());
        }

        void clearCookies() {
            cookies.getCookieStore().removeAll();
        }
    }
}
