package cl.gorearaucania.dti.modules.contrato.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mockStatic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cl.gorearaucania.dti.modules.contrato.dto.Modulo3Dtos.Contrato;
import cl.gorearaucania.dti.modules.contrato.dto.Modulo3Dtos.ContratoRequest;
import cl.gorearaucania.dti.modules.contrato.dto.Modulo3Dtos.ConfiguracionAlertasRequest;
import cl.gorearaucania.dti.modules.contrato.dto.Modulo3Dtos.GarantiaRequest;
import cl.gorearaucania.dti.modules.contrato.dto.Modulo3Dtos.LicitacionRequest;
import cl.gorearaucania.dti.modules.contrato.dto.Modulo3Dtos.ProveedorRequest;
import cl.gorearaucania.dti.modules.contrato.controller.Modulo3Controller;
import cl.gorearaucania.dti.modules.contrato.repository.Modulo3AlertRepository;
import cl.gorearaucania.dti.modules.contrato.repository.Modulo3Repository;
import cl.gorearaucania.dti.modules.contrato.repository.JpaNativeQueryExecutor;
import cl.gorearaucania.dti.security.ActorActual;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Future;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.flywaydb.core.Flyway;

@Testcontainers(disabledWithoutDocker = true)
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({Modulo3Repository.class, Modulo3AlertRepository.class, JpaNativeQueryExecutor.class, Modulo3AlertService.class, Modulo3Service.class,
        ExpedienteFolderLockService.class, ExpedienteMaintenanceGate.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class Modulo3CorePostgresIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:18.6");

    @Autowired JdbcTemplate jdbc;
    @Autowired Modulo3Repository repository;
    @Autowired Modulo3AlertRepository alertRepository;
    @Autowired Modulo3Service service;
    @Autowired Modulo3AlertService alertService;
    @Autowired PlatformTransactionManager transactionManager;

    private TransactionTemplate tx;
    private int actorId;
    private int stateId;
    private int contractTypeId;
    private int providerId;
    private final LocalDate today = LocalDate.now(java.time.ZoneId.of("America/Santiago"));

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

    @BeforeEach
    void createIsolatedFixtures() {
        tx = new TransactionTemplate(transactionManager);
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        int unitId = jdbc.queryForObject("""
                INSERT INTO unidad_organizacional(nombre_unidad_org,tipo_nivel)
                VALUES (?, 'Departamento') RETURNING id_unidad_org
                """, Integer.class, "M3 integration " + suffix);
        actorId = jdbc.queryForObject("""
                INSERT INTO funcionario(id_unidad_org,rut,primer_nombre,primer_apellido,correo_institucional,cargo,
                    rol_sistema,vinculo_institucional,estado_operativo,fecha_ingreso)
                VALUES (?,?, 'Test','Modulo3',?,'Personal DTI','PersonalDTI','CONTRATA','Activo',CURRENT_DATE)
                RETURNING id_funcionario
                """, Integer.class, unitId, validRut(suffix), suffix + "@example.invalid");
        stateId = jdbc.queryForObject("""
                INSERT INTO cat_estado_licitacion(nombre_estado,orden_flujo)
                VALUES (?,1) RETURNING id_estado_licitacion
                """, Integer.class, "Estado prueba " + suffix);
        contractTypeId = jdbc.queryForObject("""
                INSERT INTO cat_tipo_contrato(nombre_tipo,descripcion_normativa,activo)
                VALUES (?, 'Fixture de integración', TRUE) RETURNING id_tipo_contrato
                """, Integer.class, "Tipo prueba " + suffix);
        providerId = service.crearProveedor(new ProveedorRequest(validRut(suffix), "Proveedor " + suffix,
                "proveedor-" + suffix + "@example.invalid")).idProveedor();
    }

    @Test
    void licitacionesPersistFieldsFiltersPaginationAndDatabaseConstraints() {
        try (MockedStatic<ActorActual> actor = actor(actorId)) {
            var first = service.crearLicitacion(licitacion("LIC-" + UUID.randomUUID(), "Servicio Alpha", null));
            var second = service.crearLicitacion(licitacion("LIC-" + UUID.randomUUID(), "Servicio Beta", today.plusDays(3)));

            var edited = service.editarLicitacion(first.id(), new LicitacionRequest(first.numeroLicitacionId(),
                    "Servicio Alpha actualizado", stateId, "https://drive.google.com/expediente", today,
                    today.plusDays(10), today.plusDays(11), today.plusDays(12), "RES-22",
                    new BigDecimal("1200000.50"), new BigDecimal("1100000.25")));

            assertEquals("Servicio Alpha actualizado", edited.nombreLicitacion());
            assertEquals(today.plusDays(12), edited.fechaResolucionAdjudicacion());
            assertEquals("RES-22", edited.numeroResolucionAdjudicacion());
            assertEquals(new BigDecimal("1200000.50"), edited.presupuestoEstimado());
            assertEquals(new BigDecimal("1100000.25"), edited.montoAdjudicado());
            assertEquals("https://drive.google.com/expediente", edited.urlExpedienteDigital());
            assertEquals(first.id(), service.obtenerLicitacion(first.id()).id());

            var page = service.listarLicitaciones("Alpha", stateId, false, 0, 1);
            assertEquals(1, page.totalElementos());
            assertEquals(1, page.contenido().size());
            assertEquals(edited.id(), page.contenido().getFirst().id());
            assertEquals(1, service.listarLicitaciones("Beta", stateId, false, 0, 10).totalElementos());

            var duplicate = assertThrows(ResponseStatusException.class,
                    () -> service.crearLicitacion(licitacion(first.numeroLicitacionId(), "Duplicada", null)));
            assertEquals(409, duplicate.getStatusCode().value());
            assertTrue(repository.existeLicitacion(second.id()));
        }
    }

    @Test
    void httpPostFromFrontendPayloadCreatesLicitacionAndPersistsItInPostgres() throws Exception {
        String number = "E2E-" + UUID.randomUUID();
        String body = """
                {"numeroLicitacionId":"%s","nombreLicitacion":"Servicio de integración frontend backend",
                 "idEstadoLicitacion":%d,"urlExpedienteDigital":null,"fechaPublicacion":null,"fechaCierre":"%s",
                 "fechaAdjudicacion":null,"fechaResolucionAdjudicacion":null,"numeroResolucionAdjudicacion":null,
                 "presupuestoEstimado":null,"montoAdjudicado":null}
                """.formatted(number, stateId, today.plusDays(120));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new Modulo3Controller(service)).build();

        try (MockedStatic<ActorActual> currentActor = actor(actorId)) {
            var response = mvc.perform(post("/api/licitaciones")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.numeroLicitacionId").value(number))
                    .andExpect(jsonPath("$.nombreLicitacion").value("Servicio de integración frontend backend"))
                    .andReturn();

            int createdId = tools.jackson.databind.json.JsonMapper.builder().build()
                    .readTree(response.getResponse().getContentAsString()).path("id").asInt();
            assertTrue(createdId > 0);
            assertEquals(1, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM public.licitacion WHERE id_licitacion=? AND numero_licitacion_id=?",
                    Integer.class, createdId, number));
            mvc.perform(get("/api/licitaciones/{id}", createdId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(createdId))
                    .andExpect(jsonPath("$.numeroLicitacionId").value(number));
        }
    }

    @Test
    void contractRepositoryPersistsRelationsAndServiceRejectsCycles() {
        try (MockedStatic<ActorActual> actor = actor(actorId)) {
            int tenderId = service.crearLicitacion(licitacion("LIC-" + UUID.randomUUID(), "Licitación", null)).id();
            int rootId = repository.crearContrato(contract("CTR-" + UUID.randomUUID(), "Contrato raíz", tenderId, null), actorId);
            int childId = repository.crearContrato(contract("CTR-" + UUID.randomUUID(), "Renovación", null, rootId), actorId);

            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM contrato WHERE id_contrato=? AND id_licitacion=? AND id_proveedor=?",
                    Integer.class, rootId, tenderId, providerId));
            assertEquals(rootId, jdbc.queryForObject("SELECT id_contrato_origen FROM contrato WHERE id_contrato=?",
                    Integer.class, childId));
            assertTrue(repository.esDescendiente(rootId, childId));

            var cycleRequest = new ContratoRequest("CTR-CYCLE", "No debe persistirse", contractTypeId,
                    providerId, BigDecimal.ONE, today, today.plusDays(10), tenderId, childId,
                    true, 60, "En Ejecucion", "RENOVACION");
            var cycle = assertThrows(ResponseStatusException.class,
                    () -> service.editarContrato(rootId, cycleRequest));
            assertEquals(400, cycle.getStatusCode().value());
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM contrato WHERE id_contrato=? AND id_contrato_origen IS NULL",
                    Integer.class, rootId));

            Contrato root = service.obtenerContrato(rootId);
            assertEquals(rootId, root.id());
            assertNotNull(root.fechaRegistro());
            assertEquals(1, root.contratosPosteriores().size());
            assertEquals(childId, root.contratosPosteriores().getFirst().id());
        }
    }

    @Test
    void contractRegistrationDateMigrationKeepsExistingRowsNullAndDefaultsNewRows() throws Exception {
        String databaseName = "m3_upgrade_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String databaseUrl = POSTGRES.getJdbcUrl().replace("/" + POSTGRES.getDatabaseName(), "/" + databaseName);
        try {
            try (var connection = POSTGRES.createConnection(""); var statement = connection.createStatement()) {
                statement.execute("CREATE DATABASE \"" + databaseName + "\"");
            }

            Flyway.configure().dataSource(databaseUrl, POSTGRES.getUsername(), POSTGRES.getPassword())
                    .target("59").load().migrate();

            var source = new DriverManagerDataSource(databaseUrl, POSTGRES.getUsername(), POSTGRES.getPassword());
            JdbcTemplate legacyDb = new JdbcTemplate(source);
            String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
            int unitId = legacyDb.queryForObject("""
                    INSERT INTO unidad_organizacional(nombre_unidad_org,tipo_nivel)
                    VALUES (?, 'Departamento') RETURNING id_unidad_org
                    """, Integer.class, "M3 legacy " + suffix);
            int legacyActor = legacyDb.queryForObject("""
                    INSERT INTO funcionario(id_unidad_org,rut,primer_nombre,primer_apellido,correo_institucional,cargo,
                        rol_sistema,vinculo_institucional,estado_operativo,fecha_ingreso)
                    VALUES (?,?, 'Test','Legacy',?,'Personal DTI','PersonalDTI','CONTRATA','Activo',CURRENT_DATE)
                    RETURNING id_funcionario
                    """, Integer.class, unitId, validRut(suffix), suffix + "@example.invalid");
            int legacyType = legacyDb.queryForObject("""
                    INSERT INTO cat_tipo_contrato(nombre_tipo,descripcion_normativa,activo)
                    VALUES (?, 'Migration fixture', TRUE) RETURNING id_tipo_contrato
                    """, Integer.class, "Legacy type " + suffix);
            int legacyProvider = legacyDb.queryForObject("""
                    INSERT INTO proveedor(rut_proveedor,razon_social,contacto_email)
                    VALUES (?, ?, ?) RETURNING id_proveedor
                    """, Integer.class, validRut("p" + suffix), "Legacy provider " + suffix,
                    "legacy-" + suffix + "@example.invalid");
            int legacyContract = legacyDb.queryForObject("""
                    INSERT INTO contrato(id_proveedor,id_funcionario_ti_registro,numero_contrato,nombre_contrato,
                        id_tipo_contrato,fecha_inicio,fecha_termino)
                    VALUES (?,?,?, ?, ?, ?, ?) RETURNING id_contrato
                    """, Integer.class, legacyProvider, legacyActor, "LEGACY-" + suffix, "Contrato previo",
                    legacyType, today, today.plusDays(90));

            Flyway.configure().dataSource(databaseUrl, POSTGRES.getUsername(), POSTGRES.getPassword()).load().migrate();

            assertNull(legacyDb.queryForObject("SELECT fecha_registro FROM contrato WHERE id_contrato=?",
                    java.time.OffsetDateTime.class, legacyContract));
            var newContractDate = legacyDb.queryForObject("""
                    INSERT INTO contrato(id_proveedor,id_funcionario_ti_registro,numero_contrato,nombre_contrato,
                        id_tipo_contrato,fecha_inicio,fecha_termino)
                    VALUES (?,?,?, ?, ?, ?, ?) RETURNING fecha_registro
                    """, java.time.OffsetDateTime.class, legacyProvider, legacyActor, "NEW-" + suffix,
                    "Contrato nuevo", legacyType, today, today.plusDays(90));
            assertNotNull(newContractDate);
        } finally {
            try (var connection = POSTGRES.createConnection(""); var statement = connection.createStatement()) {
                statement.execute("DROP DATABASE IF EXISTS \"" + databaseName + "\" WITH (FORCE)");
            }
        }
    }

    @Test
    void contractCountFiltersAndPaginationMatchListedContracts() {
        try (MockedStatic<ActorActual> actor = actor(actorId)) {
            assertEquals(0, service.listarContratos(null, providerId, contractTypeId, null, null, 0, 10).totalElementos());

            String firstNumber = "CTR-COUNT-A-" + UUID.randomUUID();
            String secondNumber = "CTR-COUNT-B-" + UUID.randomUUID();
            Contrato first = service.crearContrato(contract(firstNumber, "Contrato conteo A", null, null));
            assertEquals(1, service.listarContratos(null, providerId, contractTypeId, null, null, 0, 10).totalElementos());
            int legacyId = jdbc.queryForObject("""
                    INSERT INTO contrato(id_proveedor,id_funcionario_ti_registro,numero_contrato,nombre_contrato,
                        id_tipo_contrato,monto_total,fecha_inicio,fecha_termino,fecha_registro)
                    VALUES (?,?,?,?,?,NULL,?,?,NULL) RETURNING id_contrato
                    """, Integer.class, providerId, actorId, "CTR-LEGACY-" + UUID.randomUUID(),
                    "Contrato previo sin fecha", contractTypeId, today, today.plusDays(90));
            assertNull(service.obtenerContrato(legacyId).fechaRegistro());
            Contrato second = service.crearContrato(contractWithState(secondNumber, "Contrato conteo B", "En Firma"));

            var all = service.listarContratos(null, providerId, contractTypeId, null, null, 0, 10);
            assertEquals(3, all.totalElementos());
            assertEquals(3, all.contenido().size());
            assertTrue(all.contenido().stream().anyMatch(item -> item.id().equals(legacyId) && item.fechaRegistro() == null));
            assertNotNull(first.fechaRegistro());
            assertNotNull(second.fechaRegistro());
            assertEquals(1, service.listarContratos(firstNumber, providerId, contractTypeId, null, null, 0, 10)
                    .totalElementos());
            assertEquals(1, service.listarContratos(null, providerId, contractTypeId, "En Firma", null, 0, 10)
                    .totalElementos());
            assertEquals(0, service.listarContratos("sin-coincidencia-" + UUID.randomUUID(), providerId,
                    contractTypeId, null, null, 0, 10).totalElementos());

            var page0 = service.listarContratos(null, providerId, contractTypeId, null, null, 0, 1);
            var page1 = service.listarContratos(null, providerId, contractTypeId, null, null, 1, 1);
            assertEquals(3, page0.totalElementos());
            assertEquals(3, page1.totalElementos());
            assertEquals(1, page0.contenido().size());
            assertEquals(1, page1.contenido().size());
            assertNotEquals(page0.contenido().getFirst().id(), page1.contenido().getFirst().id());
            var page2 = service.listarContratos(null, providerId, contractTypeId, null, null, 2, 1);
            assertEquals(3, page2.totalElementos());
            assertEquals(1, page2.contenido().size());
        }
    }

    @Test
    void guaranteePersistenceRetainsEnumValuesAndSantiagoDateCalculation() {
        try (MockedStatic<ActorActual> actor = actor(actorId)) {
            int contractId = repository.crearContrato(contract("CTR-" + UUID.randomUUID(), "Contrato garantía", null, null), actorId);
            var created = service.crearGarantia(contractId, new GarantiaRequest("Otros", "Póliza especial",
                    "DOC-" + UUID.randomUUID(), "Emisor", new BigDecimal("500000.00"), today.plusDays(30),
                    15, "Vigente"));
            assertEquals("Otros", created.tipoGarantia());
            assertEquals(30, created.diasRestantes());
            assertEquals(contractId, created.idContrato());

            var edited = service.editarGarantia(contractId, created.id(), new GarantiaRequest("Boleta_Bancaria", null,
                    "DOC-EDIT-" + UUID.randomUUID(), "Emisor actualizado", new BigDecimal("600000.00"),
                    today.plusDays(45), 20, "Devuelta"));
            assertEquals("Boleta_Bancaria", edited.tipoGarantia());
            assertEquals("Devuelta", edited.estadoGarantia());
            assertEquals(45, edited.diasRestantes());
            assertEquals(1, service.listarGarantias(contractId).size());
            assertEquals("Devuelta", service.listarGarantias(contractId).getFirst().estadoGarantia());

            int legacyId = jdbc.queryForObject("""
                    INSERT INTO boleta_garantia(id_contrato,tipo_garantia,codigo_documento,banco_emisor,
                        monto_garantizado,fecha_vencimiento,dias_alerta_garantia,estado_garantia)
                    VALUES (?, 'Seriedad_Oferta', ?, 'Emisor legacy', 250000, ?, 30, 'Vigente')
                    RETURNING id_garantia
                    """, Integer.class, contractId, "LEGACY-" + UUID.randomUUID(), today.minusDays(1));
            assertEquals(1, repository.editarGarantia(legacyId, new GarantiaRequest("Seriedad_Oferta", null,
                    "LEGACY-UPDATED", "Emisor legacy", new BigDecimal("250000.00"), today.minusDays(1),
                    30, "Vencida")));
            var legacy = repository.obtenerGarantia(legacyId);
            assertEquals("Seriedad_Oferta", legacy.tipoGarantia());
            assertEquals("LEGACY-UPDATED", legacy.codigoDocumento());
            assertEquals("Vencida", legacy.estadoGarantia());
            assertEquals(-1, legacy.diasRestantes());

            int otherContract = repository.crearContrato(contract("CTR-" + UUID.randomUUID(), "Otro contrato", null, null), actorId);
            assertNotEquals(contractId, otherContract);
            assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM boleta_garantia WHERE id_contrato=?",
                    Integer.class, contractId));
        }
    }

    @Test
    void creatingContractThroughServiceReturnsDatabaseRegistrationTimestamp() {
        try (MockedStatic<ActorActual> actor = actor(actorId)) {
            String number = "CTR-READ-FAIL-" + UUID.randomUUID();
            Contrato created = service.crearContrato(contract(number, "Contrato caracterización", null, null));
            assertNotNull(created.fechaRegistro());
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM contrato WHERE numero_contrato=?",
                    Integer.class, number));
            assertEquals(created.fechaRegistro(), service.obtenerContrato(created.id()).fechaRegistro());
        }
    }

    @Test
    void alertSynchronizationFailureRollsBackTheTenderWrite() {
        String tenderNumber = "LIC-ROLLBACK-" + UUID.randomUUID();
        jdbc.update("DELETE FROM configuracion_alerta_modulo3 WHERE id_configuracion=1");
        assertThrows(EmptyResultDataAccessException.class, alertRepository::configuracion);
        try (MockedStatic<ActorActual> actor = actor(actorId)) {
            assertThrows(RuntimeException.class,
                    () -> service.crearLicitacion(licitacion(tenderNumber, "Debe revertirse", null)));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM licitacion WHERE numero_licitacion_id=?",
                    Integer.class, tenderNumber));
        } finally {
            jdbc.update("""
                    INSERT INTO configuracion_alerta_modulo3(id_configuracion,dias_anticipacion_cierre_licitacion)
                    VALUES (1,0) ON CONFLICT (id_configuracion) DO NOTHING
                    """);
        }
    }

    @Test
    void alertSyncUnionsAllSourcesRefreshesActiveRowsAndIsIdempotent() {
        AlertFixture fixture = createAlertSources(5, 4, 3, true);
        try {
            alertRepository.actualizarConfiguracion(10, actorId);
            alertService.sincronizar();

            assertEquals(1, alertCount("LICITACION_CIERRE", fixture.licitacionId(), null, null));
            assertEquals(1, alertCount("CONTRATO_VENCIMIENTO", null, fixture.contratoId(), null));
            assertEquals(0, alertCount("CONTRATO_RENOVACION", null, fixture.contratoId(), null));
            assertEquals(1, alertCount("GARANTIA_VENCIMIENTO", null, null, fixture.garantiaId()));
            assertEquals(3, activeAlertCount(fixture));

            var tenderPage = alertService.listar("LICITACION", "LICITACION_CIERRE", "ACTIVA", 0, 100);
            assertTrue(tenderPage.contenido().stream().anyMatch(a -> a.idLicitacion() != null && fixture.licitacionId() == a.idLicitacion()));
            var contractPage = alertService.listar("CONTRATO", "CONTRATO_VENCIMIENTO", "ACTIVA", 0, 100);
            assertTrue(contractPage.contenido().stream().anyMatch(a -> a.idContrato() != null && fixture.contratoId() == a.idContrato()));
            var guaranteePage = alertService.listar("GARANTIA", "GARANTIA_VENCIMIENTO", "ACTIVA", 0, 100);
            assertTrue(guaranteePage.contenido().stream().anyMatch(a -> a.idGarantia() != null && fixture.garantiaId() == a.idGarantia()));

            long originalId = alertId("LICITACION_CIERRE", fixture.licitacionId(), null, null);
            jdbc.update("UPDATE licitacion SET nombre_licitacion=? WHERE id_licitacion=?",
                    "Licitación actualizada " + UUID.randomUUID(), fixture.licitacionId());
            alertService.sincronizar();
            assertEquals(originalId, alertId("LICITACION_CIERRE", fixture.licitacionId(), null, null));
            assertTrue(alertMotivo(originalId).contains("Licitación actualizada"));

            alertService.sincronizar();
            assertEquals(1, alertCount("LICITACION_CIERRE", fixture.licitacionId(), null, null));
            assertEquals(1, alertCount("CONTRATO_VENCIMIENTO", null, fixture.contratoId(), null));
            assertEquals(0, alertCount("CONTRATO_RENOVACION", null, fixture.contratoId(), null));
            assertEquals(1, alertCount("GARANTIA_VENCIMIENTO", null, null, fixture.garantiaId()));
            assertEquals(3, activeAlertCount(fixture));
        } finally {
            alertRepository.actualizarConfiguracion(0, actorId);
        }
    }

    @Test
    void alertSyncClosesStaleSourcesAndDoesNotReopenManuallyResolvedAlerts() {
        AlertFixture fixture = createAlertSources(5, 4, 3, true);
        try {
            alertRepository.actualizarConfiguracion(10, actorId);
            alertService.sincronizar();
            long tenderAlert = alertId("LICITACION_CIERRE", fixture.licitacionId(), null, null);

            try (MockedStatic<ActorActual> actor = actor(actorId)) {
                alertService.resolver(tenderAlert, "Revisada por el equipo");
            }
            alertService.sincronizar();
            assertEquals("RESUELTA", alertState(tenderAlert));
            assertEquals("Revisada por el equipo", alertNote(tenderAlert));

            jdbc.update("UPDATE licitacion SET fecha_cierre=? WHERE id_licitacion=?", today.plusDays(400), fixture.licitacionId());
            jdbc.update("UPDATE contrato SET estado_contrato='Finalizado'::public.contrato_estado WHERE id_contrato=?", fixture.contratoId());
            jdbc.update("UPDATE boleta_garantia SET estado_garantia='Devuelta'::public.garantia_estado WHERE id_garantia=?", fixture.garantiaId());
            alertService.sincronizar();

            assertEquals(3, resolvedAlertCount(fixture));
            assertEquals("Revisada por el equipo", alertNote(tenderAlert));
            long contractAlert = alertId("CONTRATO_VENCIMIENTO", null, fixture.contratoId(), null);
            assertEquals("Condición de alerta ya no vigente.", alertNote(contractAlert));
        } finally {
            alertRepository.actualizarConfiguracion(0, actorId);
        }
    }

    @Test
    void alertConfigurationCanBeReadUpdatedAndAudited() {
        AlertFixture fixture = createAlertSources(5, 100, 100, false);
        try (MockedStatic<ActorActual> actor = actor(actorId)) {
            alertRepository.actualizarConfiguracion(0, actorId);
            var before = alertService.configuracion();
            assertEquals(0, before.diasAnticipacionCierreLicitacion());
            alertRepository.actualizarConfiguracion(0, actorId);
            alertService.sincronizar();
            assertEquals(0, alertCount("LICITACION_CIERRE", fixture.licitacionId(), null, null));

            var configured = alertService.actualizarConfiguracion(new ConfiguracionAlertasRequest(10));
            assertEquals(10, configured.diasAnticipacionCierreLicitacion());
            assertEquals(1, alertCount("LICITACION_CIERRE", fixture.licitacionId(), null, null));
            assertEquals(actorId, jdbc.queryForObject("SELECT actualizado_por FROM configuracion_alerta_modulo3 WHERE id_configuracion=1", Integer.class));
            var updatedAt = jdbc.queryForObject("SELECT actualizado_en FROM configuracion_alerta_modulo3 WHERE id_configuracion=1", java.sql.Timestamp.class);
            assertNotNull(updatedAt);
            assertTrue(updatedAt.toInstant().isAfter(before.actualizadoEn()));

            var disabled = alertService.actualizarConfiguracion(new ConfiguracionAlertasRequest(0));
            assertEquals(0, disabled.diasAnticipacionCierreLicitacion());
            assertEquals("RESUELTA", alertState(alertId("LICITACION_CIERRE", fixture.licitacionId(), null, null)));
        } finally {
            alertRepository.actualizarConfiguracion(0, actorId);
        }
    }

    @Test
    void alertOptionalFiltersWorkForAllCombinationsAndKeepCountListAndPaginationConsistent() {
        alertRepository.actualizarConfiguracion(10, actorId);
        alertService.sincronizar();

        List<AlertFilterCase> filters = List.of(
                alertFilter(null, null, null, 3),
                alertFilter(null, "LICITACION_CIERRE", null, 1),
                alertFilter("CONTRATO", null, null, 1),
                alertFilter(null, null, "ACTIVA", 3),
                alertFilter("LICITACION", "LICITACION_CIERRE", "ACTIVA", 1),
                alertFilter("CONTRATO", "CONTRATO_RENOVACION", null, 0),
                alertFilter("CONTRATO", null, "ACTIVA", 1),
                alertFilter(null, "GARANTIA_VENCIMIENTO", "ACTIVA", 1),
                alertFilter("LICITACION", "CONTRATO_RENOVACION", "ACTIVA", 0));

        createAlertSources(5, 4, 3, true);
        alertService.sincronizar();
        for (AlertFilterCase filter : filters) {
            assertAlertFilterDelta(filter);
        }

        var page0 = alertService.listar("CONTRATO", null, "ACTIVA", 0, 1);
        var page1 = alertService.listar("CONTRATO", null, "ACTIVA", 1, 1);
        long totalContracts = filters.get(6).baseline() + 1;
        var pageAfterLast = alertService.listar("CONTRATO", null, "ACTIVA", (int) totalContracts, 1);
        assertEquals(totalContracts, page0.totalElementos());
        assertEquals(totalContracts, page1.totalElementos());
        assertEquals(totalContracts, pageAfterLast.totalElementos());
        assertEquals(1, page0.contenido().size());
        assertEquals(1, page1.contenido().size());
        assertTrue(pageAfterLast.contenido().isEmpty());
        assertNotEquals(page0.contenido().getFirst().id(), page1.contenido().getFirst().id());

        var noMatches = alertService.listar("LICITACION", "CONTRATO_RENOVACION", "ACTIVA", 0, 1);
        assertEquals(0, noMatches.totalElementos());
        assertEquals(0, noMatches.totalPaginas());
        assertTrue(noMatches.contenido().isEmpty());
    }

    private AlertFilterCase alertFilter(String categoria, String tipo, String estado, long addedExpected) {
        return new AlertFilterCase(categoria, tipo, estado, alertRepository.contar(categoria, tipo, estado), addedExpected);
    }

    private void assertAlertFilterDelta(AlertFilterCase filter) {
        var page = alertService.listar(filter.categoria(), filter.tipo(), filter.estado(), 0, 100);
        long counted = alertRepository.contar(filter.categoria(), filter.tipo(), filter.estado());
        var listed = alertRepository.listar(filter.categoria(), filter.tipo(), filter.estado(), 100, 0);
        long expected = filter.baseline() + filter.addedExpected();
        assertEquals(expected, page.totalElementos());
        assertEquals(expected, counted);
        assertEquals(expected, listed.size());
        assertEquals(counted, (long) listed.size());
        assertEquals(expected, page.contenido().size());
    }

    private record AlertFilterCase(String categoria, String tipo, String estado, long baseline, long addedExpected) {}

    @Test
    void concurrentAlertSynchronizationReliesOnTheUniqueIndexToAvoidDuplicates() throws Exception {
        AlertFixture fixture = createAlertSources(5, 100, 100, false);
        alertRepository.actualizarConfiguracion(10, actorId);
        ExecutorService workers = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<?> first = workers.submit(() -> synchronizeAtBarrier(ready, start));
            Future<?> second = workers.submit(() -> synchronizeAtBarrier(ready, start));
            assertTrue(ready.await(10, TimeUnit.SECONDS), "Las dos tareas deben llegar a la barrera.");
            start.countDown();
            first.get(30, TimeUnit.SECONDS);
            second.get(30, TimeUnit.SECONDS);
            assertEquals(1, alertCount("LICITACION_CIERRE", fixture.licitacionId(), null, null));
            assertEquals(1, activeAlertCount(fixture));
        } finally {
            start.countDown();
            workers.shutdownNow();
            workers.awaitTermination(10, TimeUnit.SECONDS);
            alertRepository.actualizarConfiguracion(0, actorId);
        }
    }

    @Test
    void flywayHasMigratedTheExpectedSchemaVersion() {
        assertEquals("18.6", jdbc.queryForObject("SHOW server_version", String.class).substring(0, 4));
        assertEquals(61, jdbc.queryForObject("""
                SELECT COUNT(*) FROM flyway_schema_history
                WHERE success=TRUE AND version IS NOT NULL
                """, Integer.class));
        assertEquals("61", jdbc.queryForObject("""
                SELECT MAX(version::integer)::text FROM flyway_schema_history
                WHERE success=TRUE AND version IS NOT NULL
                """, String.class));
    }

    private LicitacionRequest licitacion(String number, String name, LocalDate closeDate) {
        return new LicitacionRequest(number, name, stateId, null, today, closeDate==null?today.plusDays(120):closeDate, null, null, null,
                new BigDecimal("2000000.00"), null);
    }

    private ContratoRequest contract(String number, String name, Integer tenderId, Integer originId) {
        return new ContratoRequest(number, name, contractTypeId, providerId, new BigDecimal("1000000.00"),
                today, today.plusDays(90), tenderId, originId, originId != null, 30, "En Ejecucion",
                originId == null ? null : "RENOVACION");
    }

    private ContratoRequest contractWithState(String number, String name, String state) {
        return new ContratoRequest(number, name, contractTypeId, providerId, new BigDecimal("1000000.00"),
                today, today.plusDays(90), null, null, false, 30, state, null);
    }

    private AlertFixture createAlertSources(int licitationDays, int contractDays, int guaranteeDays, boolean renewal) {
        String suffix = UUID.randomUUID().toString();
        int licitationId = jdbc.queryForObject("""
                INSERT INTO licitacion(id_funcionario_ti_registro,numero_licitacion_id,nombre_licitacion,
                    url_expediente_digital,id_estado_licitacion,fecha_cierre)
                VALUES (?,?,?,?,?,?) RETURNING id_licitacion
                """, Integer.class, actorId, "ALERT-LIC-" + suffix, "Licitación alerta " + suffix,
                "https://example.invalid/" + suffix, stateId, today.plusDays(licitationDays));
        int contractId = jdbc.queryForObject("""
                INSERT INTO contrato(id_proveedor,id_funcionario_ti_registro,numero_contrato,nombre_contrato,
                    id_tipo_contrato,monto_total,fecha_inicio,fecha_termino,permite_renovacion,
                    estado_contrato,dias_alerta_contrato)
                VALUES (?,?,?,?,?,?,?, ?,?,'En Ejecucion'::public.contrato_estado,30) RETURNING id_contrato
                """, Integer.class, providerId, actorId, "ALERT-CTR-" + suffix, "Contrato alerta " + suffix,
                contractTypeId, new BigDecimal("100000.00"), today.minusDays(10), today.plusDays(contractDays), renewal);
        int guaranteeId = jdbc.queryForObject("""
                INSERT INTO boleta_garantia(id_contrato,tipo_garantia,codigo_documento,banco_emisor,
                    monto_garantizado,fecha_vencimiento,dias_alerta_garantia,estado_garantia)
                VALUES (?,'Boleta_Bancaria',?,'Emisor prueba',10000,?,30,'Vigente') RETURNING id_garantia
                """, Integer.class, contractId, "ALERT-GAR-" + suffix, today.plusDays(guaranteeDays));
        return new AlertFixture(licitationId, contractId, guaranteeId);
    }

    private void synchronizeAtBarrier(CountDownLatch ready, CountDownLatch start) {
        ready.countDown();
        try {
            if (!start.await(10, TimeUnit.SECONDS)) throw new AssertionError("La barrera de sincronización expiró.");
            alertService.sincronizar();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError("La sincronización concurrente fue interrumpida.", e);
        }
    }

    private int alertCount(String type, Integer licitacionId, Integer contratoId, Integer garantiaId) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM alerta_modulo3 WHERE tipo_evento=?
                  AND id_licitacion IS NOT DISTINCT FROM ? AND id_contrato IS NOT DISTINCT FROM ?
                  AND id_garantia IS NOT DISTINCT FROM ?
                """, Integer.class, type, licitacionId, contratoId, garantiaId);
    }

    private int activeAlertCount(AlertFixture fixture) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM alerta_modulo3 WHERE estado='ACTIVA' AND (
                    id_licitacion=? OR id_contrato=? OR id_garantia=?)
                """, Integer.class, fixture.licitacionId(), fixture.contratoId(), fixture.garantiaId());
    }

    private int resolvedAlertCount(AlertFixture fixture) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM alerta_modulo3 WHERE estado='RESUELTA' AND (
                    id_licitacion=? OR id_contrato=? OR id_garantia=?)
                """, Integer.class, fixture.licitacionId(), fixture.contratoId(), fixture.garantiaId());
    }

    private long alertId(String type, Integer licitacionId, Integer contratoId, Integer garantiaId) {
        return jdbc.queryForObject("""
                SELECT id_alerta FROM alerta_modulo3 WHERE tipo_evento=?
                  AND id_licitacion IS NOT DISTINCT FROM ? AND id_contrato IS NOT DISTINCT FROM ?
                  AND id_garantia IS NOT DISTINCT FROM ?
                """, Long.class, type, licitacionId, contratoId, garantiaId);
    }

    private String alertState(long id) {
        return jdbc.queryForObject("SELECT estado FROM alerta_modulo3 WHERE id_alerta=?", String.class, id);
    }

    private String alertNote(long id) {
        return jdbc.queryForObject("SELECT nota_resolucion FROM alerta_modulo3 WHERE id_alerta=?", String.class, id);
    }

    private String alertMotivo(long id) {
        return jdbc.queryForObject("SELECT motivo FROM alerta_modulo3 WHERE id_alerta=?", String.class, id);
    }

    private record AlertFixture(int licitacionId, int contratoId, int garantiaId) {}

    private MockedStatic<ActorActual> actor(int id) {
        MockedStatic<ActorActual> actor = mockStatic(ActorActual.class);
        actor.when(ActorActual::idFuncionario).thenReturn(id);
        return actor;
    }

    private static String validRut(String seed) {
        String digits = String.format("%08d", Math.abs(seed.hashCode()) % 100_000_000);
        int sum = 0, multiplier = 2;
        for (int i = digits.length() - 1; i >= 0; i--) {
            sum += (digits.charAt(i) - '0') * multiplier;
            multiplier = multiplier == 7 ? 2 : multiplier + 1;
        }
        int value = 11 - sum % 11;
        char check = value == 11 ? '0' : value == 10 ? 'K' : (char) ('0' + value);
        return digits + check;
    }
}
