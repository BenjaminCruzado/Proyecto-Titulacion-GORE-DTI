package cl.gorearaucania.dti.modules.activo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cl.gorearaucania.dti.modules.activo.controller.ActivoController;
import cl.gorearaucania.dti.modules.activo.repository.ActivoJpaQuery;
import cl.gorearaucania.dti.modules.activo.repository.ActivoRepository;
import cl.gorearaucania.dti.modules.activo.service.ActivoService;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Bean;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
        classes = ActivoStockResponseTimeIntegrationTest.TestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "server.address=127.0.0.1")
class ActivoStockResponseTimeIntegrationTest {
    private static final int ITERATIONS = 30;
    private static final int WARMUP_ITERATIONS = 5;
    private static final double MAX_RESPONSE_MILLIS = 2_000.0;

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @LocalServerPort
    int port;

    @org.springframework.beans.factory.annotation.Autowired
    JdbcTemplate jdbc;

    @org.springframework.beans.factory.annotation.Autowired
    PlatformTransactionManager transactionManager;

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        properties.add("spring.datasource.username", POSTGRES::getUsername);
        properties.add("spring.datasource.password", POSTGRES::getPassword);
        properties.add("spring.flyway.url", POSTGRES::getJdbcUrl);
        properties.add("spring.flyway.user", POSTGRES::getUsername);
        properties.add("spring.flyway.password", POSTGRES::getPassword);
    }

    @BeforeEach
    void loadPerformanceFixture() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            int unitId = jdbc.queryForObject("""
                    INSERT INTO public.unidad_organizacional(nombre_unidad_org,tipo_nivel)
                    VALUES (?, 'Departamento') RETURNING id_unidad_org
                    """, Integer.class, "Unidad rendimiento " + suffix);
            int actorId = jdbc.queryForObject("""
                    INSERT INTO public.funcionario(id_unidad_org,rut,primer_nombre,primer_apellido,
                        correo_institucional,cargo,vinculo_institucional,estado_operativo,fecha_ingreso)
                    VALUES (?, ?, 'Usuario', 'Rendimiento', ?, 'Técnico', 'CONTRATA', 'Activo', CURRENT_DATE)
                    RETURNING id_funcionario
                    """, Integer.class, unitId,
                    String.format(Locale.ROOT, "%08d-1", Math.abs(UUID.randomUUID().hashCode() % 100_000_000)),
                    "rendimiento-" + suffix + "@example.invalid");
            int typeId = jdbc.queryForObject("""
                    INSERT INTO public.tipo_equipo(nombre_tipo, requiere_detalle_pc, categoria_predeterminada)
                    VALUES (?, FALSE, 'Principal'::public.activo_categoria_equipo)
                    RETURNING id_tipo_equipo
                    """, Integer.class, "Rendimiento " + suffix);

            for (int index = 1; index <= 120; index++) {
                int assetId = jdbc.queryForObject("""
                        INSERT INTO public.activo_inventario(id_tipo_equipo, numero_serie, categoria_equipo,
                            marca, modelo, estado_operativo, fecha_ingreso, identificador_visual)
                        VALUES (?, ?, 'Principal'::public.activo_categoria_equipo, 'MarcaPerf', ?,
                            'Disponible'::public.activo_estado_operativo, CURRENT_DATE, ?)
                        RETURNING id_activo
                        """, Integer.class, typeId, "SER-PERF-" + suffix + "-" + index,
                        "EquipoPerf-" + suffix + "-" + index, "ACT-PERF-" + suffix + "-" + index);
                jdbc.update("""
                        INSERT INTO public.historial_activo(id_activo,id_funcionario_ti_registro,
                            tipo_movimiento,observacion)
                        VALUES (?, ?, 'Registro_Inicial'::public.activo_tipo_movimiento, 'Fixture de rendimiento')
                        """, assetId, actorId);
            }
        });
    }

    @Test
    void stockConsultationAndFilteredSearchMeetTwoSecondLimitAcrossThirtyHttpRequests() throws Exception {
        List<Measurement> measurements = new ArrayList<>();
        measurements.add(measure("Consulta de stock", "/api/activos/stock?page=0&size=20"));
        measurements.add(measure("Búsqueda filtrada de stock", "/api/activos/stock?q=EquipoPerf&page=0&size=20"));
        writeCsv(measurements);

        for (Measurement measurement : measurements) {
            assertEquals(ITERATIONS, measurement.samplesMillis().size());
            assertTrue(measurement.p95Millis() <= MAX_RESPONSE_MILLIS,
                    () -> measurement.operation() + " supera 2 segundos en p95: " + measurement.p95Millis() + " ms");
            assertTrue(measurement.maximumMillis() <= MAX_RESPONSE_MILLIS,
                    () -> measurement.operation() + " superó 2 segundos: " + measurement.maximumMillis() + " ms");
        }
    }

    private Measurement measure(String operation, String path) throws Exception {
        String url = "http://127.0.0.1:" + port + path;
        for (int index = 0; index < WARMUP_ITERATIONS; index++) {
            HttpResponse<String> warmup = send(url);
            assertEquals(200, warmup.statusCode());
            assertFalse(warmup.body().isBlank());
        }

        List<Double> samples = new ArrayList<>(ITERATIONS);
        for (int index = 0; index < ITERATIONS; index++) {
            long started = System.nanoTime();
            HttpResponse<String> response = send(url);
            long elapsed = System.nanoTime() - started;
            assertEquals(200, response.statusCode(), "La respuesta HTTP debe ser exitosa");
            assertFalse(response.body().isBlank(), "La consulta debe devolver contenido");
            samples.add(elapsed / 1_000_000.0);
        }
        List<Double> sorted = samples.stream().sorted(Comparator.naturalOrder()).toList();
        double median = (sorted.get(14) + sorted.get(15)) / 2.0;
        double p95 = sorted.get((int) Math.ceil(0.95 * ITERATIONS) - 1);
        return new Measurement(operation, samples, median, p95, sorted.getLast());
    }

    private HttpResponse<String> send(String url) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url)).GET().build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private void writeCsv(List<Measurement> measurements) throws IOException {
        Path output = Path.of("target", "rnf03-mediciones.csv");
        Files.createDirectories(output.getParent());
        List<String> lines = new ArrayList<>();
        lines.add("tipo,operacion,ejecucion,tiempo_ms,mediana_ms,p95_ms,maximo_ms");
        for (Measurement measurement : measurements) {
            for (int index = 0; index < measurement.samplesMillis().size(); index++) {
                lines.add(String.format(Locale.ROOT, "muestra,\"%s\",%d,%.3f,,,",
                        measurement.operation(), index + 1, measurement.samplesMillis().get(index)));
            }
            lines.add(String.format(Locale.ROOT, "resumen,\"%s\",%d,,%.3f,%.3f,%.3f",
                    measurement.operation(), ITERATIONS, measurement.medianMillis(),
                    measurement.p95Millis(), measurement.maximumMillis()));
        }
        Files.write(output, lines, StandardCharsets.UTF_8);
    }

    record Measurement(String operation, List<Double> samplesMillis,
                       double medianMillis, double p95Millis, double maximumMillis) {}

    @SpringBootConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration(exclude = DataJpaRepositoriesAutoConfiguration.class)
    @EntityScan("cl.gorearaucania.dti")
    @Import({ActivoController.class, ActivoService.class, ActivoRepository.class, ActivoJpaQuery.class,
            PerformanceSecurityConfiguration.class})
    static class TestApplication {}

    /** Keeps authentication out of the measurement so it focuses on the stock query/API path. */
    @TestConfiguration(proxyBeanMethods = false)
    static class PerformanceSecurityConfiguration {
        @Bean
        SecurityFilterChain performanceSecurityFilterChain(HttpSecurity http) throws Exception {
            return http.csrf(csrf -> csrf.disable())
                    .authorizeHttpRequests(authorize -> authorize.anyRequest().permitAll())
                    .build();
        }
    }
}
