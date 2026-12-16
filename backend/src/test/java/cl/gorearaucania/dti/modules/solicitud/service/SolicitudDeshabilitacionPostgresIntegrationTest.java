package cl.gorearaucania.dti.modules.solicitud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import cl.gorearaucania.dti.modules.activo.dto.CorreccionDtos.SolicitudRequest;
import cl.gorearaucania.dti.modules.activo.dto.AsignacionDtos.DevolucionRequest;
import cl.gorearaucania.dti.modules.activo.repository.*;
import cl.gorearaucania.dti.modules.activo.service.*;
import cl.gorearaucania.dti.modules.solicitud.dto.SolicitudDeshabilitacionDtos.EjecucionRequest;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudDeshabilitacionRepository;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudDeshabilitacionChecklistRepository;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudJpaQuery;
import cl.gorearaucania.dti.security.AuthRepository;
import cl.gorearaucania.dti.security.FuncionarioPrincipal;
import cl.gorearaucania.dti.common.persistence.JpaQueryExecutor;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.flywaydb.core.Flyway;
import jakarta.persistence.EntityManagerFactory;
import org.junit.jupiter.api.*;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Transaction-level race and rollback checks against an isolated PostgreSQL container.
 */
@Testcontainers(disabledWithoutDocker=true)
class SolicitudDeshabilitacionPostgresIntegrationTest {
    @Container static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:18.6-alpine");
    private static JdbcTemplate jdbc;
    private static TransactionTemplate tx;
    private static ObjectMapper mapper;
    private static EntityManagerFactory entityManagerFactory;
    private static JpaQueryExecutor jpa;
    private static ActivoJpaQuery activoJpaQuery;
    private static SolicitudJpaQuery solicitudJpaQuery;

    @BeforeAll static void migrateDisposableDatabase() {
        var source=new DriverManagerDataSource(POSTGRES.getJdbcUrl(),POSTGRES.getUsername(),POSTGRES.getPassword());
        String migrations=java.nio.file.Path.of(System.getProperty("user.dir"),"src","main","resources","db","migration")
                .toAbsolutePath().toString().replace('\\','/');
        Flyway.configure().dataSource(source).locations("filesystem:"+migrations).load().migrate();
        jdbc=new JdbcTemplate(source);
        var factoryBean = new LocalContainerEntityManagerFactoryBean();
        factoryBean.setDataSource(source);
        factoryBean.setPackagesToScan("cl.gorearaucania.dti.modules");
        factoryBean.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        factoryBean.setJpaPropertyMap(java.util.Map.of("hibernate.hbm2ddl.auto", "none", "hibernate.show_sql", "false"));
        factoryBean.afterPropertiesSet();
        entityManagerFactory = factoryBean.getObject();
        var entityManager = SharedEntityManagerCreator.createSharedEntityManager(entityManagerFactory);
        var transactionManager = new JpaTransactionManager(entityManagerFactory);
        jpa = new JpaQueryExecutor(entityManager, transactionManager);
        activoJpaQuery = new ActivoJpaQuery(entityManager);
        solicitudJpaQuery = new SolicitudJpaQuery(entityManager);
        tx=new TransactionTemplate(transactionManager);
        mapper=new ObjectMapper();
    }

    @AfterAll static void closeEntityManagerFactory() {
        if (entityManagerFactory != null) entityManagerFactory.close();
    }

    @AfterEach void clearSecurityContext() { SecurityContextHolder.clearContext(); }

    @Test void checklistPersistsAcrossServiceInstancesIsReversibleAndDoesNotDisableRelations() throws Exception {
        Fixture f=createFixture();
        try {
            setActor(f.employeeId());
            var service=services().disablement();
            var first=service.checklist(f.requestId());
            assertEquals(3,first.tareasVigentes());
            assertEquals(0,first.tareasCompletadas());
            assertFalse(first.permiteAprobar());
            var reopened=services().disablement().checklist(f.requestId());
            assertEquals(first.tareas().stream().map(t->t.idTarea()).toList(),reopened.tareas().stream().map(t->t.idTarea()).toList());

            var task=first.tareas().getFirst();
            var marked=service.marcarTarea(f.requestId(),task.idTarea(),task.version(),true);
            assertEquals(1,marked.tareasCompletadas());
            var fromOtherSession=services().disablement().checklist(f.requestId());
            var sameTask=fromOtherSession.tareas().stream().filter(t->t.idTarea()==task.idTarea()).findFirst().orElseThrow();
            assertTrue(sameTask.completada());
            assertEquals(1,count("SELECT COUNT(*) FROM public.solicitud_deshabilitacion_tarea_evento WHERE id_tarea=?",task.idTarea()));
            assertEquals(f.employeeId(),sameTask.idFuncionarioUltimaMarca());
            assertNotNull(sameTask.fechaUltimaMarca());
            assertEquals("Habilitado",accessState(f.employeeId()));
            assertEquals("Habilitado",mailGroupState(f.employeeId()));
            assertEquals("Vigente",assignmentState(f.assignmentId()));
            assertEquals("Asignado",assetState(f.assetId()));

            var unmarked=service.marcarTarea(f.requestId(),sameTask.idTarea(),sameTask.version(),false);
            var restored=unmarked.tareas().stream().filter(t->t.idTarea()==task.idTarea()).findFirst().orElseThrow();
            assertFalse(restored.completada());
            assertEquals(2,count("SELECT COUNT(*) FROM public.solicitud_deshabilitacion_tarea_evento WHERE id_tarea=?",task.idTarea()));
            var preview=service.vistaPrevia(f.requestId());
            assertThrows(ResponseStatusException.class,()->tx.execute(status->service.ejecutar(f.requestId(),
                    new EjecucionRequest(preview.snapshotToken(),unmarked.revision(),unmarked.snapshotHash()))));
            assertEquals("Activo",employeeState(f.employeeId()));
            assertEquals("Habilitado",accessState(f.employeeId()));
        } finally { deleteFixture(f); }
    }

    @Test void checklistReconcilesNewAndRemovedRelationsWithoutDeletingHistory() throws Exception {
        Fixture f=createFixture();
        try {
            setActor(f.employeeId());
            var service=services().disablement();
            var initial=service.checklist(f.requestId());
            long originalAccess=initial.tareas().stream().filter(t->t.tipoRelacion().equals("ACCESO")).findFirst().orElseThrow().idTarea();
            Integer newSystem=jdbc.queryForObject("INSERT INTO public.sistema_institucional(codigo_catalogo,grupo,nombre_sistema,estado) VALUES (?, 'Accesos generales', ?, 'Activo'::public.sistema_estado) RETURNING id_sistema",Integer.class,
                    "IT-"+UUID.randomUUID().toString().substring(0,8),"IT segundo sistema "+UUID.randomUUID());
            Integer newAccess=jdbc.queryForObject("INSERT INTO public.acceso_funcionario(id_funcionario,id_sistema,id_funcionario_ti_registro,estado_acceso) VALUES (?, ?, ?, 'Habilitado'::public.acceso_estado) RETURNING id_acceso",Integer.class,f.employeeId(),newSystem,f.employeeId());
            var expanded=service.checklist(f.requestId());
            assertEquals(4,expanded.tareasVigentes());
            assertEquals(1,expanded.tareas().stream().filter(t->t.idRelacion()==newAccess&&!t.completada()).count());
            var extraTask=expanded.tareas().stream().filter(t->t.idRelacion()==newAccess).findFirst().orElseThrow();
            var completed=service.marcarTarea(f.requestId(),extraTask.idTarea(),extraTask.version(),true);
            jdbc.update("UPDATE public.acceso_funcionario SET observaciones='Perfil actualizado' WHERE id_acceso=?",newAccess);
            var modified=service.checklist(f.requestId());
            var reset=modified.tareas().stream().filter(t->t.idTarea()==extraTask.idTarea()).findFirst().orElseThrow();
            assertFalse(reset.completada());
            assertEquals(1,count("SELECT COUNT(*) FROM public.solicitud_deshabilitacion_tarea_evento WHERE id_tarea=?",extraTask.idTarea()));
            assertTrue(modified.revision()>completed.revision());
            jdbc.update("UPDATE public.acceso_funcionario SET estado_acceso='Deshabilitado'::public.acceso_estado WHERE id_funcionario=? AND id_sistema=?",f.employeeId(),f.systemId());
            var reconciled=service.checklist(f.requestId());
            var historical=reconciled.tareas().stream().filter(t->t.idTarea()==originalAccess).findFirst().orElseThrow();
            assertFalse(historical.vigente());
            assertEquals(0,count("SELECT COUNT(*) FROM public.solicitud_deshabilitacion_tarea_evento WHERE id_tarea=?",originalAccess));
            assertEquals(3,reconciled.tareasVigentes());
            jdbc.update("DELETE FROM public.acceso_funcionario WHERE id_funcionario=? AND id_sistema=?",f.employeeId(),newSystem);
            jdbc.update("DELETE FROM public.sistema_institucional WHERE id_sistema=?",newSystem);
        } finally { deleteFixture(f); }
    }

    @Test void pendingCorrectionIsCancelledAndAssetReturnsToStockWhenDisableIsApproved() throws Exception {
        Fixture f=createFixture();
        try {
            Services services=services();
            setActor(f.employeeId());
            createPendingCorrection(f,"Corrección concurrente");

            assertThrows(ResponseStatusException.class,()->tx.execute(status->services.assignments().devolverAStock(
                    f.assignmentId(),new DevolucionRequest("Intento de devolución directa","STOCK",null))));

            var preview=services.disablement().vistaPrevia(f.requestId());
            assertTrue(preview.puedeEjecutar());
            assertEquals(1,preview.correccionesPendientes().size());
            var checklist=completeChecklist(services.disablement(),f.requestId());
            tx.execute(status->services.disablement().ejecutar(f.requestId(),new EjecucionRequest(
                    preview.snapshotToken(),checklist.revision(),checklist.snapshotHash())));

            assertEquals("Desactivado",employeeState(f.employeeId()));
            assertEquals("Devuelto",assignmentState(f.assignmentId()));
            assertEquals("Disponible",assetState(f.assetId()));
            assertNull(assetBodega(f.assetId()));
            assertEquals(1,count("SELECT COUNT(*) FROM public.solicitud_correccion WHERE id_asignacion=? AND estado_solicitud='Cancelada'::public.correccion_estado",f.assignmentId()));
            assertEquals(1,count("SELECT COUNT(*) FROM public.historial_activo WHERE id_correccion IN (SELECT id_correccion FROM public.solicitud_correccion WHERE id_asignacion=?) AND observacion LIKE 'Solicitud de corrección cancelada automáticamente por deshabilitación%'",f.assignmentId()));
            assertEquals(1,count("SELECT COUNT(*) FROM public.auditoria_ficha WHERE id_solicitud=?",f.requestId()));
        } finally { deleteFixture(f); }
    }

    @Test void disablingRemovesDirectReportsManagerWithoutChangingTheirStatus() throws Exception {
        Fixture f=createFixture();
        Integer report=createDirectReport(f);
        try {
            Services services=services();setActor(f.employeeId());
            var preview=services.disablement().vistaPrevia(f.requestId());
            assertEquals(1,preview.subordinados().size());
            var checklist=completeChecklist(services.disablement(),f.requestId());
            var result=tx.execute(status->services.disablement().ejecutar(f.requestId(),new EjecucionRequest(
                    preview.snapshotToken(),checklist.revision(),checklist.snapshotHash())));

            assertNotNull(result);
            assertNull(jdbc.queryForObject("SELECT id_jefe_directo FROM public.funcionario WHERE id_funcionario=?",Integer.class,report));
            assertEquals("Activo",employeeState(report));
            assertEquals("1",jdbc.queryForObject("SELECT resumen_cambios->>'cantidadJefaturasEliminadas' FROM public.auditoria_ficha WHERE id_solicitud=?",String.class,f.requestId()));
        } finally {
            jdbc.update("DELETE FROM public.funcionario WHERE id_funcionario=?",report);
            deleteFixture(f);
        }
    }

    @Test void correctionCancellationFailureRollsBackAndKeepsChecklistCompleted() throws Exception {
        Fixture f=createFixture();
        try {
            Services base=services();setActor(f.employeeId());
            int correctionId=createPendingCorrection(f,"Error de inventario");
            var preview=base.disablement().vistaPrevia(f.requestId());
            assertEquals(1,preview.correccionesPendientes().size());
            var checklist=completeChecklist(base.disablement(),f.requestId());
            SolicitudDeshabilitacionRepository failing=spy(base.disablementRepository());
            doReturn(0).when(failing).cancelarCorreccion(eq(correctionId),eq(f.employeeId()));
            var service=transactional(new SolicitudDeshabilitacionService(failing,base.assignments(),base.auth(),mapper,base.checklistRepository(),
                    new HistorialActivoService(new HistorialActivoRepository(activoJpaQuery))));

            assertThrows(ResponseStatusException.class,()->tx.execute(status->service.ejecutar(f.requestId(),new EjecucionRequest(
                    preview.snapshotToken(),checklist.revision(),checklist.snapshotHash()))));

            assertEquals("Activo",employeeState(f.employeeId()));
            assertEquals("Vigente",assignmentState(f.assignmentId()));
            assertEquals("Asignado",assetState(f.assetId()));
            assertEquals("Pendiente",jdbc.queryForObject("SELECT estado_solicitud::text FROM public.solicitud_correccion WHERE id_correccion=?",String.class,correctionId));
            var reopened=base.disablement().checklist(f.requestId());
            assertTrue(reopened.permiteAprobar());
            assertTrue(reopened.tareas().stream().filter(t->t.vigente()).allMatch(t->t.completada()));
            assertEquals(checklist.tareas().stream().map(t->t.idTarea()).toList(),reopened.tareas().stream().map(t->t.idTarea()).toList());
        } finally { deleteFixture(f); }
    }

    @Test void disableLockMakesConcurrentCorrectionWaitThenRejectsAfterCommit() throws Exception {
        Fixture f=createFixture();
        var workers=Executors.newFixedThreadPool(2);
        var employeeLocked=new CountDownLatch(1);
        var releaseDisable=new CountDownLatch(1);
        var correctionPidReady=new CountDownLatch(1);
        var correctionPid=new AtomicInteger();
        Services services=services();
        var preview=services.disablement().vistaPrevia(f.requestId());
            setActor(f.employeeId());
        var checklist=completeChecklist(services.disablement(),f.requestId());
        try {
            Future<?> disabling=workers.submit(()->{
                setActor(f.employeeId());
                return tx.execute(status->{
                    services.disablementRepository().buscarSolicitud(f.requestId(),true);
                    services.disablementRepository().buscarFuncionarioPorRut(f.rut(),true);
                    employeeLocked.countDown();
                    await(releaseDisable);
                    return services.disablement().ejecutar(f.requestId(),new EjecucionRequest(preview.snapshotToken(),checklist.revision(),checklist.snapshotHash()));
                });
            });
            assertTrue(employeeLocked.await(5,TimeUnit.SECONDS),"disable transaction acquired the employee lock");
            Future<?> correction=workers.submit(()->{
                setActor(f.employeeId());
                return tx.execute(status->{
                    correctionPid.set(jdbc.queryForObject("SELECT pg_backend_pid()",Integer.class));
                    correctionPidReady.countDown();
                    return services.corrections().solicitar(new SolicitudRequest(f.assignmentId(),"No debe insertarse"));
                });
            });
            assertTrue(correctionPidReady.await(5,TimeUnit.SECONDS));
            awaitDatabaseLock(correctionPid.get());
            releaseDisable.countDown();

            assertNotNull(disabling.get(10,TimeUnit.SECONDS));
            var error=assertThrows(ExecutionException.class,()->correction.get(10,TimeUnit.SECONDS));
            assertInstanceOf(ResponseStatusException.class,error.getCause());
            assertEquals(HttpStatus.CONFLICT,((ResponseStatusException)error.getCause()).getStatusCode());
            assertEquals("Desactivado",employeeState(f.employeeId()));
            assertEquals("Devuelto",assignmentState(f.assignmentId()));
            assertEquals("Disponible",assetState(f.assetId()));
            assertNull(assetBodega(f.assetId()));
            assertEquals(0,count("SELECT COUNT(*) FROM public.solicitud_correccion WHERE id_asignacion=?",f.assignmentId()));
            assertEquals(1,count("SELECT COUNT(*) FROM public.historial_activo WHERE id_asignacion=? AND tipo_movimiento='Devolucion'::public.activo_tipo_movimiento",f.assignmentId()));
        } finally {
            releaseDisable.countDown();
            workers.shutdownNow();
            workers.awaitTermination(5,TimeUnit.SECONDS);
            deleteFixture(f);
        }
    }

    @Test void concurrentDisableExecutionsOfSameRequestCompleteOnlyOnce() throws Exception {
        Fixture f=createFixture();
        var workers=Executors.newFixedThreadPool(2);
        var firstAtFinalUpdate=new CountDownLatch(1);
        var releaseFirst=new CountDownLatch(1);
        var secondTransactionStarted=new CountDownLatch(1);
        var secondPid=new AtomicInteger();
        var pauseOnce=new java.util.concurrent.atomic.AtomicBoolean(true);
        try {
            Services base=services();
            setActor(f.employeeId());
            var preview=base.disablement().vistaPrevia(f.requestId());
            var checklist=completeChecklist(base.disablement(),f.requestId());

            SolicitudDeshabilitacionRepository blocking=spy(base.disablementRepository());
            doAnswer(invocation->{
                Object result=invocation.callRealMethod();
                if(pauseOnce.compareAndSet(true,false)) {
                    firstAtFinalUpdate.countDown();
                    await(releaseFirst);
                }
                return result;
            }).when(blocking).marcarProcesada(f.requestId());
            var service=transactional(new SolicitudDeshabilitacionService(blocking,base.assignments(),base.auth(),mapper,
                    base.checklistRepository(),new HistorialActivoService(new HistorialActivoRepository(activoJpaQuery))));

            Future<?> first=workers.submit(()->executeDisableInOwnTransaction(f,service,preview.snapshotToken(),
                    checklist.revision(),checklist.snapshotHash(),null,null));
            assertTrue(firstAtFinalUpdate.await(10,TimeUnit.SECONDS),"First disablement reached the final state update");
            Future<?> second=workers.submit(()->executeDisableInOwnTransaction(f,service,preview.snapshotToken(),
                    checklist.revision(),checklist.snapshotHash(),secondPid,secondTransactionStarted));
            assertTrue(secondTransactionStarted.await(10,TimeUnit.SECONDS),"Second transaction started");
            awaitDatabaseLock(secondPid.get());
            releaseFirst.countDown();

            assertNotNull(first.get(20,TimeUnit.SECONDS));
            ExecutionException conflict=assertThrows(ExecutionException.class,()->second.get(20,TimeUnit.SECONDS));
            assertInstanceOf(ResponseStatusException.class,conflict.getCause());
            assertEquals(HttpStatus.CONFLICT,((ResponseStatusException)conflict.getCause()).getStatusCode());
            assertEquals("Desactivado",employeeState(f.employeeId()));
            assertEquals("Devuelto",assignmentState(f.assignmentId()));
            assertEquals("Disponible",assetState(f.assetId()));
            assertEquals("Deshabilitado",accessState(f.employeeId()));
            assertEquals("Deshabilitado",mailGroupState(f.employeeId()));
            assertEquals("Procesada",requestState(f.requestId()));
            assertEquals(1,count("SELECT COUNT(*) FROM public.auditoria_ficha WHERE id_solicitud=? AND accion_realizada='Aprobacion_Deshabilitacion'::public.auditoria_ficha_accion",f.requestId()));
            assertEquals(1,count("SELECT COUNT(*) FROM public.historial_activo WHERE id_asignacion=? AND tipo_movimiento='Devolucion'::public.activo_tipo_movimiento",f.assignmentId()));
        } finally {
            releaseFirst.countDown();
            workers.shutdownNow();
            workers.awaitTermination(5,TimeUnit.SECONDS);
            deleteFixture(f);
        }
    }

    private Object executeDisableInOwnTransaction(Fixture f,SolicitudDeshabilitacionService service,String snapshot,
            long revision,String checklistHash,AtomicInteger pid,CountDownLatch started) {
        setActor(f.employeeId());
        try {
            return tx.execute(status->{
                if(pid!=null) pid.set(jdbc.queryForObject("SELECT pg_backend_pid()",Integer.class));
                if(started!=null) started.countDown();
                return service.ejecutar(f.requestId(),new EjecucionRequest(snapshot,revision,checklistHash));
            });
        } finally { SecurityContextHolder.clearContext(); }
    }

    @Test void failureAfterStatusChangesRollsBackAssetAccessGroupCodesAndRequest() throws Exception {
        Fixture f=createFixture();
        Integer report=null;
        try {
            Services base=services();
            setActor(f.employeeId());
            report=createDirectReport(f);
            int correctionId=createPendingCorrection(f,"Error a corregir");
            var preview=base.disablement().vistaPrevia(f.requestId());
            var checklist=completeChecklist(base.disablement(),f.requestId());
            SolicitudDeshabilitacionRepository failing=spy(base.disablementRepository());
            doThrow(new DataAccessResourceFailureException("injected audit failure"))
                    .when(failing).insertarAuditoria(eq(f.requestId()),eq(f.employeeId()),eq(f.employeeId()),anyString());
            var service=transactional(new SolicitudDeshabilitacionService(failing,base.assignments(),base.auth(),mapper,base.checklistRepository(),
                    new HistorialActivoService(new HistorialActivoRepository(activoJpaQuery))));
            setActor(f.employeeId());

            assertThrows(DataAccessResourceFailureException.class,()->tx.execute(status->
                    service.ejecutar(f.requestId(),new EjecucionRequest(preview.snapshotToken(),checklist.revision(),checklist.snapshotHash()))));

            assertEquals("Activo",employeeState(f.employeeId()));
            assertEquals("Vigente",assignmentState(f.assignmentId()));
            assertEquals("Asignado",assetState(f.assetId()));
            assertNull(assetBodega(f.assetId()));
            assertEquals("Habilitado",accessState(f.employeeId()));
            assertEquals("Habilitado",mailGroupState(f.employeeId()));
            assertEquals(0,count("SELECT COUNT(*) FROM public.funcionario_codigo_verificacion WHERE id_funcionario=? AND invalidado_en IS NOT NULL",f.employeeId()));
            assertEquals("Pendiente",requestState(f.requestId()));
            assertEquals("Pendiente",jdbc.queryForObject("SELECT estado_solicitud::text FROM public.solicitud_correccion WHERE id_correccion=?",String.class,correctionId));
            assertEquals(f.employeeId(),jdbc.queryForObject("SELECT id_jefe_directo FROM public.funcionario WHERE id_funcionario=?",Integer.class,report));
            assertEquals(0,count("SELECT COUNT(*) FROM public.auditoria_ficha WHERE id_solicitud=?",f.requestId()));
            assertEquals(0,count("SELECT COUNT(*) FROM public.historial_activo WHERE id_asignacion=? AND tipo_movimiento='Devolucion'::public.activo_tipo_movimiento",f.assignmentId()));
            var preserved=base.disablement().checklist(f.requestId());
            assertTrue(preserved.permiteAprobar());
            assertEquals(3,count("SELECT COUNT(*) FROM public.solicitud_deshabilitacion_tarea_evento e JOIN public.solicitud_deshabilitacion_tarea t USING(id_tarea) WHERE t.id_solicitud=?",f.requestId()));
        } finally { if(report!=null) jdbc.update("DELETE FROM public.funcionario WHERE id_funcionario=?",report);deleteFixture(f); }
    }

    private static Services services() {
        var disableRepo=new SolicitudDeshabilitacionRepository(solicitudJpaQuery);
        var checklistRepo=new SolicitudDeshabilitacionChecklistRepository(solicitudJpaQuery);
        var assignments=new AsignacionService(new AsignacionRepository(activoJpaQuery),new HistorialActivoService(new HistorialActivoRepository(activoJpaQuery)));
        var auth=new AuthRepository(jpa);
        var correctionRepo=spy(new CorreccionRepository(activoJpaQuery));
        doReturn(new cl.gorearaucania.dti.modules.activo.dto.CorreccionDtos.SolicitudDto(
                1,1,1,"Notebook","Principal","Marca","Modelo",null,"TEST",1,"Funcionario","1000005-K",
                1,"Solicitante",null,"Prueba","Pendiente",null,null,null,null)).when(correctionRepo).obtener(anyInt());
        var corrections=new CorreccionService(correctionRepo,new ActivoRepository(activoJpaQuery),new HistorialActivoService(new HistorialActivoRepository(activoJpaQuery)));
        return new Services(disableRepo,checklistRepo,transactional(new SolicitudDeshabilitacionService(disableRepo,assignments,auth,mapper,checklistRepo,
                new HistorialActivoService(new HistorialActivoRepository(activoJpaQuery)))),assignments,auth,corrections);
    }

    @SuppressWarnings("unchecked")
    private static <T> T transactional(T target) {
        var proxy = new ProxyFactory(target);
        proxy.setProxyTargetClass(true);
        proxy.addAdvice(new TransactionInterceptor(new JpaTransactionManager(entityManagerFactory),
                new AnnotationTransactionAttributeSource()));
        return (T) proxy.getProxy();
    }

    private static cl.gorearaucania.dti.modules.solicitud.dto.SolicitudDeshabilitacionDtos.ChecklistDto completeChecklist(
            SolicitudDeshabilitacionService service,int requestId) {
        var checklist=service.checklist(requestId);
        for(var task:checklist.tareas()) if(task.vigente()&&!task.completada())
            checklist=service.marcarTarea(requestId,task.idTarea(),task.version(),true);
        return checklist;
    }

    private static Fixture createFixture() throws Exception {
        String suffix=UUID.randomUUID().toString().replace("-","").substring(0,12);
        int body=1_000_000+Math.floorMod(suffix.hashCode(),8_999_999);
        String rut=body+"-"+rutDv(body);
        String rutJanis=rut.substring(0,rut.length()-1)+rut.substring(rut.length()-1).toLowerCase(java.util.Locale.ROOT);
        String json=mapper.writeValueAsString(java.util.Map.of("usuario",java.util.Map.of("rut",rutJanis,"nombre","Jose Prueba")));
        return tx.execute(status->{
        Integer unit=jdbc.queryForObject("INSERT INTO public.unidad_organizacional(nombre_unidad_org,tipo_nivel) VALUES (?, 'Departamento'::public.unidad_tipo_nivel) RETURNING id_unidad_org",Integer.class,"IT deshabilitación "+suffix);
        Integer employee=jdbc.queryForObject("""
                INSERT INTO public.funcionario(id_unidad_org,rut,primer_nombre,primer_apellido,correo_institucional,cargo,
                    rol_sistema,vinculo_institucional,estado_operativo,fecha_ingreso)
                VALUES (?,?,'Jose','Prueba',?,'Analista','PersonalDTI'::public.funcionario_rol_sistema,
                    'CONTRATA'::public.funcionario_vinculo,'Activo'::public.funcionario_estado_operativo,CURRENT_DATE)
                RETURNING id_funcionario
                """,Integer.class,unit,rut,suffix+"@example.test");
        Integer type=jdbc.queryForObject("INSERT INTO public.tipo_equipo(nombre_tipo,requiere_detalle_pc,categoria_predeterminada) VALUES (?,false,'Accesorio'::public.activo_categoria_equipo) RETURNING id_tipo_equipo",Integer.class,"IT equipo "+suffix);
        Integer asset=jdbc.queryForObject("""
                INSERT INTO public.activo_inventario(id_tipo_equipo,categoria_equipo,marca,modelo,estado_operativo,identificador_visual)
                VALUES (?, 'Accesorio'::public.activo_categoria_equipo,'Marca','Modelo','Asignado'::public.activo_estado_operativo,?)
                RETURNING id_activo
                """,Integer.class,type,"IT-ACT-"+suffix);
        Integer assignment=jdbc.queryForObject("""
                INSERT INTO public.asignacion_activo(id_funcionario,id_activo,id_funcionario_ti_registro,estado_custodia)
                VALUES (?,?,?,'Vigente'::public.asignacion_estado_custodia) RETURNING id_asignacion
                """,Integer.class,employee,asset,employee);
        Integer request=jdbc.queryForObject("""
                INSERT INTO public.solicitud_ficha(codigo_solicitud,tipo_solicitud,datos_json_recibidos,estado_solicitud)
                VALUES (?, 'Deshabilitacion'::public.solicitud_ficha_tipo, CAST(? AS jsonb),'Pendiente'::public.solicitud_ficha_estado)
                RETURNING id_solicitud
                """,Integer.class,"IT-DESH-"+suffix,json);
        jdbc.update("""
                INSERT INTO public.historial_activo(id_activo,id_funcionario_ti_registro,tipo_movimiento,observacion)
                VALUES (?,?,'Registro_Inicial'::public.activo_tipo_movimiento,'Fixture de integración transaccional')
                """,asset,employee);
        jdbc.update("UPDATE public.asignacion_activo SET id_solicitud=? WHERE id_asignacion=?",request,assignment);
        Integer system=jdbc.queryForObject("""
                INSERT INTO public.sistema_institucional(codigo_catalogo,grupo,nombre_sistema,estado)
                VALUES (?, 'Accesos generales', ?, 'Activo'::public.sistema_estado) RETURNING id_sistema
                """,Integer.class,"IT-SYS-"+suffix,"IT Sistema "+suffix);
        jdbc.update("""
                INSERT INTO public.acceso_funcionario(id_funcionario,id_sistema,id_funcionario_ti_registro,estado_acceso)
                VALUES (?,?,?,'Habilitado'::public.acceso_estado)
                """,employee,system,employee);
        Integer group=jdbc.queryForObject("INSERT INTO public.grupo_correo(nombre,correo) VALUES (?,?) RETURNING id_grupo_correo",Integer.class,"IT Grupo "+suffix,"it-"+suffix+"@example.test");
        jdbc.update("INSERT INTO public.funcionario_grupo_correo(id_funcionario,id_grupo_correo,estado) VALUES (?,?,'Habilitado'::public.acceso_estado)",employee,group);
        jdbc.update("INSERT INTO public.funcionario_codigo_verificacion(id_funcionario,codigo_hmac,fecha_expiracion) VALUES (?,'0123456789abcdef',NOW()+INTERVAL '10 minutes')",employee);
        return new Fixture(unit,employee,type,asset,assignment,request,system,group,rut);
        });
    }

    private static Integer createDirectReport(Fixture fixture) {
        String suffix=UUID.randomUUID().toString().replace("-","").substring(0,12);
        int body=10_000_000+Math.floorMod(suffix.hashCode(),89_999_999);
        String rut=body+"-"+rutDv(body);
        return jdbc.queryForObject("""
                INSERT INTO public.funcionario(id_unidad_org,id_jefe_directo,rut,primer_nombre,primer_apellido,
                    correo_institucional,cargo,vinculo_institucional,estado_operativo,fecha_ingreso)
                VALUES (?,?,?,'Sub','Prueba',?,'Analista',
                    'CONTRATA'::public.funcionario_vinculo,'Activo'::public.funcionario_estado_operativo,CURRENT_DATE)
                RETURNING id_funcionario
                """,Integer.class,fixture.unitId(),fixture.employeeId(),rut,"sub-"+suffix+"@example.test");
    }

    private static int createPendingCorrection(Fixture fixture,String reason) {
        return jdbc.queryForObject("""
                INSERT INTO public.solicitud_correccion
                    (id_asignacion,id_funcionario_solicita,estado_solicitud,fecha_solicitud,motivo_correccion)
                VALUES (?,?,'Pendiente'::public.correccion_estado,NOW(),?) RETURNING id_correccion
                """,Integer.class,fixture.assignmentId(),fixture.employeeId(),reason);
    }

    private static void deleteFixture(Fixture f) {
        tx.executeWithoutResult(status->{
        jdbc.update("DELETE FROM public.solicitud_deshabilitacion_tarea_evento WHERE id_tarea IN (SELECT id_tarea FROM public.solicitud_deshabilitacion_tarea WHERE id_solicitud=?)",f.requestId());
        jdbc.update("DELETE FROM public.solicitud_deshabilitacion_tarea WHERE id_solicitud=?",f.requestId());
        jdbc.update("DELETE FROM public.solicitud_deshabilitacion_checklist WHERE id_solicitud=?",f.requestId());
        jdbc.update("DELETE FROM public.auditoria_ficha WHERE id_solicitud=?",f.requestId());
        jdbc.update("DELETE FROM public.historial_activo WHERE id_correccion IN (SELECT id_correccion FROM public.solicitud_correccion WHERE id_asignacion=?)",f.assignmentId());
        jdbc.update("DELETE FROM public.solicitud_correccion WHERE id_asignacion=?",f.assignmentId());
        jdbc.update("DELETE FROM public.acceso_funcionario WHERE id_funcionario=?",f.employeeId());
        jdbc.update("DELETE FROM public.funcionario_grupo_correo WHERE id_funcionario=?",f.employeeId());
        jdbc.update("DELETE FROM public.funcionario_codigo_verificacion WHERE id_funcionario=?",f.employeeId());
        jdbc.update("DELETE FROM public.historial_activo WHERE id_activo=?",f.assetId());
        jdbc.update("DELETE FROM public.asignacion_activo WHERE id_asignacion=?",f.assignmentId());
        jdbc.update("DELETE FROM public.solicitud_ficha WHERE id_solicitud=?",f.requestId());
        jdbc.update("DELETE FROM public.activo_inventario WHERE id_activo=?",f.assetId());
        jdbc.update("DELETE FROM public.grupo_correo WHERE id_grupo_correo=?",f.groupId());
        jdbc.update("DELETE FROM public.sistema_institucional WHERE id_sistema=?",f.systemId());
        jdbc.update("DELETE FROM public.tipo_equipo WHERE id_tipo_equipo=?",f.typeId());
        jdbc.update("DELETE FROM public.funcionario WHERE id_funcionario=?",f.employeeId());
        jdbc.update("DELETE FROM public.unidad_organizacional WHERE id_unidad_org=?",f.unitId());
        });
    }

    private static void setActor(int id) {
        var principal=new FuncionarioPrincipal(id,"test@example.test","IT actor","PersonalDTI","test");
        var context=SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(principal,null,principal.getAuthorities()));
        SecurityContextHolder.setContext(context);
    }
    private static String rutDv(int body) {
        int sum=0,factor=2;
        for(int i=Integer.toString(body).length()-1;i>=0;i--) {
            sum+=Character.digit(Integer.toString(body).charAt(i),10)*factor;
            factor=factor==7?2:factor+1;
        }
        int dv=11-sum%11;
        return dv==11?"0":dv==10?"K":Integer.toString(dv);
    }
    private static void await(CountDownLatch latch) {
        try { if(!latch.await(10,TimeUnit.SECONDS)) throw new IllegalStateException("Timed out waiting to release transaction"); }
        catch(InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
    }
    private static void awaitDatabaseLock(int pid) throws Exception {
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(8);
        while(System.nanoTime()<deadline) {
            Boolean blocked=jdbc.queryForObject("SELECT cardinality(pg_blocking_pids(?)) > 0",Boolean.class,pid);
            if(Boolean.TRUE.equals(blocked)) return;
            Thread.sleep(25);
        }
        fail("The concurrent correction transaction never waited on a PostgreSQL lock.");
    }
    private static int count(String sql,Object... args) { return jdbc.queryForObject(sql,Integer.class,args); }
    private static String employeeState(int id) { return jdbc.queryForObject("SELECT estado_operativo::text FROM public.funcionario WHERE id_funcionario=?",String.class,id); }
    private static String assignmentState(int id) { return jdbc.queryForObject("SELECT estado_custodia::text FROM public.asignacion_activo WHERE id_asignacion=?",String.class,id); }
    private static String assetState(int id) { return jdbc.queryForObject("SELECT estado_operativo::text FROM public.activo_inventario WHERE id_activo=?",String.class,id); }
    private static Integer assetBodega(int id) { return jdbc.queryForObject("SELECT id_bodega FROM public.activo_inventario WHERE id_activo=?",Integer.class,id); }
    private static String accessState(int id) { return jdbc.queryForObject("SELECT estado_acceso::text FROM public.acceso_funcionario WHERE id_funcionario=?",String.class,id); }
    private static String mailGroupState(int id) { return jdbc.queryForObject("SELECT estado::text FROM public.funcionario_grupo_correo WHERE id_funcionario=?",String.class,id); }
    private static String requestState(int id) { return jdbc.queryForObject("SELECT estado_solicitud::text FROM public.solicitud_ficha WHERE id_solicitud=?",String.class,id); }
    private record Fixture(int unitId,int employeeId,int typeId,int assetId,int assignmentId,int requestId,int systemId,int groupId,String rut) {}
    private record Services(SolicitudDeshabilitacionRepository disablementRepository,
            SolicitudDeshabilitacionChecklistRepository checklistRepository,
            SolicitudDeshabilitacionService disablement,AsignacionService assignments,AuthRepository auth,
            CorreccionService corrections) {}
}
