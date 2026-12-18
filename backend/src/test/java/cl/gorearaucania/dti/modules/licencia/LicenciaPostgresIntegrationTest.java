package cl.gorearaucania.dti.modules.licencia;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mockStatic;

import cl.gorearaucania.dti.modules.licencia.dto.LicenciaDtos.CrearLicenciaRequest;
import cl.gorearaucania.dti.modules.licencia.dto.LicenciaDtos.EditarLicenciaRequest;
import cl.gorearaucania.dti.modules.licencia.dto.LicenciaDtos.ProveedorNuevoRequest;
import cl.gorearaucania.dti.modules.licencia.dto.LicenciaDtos.RenovarLicenciaRequest;
import cl.gorearaucania.dti.modules.licencia.repository.LicenciaRepository;
import cl.gorearaucania.dti.modules.licencia.service.LicenciaService;
import cl.gorearaucania.dti.security.ActorActual;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({LicenciaService.class, LicenciaRepository.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class LicenciaPostgresIntegrationTest {
    @Container static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired JdbcTemplate jdbc;
    @Autowired LicenciaService service;
    @Autowired LicenciaRepository repository;
    @Autowired PlatformTransactionManager transactionManager;
    TransactionTemplate tx;
    int actorId;
    int providerId;
    final LocalDate today = LocalDate.now(java.time.ZoneId.of("America/Santiago"));

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        properties.add("spring.datasource.username", POSTGRES::getUsername);
        properties.add("spring.datasource.password", POSTGRES::getPassword);
        properties.add("spring.flyway.url", POSTGRES::getJdbcUrl);
        properties.add("spring.flyway.user", POSTGRES::getUsername);
        properties.add("spring.flyway.password", POSTGRES::getPassword);
        properties.add("GORE_DTI_APP_PASSWORD", POSTGRES::getPassword);
    }

    @BeforeEach void prepareFixtures() {
        tx = new TransactionTemplate(transactionManager);
        tx.executeWithoutResult(status -> {
            jdbc.update("DELETE FROM public.historial_licencia");
            jdbc.update("DELETE FROM public.licencia_suscripcion");
            jdbc.update("DELETE FROM public.proveedor");
        });
        int unit = jdbc.queryForObject("""
                INSERT INTO public.unidad_organizacional(nombre_unidad_org,tipo_nivel)
                VALUES ('Unidad prueba licencias','Departamento') RETURNING id_unidad_org
                """, Integer.class);
        actorId = jdbc.queryForObject("""
                INSERT INTO public.funcionario(
                    id_unidad_org,rut,primer_nombre,primer_apellido,correo_institucional,cargo,
                    vinculo_institucional,estado_operativo,fecha_ingreso
                ) VALUES (?,?, 'Test','Licencias',?,'Personal DTI','CONTRATA','Activo',CURRENT_DATE)
                RETURNING id_funcionario
                """, Integer.class, unit, uniqueRut(), UUID.randomUUID() + "@example.invalid");
        providerId = jdbc.queryForObject("""
                INSERT INTO public.proveedor(rut_proveedor,razon_social,contacto_email)
                VALUES (?,?,?) RETURNING id_proveedor
                """, Integer.class, String.format("P%08X", UUID.randomUUID().hashCode()), "Proveedor de prueba", "proveedor@example.invalid");
    }

    @Test void createsEditsRenewsDeactivatesAndReactivatesWithEnumHistoryAndCalculatedStatus() {
        try (MockedStatic<ActorActual> actor = actor()) {
            var created = tx.execute(status -> service.crear(new CrearLicenciaRequest("ArcGIS", "Suscripción", providerId,
                    null, 8, today, today.plusDays(45), 30)));
            assertNotNull(created);
            assertEquals("Vigente", created.estadoVigencia());

            var edited = tx.execute(status -> service.editar(created.idLicencia(), new EditarLicenciaRequest(
                    "ArcGIS Pro", "Suscripción", providerId, 10, today, today.plusDays(20), 30, "Ajuste")));
            assertEquals("Por Vencer", edited.estadoVigencia());

            var renewed = tx.execute(status -> service.renovar(created.idLicencia(), new RenovarLicenciaRequest(
                    today, today.plusDays(365), 12, 30, "Renovación anual")));
            assertEquals(today.plusDays(365), renewed.fechaVencimiento());
            assertEquals(12, renewed.cantidadTotal());

            var inactive = tx.execute(status -> service.inactivar(created.idLicencia(), "Fin de contrato"));
            assertFalse(inactive.activa());
            var inactiveFiltered = tx.execute(status -> service.inactivas("ArcGIS", null, providerId,
                    "Suscripción", "Vigente", 0, 20));
            assertEquals(1, inactiveFiltered.totalElementos());
            assertEquals(created.idLicencia(), inactiveFiltered.contenido().getFirst().idLicencia());

            var restored = tx.execute(status -> service.reactivar(created.idLicencia(), new RenovarLicenciaRequest(
                    today, today.plusDays(180), null, null, "Nueva adquisición")));
            assertTrue(restored.activa());
            assertEquals(12, restored.cantidadTotal());

            List<String> events = jdbc.query("""
                    SELECT tipo_evento::text FROM public.historial_licencia
                    WHERE id_licencia=? ORDER BY id_historial_licencia
                    """, (rs, row) -> rs.getString(1), created.idLicencia());
            assertEquals(List.of("Creacion", "Modificacion_Parametros", "Alerta_Generada", "Renovacion",
                    "Inactivacion", "Reactivacion"), events);
            assertEquals(6, service.historial(created.idLicencia(), 0, 20).totalElementos());
        }
    }

    @Test void createsNewProviderAndKeepsCalculatedAlertBandAndSearchFilters() {
        try (MockedStatic<ActorActual> actor = actor()) {
            var license = tx.execute(status -> service.crear(new CrearLicenciaRequest("Diseño", "Suscripción", null,
                    new ProveedorNuevoRequest("12.345.678-9", "Proveedor Ágil", "agil@example.invalid"),
                    2, today, today.plusDays(10), 30)));
            assertEquals("Alerta <14", license.estadoVigencia());
            assertEquals("12345678-9", license.proveedor().rut());
        }

        var filteredBySupplier = tx.execute(status -> service.listar("agil", null, null, null, "Alerta <14", 0, 20));
        var filteredBySoftware = tx.execute(status -> service.listar("Diseño", null, null, null, "Alerta <14", 0, 20));
        var filteredByType = tx.execute(status -> service.listar("Suscripción", null, null, null, "Alerta <14", 0, 20));
        assertEquals(1, filteredBySupplier.totalElementos());
        assertEquals(1, filteredBySoftware.totalElementos());
        assertEquals(1, filteredByType.totalElementos());
        var byFormattedRut = tx.execute(status -> service.listar("12.345.678-9", null, null, null, null, 0, 20));
        var byRawRut = tx.execute(status -> service.listar("12345678-9", null, null, null, null, 0, 20));
        assertEquals(1, byFormattedRut.totalElementos());
        assertEquals(1, byRawRut.totalElementos());
        var alerts = tx.execute(status -> service.alertas(0, 20));
        assertEquals(1, alerts.totalElementos());
        assertEquals("Alerta <14", alerts.contenido().getFirst().estadoVigencia());
    }

    @Test void schedulerStateSyncWritesTransitionOnlyWhenStoredStateChanges() {
        final Integer[] id = new Integer[1];
        try (MockedStatic<ActorActual> actor = actor()) {
            id[0] = tx.execute(status -> service.crear(new CrearLicenciaRequest("Antivirus", "Suscripción", providerId,
                    null, 3, today.minusDays(30), today.plusDays(45), 30)).idLicencia());
        }
        jdbc.update("UPDATE public.licencia_suscripcion SET fecha_vencimiento=?,estado_vigencia='Vigente' WHERE id_licencia=?",
                today.minusDays(1), id[0]);
        tx.executeWithoutResult(status -> service.sincronizarEstado(id[0]));
        tx.executeWithoutResult(status -> service.sincronizarEstado(id[0]));

        assertEquals("Vencida", jdbc.queryForObject("SELECT estado_vigencia::text FROM public.licencia_suscripcion WHERE id_licencia=?", String.class, id[0]));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM public.historial_licencia WHERE id_licencia=? AND tipo_evento='Vencimiento_Automatico'", Integer.class, id[0]));
    }

    @Test void schedulerRecordsAlertTransitionAtTheConfiguredThreshold() {
        int id;
        try (MockedStatic<ActorActual> actor = actor()) {
            id = tx.execute(status -> service.crear(new CrearLicenciaRequest("Licencia umbral", "Suscripción",
                    providerId, null, 1, today, today.plusDays(20), 7)).idLicencia());
        }
        jdbc.update("UPDATE public.licencia_suscripcion SET fecha_vencimiento=? WHERE id_licencia=?",
                today.plusDays(7), id);

        tx.executeWithoutResult(status -> service.sincronizarEstado(id));
        tx.executeWithoutResult(status -> service.sincronizarEstado(id));

        assertEquals("Por Vencer", jdbc.queryForObject(
                "SELECT estado_vigencia::text FROM public.licencia_suscripcion WHERE id_licencia=?", String.class, id));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM public.historial_licencia "
                + "WHERE id_licencia=? AND tipo_evento='Alerta_Generada'", Integer.class, id));
    }

    @Test void pessimisticLicenseLockBlocksCompetingTransactionUntilCurrentTransactionCompletes() throws Exception {
        try (MockedStatic<ActorActual> actor = actor()) {
            int id = tx.execute(status -> service.crear(new CrearLicenciaRequest("Lock test", "Suscripción", providerId,
                    null, 1, today, today.plusDays(100), 30)).idLicencia());
            CountDownLatch lockAcquired = new CountDownLatch(1);
            CountDownLatch releaseLock = new CountDownLatch(1);
            CountDownLatch secondStarted = new CountDownLatch(1);
            ExecutorService executor = Executors.newFixedThreadPool(2);
            try {
                Future<?> holder = executor.submit(() -> tx.executeWithoutResult(status -> {
                    assertNotNull(repository.bloquear(id));
                    lockAcquired.countDown();
                    await(releaseLock);
                }));
                assertTrue(lockAcquired.await(5, TimeUnit.SECONDS));
                Future<?> waiter = executor.submit(() -> tx.executeWithoutResult(status -> {
                    secondStarted.countDown();
                    assertNotNull(repository.bloquear(id));
                }));
                assertTrue(secondStarted.await(5, TimeUnit.SECONDS));
                Thread.sleep(250);
                assertFalse(waiter.isDone(), "La segunda transacción debió esperar el bloqueo de fila.");
                releaseLock.countDown();
                holder.get(10, TimeUnit.SECONDS);
                waiter.get(10, TimeUnit.SECONDS);
            } finally {
                releaseLock.countDown();
                executor.shutdownNow();
            }
        }
    }

    @Test void flywayHasCreatedTheCurrentSchemaWithoutHibernateDdl() {
        assertEquals(61, jdbc.queryForObject("SELECT max(version::integer) FROM public.flyway_schema_history WHERE success", Integer.class));
        assertEquals(3, jdbc.queryForObject("""
                SELECT count(*) FROM information_schema.tables
                WHERE table_schema='public' AND table_name IN ('proveedor','licencia_suscripcion','historial_licencia')
                """, Integer.class));
    }

    private MockedStatic<ActorActual> actor() {
        MockedStatic<ActorActual> mock = mockStatic(ActorActual.class);
        mock.when(ActorActual::idFuncionario).thenReturn(actorId);
        return mock;
    }

    private static String uniqueRut() {
        return String.format("%08d-%s", Math.abs(UUID.randomUUID().hashCode() % 100_000_000), "1");
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) throw new AssertionError("Timed out waiting for lock release");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError(exception);
        }
    }
}
