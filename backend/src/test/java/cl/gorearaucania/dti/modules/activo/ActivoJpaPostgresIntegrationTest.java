package cl.gorearaucania.dti.modules.activo;

import cl.gorearaucania.dti.GoreDtiApplication;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;

import cl.gorearaucania.dti.modules.activo.dto.ActivoDtos.ActivoRequest;
import cl.gorearaucania.dti.modules.activo.dto.ActivoDtos.DetalleRequest;
import cl.gorearaucania.dti.modules.activo.dto.ActivoDtos.InterfazRequest;
import cl.gorearaucania.dti.modules.activo.dto.AsignacionDtos.CrearAsignacionRequest;
import cl.gorearaucania.dti.modules.activo.dto.AsignacionDtos.DevolucionRequest;
import cl.gorearaucania.dti.modules.activo.dto.AsignacionDtos.OperacionAsignacionDto;
import cl.gorearaucania.dti.modules.activo.dto.CorreccionDtos.ResolucionRequest;
import cl.gorearaucania.dti.modules.activo.dto.CorreccionDtos.SolicitudRequest;
import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.TrasladoBodegaRequest;
import cl.gorearaucania.dti.modules.activo.repository.ActivoEquipamientoRepository;
import cl.gorearaucania.dti.modules.activo.repository.ActivoRepository;
import cl.gorearaucania.dti.modules.activo.repository.ActivoJpaQuery;
import cl.gorearaucania.dti.modules.activo.repository.AsignacionRepository;
import cl.gorearaucania.dti.modules.activo.repository.BodegaRepository;
import cl.gorearaucania.dti.modules.activo.repository.CorreccionRepository;
import cl.gorearaucania.dti.modules.activo.repository.HistorialActivoRepository;
import cl.gorearaucania.dti.modules.activo.repository.HistorialEquipamientoRepository;
import cl.gorearaucania.dti.modules.activo.jpa.TipoEquipoJpaRepository;
import cl.gorearaucania.dti.modules.activo.jpa.ActivoInventarioJpaRepository;
import cl.gorearaucania.dti.modules.activo.jpa.AsignacionActivoJpaRepository;
import cl.gorearaucania.dti.modules.activo.jpa.SolicitudCorreccionJpaRepository;
import cl.gorearaucania.dti.modules.activo.jpa.HistorialActivoJpaRepository;
import cl.gorearaucania.dti.modules.activo.entity.ActivoEnums;
import cl.gorearaucania.dti.modules.activo.service.AsignacionService;
import cl.gorearaucania.dti.modules.activo.service.BodegaService;
import cl.gorearaucania.dti.modules.activo.service.CorreccionService;
import cl.gorearaucania.dti.modules.activo.service.HistorialActivoService;
import cl.gorearaucania.dti.security.FuncionarioPrincipal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Savepoint;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@DataJpaTest
@ContextConfiguration(classes = GoreDtiApplication.class)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({ActivoJpaQuery.class, ActivoRepository.class, ActivoEquipamientoRepository.class, AsignacionRepository.class,
        BodegaRepository.class, CorreccionRepository.class, HistorialActivoRepository.class,
        HistorialEquipamientoRepository.class, AsignacionService.class, BodegaService.class,
        CorreccionService.class, HistorialActivoService.class})
class ActivoJpaPostgresIntegrationTest {
    @Container static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired JdbcTemplate jdbc;
    @Autowired ActivoRepository activos;
    @Autowired ActivoEquipamientoRepository equipamiento;
    @MockitoSpyBean AsignacionRepository asignaciones;
    @Autowired BodegaRepository bodega;
    @Autowired CorreccionRepository correcciones;
    @MockitoSpyBean HistorialActivoRepository historial;
    @Autowired HistorialEquipamientoRepository historialEquipamiento;
    @Autowired TipoEquipoJpaRepository tipoEquipoJpa;
    @Autowired ActivoInventarioJpaRepository activoJpa;
    @Autowired AsignacionActivoJpaRepository asignacionJpa;
    @Autowired SolicitudCorreccionJpaRepository correccionJpa;
    @Autowired HistorialActivoJpaRepository historialJpa;
    @Autowired AsignacionService asignacionService;
    @Autowired BodegaService bodegaService;
    @Autowired CorreccionService correccionService;
    @Autowired DataSource dataSource;
    @Autowired PlatformTransactionManager transactionManager;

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

    @Test
    void nativeJpaQueriesPreserveAssetAssignmentWarehouseCorrectionAndHistoryFlows() {
        int employee = createEmployee();
        int type = activos.crearTipo("Equipo integración JPA", true, "Principal").id();
        var tipoEntity = tipoEquipoJpa.findById(type).orElseThrow();
        assertEquals(ActivoEnums.Categoria.PRINCIPAL, tipoEntity.getCategoriaPredeterminada());
        int processor = activos.crearProcesador("Intel", "Familia JPA", "Modelo de prueba").id();
        int warehouse = jdbc.queryForObject("INSERT INTO public.ubicacion_bodega(nombre_bodega) VALUES ('Bodega JPA') RETURNING id_bodega", Integer.class);

        var request = new ActivoRequest(type, "Principal", "Lenovo", "ThinkPad", "JPA-001", "INV-JPA-1",
                LocalDate.now(), new DetalleRequest(processor, 16, 512, "Linux", "1", "Defender"),
                List.of(new InterfazRequest(null, "Ethernet", "00:11:22:33:44:55", "192.0.2.10")), null, null);
        Integer asset = activos.crear(request);
        activos.guardarDetalle(asset, request.detalleComputador());
        activos.reemplazarInterfaces(asset, request.interfacesRed());
        activos.registrarInicial(asset, employee);

        var assetEntity = activoJpa.findById(asset).orElseThrow();
        assertEquals(ActivoEnums.EstadoOperativo.DISPONIBLE, assetEntity.getEstado());
        assertEquals("Equipo integración JPA", assetEntity.getTipoEquipo().getNombre());
        var persistedAsset = activos.obtener(asset);
        assertEquals("ThinkPad", persistedAsset.modelo());
        assertEquals(16, persistedAsset.ram());
        assertEquals(512, persistedAsset.disco());
        assertEquals("Linux", persistedAsset.so());
        assertEquals("1", persistedAsset.version());
        assertEquals("Defender", persistedAsset.antivirus());
        assertEquals(1, activos.contarStock("Familia JPA", type, "Principal"));
        assertEquals(1, activos.interfaces(asset).size());
        assertTrue(activos.bloquear(asset) != null);
        assertTrue(bodega.listarCategorias().contains("Principal"));

        assertEquals("Activo", asignaciones.bloquearEstadoFuncionario(employee));
        var lockedAsset = asignaciones.bloquearActivo(asset);
        assertNotNull(lockedAsset);
        Integer assignment = asignaciones.crearAsignacion(employee, asset, employee);
        assertEquals(asset, asignacionJpa.findById(assignment).orElseThrow().getActivo().getId());
        asignaciones.actualizarActivo(asset, "Asignado", null);
        historial.registrarMovimiento(asset, employee, employee, null, assignment, "Asignacion", "Entrega JPA");
        assertEquals(1, asignaciones.contarVigentes("JPA-001", true));
        assertEquals(1, equipamiento.listarAsignacionesVigentes(employee).size());
        assertEquals(1, historialEquipamiento.contarEventos(employee));

        assertNotNull(correcciones.bloquearAsignacion(assignment));
        Integer correction = correcciones.crearSolicitud(assignment, employee, "Regularizar registro");
        assertEquals(ActivoEnums.EstadoCorreccion.PENDIENTE,
                correccionJpa.findById(correction).orElseThrow().getEstado());
        assertTrue(correcciones.tienePendiente(assignment));
        assertNotNull(correcciones.bloquearSolicitud(correction));
        assertEquals(1, correcciones.contar("Pendiente"));
        assertEquals(1, correcciones.resolver(correction, "Rechazada", employee));
        historial.registrarCorreccion(asset, employee, employee, assignment, correction, "Regularización rechazada");

        assertEquals(1, asignaciones.cerrarAsignacion(assignment));
        asignaciones.actualizarActivo(asset, "En Bodega", warehouse);
        historial.registrarMovimiento(asset, employee, warehouse, "Ingreso_Bodega", "Ingreso de prueba");
        assertEquals(1, bodega.contar(warehouse, null, null, "En Bodega", "JPA-001"));
        assertEquals(4, historial.contar(asset));
        assertEquals(4, historialJpa.findAll().stream()
                .filter(event -> event.getActivo().getId().equals(asset)).count());
        assertFalse(correcciones.tienePendiente(assignment));
    }

    @Test
    void approvedAssignmentCorrectionReturnsAssetToStockAndDoesNotCreateCustodyPeriod() throws Exception {
        int custodian = createEmployee();
        int requester = createEmployee();
        int reviewer = createEmployee();
        int type = jdbc.queryForObject("""
                INSERT INTO public.tipo_equipo(nombre_tipo,requiere_detalle_pc,categoria_predeterminada)
                VALUES (?, TRUE, 'Principal'::public.activo_categoria_equipo) RETURNING id_tipo_equipo
                """, Integer.class, "Notebook corr-" + UUID.randomUUID().toString().substring(0, 8));
        String serial = "CORRECCION-" + UUID.randomUUID();
        int asset = insertStockAsset(type, "Principal", "Dell", "Latitude", serial, "INV-" + serial);
        int assignment = asignaciones.crearAsignacion(custodian, asset, requester);
        asignaciones.actualizarActivo(asset, "Asignado", null);
        historial.registrarMovimiento(asset, requester, custodian, null, assignment,
                "Asignacion", "Asignación de fixture para corrección");

        var request = withActor(requester,
                () -> correccionService.solicitar(new SolicitudRequest(assignment, "Custodio registrado por error")));
        var result = withActor(reviewer,
                () -> correccionService.resolver(request.idCorreccion(), new ResolucionRequest("APROBAR", null)));

        assertEquals("Aprobada", result.estado());
        assertEquals("Disponible", assetState(asset));
        assertEquals(0, vigenteCount(asset));
        assertEquals(reviewer, correcciones.obtener(request.idCorreccion()).idResolutor());
        assertEquals(1, movementCount(asset, "Correccion_Admin"));
        assertTrue(correcciones.hojaVida(asset).isEmpty(),
                "Una asignación regularizada no debe aparecer como período de custodia");
        assertTrue(historial.listar(asset, "funcionarios", 20, 0).isEmpty(),
                "La asignación corregida no debe aparecer en la hoja de vida de custodios");
    }

    @Test
    void computerParkSearchFindsBySerialBrandModelCustodianNamesAndRut() {
        int custodian = createEmployee();
        jdbc.update("""
                UPDATE public.funcionario
                SET primer_nombre='Camila', segundo_nombre='Sofía', primer_apellido='Torres',
                    segundo_apellido='Riquelme', rut='99000031-K'
                WHERE id_funcionario=?
                """, custodian);
        int type = jdbc.queryForObject("""
                INSERT INTO public.tipo_equipo(nombre_tipo,requiere_detalle_pc,categoria_predeterminada)
                VALUES (?, TRUE, 'Principal'::public.activo_categoria_equipo) RETURNING id_tipo_equipo
                """, Integer.class, "AIO búsqueda " + UUID.randomUUID().toString().substring(0, 8));
        String serial = "PARQUE-" + UUID.randomUUID();
        int asset = jdbc.queryForObject("""
                INSERT INTO public.activo_inventario(id_tipo_equipo,id_bodega,numero_serie,categoria_equipo,
                    marca,modelo,estado_operativo,fecha_ingreso,identificador_visual)
                VALUES (?, NULL, ?, 'Principal'::public.activo_categoria_equipo, 'MarcaPrueba', 'ModeloPrueba',
                    'Disponible'::public.activo_estado_operativo, CURRENT_DATE, ?)
                RETURNING id_activo
                """, Integer.class, type, serial, "INV-" + serial);
        asignaciones.crearAsignacion(custodian, asset, custodian);
        asignaciones.actualizarActivo(asset, "Asignado", null);

        for (String term : List.of(serial, "MarcaPrueba", "ModeloPrueba", "Camila", "Torres", "Riquelme",
                "99000031-K", "99.000.031-K")) {
            assertTrue(asignaciones.listarVigentes(term, true, 20, 0).stream()
                            .anyMatch(row -> row.idActivo().equals(asset)),
                    "El parque debe encontrar el computador por " + term);
            assertEquals(1, asignaciones.contarVigentes(term, true),
                    "El conteo del parque debe coincidir al buscar por " + term);
        }
    }

    @Test
    void warehouseMetricsAggregateStoredAssetsByLocationCategoryAndBrand() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String dtiName = "Bodega DTI evidencia " + suffix;
        String maquehueName = "Bodega Maquehue evidencia " + suffix;
        int type = activos.crearTipo("RF-ACT-01 métricas " + suffix, false, "Principal").id();
        int dti = insertWarehouse(dtiName);
        int maquehue = insertWarehouse(maquehueName);

        insertWarehouseAsset(type, dti, "Dell", "ACT-" + suffix + "-1");
        insertWarehouseAsset(type, dti, "Dell", "ACT-" + suffix + "-2");
        insertWarehouseAsset(type, maquehue, "Lenovo", "ACT-" + suffix + "-3");

        var metrics = bodegaService.metricas(null);

        assertEquals(2, metrics.porUbicacion().stream().filter(row -> row.nombre().equals(dtiName))
                .findFirst().orElseThrow().cantidad());
        assertEquals(1, metrics.porUbicacion().stream().filter(row -> row.nombre().equals(maquehueName))
                .findFirst().orElseThrow().cantidad());
        assertEquals(2, metrics.porUbicacionCategoria().stream()
                .filter(row -> row.ubicacion().equals(dtiName) && row.categoria().equals("Principal"))
                .findFirst().orElseThrow().cantidad());
        assertEquals(2, metrics.porMarcaUbicacionCategoria().stream()
                .filter(row -> row.ubicacion().equals(dtiName) && row.categoria().equals("Principal")
                        && row.nombre().equals("Dell"))
                .findFirst().orElseThrow().cantidad());
        assertEquals(1, metrics.porMarcaUbicacionCategoria().stream()
                .filter(row -> row.ubicacion().equals(maquehueName) && row.categoria().equals("Principal")
                        && row.nombre().equals("Lenovo"))
                .findFirst().orElseThrow().cantidad());
    }

    @Test
    void stockSearchFindsAssetsByIdIdentifierSerialBrandModelAndTypeAndCombinesTypeAndCategoryFilters() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String typeName = "RF-ACT-02 tipo " + suffix;
        String brand = "RF-ACT-02 marca " + suffix;
        String model = "RF-ACT-02 modelo " + suffix;
        String identifier = "RF-ACT-02 visual " + suffix;
        String serial = "RF-ACT-02 serie " + suffix;
        int type = activos.crearTipo(typeName, false, "Principal").id();
        int principal = insertStockAsset(type, "Principal", brand, model, serial, identifier);
        insertStockAsset(type, "Accesorio", brand, model + " accesorio", serial + "-A", identifier + "-A");

        for (String query : List.of(identifier, serial, brand, model, typeName)) {
            assertTrue(activos.listarStock(query, null, null, 100, 0).stream()
                    .anyMatch(row -> row.id().equals(principal)), "La búsqueda debe encontrar el activo por " + query);
        }
        assertTrue(activos.listarStock(String.valueOf(principal), null, null, 100, 0).stream()
                .anyMatch(row -> row.id().equals(principal)), "La búsqueda debe encontrar el activo por su código");
        assertTrue(activos.listarStock(null, type, "Principal", 100, 0).stream()
                .anyMatch(row -> row.id().equals(principal)));
        assertEquals(1, activos.listarStock(null, type, "Principal", 100, 0).size());
        assertEquals(1, activos.listarStock(null, type, "Accesorio", 100, 0).size());
        assertEquals(1, activos.contarStock(serial, type, "Principal"));
    }

    @Test
    void stockDashboardAggregatesAvailableAssetsByCategoryTypeAndBrand() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String firstTypeName = "RF-ACT-02 tipo A " + suffix;
        String secondTypeName = "RF-ACT-02 tipo B " + suffix;
        String firstBrand = "RF-ACT-02 marca A " + suffix;
        String secondBrand = "RF-ACT-02 marca B " + suffix;
        int firstType = activos.crearTipo(firstTypeName, false, "Principal").id();
        int secondType = activos.crearTipo(secondTypeName, false, "Principal").id();

        long stockBefore = activos.stockTotal();
        long principalBefore = activos.contarStockPorCategoria().stream()
                .filter(row -> row.categoria().equals("Principal")).mapToLong(row -> row.cantidad()).findFirst().orElse(0);
        long accessoryBefore = activos.contarStockPorCategoria().stream()
                .filter(row -> row.categoria().equals("Accesorio")).mapToLong(row -> row.cantidad()).findFirst().orElse(0);

        insertStockAsset(firstType, "Principal", firstBrand, "Modelo 1", "RF-ACT-02-1-" + suffix, "INV-1-" + suffix);
        insertStockAsset(firstType, "Accesorio", firstBrand, "Modelo 2", "RF-ACT-02-2-" + suffix, "INV-2-" + suffix);
        insertStockAsset(secondType, "Principal", secondBrand, "Modelo 3", "RF-ACT-02-3-" + suffix, "INV-3-" + suffix);

        assertEquals(stockBefore + 3, activos.stockTotal());
        assertEquals(principalBefore + 2, activos.contarStockPorCategoria().stream()
                .filter(row -> row.categoria().equals("Principal")).findFirst().orElseThrow().cantidad());
        assertEquals(accessoryBefore + 1, activos.contarStockPorCategoria().stream()
                .filter(row -> row.categoria().equals("Accesorio")).findFirst().orElseThrow().cantidad());
        assertEquals(2, activos.contarStockPorTipo().stream()
                .filter(row -> row.tipoEquipo().equals(firstTypeName)).findFirst().orElseThrow().cantidad());
        assertEquals(1, activos.contarStockPorTipo().stream()
                .filter(row -> row.tipoEquipo().equals(secondTypeName)).findFirst().orElseThrow().cantidad());
        assertEquals(2, activos.contarStockPorMarca().stream()
                .filter(row -> row.marca().equals(firstBrand)).findFirst().orElseThrow().cantidad());
        assertEquals(1, activos.contarStockPorMarca().stream()
                .filter(row -> row.marca().equals(secondBrand)).findFirst().orElseThrow().cantidad());
    }

    @Test
    void databaseRejectsDuplicateSerialForSameBrandAndAllowsItForAnotherBrand() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        int type = activos.crearTipo("RF-ACT-02 serial " + suffix, false, "Principal").id();
        String serial = "RF-ACT-02 serie " + suffix;
        String brand = "RF-ACT-02 marca " + suffix;
        insertStockAsset(type, "Principal", brand, "Modelo original", serial, "INV-ORIGINAL-" + suffix);

        Connection connection = DataSourceUtils.getConnection(dataSource);
        Savepoint savepoint = connection.setSavepoint();
        assertThrows(DataIntegrityViolationException.class, () -> insertStockAsset(type, "Principal", brand,
                "Modelo duplicado", serial, "INV-DUPLICADO-" + suffix));
        connection.rollback(savepoint);
        connection.releaseSavepoint(savepoint);

        insertStockAsset(type, "Principal", brand + " otra", "Modelo otra marca", serial, "INV-OTRA-MARCA-" + suffix);
        assertTrue(activos.existeNumeroSerie(brand, serial, null));
        assertTrue(activos.existeNumeroSerie(brand + " otra", serial, null));
        assertEquals(2, activos.contarStock(serial, type, "Principal"));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void rnf02AssignmentAuditStoresOperationAffectedAssetTimestampAndResponsible() {
        Fixture fixture = createFixture(false);
        authenticateAs(fixture.actor());
        try {
            asignacionService.asignar(fixture.recipient(), new CrearAsignacionRequest(fixture.asset()));

            List<AuditEvent> events = jdbc.query("""
                    SELECT id_activo, id_funcionario, id_funcionario_ti_registro,
                           tipo_movimiento::text, fecha_movimiento
                    FROM public.historial_activo
                    WHERE id_activo=? AND tipo_movimiento='Asignacion'::public.activo_tipo_movimiento
                    ORDER BY fecha_movimiento DESC, id_historial_activo DESC
                    """, (rs, row) -> new AuditEvent(rs.getInt("id_activo"),
                    (Integer) rs.getObject("id_funcionario"), rs.getInt("id_funcionario_ti_registro"),
                    rs.getString("tipo_movimiento"), rs.getObject("fecha_movimiento", java.time.OffsetDateTime.class)),
                    fixture.asset());

            assertEquals(1, events.size(), "La asignación debe generar un evento de historial");
            AuditEvent event = events.getFirst();
            assertEquals(fixture.asset(), event.affectedAsset());
            assertEquals(fixture.recipient(), event.relatedEmployee());
            assertEquals(fixture.actor(), event.responsible());
            assertEquals("Asignacion", event.operation());
            assertNotNull(event.timestamp(), "La fecha y hora deben generarse automáticamente");
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void assignmentRollsBackWhenAssetUpdateFails() {
        Fixture fixture = createFixture(false);
        authenticateAs(fixture.actor());
        try {
            doReturn(0).when(asignaciones).actualizarActivo(fixture.asset(), "Asignado", null);

            assertThrows(ResponseStatusException.class, () -> asignacionService.asignar(
                    fixture.recipient(), new CrearAsignacionRequest(fixture.asset())));

            assertEquals("Disponible", assetState(fixture.asset()));
            assertEquals(0, vigenteCount(fixture.asset()));
            assertEquals(1, historyCount(fixture.asset()));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void assignmentRollsBackWhenHistoryInsertFailsAfterBeingExecuted() {
        Fixture fixture = createFixture(false);
        authenticateAs(fixture.actor());
        doAnswer(invocation -> {
            invocation.callRealMethod();
            throw new IllegalStateException("Fallo de historial inducido por la prueba");
        }).when(historial).registrarMovimiento(anyInt(), anyInt(), nullable(Integer.class),
                nullable(Integer.class), nullable(Integer.class), eq("Asignacion"), anyString());

        try {
            assertThrows(IllegalStateException.class, () -> asignacionService.asignar(
                    fixture.recipient(), new CrearAsignacionRequest(fixture.asset())));
            verify(historial).registrarMovimiento(anyInt(), anyInt(), nullable(Integer.class),
                    nullable(Integer.class), nullable(Integer.class), eq("Asignacion"), anyString());

            assertEquals("Disponible", assetState(fixture.asset()));
            assertEquals(0, vigenteCount(fixture.asset()));
            assertEquals(1, historyCount(fixture.asset()));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void returnRollsBackCustodyAssetAndHistoryWhenHistoryInsertFails() {
        Fixture fixture = createFixture(false);
        authenticateAs(fixture.actor());
        OperacionAsignacionDto assignment = asignacionService.asignar(
                fixture.recipient(), new CrearAsignacionRequest(fixture.asset()));
        doAnswer(invocation -> {
            invocation.callRealMethod();
            if ("Devolucion".equals(invocation.getArgument(5))) {
                throw new IllegalStateException("Fallo de historial inducido por la prueba");
            }
            return null;
        }).when(historial).registrarMovimiento(anyInt(), anyInt(), nullable(Integer.class),
                nullable(Integer.class), nullable(Integer.class), anyString(), anyString());

        try {
            assertThrows(IllegalStateException.class, () -> asignacionService.devolverAStock(
                    assignment.idAsignacion(), new DevolucionRequest("Prueba", "STOCK", "Devolución")));

            assertEquals("Asignado", assetState(fixture.asset()));
            assertEquals(1, vigenteCount(fixture.asset()));
            assertEquals(2, historyCount(fixture.asset()));
            assertEquals(0, movementCount(fixture.asset(), "Devolucion"));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentAssignmentsCannotAssignTheSameAssetTwice() throws Exception {
        Fixture fixture = createFixture(false);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try (Connection blocker = lockAsset(fixture.asset())) {
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);
            Future<Object> first = submitAssignment(executor, ready, start, fixture.actor(), fixture.recipient(), fixture.asset());
            Future<Object> second = submitAssignment(executor, ready, start, fixture.otherRecipient(), fixture.otherRecipient(), fixture.asset());
            assertTrue(ready.await(10, TimeUnit.SECONDS), "Las dos operaciones deben quedar listas antes de iniciar.");
            start.countDown();
            awaitLockWaiters("activo_inventario", 2);

            blocker.commit();
            List<Object> outcomes = List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS));
            assertEquals(1, outcomes.stream().filter(OperacionAsignacionDto.class::isInstance).count());
            assertEquals(1, outcomes.stream().filter(ResponseStatusException.class::isInstance)
                    .map(ResponseStatusException.class::cast)
                    .filter(ex -> ex.getStatusCode() == HttpStatus.CONFLICT).count());
            assertEquals("Asignado", assetState(fixture.asset()));
            assertEquals(1, vigenteCount(fixture.asset()));
            assertEquals(2, historyCount(fixture.asset()));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentWarehouseTransfersKeepLocationAndHistoryInSequence() throws Exception {
        Fixture fixture = createFixture(true);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try (Connection blocker = lockAsset(fixture.asset())) {
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);
            Future<?> first = submitTransfer(executor, ready, start, fixture.actor(), fixture.asset(), fixture.warehouseB());
            Future<?> second = submitTransfer(executor, ready, start, fixture.otherRecipient(), fixture.asset(), fixture.warehouseC());
            assertTrue(ready.await(10, TimeUnit.SECONDS), "Las dos operaciones deben quedar listas antes de iniciar.");
            start.countDown();
            awaitLockWaiters("activo_inventario", 2);

            blocker.commit();
            first.get(20, TimeUnit.SECONDS);
            second.get(20, TimeUnit.SECONDS);

            List<TransferHistory> transfers = jdbc.query("""
                    SELECT id_bodega, observacion FROM public.historial_activo
                    WHERE id_activo=? AND tipo_movimiento='Traslado_Bodega'::public.activo_tipo_movimiento
                    ORDER BY id_historial_activo
                    """, (rs, row) -> new TransferHistory(rs.getInt(1), rs.getString(2)), fixture.asset());
            assertEquals(2, transfers.size());
            assertTrue(transfers.get(0).observation().contains("Origen: Bodega A"));
            String firstDestination = transfers.get(0).idWarehouse() == fixture.warehouseB() ? "Bodega B" : "Bodega C";
            assertTrue(transfers.get(0).observation().contains("Destino: " + firstDestination));
            assertTrue(transfers.get(1).observation().contains("Origen: " + firstDestination));
            assertEquals("En Bodega", assetState(fixture.asset()));
            assertEquals(transfers.get(1).idWarehouse(), assetWarehouse(fixture.asset()));
            assertEquals(0, vigenteCount(fixture.asset()));
        } finally {
            executor.shutdownNow();
        }
    }

    private Future<Object> submitAssignment(ExecutorService executor, CountDownLatch ready, CountDownLatch start,
                                            int actor, int recipient, int asset) {
        return executor.submit(() -> withActor(actor, () -> {
            ready.countDown();
            if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("No se liberó la barrera de inicio.");
            try {
                return asignacionService.asignar(recipient, new CrearAsignacionRequest(asset));
            } catch (ResponseStatusException ex) {
                return ex;
            }
        }));
    }

    private Future<?> submitTransfer(ExecutorService executor, CountDownLatch ready, CountDownLatch start,
                                     int actor, int asset, int destination) {
        return executor.submit(() -> withActor(actor, () -> {
            ready.countDown();
            if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("No se liberó la barrera de inicio.");
            return bodegaService.trasladar(asset, new TrasladoBodegaRequest(destination, "Movimiento concurrente", "Prueba de bloqueo"));
        }));
    }

    private <T> T withActor(int actor, Callable<T> action) throws Exception {
        authenticateAs(actor);
        try { return action.call(); }
        finally { SecurityContextHolder.clearContext(); }
    }

    private void authenticateAs(int actor) {
        var principal = new FuncionarioPrincipal(actor, "activo-test-" + actor + "@example.invalid", "Prueba", "PersonalDTI", "");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private Connection lockAsset(int asset) throws Exception {
        Connection connection = dataSource.getConnection();
        connection.setAutoCommit(false);
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id_activo FROM public.activo_inventario WHERE id_activo=? FOR UPDATE")) {
            statement.setInt(1, asset);
            statement.executeQuery().close();
        }
        return connection;
    }

    private void awaitLockWaiters(String tableName, int expected) throws Exception {
        long deadline = System.nanoTime() + Duration.ofSeconds(15).toNanos();
        while (System.nanoTime() < deadline) {
            Integer waiting = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM pg_stat_activity
                    WHERE datname=current_database() AND pid<>pg_backend_pid()
                      AND wait_event_type='Lock' AND query ILIKE ?
                    """, Integer.class, "%" + tableName + "%");
            if (waiting != null && waiting >= expected) return;
            Thread.sleep(20);
        }
        fail("PostgreSQL no mostró " + expected + " operaciones esperando el bloqueo de " + tableName + ".");
    }

    private Fixture createFixture(boolean inWarehouse) {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        return tx.execute(status -> {
            Integer unit = jdbc.queryForObject("""
                    INSERT INTO public.unidad_organizacional(nombre_unidad_org,tipo_nivel)
                    VALUES (?, 'Departamento') RETURNING id_unidad_org
                    """, Integer.class, "Unidad de prueba Activos " + UUID.randomUUID());
            int actor = insertEmployee(unit);
            int recipient = insertEmployee(unit);
            int otherRecipient = insertEmployee(unit);
            int type = jdbc.queryForObject("""
                    INSERT INTO public.tipo_equipo(nombre_tipo,requiere_detalle_pc,categoria_predeterminada)
                    VALUES (?, FALSE, 'Principal'::public.activo_categoria_equipo) RETURNING id_tipo_equipo
                    """, Integer.class, "Prueba " + UUID.randomUUID().toString().substring(0, 8));
            int warehouseA = insertWarehouse("Bodega A " + UUID.randomUUID());
            int warehouseB = insertWarehouse("Bodega B " + UUID.randomUUID());
            int warehouseC = insertWarehouse("Bodega C " + UUID.randomUUID());
            Integer asset = jdbc.queryForObject("""
                    INSERT INTO public.activo_inventario(id_tipo_equipo,id_bodega,numero_serie,categoria_equipo,
                        marca,modelo,estado_operativo,fecha_ingreso,identificador_visual)
                    VALUES (?, ?, ?, 'Principal'::public.activo_categoria_equipo, 'Marca prueba', 'Modelo prueba',
                        CAST(? AS public.activo_estado_operativo), CURRENT_DATE, ?)
                    RETURNING id_activo
                    """, Integer.class, type, inWarehouse ? warehouseA : null,
                    "SERIE-" + UUID.randomUUID(), inWarehouse ? "En Bodega" : "Disponible", "ACT-" + UUID.randomUUID());
            jdbc.update("""
                    INSERT INTO public.historial_activo(id_activo,id_funcionario_ti_registro,id_bodega,tipo_movimiento,observacion)
                    VALUES (?, ?, ?, 'Registro_Inicial'::public.activo_tipo_movimiento, 'Fixture integración')
                    """, asset, actor, inWarehouse ? warehouseA : null);
            return new Fixture(actor, recipient, otherRecipient, asset, warehouseA, warehouseB, warehouseC);
        });
    }

    private int insertEmployee(int unit) {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String rut = String.format("%08d-1", Math.abs(UUID.randomUUID().hashCode() % 100_000_000));
        return jdbc.queryForObject("""
                INSERT INTO public.funcionario(id_unidad_org,rut,primer_nombre,primer_apellido,correo_institucional,
                    cargo,vinculo_institucional,estado_operativo,fecha_ingreso)
                VALUES (?, ?, 'Prueba', 'Activos', ?, 'Técnico', 'CONTRATA', 'Activo', CURRENT_DATE)
                RETURNING id_funcionario
                """, Integer.class, unit, rut, suffix + "@example.invalid");
    }

    private int insertWarehouse(String name) {
        return jdbc.queryForObject("INSERT INTO public.ubicacion_bodega(nombre_bodega) VALUES (?) RETURNING id_bodega",
                Integer.class, name);
    }

    private int insertWarehouseAsset(int type, int warehouse, String brand, String identifier) {
        return jdbc.queryForObject("""
                INSERT INTO public.activo_inventario(id_tipo_equipo,id_bodega,numero_serie,categoria_equipo,
                    marca,modelo,estado_operativo,fecha_ingreso,identificador_visual)
                VALUES (?, ?, ?, 'Principal'::public.activo_categoria_equipo, ?, 'Modelo métricas',
                    'En Bodega'::public.activo_estado_operativo, CURRENT_DATE, ?)
                RETURNING id_activo
                """, Integer.class, type, warehouse, identifier, brand, identifier);
    }

    private int insertStockAsset(int type, String category, String brand, String model, String serial, String identifier) {
        return jdbc.queryForObject("""
                INSERT INTO public.activo_inventario(id_tipo_equipo,id_bodega,numero_serie,categoria_equipo,
                    marca,modelo,estado_operativo,fecha_ingreso,identificador_visual)
                VALUES (?, NULL, ?, CAST(? AS public.activo_categoria_equipo), ?, ?,
                    'Disponible'::public.activo_estado_operativo, CURRENT_DATE, ?)
                RETURNING id_activo
                """, Integer.class, type, serial, category, brand, model, identifier);
    }

    private String assetState(int asset) {
        return jdbc.queryForObject("SELECT estado_operativo::text FROM public.activo_inventario WHERE id_activo=?",
                String.class, asset);
    }

    private Integer assetWarehouse(int asset) {
        return jdbc.queryForObject("SELECT id_bodega FROM public.activo_inventario WHERE id_activo=?",
                Integer.class, asset);
    }

    private int vigenteCount(int asset) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM public.asignacion_activo
                WHERE id_activo=? AND estado_custodia='Vigente'::public.asignacion_estado_custodia
                """, Integer.class, asset);
    }

    private int historyCount(int asset) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM public.historial_activo WHERE id_activo=?",
                Integer.class, asset);
    }

    private int movementCount(int asset, String movement) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM public.historial_activo WHERE id_activo=? AND tipo_movimiento::text=?",
                Integer.class, asset, movement);
    }

    private record Fixture(int actor, int recipient, int otherRecipient, int asset,
                           int warehouseA, int warehouseB, int warehouseC) {}
    private record TransferHistory(int idWarehouse, String observation) {}
    private record AuditEvent(int affectedAsset, Integer relatedEmployee, int responsible,
                              String operation, java.time.OffsetDateTime timestamp) {}

    private int createEmployee() {
        int unit = jdbc.queryForObject("""
                INSERT INTO public.unidad_organizacional(nombre_unidad_org,tipo_nivel)
                VALUES ('Unidad integración activos','Departamento') RETURNING id_unidad_org
                """, Integer.class);
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String rut = String.format("%08d-1", Math.abs(UUID.randomUUID().hashCode() % 100_000_000));
        return jdbc.queryForObject("""
                INSERT INTO public.funcionario(id_unidad_org,rut,primer_nombre,primer_apellido,correo_institucional,
                    cargo,vinculo_institucional,estado_operativo,fecha_ingreso)
                VALUES (?, ?, 'Prueba', 'JPA', ?, 'Técnico', 'CONTRATA', 'Activo', CURRENT_DATE)
                RETURNING id_funcionario
                """, Integer.class, unit, rut, suffix + "@example.invalid");
    }
}
