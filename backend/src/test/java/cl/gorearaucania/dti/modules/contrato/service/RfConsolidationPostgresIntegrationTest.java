package cl.gorearaucania.dti.modules.contrato.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.EstadoTrabajo;
import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ReferenciaPagina;
import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ResultadoDocumento;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Runs against an explicitly supplied, disposable PostgreSQL database. */
@EnabledIfEnvironmentVariable(named="RFCON_TEST_DB_DISPOSABLE",matches="true")
class RfConsolidationPostgresIntegrationTest {
    private static JdbcTemplate jdbc;
    private static DriverManagerDataSource dataSource;
    private static Modulo3JpaIntegrationSupport jpaSupport;
    private static cl.gorearaucania.dti.modules.contrato.repository.JpaNativeQueryExecutor jpa;
    private static final ObjectMapper mapper=new ObjectMapper();

    @AfterAll static void closeJpa(){if(jpaSupport!=null)jpaSupport.close();}

    @Test void v25CreatesFolderLockImmutableAiSnapshotAndReferentiallyConstrainedOfficialSnapshots(){
        assertEquals("61",jdbc.queryForObject("SELECT max(version::integer)::text FROM flyway_schema_history WHERE success=TRUE AND version IS NOT NULL",String.class));
        assertTrue(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema='public' AND table_name='expediente_propuesta' AND column_name='datos_revision')",Boolean.class));
        assertTrue(jdbc.queryForObject("SELECT to_regclass('public.expediente_analisis_resultado_ia') IS NOT NULL",Boolean.class));
        assertTrue(jdbc.queryForObject("SELECT to_regclass('public.expediente_resultado_guardado') IS NOT NULL",Boolean.class));
        assertTrue(jdbc.queryForObject("SELECT to_regclass('public.expediente_bloqueo_carpeta') IS NOT NULL",Boolean.class));
        assertTrue(jdbc.queryForObject("SELECT to_regclass('public.expediente_analisis_catalogo_documento') IS NOT NULL",Boolean.class));
        assertTrue(jdbc.queryForObject("SELECT to_regclass('public.expediente_analisis_seleccion_lote') IS NOT NULL",Boolean.class));
        assertTrue(jdbc.queryForObject("SELECT to_regclass('public.expediente_groq_cuota_reserva') IS NOT NULL",Boolean.class));
        assertTrue(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema='public' AND table_name='expediente_analisis_catalogo_documento' AND column_name='codigo_error_seleccion')",Boolean.class));
        assertFalse(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM pg_indexes WHERE schemaname='public' AND indexname='uq_contrato_licitacion_unica')",Boolean.class));
        assertTrue(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM pg_indexes WHERE schemaname='public' AND indexname='ix_contrato_licitacion' AND indexdef NOT LIKE '%UNIQUE%')",Boolean.class));
        assertEquals(3,jdbc.queryForObject("SELECT COUNT(*) FROM pg_constraint WHERE conrelid='expediente_resultado_guardado_registro'::regclass AND contype='f'",Integer.class));
        assertTrue(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM pg_constraint WHERE conrelid='expediente_resultado_guardado_registro'::regclass AND contype='c')",Boolean.class));
    }

    @Test void v31QuotaReservationsAreSharedAcrossCoordinatorRecreationAndDailyLimitIsDistinct(){
        var tx=jpaSupport.transactionTemplate();String model="quota-itpm-"+UUID.randomUUID();
        var first=new GroqQuotaCoordinator(jpa,tx,100,100,1000,0,0,0);
        var reserved=first.reserve(null,model,60,10);assertTrue(reserved.permitted());first.confirm(reserved.reservationId(),90,5);
        var recreated=new GroqQuotaCoordinator(jpa,tx,100,100,1000,0,0,0);
        var blocked=recreated.reserve(null,model,20,10);assertFalse(blocked.permitted());assertEquals("ITPM",blocked.dimension());assertTrue(blocked.waitKnown());
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM expediente_groq_cuota_reserva WHERE modelo=? AND estado='CONSUMIDA'",Integer.class,model));

        String outputModel="quota-otpm-"+UUID.randomUUID();var output=new GroqQuotaCoordinator(jpa,tx,1000,100,10000,0,0,0);
        var outputReservation=output.reserve(null,outputModel,10,60);assertTrue(outputReservation.permitted());output.confirm(outputReservation.reservationId(),8,95);
        var outputBlocked=output.reserve(null,outputModel,5,10);assertFalse(outputBlocked.permitted());assertEquals("OTPM",outputBlocked.dimension());
        assertEquals(95,jdbc.queryForObject("SELECT tokens_salida_reales FROM expediente_groq_cuota_reserva WHERE id_reserva=?",Integer.class,outputReservation.reservationId()));

        String dailyModel="quota-tpd-"+UUID.randomUUID();var daily=new GroqQuotaCoordinator(jpa,tx,1000,1000,100,0,0,0);
        var dailyFirst=daily.reserve(null,dailyModel,80,10);assertTrue(dailyFirst.permitted());daily.confirm(dailyFirst.reservationId(),80,10);
        var dailyBlocked=daily.reserve(null,dailyModel,20,5);assertFalse(dailyBlocked.permitted());assertEquals("TPD",dailyBlocked.dimension());
        daily.reject(null,dailyModel,"TPD",100,95,25,Instant.now().plusMillis(100));
        try{Thread.sleep(150);}catch(InterruptedException e){Thread.currentThread().interrupt();fail(e);}
        var afterDailyReset=daily.reserve(null,dailyModel,20,5);assertTrue(afterDailyReset.permitted(),"a provider-confirmed TPD reset starts a new accounting window; blocked by "+afterDailyReset.dimension());

        String unknownModel="quota-unknown-"+UUID.randomUUID();daily.reject(null,unknownModel,"TPD",200000,198803,2418,null);
        var unknown=daily.reserve(null,unknownModel,1,1);assertFalse(unknown.permitted());assertFalse(unknown.waitKnown());
        daily.clearUnknownProviderBlocks(unknownModel);assertTrue(daily.reserve(null,unknownModel,1,1).permitted());
        assertTrue(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema='public' AND table_name='expediente_analisis_contexto' AND column_name='checkpoint_actualizado_en')",Boolean.class));
    }

    @Test void v27PersistsImmutableInitialSelectionAndPerDocumentAnalysisStatus(){
        assertTrue(jdbc.queryForObject("SELECT to_regclass('public.expediente_analisis_seleccion_documento') IS NOT NULL",Boolean.class));
        assertTrue(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema='public' AND table_name='expediente_analisis_contexto' AND column_name='consolidacion_ia_completada')",Boolean.class));
        Integer unit=jdbc.queryForObject("INSERT INTO unidad_organizacional(nombre_unidad_org,tipo_nivel) VALUES ('DTI selection fixture','Departamento') RETURNING id_unidad_org",Integer.class);
        String suffix=UUID.randomUUID().toString().substring(0,8);
        Integer employee=jdbc.queryForObject("INSERT INTO funcionario(id_unidad_org,rut,primer_nombre,primer_apellido,correo_institucional,cargo,rol_sistema,vinculo_institucional,estado_operativo,fecha_ingreso) VALUES (?,?,'Select','Fixture',?,'Analista','PersonalDTI','CONTRATA','Activo',CURRENT_DATE) RETURNING id_funcionario",Integer.class,unit,"SL"+suffix,suffix+"@gorearaucania.cl");
        Long expedition=jdbc.queryForObject("INSERT INTO expediente_licitacion(drive_folder_id,url_expediente,nombre,id_funcionario_registro) VALUES (?,?, 'Selection fixture',?) RETURNING id_expediente",Long.class,"selection-"+suffix,"https://drive.google.com/drive/folders/selection-"+suffix,employee);
        UUID run=UUID.randomUUID();jdbc.update("INSERT INTO expediente_analisis(id_analisis,id_expediente,id_funcionario,proveedor_ia,modelo_ia,estado) VALUES (?,?,?,'fixture','fixture','EN_PROCESO')",run,expedition,employee);
        jdbc.update("INSERT INTO expediente_analisis_contexto(id_analisis,estado,etapa_actual) VALUES (?,'EN_PROCESO','SELECCION_INICIAL')",run);
        var statusService=new ExpedienteAnalysisService(jpa,mock(GoogleDriveProcessingJobService.class),mock(ExpedienteDocumentStore.class),mock(DocumentAiProvider.class),mapper,mock(Modulo3Service.class),new TransactionTemplate(jpaSupport.transactionManager),new ExpedienteAnalysisErrorStore(jpa));
        assertEquals("PENDIENTE",statusService.status(employee,run).cobertura(),"coverage must remain pending until the initial catalog classification is persisted");
        Long doc=insertDocument(expedition,"selection-file-"+suffix,"Bases.pdf","texto de fixture");
        jdbc.update("INSERT INTO expediente_analisis_seleccion_documento(id_analisis,id_documento,drive_file_id,nombre_documento,sha256_extraccion,clasificacion,motivo,secuencia,estado_analisis) VALUES (?,?,?,?,?,'SELECCIONADO','Bases técnicas del proceso',1,'PENDIENTE')",run,doc,"selection-file-"+suffix,"Bases.pdf","sha256-fixture");
        assertEquals("SELECCIONADO",jdbc.queryForObject("SELECT clasificacion FROM expediente_analisis_seleccion_documento WHERE id_analisis=? AND drive_file_id=?",String.class,run,"selection-file-"+suffix));
        assertEquals(1,jdbc.update("UPDATE expediente_analisis_seleccion_documento SET estado_analisis='COMPLETADO',fecha_fin_analisis=NOW() WHERE id_analisis=? AND drive_file_id=?",run,"selection-file-"+suffix));
        assertEquals("COMPLETADO",jdbc.queryForObject("SELECT estado_analisis FROM expediente_analisis_seleccion_documento WHERE id_analisis=? AND drive_file_id=?",String.class,run,"selection-file-"+suffix));
        jdbc.update("INSERT INTO expediente_analisis_catalogo_documento(id_analisis,drive_file_id,id_documento,nombre_documento,estado_extraccion,enviado_a_groq,estado_catalogo,clasificacion,motivo_clasificacion) VALUES (?,?,?,?,'EXTRAIDO',TRUE,'CLASIFICADO','SELECCIONADO','Fixture clasificado')",run,"selection-file-"+suffix,doc,"Bases.pdf");
        JsonNode manifest=statusService.catalogManifest(employee,run);assertTrue(manifest.path("disponible").asBoolean());assertEquals(1,manifest.path("totales").path("considerados").asInt());assertEquals("SELECCIONADO",manifest.path("documentos").get(0).path("clasificacion").asText());
        UUID oldRun=UUID.randomUUID();jdbc.update("INSERT INTO expediente_analisis(id_analisis,id_expediente,id_funcionario,proveedor_ia,modelo_ia,estado) VALUES (?,?,?,'fixture','fixture','ERROR')",oldRun,expedition,employee);
        assertFalse(statusService.catalogManifest(employee,oldRun).path("disponible").asBoolean());
    }

    @Test void v28PersistsCatalogExclusionReasonsAndExistingRowsRemainReadable(){
        assertTrue(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema='public' AND table_name='expediente_analisis_documento' AND column_name='motivo_exclusion')",Boolean.class));
        assertTrue(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema='public' AND table_name='expediente_analisis_documento' AND column_name='detalle_exclusion')",Boolean.class));
        assertTrue(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM pg_constraint WHERE conname='ck_expediente_analisis_documento_motivo_exclusion' AND convalidated)",Boolean.class));
        assertNull(jdbc.queryForObject("SELECT column_default FROM information_schema.columns WHERE table_schema='public' AND table_name='expediente_analisis_documento' AND column_name='motivo_exclusion'",String.class),"V28 must not assign exclusion labels to historical rows automatically");
    }

    @Test void persistedCatalogUsesFullPostgresExtractionAndReturnsSpecificExclusionReason(){
        Integer unit=jdbc.queryForObject("INSERT INTO unidad_organizacional(nombre_unidad_org,tipo_nivel) VALUES ('DTI persisted catalog fixture','Departamento') RETURNING id_unidad_org",Integer.class);
        String suffix=UUID.randomUUID().toString().substring(0,8),folder="catalog-"+suffix,text="Texto íntegro persistido en PostgreSQL ".repeat(2000);
        Integer employee=jdbc.queryForObject("INSERT INTO funcionario(id_unidad_org,rut,primer_nombre,primer_apellido,correo_institucional,cargo,rol_sistema,vinculo_institucional,estado_operativo,fecha_ingreso) VALUES (?,?,'Catalog','Fixture',?,'Analista','PersonalDTI','CONTRATA','Activo',CURRENT_DATE) RETURNING id_funcionario",Integer.class,unit,"CT"+suffix,suffix+"@gorearaucania.cl");
        var store=new ExpedienteDocumentStore(jpa,mapper);store.registerFolder(employee,folder,"Catalog fixture");UUID sync=UUID.randomUUID();store.beginSync(employee,folder,sync);
        var entry=new DriveProcessingGateway.DriveEntry("catalog-file-"+suffix,"Bases.pdf","application/pdf",String.valueOf(text.length()),true,"2026-11-25T10:00:00Z",null,null,folder);
        store.markDiscovered(employee,folder,sync,entry);store.save(employee,folder,sync,new ResultadoDocumento(entry.id(),entry.name(),entry.mimeType(),entry.size(),"EXTRAIDO",text,1,List.of(new ReferenciaPagina(1,text)),false,null,null,null,null,1L,entry.modifiedTime(),null,null,"2026-11-25T10:00:01Z","2026-11-25T10:00:02Z"));store.finishSync(employee,folder,sync,true,false,List.of(entry.id()));
        List<ResultadoDocumento> snapshot=store.loadForAnalysisSnapshot(employee,folder,sync);assertEquals(1,snapshot.size());assertEquals(text,snapshot.getFirst().texto());assertEquals(text,snapshot.getFirst().paginas().getFirst().texto());
        Long expedition=jdbc.queryForObject("SELECT id_expediente FROM expediente_licitacion WHERE drive_folder_id=? AND id_funcionario_registro=?",Long.class,folder,employee);UUID run=UUID.randomUUID();
        jdbc.update("INSERT INTO expediente_analisis(id_analisis,id_expediente,id_funcionario,proveedor_ia,modelo_ia,estado) VALUES (?,?,?,'fixture','fixture','ERROR')",run,expedition,employee);
        Long document=jdbc.queryForObject("SELECT id_documento FROM expediente_documento WHERE drive_file_id=?",Long.class,entry.id());
        jdbc.update("INSERT INTO expediente_analisis_documento(id_analisis,id_documento,estado,motivo_exclusion,detalle_exclusion) VALUES (?,?, 'EXTRAIDO','TEXTO_TRUNCADO','El documento persistido estaba marcado como truncado en la vista temporal.')",run,document);
        var service=new ExpedienteAnalysisService(jpa,mock(GoogleDriveProcessingJobService.class),store,mock(DocumentAiProvider.class),mapper,mock(Modulo3Service.class),new TransactionTemplate(jpaSupport.transactionManager),new ExpedienteAnalysisErrorStore(jpa));
        try{JsonNode listed=service.analysisDocuments(employee,run).getFirst();assertEquals("TEXTO_TRUNCADO",listed.path("motivoExclusion").asText());assertFalse(listed.path("extraccionUtilizable").asBoolean());assertFalse(listed.path("enviadoCatalogo").asBoolean());}
        finally{service.stopAnalysisExecutor();}
    }

    @Test void retryManifestLoadsOnlySelectedDocumentsAndIgnoresChangedPostponedSources(){
        Integer unit=jdbc.queryForObject("INSERT INTO unidad_organizacional(nombre_unidad_org,tipo_nivel) VALUES ('DTI retry manifest fixture','Departamento') RETURNING id_unidad_org",Integer.class);
        String suffix=UUID.randomUUID().toString().substring(0,8),folder="retry-manifest-"+suffix;
        Integer employee=jdbc.queryForObject("INSERT INTO funcionario(id_unidad_org,rut,primer_nombre,primer_apellido,correo_institucional,cargo,rol_sistema,vinculo_institucional,estado_operativo,fecha_ingreso) VALUES (?,?,'Retry','Manifest',?,'Analista','PersonalDTI','CONTRATA','Activo',CURRENT_DATE) RETURNING id_funcionario",Integer.class,unit,"RM"+suffix,suffix+"@gorearaucania.cl");
        var store=new ExpedienteDocumentStore(jpa,mapper);long expedition=store.registerFolder(employee,folder,"Retry manifest fixture");UUID sync=UUID.randomUUID();store.beginSync(employee,folder,sync);
        UUID run=UUID.randomUUID();List<String> ids=new java.util.ArrayList<>();List<String> texts=new java.util.ArrayList<>();
        for(int i=0;i<17;i++){
            String id="manifest-file-"+suffix+"-"+i,name="Documento "+i+".pdf",text="Texto íntegro del documento "+i;
            var entry=new DriveProcessingGateway.DriveEntry(id,name,"application/pdf",String.valueOf(text.length()),true,"2026-11-25T10:00:00Z",null,null,folder);
            store.markDiscovered(employee,folder,sync,entry);
            store.save(employee,folder,sync,new ResultadoDocumento(id,name,entry.mimeType(),entry.size(),"EXTRAIDO",text,1,List.of(new ReferenciaPagina(1,text)),false,null,null,null,null,1L,entry.modifiedTime(),null,null,"2026-11-25T10:00:01Z","2026-11-25T10:00:02Z"));
            ids.add(id);texts.add(text);
        }
        store.finishSync(employee,folder,sync,true,false,ids);
        jdbc.update("INSERT INTO expediente_analisis(id_analisis,id_expediente,id_funcionario,proveedor_ia,modelo_ia,estado) VALUES (?,?,?,'fixture','fixture','ERROR')",run,expedition,employee);
        for(int i=0;i<ids.size();i++){
            Long document=jdbc.queryForObject("SELECT id_documento FROM expediente_documento WHERE id_expediente=? AND drive_file_id=?",Long.class,expedition,ids.get(i));
            boolean selected=i<10;String classification=selected?"SELECCIONADO":"POSPUESTO",analysisState=selected?"PENDIENTE":"NO_SELECCIONADO";
            jdbc.update("INSERT INTO expediente_analisis_seleccion_documento(id_analisis,id_documento,drive_file_id,nombre_documento,sha256_extraccion,clasificacion,motivo,secuencia,estado_analisis) VALUES (?,?,?,?,?,?,?,?,?)",run,document,ids.get(i),"Documento "+i+".pdf",sha256(texts.get(i)),classification,"Fixture "+classification,selected?i+1:null,analysisState);
            jdbc.update("INSERT INTO expediente_analisis_catalogo_documento(id_analisis,drive_file_id,id_documento,nombre_documento,estado_extraccion,sha256_extraccion,enviado_a_groq,estado_catalogo,clasificacion,motivo_clasificacion) VALUES (?,?,?,?,?, ?,TRUE,'CLASIFICADO',?,?)",run,ids.get(i),document,"Documento "+i+".pdf","EXTRAIDO",sha256(texts.get(i)),classification,"Fixture "+classification);
        }
        // A postponed file may have changed or lost its extraction; it must not participate in retry validation.
        jdbc.update("UPDATE expediente_documento SET estado_ultima_extraccion='ERROR_OCR',texto_truncado=TRUE WHERE id_expediente=? AND drive_file_id=?",expedition,ids.get(16));
        List<ResultadoDocumento> retry=store.loadSelectedForRetry(expedition,run);
        assertEquals(10,retry.size());assertEquals(ids.subList(0,10),retry.stream().map(ResultadoDocumento::id).toList());

        jdbc.update("UPDATE expediente_documento SET sha256_contenido='changed-selected-hash' WHERE id_expediente=? AND drive_file_id=?",expedition,ids.get(0));
        var changed=assertThrows(org.springframework.web.server.ResponseStatusException.class,()->store.loadSelectedForRetry(expedition,run));
        assertEquals(409,changed.getStatusCode().value());assertTrue(changed.getReason().contains("hash de extracción"));assertTrue(changed.getReason().contains(ids.get(0)));

        jdbc.update("UPDATE expediente_documento SET sha256_contenido=?,estado_sincronizacion='NO_PRESENTE' WHERE id_expediente=? AND drive_file_id=?",sha256(texts.get(0)),expedition,ids.get(0));
        var absent=assertThrows(org.springframework.web.server.ResponseStatusException.class,()->store.loadSelectedForRetry(expedition,run));
        assertEquals(409,absent.getStatusCode().value());assertTrue(absent.getReason().contains("dejó de estar presente"));assertTrue(absent.getReason().contains(ids.get(0)));
    }

    @Test void retrySnapshotUsesOnlyOriginalSelectedDocumentsAndRejectsChangedSelectedSource(){
        Integer unit=jdbc.queryForObject("INSERT INTO unidad_organizacional(nombre_unidad_org,tipo_nivel) VALUES ('DTI retry selection fixture','Departamento') RETURNING id_unidad_org",Integer.class);
        String suffix=UUID.randomUUID().toString().substring(0,8),folder="retry-selection-"+suffix;
        Integer employee=jdbc.queryForObject("INSERT INTO funcionario(id_unidad_org,rut,primer_nombre,primer_apellido,correo_institucional,cargo,rol_sistema,vinculo_institucional,estado_operativo,fecha_ingreso) VALUES (?,?,'Retry','Fixture',?,'Analista','PersonalDTI','CONTRATA','Activo',CURRENT_DATE) RETURNING id_funcionario",Integer.class,unit,"RS"+suffix,suffix+"@gorearaucania.cl");
        var store=new ExpedienteDocumentStore(jpa,mapper);store.registerFolder(employee,folder,"Retry selection fixture");UUID sync=UUID.randomUUID();store.beginSync(employee,folder,sync);
        String selectedText="Bases de licitación elegidas";String postponedText="Documento pospuesto";
        var selectedEntry=new DriveProcessingGateway.DriveEntry("selected-"+suffix,"Bases.pdf","application/pdf",String.valueOf(selectedText.length()),true,"2026-11-25T10:00:00Z",null,null,folder);
        var postponedEntry=new DriveProcessingGateway.DriveEntry("postponed-"+suffix,"Lectura.pdf","application/pdf",String.valueOf(postponedText.length()),true,"2026-11-25T10:00:00Z",null,null,folder);
        store.markDiscovered(employee,folder,sync,selectedEntry);store.markDiscovered(employee,folder,sync,postponedEntry);
        store.save(employee,folder,sync,new ResultadoDocumento(selectedEntry.id(),selectedEntry.name(),selectedEntry.mimeType(),selectedEntry.size(),"EXTRAIDO",selectedText,1,List.of(new ReferenciaPagina(1,selectedText)),false,null,null,null,null,1L,selectedEntry.modifiedTime(),null,null,"2026-11-25T10:00:01Z","2026-11-25T10:00:02Z"));
        store.save(employee,folder,sync,new ResultadoDocumento(postponedEntry.id(),postponedEntry.name(),postponedEntry.mimeType(),postponedEntry.size(),"EXTRAIDO",postponedText,1,List.of(new ReferenciaPagina(1,postponedText)),false,null,null,null,null,1L,postponedEntry.modifiedTime(),null,null,"2026-11-25T10:00:01Z","2026-11-25T10:00:02Z"));
        store.finishSync(employee,folder,sync,true,false,List.of(selectedEntry.id(),postponedEntry.id()));
        Long expedition=jdbc.queryForObject("SELECT id_expediente FROM expediente_licitacion WHERE drive_folder_id=? AND id_funcionario_registro=?",Long.class,folder,employee);
        UUID run=UUID.randomUUID();jdbc.update("INSERT INTO expediente_analisis(id_analisis,id_expediente,id_funcionario,proveedor_ia,modelo_ia,estado) VALUES (?,?,?,'fixture','fixture','ERROR')",run,expedition,employee);
        Long selectedId=jdbc.queryForObject("SELECT id_documento FROM expediente_documento WHERE drive_file_id=?",Long.class,selectedEntry.id());Long postponedId=jdbc.queryForObject("SELECT id_documento FROM expediente_documento WHERE drive_file_id=?",Long.class,postponedEntry.id());
        jdbc.update("INSERT INTO expediente_analisis_seleccion_documento(id_analisis,id_documento,drive_file_id,nombre_documento,sha256_extraccion,clasificacion,motivo,secuencia,estado_analisis) VALUES (?,?,?,?,?,'SELECCIONADO','Fixture elegido',1,'COMPLETADO'),(?,?,?,?,?,'POSPUESTO','Fixture pospuesto',NULL,'NO_SELECCIONADO')",run,selectedId,selectedEntry.id(),selectedEntry.name(),sha256(selectedText),run,postponedId,postponedEntry.id(),postponedEntry.name(),sha256(postponedText));
        List<ResultadoDocumento> retry=store.loadSelectedForRetry(expedition,run);assertEquals(1,retry.size());assertEquals(selectedEntry.id(),retry.getFirst().id());assertEquals(selectedText,retry.getFirst().texto());
        UUID changedSync=UUID.randomUUID();store.beginSync(employee,folder,changedSync);
        var changed=assertThrows(org.springframework.web.server.ResponseStatusException.class,()->store.loadSelectedForRetry(expedition,run));
        assertEquals(409,changed.getStatusCode().value());assertTrue(changed.getReason().contains(selectedEntry.id()));
    }

    @Test void selectionHashFailureIsAttributedToTheSelectedDocumentNotTheLastCatalogCandidate(){
        Integer unit=jdbc.queryForObject("INSERT INTO unidad_organizacional(nombre_unidad_org,tipo_nivel) VALUES ('DTI selection attribution fixture','Departamento') RETURNING id_unidad_org",Integer.class);
        String suffix=UUID.randomUUID().toString().substring(0,8),folder="selection-attribution-"+suffix;
        Integer employee=jdbc.queryForObject("INSERT INTO funcionario(id_unidad_org,rut,primer_nombre,primer_apellido,correo_institucional,cargo,rol_sistema,vinculo_institucional,estado_operativo,fecha_ingreso) VALUES (?,?,'Retry','Attribution',?,'Analista','PersonalDTI','CONTRATA','Activo',CURRENT_DATE) RETURNING id_funcionario",Integer.class,unit,"RA"+suffix,suffix+"@gorearaucania.cl");
        var persistenceStore=new ExpedienteDocumentStore(jpa,mapper);long expedition=persistenceStore.registerFolder(employee,folder,"Selection attribution fixture");UUID sync=UUID.randomUUID();persistenceStore.beginSync(employee,folder,sync);
        String selectedId="selected-attribute-"+suffix,postponedId="postponed-attribute-"+suffix,selectedText="Texto original seleccionado",postponedText="Texto pospuesto";
        var selectedEntry=new DriveProcessingGateway.DriveEntry(selectedId,"Bases elegidas.pdf","text/plain",String.valueOf(selectedText.length()),true,"2026-11-25T10:00:00Z",null,null,folder);
        var postponedEntry=new DriveProcessingGateway.DriveEntry(postponedId,"Documento pospuesto.pdf","text/plain",String.valueOf(postponedText.length()),true,"2026-11-25T10:00:00Z",null,null,folder);
        persistenceStore.markDiscovered(employee,folder,sync,selectedEntry);persistenceStore.markDiscovered(employee,folder,sync,postponedEntry);
        persistenceStore.save(employee,folder,sync,new ResultadoDocumento(selectedId,selectedEntry.name(),selectedEntry.mimeType(),selectedEntry.size(),"EXTRAIDO",selectedText,1,List.of(),false,null,null,null,null,1L,selectedEntry.modifiedTime(),null,null,"2026-11-25T10:00:01Z","2026-11-25T10:00:02Z"));
        persistenceStore.save(employee,folder,sync,new ResultadoDocumento(postponedId,postponedEntry.name(),postponedEntry.mimeType(),postponedEntry.size(),"EXTRAIDO",postponedText,1,List.of(),false,null,null,null,null,1L,postponedEntry.modifiedTime(),null,null,"2026-11-25T10:00:01Z","2026-11-25T10:00:02Z"));
        persistenceStore.finishSync(employee,folder,sync,true,false,List.of(selectedId,postponedId));
        UUID run=UUID.randomUUID();jdbc.update("INSERT INTO expediente_analisis(id_analisis,id_expediente,id_funcionario,proveedor_ia,modelo_ia,estado) VALUES (?,?,?,'fixture','fixture','ERROR')",run,expedition,employee);
        Long selectedPk=jdbc.queryForObject("SELECT id_documento FROM expediente_documento WHERE id_expediente=? AND drive_file_id=?",Long.class,expedition,selectedId);
        Long postponedPk=jdbc.queryForObject("SELECT id_documento FROM expediente_documento WHERE id_expediente=? AND drive_file_id=?",Long.class,expedition,postponedId);
        jdbc.update("INSERT INTO expediente_analisis_seleccion_documento(id_analisis,id_documento,drive_file_id,nombre_documento,sha256_extraccion,clasificacion,motivo,secuencia,estado_analisis) VALUES (?,?,?,?,?,'SELECCIONADO','Fixture seleccionado',1,'PENDIENTE'),(?,?,?,?,?,'POSPUESTO','Fixture pospuesto',NULL,'NO_SELECCIONADO')",run,selectedPk,selectedId,selectedEntry.name(),sha256(selectedText),run,postponedPk,postponedId,postponedEntry.name(),sha256(postponedText));

        var jobs=mock(GoogleDriveProcessingJobService.class);var store=mock(ExpedienteDocumentStore.class);var ai=mock(DocumentAiProvider.class);
        when(store.isCurrentSync(employee,folder,sync)).thenReturn(true);when(store.claimAnalysis(eq(employee),eq(folder),eq(sync),any())).thenReturn(true);
        when(store.loadSelectedForRetry(expedition,run)).thenReturn(List.of(result(selectedId,selectedEntry.name(),"Texto modificado seleccionado"),result(postponedId,postponedEntry.name(),postponedText)));
        when(store.isCurrentForAnalysis(eq(employee),eq(expedition),eq(sync),any(),any(),anyString())).thenReturn(true);
        when(jobs.matchesCurrentDriveEntry(eq(employee),eq(folder),eq(sync),anyString())).thenReturn(true);
        var tx=new TransactionTemplate(jpaSupport.transactionManager);var service=new ExpedienteAnalysisService(jpa,jobs,store,ai,mapper,mock(Modulo3Service.class),tx,new ExpedienteAnalysisErrorStore(jpa));
        try{
            service.retry(employee,run);awaitState(service,employee,run,"ERROR");
            String errorFile=jdbc.queryForObject("SELECT drive_file_id FROM expediente_analisis_error WHERE id_analisis=? ORDER BY fecha_error DESC,id_error DESC LIMIT 1",String.class,run);
            assertEquals(selectedId,errorFile,"the validation error must be attributed to the selected row that failed, not the last iterated postponed document");
            verify(ai,never()).analyzeStructured(anyString(),anyList(),any(DocumentAiProvider.AttemptObserver.class));
        }finally{service.stopAnalysisExecutor();}
    }

    @Test void selectionBatchesSplitTruncatedRepliesPersistAtomicallyAndRetryOnlyIncompleteBatches(){
        Integer unit=jdbc.queryForObject("INSERT INTO unidad_organizacional(nombre_unidad_org,tipo_nivel) VALUES ('DTI selection batches','Departamento') RETURNING id_unidad_org",Integer.class);
        String suffix=UUID.randomUUID().toString().substring(0,8),folder="selection-batches-"+suffix;Integer employee=jdbc.queryForObject("INSERT INTO funcionario(id_unidad_org,rut,primer_nombre,primer_apellido,correo_institucional,cargo,rol_sistema,vinculo_institucional,estado_operativo,fecha_ingreso) VALUES (?,?,'Batch','Fixture',?,'Analista','PersonalDTI','CONTRATA','Activo',CURRENT_DATE) RETURNING id_funcionario",Integer.class,unit,"SB"+suffix,suffix+"@gorearaucania.cl");
        var store=new ExpedienteDocumentStore(jpa,mapper);long expedition=store.registerFolder(employee,folder,"Selection batches fixture");UUID sync=UUID.randomUUID();store.beginSync(employee,folder,sync);
        List<ResultadoDocumento> documents=new java.util.ArrayList<>();List<String> ids=new java.util.ArrayList<>();
        for(int i=1;i<=20;i++){String id="batch-"+suffix+"-"+String.format("%02d",i),name="Documento "+i+".pdf",text="Contenido privado del documento "+i;ids.add(id);var entry=new DriveProcessingGateway.DriveEntry(id,name,"application/pdf",String.valueOf(text.length()),true,"2026-11-25T10:00:00Z",null,null,folder);store.markDiscovered(employee,folder,sync,entry);var result=new ResultadoDocumento(id,name,"application/pdf",entry.size(),"EXTRAIDO",text,1,List.of(new ReferenciaPagina(1,text)),false,null,null,null,null,1L,entry.modifiedTime(),null,null,"2026-11-25T10:00:01Z","2026-11-25T10:00:02Z");store.save(employee,folder,sync,result);documents.add(result);}
        store.finishSync(employee,folder,sync,true,false,ids);
        var jobs=mock(GoogleDriveProcessingJobService.class);when(jobs.status(employee,sync.toString())).thenReturn(new EstadoTrabajo(sync.toString(),"COMPLETADO",folder,"Selection batches fixture",20,20,0,100,true,false,false,false,"ok",Instant.now().toString()));when(jobs.analysisDocuments(employee,sync.toString())).thenReturn(List.copyOf(documents));when(jobs.matchesCurrentDriveEntry(eq(employee),eq(folder),eq(sync),anyString())).thenReturn(true);
        var selectionCalls=new java.util.concurrent.CopyOnWriteArrayList<List<String>>();var sequentialCalls=new java.util.concurrent.atomic.AtomicInteger();var failedBatchAttempts=new java.util.concurrent.atomic.AtomicInteger();
        DocumentAiProvider ai=new DocumentAiProvider(){
            public String providerId(){return "fixture";}public String modelId(){return "no-network";}public JsonNode analyze(String id,String name,String mime,String text){throw new AssertionError("structured fixture expected");}
            public JsonNode analyzeStructured(String system,List<ConversationMessage> messages,StructuredOutputContract contract,AttemptObserver observer){
                long sequence=observer.started(1,messages);
                try{
                    JsonNode response;
                    if(contract==StructuredOutputContract.SELECTION_CATALOG){String body=messages.getLast().content();String json=body.substring(body.indexOf('\n')+1);JsonNode catalog=mapper.readTree(json);List<String> batchIds=new java.util.ArrayList<>();for(JsonNode item:catalog)batchIds.add(item.path("driveFileId").asText());selectionCalls.add(List.copyOf(batchIds));
                        if(batchIds.size()>2&&batchIds.contains(ids.getFirst())){var truncated=new AnalysisErrorCatalog.ResponseTruncatedException(700);observer.failed(sequence,truncated,false);throw truncated;}
                        if(batchIds.contains(ids.get(5))&&failedBatchAttempts.incrementAndGet()<=2){var error=new IllegalStateException("fixture selection interruption");observer.failed(sequence,error,false);throw error;}
                        var rows=mapper.createArrayNode();for(String id:batchIds){var row=rows.addObject();row.put("driveFileId",id);row.put("clasificacion",id.equals(ids.get(1))?"POSPUESTO":"SELECCIONADO");row.put("motivo","Antecedente del proceso");}var output=mapper.createObjectNode();output.set("documentos",rows);response=output;
                    }else{sequentialCalls.incrementAndGet();response=emptyFolderResponse();}
                    observer.completed(sequence,response);return response;
                }catch(tools.jackson.core.JacksonException e){var error=new IllegalStateException("fixture JSON parse failed",e);observer.failed(sequence,error,false);throw error;}
            }
        };
        var tx=new TransactionTemplate(jpaSupport.transactionManager);var service=new ExpedienteAnalysisService(jpa,jobs,store,ai,mapper,mock(Modulo3Service.class),tx,new ExpedienteAnalysisErrorStore(jpa));
        try{
            var started=service.analyze(employee,sync.toString());awaitState(service,employee,started.analysisId(),"ERROR");
            assertEquals(4,jdbc.queryForObject("SELECT COUNT(*) FROM expediente_analisis_seleccion_lote WHERE id_analisis=? AND id_lote_padre IS NULL",Integer.class,started.analysisId()));
            assertEquals(4,jdbc.queryForObject("SELECT COUNT(*) FROM expediente_analisis_seleccion_lote WHERE id_analisis=? AND id_lote_padre IS NULL AND jsonb_array_length(documentos_drive_ids)=5",Integer.class,started.analysisId()));
            assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM expediente_analisis_seleccion_documento WHERE id_analisis=? AND drive_file_id IN (?,?)",Integer.class,started.analysisId(),ids.get(5),ids.get(6)),"a failed batch must not persist partial classifications");
            assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM expediente_analisis_error WHERE id_analisis=? AND etapa='SELECCION_INICIAL' AND codigo_error='AI_RESPONSE_TRUNCATED'",Integer.class,started.analysisId()),"truncation errors must retain the initial-selection stage");
            assertEquals("DIVIDIDO",jdbc.queryForObject("SELECT estado FROM expediente_analisis_seleccion_lote WHERE id_analisis=? AND numero_lote=1",String.class,started.analysisId()));
            assertEquals("ERROR",jdbc.queryForObject("SELECT estado FROM expediente_analisis_seleccion_lote WHERE id_analisis=? AND numero_lote=2",String.class,started.analysisId()));
            int requestsBeforeRetry=selectionCalls.size();assertTrue(requestsBeforeRetry>4,"the truncated first catalog batch must be subdivided");assertEquals(5,selectionCalls.getFirst().size());
            java.util.Set<String> pendingIds=store.loadPendingSelectionForRetry(expedition,started.analysisId()).stream().map(ResultadoDocumento::id).collect(java.util.stream.Collectors.toSet());
            assertEquals(java.util.Set.copyOf(ids.subList(5,20)),pendingIds,"only documents from pending or failed persisted batches may be loaded for selection retry");
            assertFalse(pendingIds.contains(ids.get(1)),"a postponed document from a completed batch must not be reclassified");
            String completedSnapshot=jdbc.queryForObject("SELECT string_agg(drive_file_id||':'||clasificacion||':'||sha256_extraccion,',' ORDER BY drive_file_id) FROM expediente_analisis_seleccion_documento WHERE id_analisis=?",String.class,started.analysisId());
            service.stopAnalysisExecutor();var resumed=new ExpedienteAnalysisService(jpa,jobs,store,ai,mapper,mock(Modulo3Service.class),tx,new ExpedienteAnalysisErrorStore(jpa));
            var retry=resumed.retry(employee,started.analysisId());awaitState(resumed,employee,retry.analysisId(),"ERROR");
            assertEquals(completedSnapshot,jdbc.queryForObject("SELECT string_agg(drive_file_id||':'||clasificacion||':'||sha256_extraccion,',' ORDER BY drive_file_id) FROM expediente_analisis_seleccion_documento WHERE id_analisis=?",String.class,started.analysisId()),"a failed retry must preserve classifications already committed by completed batches");
            assertEquals(5,jdbc.queryForObject("SELECT COUNT(*) FROM expediente_analisis_seleccion_documento WHERE id_analisis=?",Integer.class,started.analysisId()));
            int requestsAfterFirstRetry=selectionCalls.size();
            var retryAgain=resumed.retry(employee,started.analysisId());awaitState(resumed,employee,retryAgain.analysisId(),"COMPLETADO");
            assertTrue(selectionCalls.subList(requestsBeforeRetry,selectionCalls.size()).stream().noneMatch(batch->batch.stream().anyMatch(id->ids.subList(0,5).contains(id))),"completed initial batch and its subdivisions must not be sent again on repeated retries");
            assertTrue(selectionCalls.subList(requestsAfterFirstRetry,selectionCalls.size()).stream().noneMatch(batch->batch.stream().anyMatch(id->ids.subList(0,5).contains(id))),"the second retry must also leave completed batches untouched");
            assertEquals(20,jdbc.queryForObject("SELECT COUNT(*) FROM expediente_analisis_seleccion_documento WHERE id_analisis=?",Integer.class,started.analysisId()));
            assertEquals(20,jdbc.queryForObject("SELECT COUNT(DISTINCT drive_file_id) FROM expediente_analisis_seleccion_documento WHERE id_analisis=?",Integer.class,started.analysisId()));
            assertEquals(19,sequentialCalls.get(),"only selected documents must be analyzed one at a time; postponed documents stay out of sequential analysis");
            assertEquals("POSPUESTO",jdbc.queryForObject("SELECT clasificacion FROM expediente_analisis_seleccion_documento WHERE id_analisis=? AND drive_file_id=?",String.class,started.analysisId(),ids.get(1)));
            assertEquals(6,jdbc.queryForObject("SELECT COUNT(*) FROM expediente_analisis_seleccion_lote WHERE id_analisis=? AND estado='COMPLETADO'",Integer.class,started.analysisId()));
            assertEquals(3,jdbc.queryForObject("SELECT intentos FROM expediente_analisis_seleccion_lote WHERE id_analisis=? AND numero_lote=2",Integer.class,started.analysisId()));
            JsonNode manifest=resumed.catalogManifest(employee,started.analysisId());assertEquals(20,manifest.path("totales").path("clasificados").asInt());assertEquals(20,manifest.path("totales").path("extraccionUtilizable").asInt());assertTrue(manifest.path("lotes").size()>=8);
        }finally{service.stopAnalysisExecutor();}
    }

    @Test void changedExtractionInAnIncompleteSelectionBatchIsRejectedBeforeRetry(){
        Integer unit=jdbc.queryForObject("INSERT INTO unidad_organizacional(nombre_unidad_org,tipo_nivel) VALUES ('DTI changed selection source','Departamento') RETURNING id_unidad_org",Integer.class);
        String suffix=UUID.randomUUID().toString().substring(0,8),folder="changed-selection-"+suffix,file="pending-"+suffix,originalText="extracción original",changedText="extracción modificada";
        Integer employee=jdbc.queryForObject("INSERT INTO funcionario(id_unidad_org,rut,primer_nombre,primer_apellido,correo_institucional,cargo,rol_sistema,vinculo_institucional,estado_operativo,fecha_ingreso) VALUES (?,?,'Pending','Fixture',?,'Analista','PersonalDTI','CONTRATA','Activo',CURRENT_DATE) RETURNING id_funcionario",Integer.class,unit,"PC"+suffix,suffix+"@gorearaucania.cl");
        var store=new ExpedienteDocumentStore(jpa,mapper);long expedition=store.registerFolder(employee,folder,"Changed pending source fixture");UUID sync=UUID.randomUUID();store.beginSync(employee,folder,sync);
        var entry=new DriveProcessingGateway.DriveEntry(file,"Pending.pdf","text/plain",String.valueOf(originalText.length()),true,"2026-11-25T10:00:00Z",null,null,folder);store.markDiscovered(employee,folder,sync,entry);
        var extracted=new ResultadoDocumento(file,"Pending.pdf","text/plain",String.valueOf(originalText.length()),"EXTRAIDO",originalText,1,List.of(new ReferenciaPagina(1,originalText)),false,null,null,null,null,1L,entry.modifiedTime(),null,null,"2026-11-25T10:00:01Z","2026-11-25T10:00:02Z");store.save(employee,folder,sync,extracted);store.finishSync(employee,folder,sync,true,false,List.of(file));
        Long document=jdbc.queryForObject("SELECT id_documento FROM expediente_documento WHERE id_expediente=? AND drive_file_id=?",Long.class,expedition,file);UUID run=UUID.randomUUID();
        jdbc.update("INSERT INTO expediente_analisis(id_analisis,id_expediente,id_funcionario,proveedor_ia,modelo_ia,estado,intentos) VALUES (?,?,?,'fixture','no-network','ERROR',1)",run,expedition,employee);
        jdbc.update("INSERT INTO expediente_analisis_catalogo_documento(id_analisis,drive_file_id,id_documento,nombre_documento,estado_extraccion,version_extraccion,sha256_extraccion,enviado_a_groq,estado_catalogo) VALUES (?,?,?,?,'EXTRAIDO',1,?,TRUE,'ERROR')",run,file,document,"Pending.pdf",sha256(originalText));
        jdbc.update("INSERT INTO expediente_analisis_seleccion_lote(id_lote,id_analisis,numero_lote,documentos_drive_ids,estado) VALUES (?,?,1,CAST(? AS jsonb),'ERROR')",UUID.randomUUID(),run,mapper.valueToTree(List.of(file)).toString());
        jdbc.update("UPDATE expediente_documento SET sha256_contenido=?,texto_extraido=? WHERE id_documento=?",sha256(changedText),changedText,document);
        var conflict=assertThrows(org.springframework.web.server.ResponseStatusException.class,()->store.loadPendingSelectionForRetry(expedition,run));
        assertEquals(409,conflict.getStatusCode().value());assertTrue(conflict.getReason().contains(file));assertTrue(conflict.getReason().contains("hash"));
    }

    @Test void v26PersistsAppendOnlyErrorHistoryAcrossAnalysisAttempts(){
        assertTrue(jdbc.queryForObject("SELECT to_regclass('public.expediente_analisis_error') IS NOT NULL",Boolean.class));
        Integer unit=jdbc.queryForObject("INSERT INTO unidad_organizacional(nombre_unidad_org,tipo_nivel) VALUES ('DTI error history fixture','Departamento') RETURNING id_unidad_org",Integer.class);
        String suffix=UUID.randomUUID().toString().substring(0,8);
        Integer employee=jdbc.queryForObject("INSERT INTO funcionario(id_unidad_org,rut,primer_nombre,primer_apellido,correo_institucional,cargo,rol_sistema,vinculo_institucional,estado_operativo,fecha_ingreso) VALUES (?,?,'Error','History',?,'Analista','PersonalDTI','CONTRATA','Activo',CURRENT_DATE) RETURNING id_funcionario",Integer.class,unit,"EH"+suffix,suffix+"@gorearaucania.cl");
        Long expedition=jdbc.queryForObject("INSERT INTO expediente_licitacion(drive_folder_id,url_expediente,nombre,id_funcionario_registro) VALUES (?,?, 'Error fixture',?) RETURNING id_expediente",Long.class,"errors-"+suffix,"https://drive.google.com/drive/folders/errors-"+suffix,employee);
        UUID run=UUID.randomUUID();jdbc.update("INSERT INTO expediente_analisis(id_analisis,id_expediente,id_funcionario,proveedor_ia,modelo_ia,estado,intentos) VALUES (?,?,?,'groq','fixture','ERROR',1)",run,expedition,employee);
        var store=new ExpedienteAnalysisErrorStore(jpa);
        var first=AnalysisErrorCatalog.classify(AnalysisErrorCatalog.Stage.SOLICITUD_PROVEEDOR,new java.net.SocketTimeoutException("read timed out"));
        var second=AnalysisErrorCatalog.classify(AnalysisErrorCatalog.Stage.VALIDACION_RESPUESTA,new IllegalArgumentException("invalid structured response"));
        var unauthorized=org.springframework.web.client.HttpClientErrorException.create(org.springframework.http.HttpStatus.UNAUTHORIZED,"unauthorized",
                org.springframework.http.HttpHeaders.EMPTY,"{\"error\":{\"message\":\"Invalid API key\"}}".getBytes(java.nio.charset.StandardCharsets.UTF_8),java.nio.charset.StandardCharsets.UTF_8);
        var third=AnalysisErrorCatalog.classify(AnalysisErrorCatalog.Stage.SOLICITUD_PROVEEDOR,unauthorized);
        store.append(new ExpedienteAnalysisErrorStore.ErrorEvent(run,null,null,null,first,1,2,3,Instant.parse("2026-11-27T12:00:00Z")));
        jdbc.update("UPDATE expediente_analisis SET estado='COMPLETADO',intentos=2 WHERE id_analisis=?",run);
        store.append(new ExpedienteAnalysisErrorStore.ErrorEvent(run,null,null,null,second,2,null,null,Instant.parse("2026-11-27T12:05:00Z")));
        store.append(new ExpedienteAnalysisErrorStore.ErrorEvent(run,null,null,null,third,2,1,4,Instant.parse("2026-11-27T12:06:00Z")));
        var events=store.list(employee,run);
        assertEquals(3,events.size());assertEquals(1,events.get(0).analysisAttempt());assertEquals(2,events.get(0).providerAttempt());
        assertEquals(2,events.get(1).analysisAttempt());assertEquals("AI_PROVIDER_TIMEOUT",events.get(0).code());
        assertEquals("AI_RESPONSE_INVALID",events.get(1).code());assertEquals("AI_PROVIDER_AUTH_FAILED",events.get(2).code());
        assertEquals(401,events.get(2).httpStatus());assertEquals(Instant.parse("2026-11-27T12:06:00Z"),events.get(2).occurredAt());
        assertEquals(3,store.count(run));
        assertEquals(0,store.list(employee+1,run).size(),"the error endpoint must not expose another employee's analysis");
    }

    @Test void jsonbRoundTripPreservesAlternativeAndCrossDocumentEvidence(){
        Integer unit=jdbc.queryForObject("INSERT INTO unidad_organizacional(nombre_unidad_org,tipo_nivel) VALUES ('DTI JSONB test','Departamento') RETURNING id_unidad_org",Integer.class);
        String suffix=UUID.randomUUID().toString().substring(0,8);
        Integer employee=jdbc.queryForObject("INSERT INTO funcionario(id_unidad_org,rut,primer_nombre,primer_apellido,correo_institucional,cargo,rol_sistema,vinculo_institucional,estado_operativo,fecha_ingreso) VALUES (?,?,'JSON','Fixture',?,'Analista','PersonalDTI','CONTRATA','Activo',CURRENT_DATE) RETURNING id_funcionario",Integer.class,unit,"JX"+suffix,suffix+"@gorearaucania.cl");
        Long expedition=jdbc.queryForObject("INSERT INTO expediente_licitacion(drive_folder_id,url_expediente,nombre,id_funcionario_registro) VALUES (?,?, 'JSONB fixture',?) RETURNING id_expediente",Long.class,"jsonb-"+suffix,"https://drive.google.com/drive/folders/jsonb-"+suffix,employee);
        UUID run=UUID.randomUUID();jdbc.update("INSERT INTO expediente_analisis(id_analisis,id_expediente,id_funcionario,proveedor_ia,modelo_ia,estado) VALUES (?,?,?,'fixture','fixture','COMPLETADO')",run,expedition,employee);
        JsonNode expected=mapper.readTree("""
                {"tipo":"LICITACION","sourceFileId":"fixture-file","campos":{"nombreLicitacion":{"estado":"IDENTIFICADO","alternativas":[{"valor":"Servicio X","evidencias":[{"tipo":"EXPLICITA","driveFileId":"fixture-file","nombreDocumento":"Bases.pdf","pagina":1,"ubicacion":"Objeto","fragmento":"Servicio X"},{"tipo":"INFERIDA","driveFileId":"fixture-annex","nombreDocumento":"Anexo.pdf","pagina":null,"ubicacion":null,"fragmento":"Servicio X"}]}]}}}
                """);
        UUID proposal=UUID.randomUUID();jdbc.update("INSERT INTO expediente_propuesta(id_propuesta,id_analisis,tipo,datos,estado_revision) VALUES (?,?,'LICITACION',CAST(? AS jsonb),'PENDIENTE')",proposal,run,expected.toString());
        JsonNode recovered=jdbc.queryForObject("SELECT datos FROM expediente_propuesta WHERE id_propuesta=?",(rs,n)->mapper.readTree(rs.getString(1)),proposal);
        assertEquals(expected,recovered);
        assertEquals(2,recovered.path("campos").path("nombreLicitacion").path("alternativas").get(0).path("evidencias").size());
        jdbc.update("INSERT INTO expediente_analisis_contexto(id_analisis,estado,contexto,hashes_documentos_procesados,interacciones,documentos_procesados) VALUES (?,'VALIDADO',CAST(? AS jsonb),CAST(? AS jsonb),1,1)",run,expected.toString(),"{\"fixture-file\":\"sha256-fixture\"}");
        jdbc.update("INSERT INTO expediente_analisis_interaccion(id_analisis,secuencia,estado,metadatos_entrada,respuesta,tokens_entrada_estimados,hash_entrada,fecha_fin) VALUES (?,1,'VALIDADA','{}'::jsonb,CAST(? AS jsonb),42,'fixture-hash',NOW())",run,expected.toString());
        assertEquals("sha256-fixture",jdbc.queryForObject("SELECT hashes_documentos_procesados->>'fixture-file' FROM expediente_analisis_contexto WHERE id_analisis=?",String.class,run));
    }

    @Test void conversationCheckpointResumesRemainingLongDocumentPartsAfterServiceRecreation(){
        Integer unit=jdbc.queryForObject("INSERT INTO unidad_organizacional(nombre_unidad_org,tipo_nivel) VALUES ('DTI resume fixture','Departamento') RETURNING id_unidad_org",Integer.class);
        String suffix=UUID.randomUUID().toString().substring(0,8);
        Integer employee=jdbc.queryForObject("INSERT INTO funcionario(id_unidad_org,rut,primer_nombre,primer_apellido,correo_institucional,cargo,rol_sistema,vinculo_institucional,estado_operativo,fecha_ingreso) VALUES (?,?,'Re','Resume',?,'Analista','PersonalDTI','CONTRATA','Activo',CURRENT_DATE) RETURNING id_funcionario",Integer.class,unit,"RR"+suffix,suffix+"@gorearaucania.cl");
        UUID sync=UUID.randomUUID();String folder="resume-"+suffix;String text="A".repeat(175000)+"B".repeat(5000);
        Long expedition=jdbc.queryForObject("INSERT INTO expediente_licitacion(drive_folder_id,url_expediente,nombre,id_funcionario_registro,id_sincronizacion_actual,sincronizacion_completa) VALUES (?,?, 'Resume fixture',?,?,TRUE) RETURNING id_expediente",Long.class,folder,"https://drive.google.com/drive/folders/"+folder,employee,sync);
        Long document=insertDocument(expedition,"resume-file","Long.pdf",text);activateDocument(document,sync,folder);jdbc.update("UPDATE expediente_documento SET sha256_analizado=NULL,fecha_analisis_ia=NULL WHERE id_documento=?",document);
        ResultadoDocumento extracted=result("resume-file","Long.pdf",text);
        var jobs=mock(GoogleDriveProcessingJobService.class);var store=mock(ExpedienteDocumentStore.class);
        when(jobs.status(employee,sync.toString())).thenReturn(new EstadoTrabajo(sync.toString(),"COMPLETADO",folder,"Resume fixture",1,1,0,100,true,false,false,false,"ok",Instant.now().toString()));
        when(jobs.analysisDocuments(employee,sync.toString())).thenReturn(List.of(extracted));when(jobs.matchesCurrentDriveEntry(employee,folder,sync,"resume-file")).thenReturn(true);
        when(store.isCurrentSync(employee,folder,sync)).thenReturn(true);when(store.claimAnalysis(eq(employee),eq(folder),eq(sync),any())).thenReturn(true);
        when(store.isCurrentForAnalysis(eq(employee),eq(expedition),eq(sync),any(),any(),anyString())).thenReturn(true);
        when(store.loadSelectedForRetry(eq(expedition),any())).thenReturn(List.of(extracted));
        var providerCalls=new java.util.concurrent.atomic.AtomicInteger();var inputs=new java.util.concurrent.CopyOnWriteArrayList<String>();
        var provider=new DocumentAiProvider(){
            public String providerId(){return "fixture";}public String modelId(){return "fake";}public JsonNode analyze(String id,String name,String mime,String content){throw new AssertionError("folder conversation expected");}
            public JsonNode analyzeStructured(String systemPrompt,List<ConversationMessage> messages,StructuredOutputContract contract,AttemptObserver observer){
                if(contract==StructuredOutputContract.FOLDER_INCREMENTAL)return analyzeConversation(messages,observer);
                return analyzeStructured(systemPrompt,messages,observer);
            }
            public JsonNode analyzeStructured(String systemPrompt,List<ConversationMessage> messages,AttemptObserver observer){
                long sequence=observer.started(1,messages);
                if(systemPrompt.contains("Clasifica de manera conservadora")){
                    try {String content=messages.getLast().content();int split=content.indexOf('\n');JsonNode catalog=mapper.readTree(content.substring(split+1));var rows=mapper.createArrayNode();
                        for(JsonNode item:catalog){var row=rows.addObject();row.put("driveFileId",item.path("driveFileId").asText());row.put("clasificacion","SELECCIONADO");row.put("motivo","Documento de fixture elegido");}
                        var response=mapper.createObjectNode();response.set("documentos",rows);observer.completed(sequence,response);return response;
                    } catch(Exception e){observer.failed(sequence,new IllegalStateException(e),false);throw new IllegalStateException(e);}
                }
                JsonNode response=emptyFolderResponse();observer.completed(sequence,response);return response;
            }
            public JsonNode analyzeConversation(List<ConversationMessage> messages){inputs.add(messages.stream().map(ConversationMessage::content).reduce("",String::concat));if(providerCalls.incrementAndGet()==2)throw org.springframework.web.client.HttpClientErrorException.create(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS,"rate limited",org.springframework.http.HttpHeaders.EMPTY,"{\"error\":{\"message\":\"Input tokens per minute (ITPM): Limit 7000, Used 6800, Requested 600.\"}}".getBytes(java.nio.charset.StandardCharsets.UTF_8),java.nio.charset.StandardCharsets.UTF_8);return emptyFolderResponse();}
        };
        var transaction=new TransactionTemplate(jpaSupport.transactionManager);
        var service=new ExpedienteAnalysisService(jpa,jobs,store,provider,mapper,mock(Modulo3Service.class),transaction,new ExpedienteAnalysisErrorStore(jpa));
        try {
            var started=service.analyze(employee,sync.toString());awaitState(service,employee,started.analysisId(),"ERROR");service.stopAnalysisExecutor();
            assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM expediente_analisis_interaccion WHERE id_analisis=? AND estado='VALIDADA'",Integer.class,started.analysisId()));
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM expediente_analisis_interaccion WHERE id_analisis=? AND estado='ERROR'",Integer.class,started.analysisId()));
            assertEquals("TooManyRequests",jdbc.queryForObject("SELECT metadatos_entrada->>'tipoError' FROM expediente_analisis_interaccion WHERE id_analisis=? AND estado='ERROR'",String.class,started.analysisId()));
            assertEquals(429,jdbc.queryForObject("SELECT (metadatos_entrada->>'codigoHttp')::integer FROM expediente_analisis_interaccion WHERE id_analisis=? AND estado='ERROR'",Integer.class,started.analysisId()));
            assertEquals("AI_PROVIDER_RATE_LIMIT",jdbc.queryForObject("SELECT codigo_error FROM expediente_analisis_error WHERE id_analisis=? ORDER BY id_error DESC LIMIT 1",String.class,started.analysisId()));
            assertEquals(1,jdbc.queryForObject("SELECT jsonb_array_length(metadatos_entrada->'partes') FROM expediente_analisis_interaccion WHERE id_analisis=? AND estado='ERROR'",Integer.class,started.analysisId()));
            var resumed=new ExpedienteAnalysisService(jpa,jobs,store,provider,mapper,mock(Modulo3Service.class),transaction,new ExpedienteAnalysisErrorStore(jpa));
            var retry=resumed.retry(employee,started.analysisId());awaitState(resumed,employee,retry.analysisId(),"COMPLETADO");
            assertTrue(providerCalls.get()>3,"the long fixture must span several sequential parts");assertEquals(providerCalls.get(),inputs.size());
            var completedRange=java.util.regex.Pattern.compile("offsets=(\\d+)-(\\d+)").matcher(inputs.get(0));var resumedRange=java.util.regex.Pattern.compile("offsets=(\\d+)-(\\d+)").matcher(inputs.get(2));
            assertTrue(completedRange.find());assertTrue(resumedRange.find());assertTrue(Integer.parseInt(resumedRange.group(1))>=Integer.parseInt(completedRange.group(2)),"resume must start after the successfully checkpointed source range");
            assertTrue(inputs.get(2).length()<40000,"retry must submit only the remaining part and compact state");
            String firstPartMarker=inputs.getFirst().substring(inputs.getFirst().indexOf("[DOCUMENTO"),inputs.getFirst().indexOf(']',inputs.getFirst().indexOf("[DOCUMENTO"))+1);
            assertTrue(inputs.subList(2,inputs.size()).stream().noneMatch(input->input.contains(firstPartMarker)),"already checkpointed parts must not be sent again");
            assertEquals(providerCalls.get(),jdbc.queryForObject("SELECT COUNT(*) FROM expediente_analisis_interaccion WHERE id_analisis=? AND estado='VALIDADA'",Integer.class,started.analysisId()));
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM expediente_analisis_interaccion WHERE id_analisis=? AND estado='ERROR'",Integer.class,started.analysisId()),"a recovered run must preserve the historical failed attempt");
            assertEquals(providerCalls.get()-1,jdbc.queryForObject("SELECT interacciones FROM expediente_analisis_contexto WHERE id_analisis=?",Integer.class,started.analysisId()));
        } finally {service.stopAnalysisExecutor();}
    }

    private static JsonNode emptyFolderResponse(){try{return mapper.readTree("{\"licitacion\":null,\"contratos\":[]}");}catch(Exception e){throw new IllegalStateException(e);}}
    private static void awaitState(ExpedienteAnalysisService service,Integer employee,UUID run,String expected){long deadline=System.currentTimeMillis()+60000;String state;do{try{Thread.sleep(25);}catch(InterruptedException e){Thread.currentThread().interrupt();fail(e);}state=service.status(employee,run).estado();}while("EN_PROCESO".equals(state)&&System.currentTimeMillis()<deadline);assertEquals(expected,state);}

    @BeforeAll static void migrateAndConnect(){
        String url=System.getenv("RFCON_TEST_JDBC_URL");
        if(url==null||!url.matches("jdbc:postgresql:.*"))throw new IllegalStateException("RFCON_TEST_JDBC_URL must point to a disposable PostgreSQL test database");
        String user=System.getenv().getOrDefault("RFCON_TEST_DB_USER","postgres"),password=System.getenv().getOrDefault("RFCON_TEST_DB_PASSWORD","");
        var ds=new DriverManagerDataSource(url,user,password);dataSource=ds;var probe=new JdbcTemplate(ds);
        String database=probe.queryForObject("SELECT current_database()",String.class);
        String version=probe.queryForObject("SHOW server_version",String.class);
        if(database==null||!database.toLowerCase().matches(".*(test|integration|disposable|prueba).*"))throw new IllegalStateException("Refusing destructive migration: database name must identify a disposable test database");
        if(version==null||!version.startsWith("18.6"))throw new IllegalStateException("RF-CON integration tests require PostgreSQL 18.6");
        Flyway.configure().dataSource(ds).locations("classpath:db/migration").load().migrate();jdbc=probe;jpaSupport=Modulo3JpaIntegrationSupport.open(ds);jpa=jpaSupport.queries;
    }

    @Test void v23TracksUnproposedDocumentsAndManualReassociationSurvivesServiceRecreationAndReanalysis(){
        assertEquals("18.6",jdbc.queryForObject("SHOW server_version",String.class).substring(0,4));
        assertEquals(61,jdbc.queryForObject("SELECT COUNT(*) FROM flyway_schema_history WHERE success=TRUE AND version IS NOT NULL",Integer.class));
        Integer employee=jdbc.queryForObject("INSERT INTO unidad_organizacional(nombre_unidad_org,tipo_nivel) VALUES ('DTI integración','Departamento') RETURNING id_unidad_org",Integer.class);
        String suffix=UUID.randomUUID().toString().substring(0,8);
        Integer employeeId=jdbc.queryForObject("INSERT INTO funcionario(id_unidad_org,rut,primer_nombre,primer_apellido,correo_institucional,cargo,rol_sistema,vinculo_institucional,estado_operativo,fecha_ingreso) VALUES (?,?,'Ana','Prueba',?,'Analista','PersonalDTI','CONTRATA','Activo',CURRENT_DATE) RETURNING id_funcionario",Integer.class,employee,"IT"+suffix,suffix+"@gorearaucania.cl");
        UUID currentSync=UUID.randomUUID();
        Long expedition=jdbc.queryForObject("INSERT INTO expediente_licitacion(drive_folder_id,url_expediente,nombre,id_funcionario_registro,id_sincronizacion_actual,sincronizacion_completa) VALUES ('folder-it','https://drive.google.com/drive/folders/folder-it','Expediente integración',?,?,TRUE) RETURNING id_expediente",Long.class,employeeId,currentSync);
        UUID previousRun=UUID.randomUUID();jdbc.update("INSERT INTO expediente_analisis(id_analisis,id_expediente,id_funcionario,proveedor_ia,modelo_ia,estado) VALUES (?,?,?,'integration','fake','COMPLETADO')",previousRun,expedition,employeeId);
        Long target=jdbc.queryForObject("INSERT INTO expediente_proceso(id_expediente,clave_proceso,tipo_proceso,nombre,estado_identificacion,evidencia_identificacion) VALUES (?,'LIC:9911','LICITACION','Servicio de prueba','IDENTIFICADO','{}'::jsonb) RETURNING id_proceso",Long.class,expedition);
        Long sourceDoc=insertDocument(expedition,"drive-source","Bases.pdf","Bases de la licitación número 991-1");
        Long noProposalDoc=insertDocument(expedition,"drive-no-proposal","Anexo.pdf","Antecedente complementario sin campos extraídos");
        activateDocument(sourceDoc,currentSync,"folder-it");activateDocument(noProposalDoc,currentSync,"folder-it");
        jdbc.update("INSERT INTO expediente_analisis_documento(id_analisis,id_documento,estado) VALUES (?,?, 'EXTRAIDO'),(?,?, 'EXTRAIDO')",previousRun,sourceDoc,previousRun,noProposalDoc);
        jdbc.update("INSERT INTO expediente_proceso_documento(id_analisis,id_proceso,id_documento,estado_relacion,evidencia,resultado_analisis) VALUES (?,NULL,?,'PENDIENTE_ASOCIACION','{\"motivo\":\"sin propuesta\"}'::jsonb,'SIN_PROPUESTA')",previousRun,noProposalDoc);
        jdbc.update("INSERT INTO expediente_propuesta(id_propuesta,id_analisis,tipo,datos,estado_revision) VALUES (?,?,'LICITACION',CAST(? AS jsonb),'PENDIENTE')",UUID.randomUUID(),previousRun,sourceData("drive-source","Bases.pdf","Bases de la licitación número 991-1"));
        UUID previousProposal=UUID.randomUUID();jdbc.update("INSERT INTO expediente_propuesta(id_propuesta,id_analisis,tipo,datos,datos_revision,estado_revision,id_proceso,es_consolidada) VALUES (?,?,'LICITACION',CAST(? AS jsonb),CAST(? AS jsonb),'CORREGIDA',?,TRUE)",previousProposal,previousRun,"{\"tipo\":\"LICITACION\",\"campos\":{},\"notaIA\":\"respuesta original\"}","{\"decisionFuncionario\":\"monto corregido\"}",target);

        var jobs=mock(GoogleDriveProcessingJobService.class);var store=mock(ExpedienteDocumentStore.class);var ai=mock(DocumentAiProvider.class);when(ai.providerId()).thenReturn("integration");when(ai.modelId()).thenReturn("fake");
        when(ai.analyzeStructured(anyString(),anyList(),any(DocumentAiProvider.AttemptObserver.class))).thenAnswer(invocation->{
            String system=invocation.getArgument(0);List<DocumentAiProvider.ConversationMessage> messages=invocation.getArgument(1);DocumentAiProvider.AttemptObserver observer=invocation.getArgument(2);long seq=observer.started(1,messages);
            if(system.contains("Clasifica de manera conservadora")){var rows=mapper.createArrayNode();for(JsonNode item:mapper.readTree(messages.getLast().content().split("\\n",2)[1])){var row=rows.addObject();row.put("driveFileId",item.path("driveFileId").asText());row.put("clasificacion","SELECCIONADO");row.put("motivo","Fixture relevante para el expediente");}var response=mapper.createObjectNode();response.set("documentos",rows);observer.completed(seq,response);return response;}
            JsonNode response=system.equals(GroqDocumentAiProvider.CONSOLIDATION_SYSTEM)?consolidatedLicenseResponse():emptyFolderResponse();observer.completed(seq,response);return response;
        });
        when(ai.analyzeStructured(anyString(),anyList(),any(DocumentAiProvider.StructuredOutputContract.class),any(DocumentAiProvider.AttemptObserver.class))).thenAnswer(invocation->
                ai.analyzeStructured(invocation.getArgument(0),invocation.getArgument(1),invocation.getArgument(3)));
        when(store.isCurrentSync(employeeId,"folder-it",currentSync)).thenReturn(true);when(store.claimAnalysis(eq(employeeId),eq("folder-it"),eq(currentSync),any())).thenReturn(true);when(store.isCurrentForAnalysis(eq(employeeId),eq(expedition),eq(currentSync),any(),any(),anyString())).thenReturn(true);
        var docs=List.of(result("drive-source","Bases.pdf","Bases de la licitación número 991-1"),result("drive-no-proposal","Anexo.pdf","Antecedente complementario sin campos extraídos"));
        when(jobs.status(employeeId,currentSync.toString())).thenReturn(new EstadoTrabajo(currentSync.toString(),"COMPLETADO","folder-it","Expediente integración",2,2,0,100,true,false,false,false,"ok",Instant.now().toString()));
        when(jobs.analysisDocuments(employeeId,currentSync.toString())).thenReturn(docs);when(jobs.matchesCurrentDriveEntry(employeeId,"folder-it",currentSync,"drive-source")).thenReturn(true);when(jobs.matchesCurrentDriveEntry(employeeId,"folder-it",currentSync,"drive-no-proposal")).thenReturn(true);
        var transaction=new TransactionTemplate(jpaSupport.transactionManager);var service=new ExpedienteAnalysisService(jpa,jobs,store,ai,mapper,mock(Modulo3Service.class),transaction,new ExpedienteAnalysisErrorStore(jpa));
        try {
            UUID failedRun=UUID.randomUUID();
            jdbc.update("INSERT INTO expediente_analisis(id_analisis,id_expediente,id_funcionario,proveedor_ia,modelo_ia,estado) VALUES (?,?,?,'integration','fake','ERROR')",failedRun,expedition,employeeId);
            jdbc.update("INSERT INTO expediente_analisis_documento(id_analisis,id_documento,estado) VALUES (?,?, 'EXTRAIDO'),(?,?, 'EXTRAIDO')",failedRun,sourceDoc,failedRun,noProposalDoc);
            var failedRunDocuments=service.analysisDocuments(employeeId,failedRun);
            for(JsonNode row:failedRunDocuments){
                assertEquals("ANALISIS_NO_FINALIZADO",row.path("estadoAsociacion").asText());
                assertEquals("ANALISIS_GLOBAL_ERROR",row.path("resultadoAnalisis").asText());
            }
            var firstView=service.analysisDocuments(employeeId,previousRun);
            assertEquals(2,firstView.size());
            var noProposal=byFile(firstView,"drive-no-proposal");assertEquals("PENDIENTE_ASOCIACION",noProposal.path("estadoAsociacion").asText());assertEquals("SIN_PROPUESTA",noProposal.path("resultadoAnalisis").asText());

            service.associate(employeeId,expedition,"drive-no-proposal",target);
            service.associate(employeeId,expedition,"drive-no-proposal",target);
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM expediente_asociacion_manual WHERE id_expediente=? AND drive_file_id='drive-no-proposal'",Integer.class,expedition));
            var recreated=new ExpedienteAnalysisService(jpa,jobs,store,ai,mapper,mock(Modulo3Service.class),transaction,new ExpedienteAnalysisErrorStore(jpa));
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM expediente_asociacion_manual WHERE id_expediente=? AND drive_file_id='drive-no-proposal' AND id_proceso_destino=?",Integer.class,expedition,target));

            var started=recreated.analyze(employeeId,currentSync.toString());
            long deadline=System.currentTimeMillis()+10000;String state;
            do {Thread.sleep(25);state=recreated.status(employeeId,started.analysisId()).estado();} while("EN_PROCESO".equals(state)&&System.currentTimeMillis()<deadline);
            assertEquals("SIN_CAMBIOS",state,"mensaje_error="+jdbc.queryForObject("SELECT mensaje_error FROM expediente_analisis WHERE id_analisis=?",String.class,started.analysisId()));
            verify(ai,never()).analyze(anyString(),anyString(),anyString(),anyString());

            List<JsonNode> current=recreated.proposals(employeeId,started.analysisId());assertEquals(1,current.size());
            JsonNode proposal=current.getFirst();assertEquals(target,proposal.path("datos").path("idProceso").asLong());
            assertEquals("CORREGIDA",jdbc.queryForObject("SELECT estado_revision FROM expediente_propuesta WHERE id_propuesta=?",String.class,previousProposal));
            assertEquals("monto corregido",jdbc.queryForObject("SELECT datos_revision->>'decisionFuncionario' FROM expediente_propuesta WHERE id_propuesta=?",String.class,previousProposal));
            assertEquals("respuesta original",jdbc.queryForObject("SELECT datos->>'notaIA' FROM expediente_propuesta WHERE id_propuesta=?",String.class,previousProposal));
            assertNull(jdbc.queryForObject("SELECT datos->>'decisionFuncionario' FROM expediente_propuesta WHERE id_propuesta=?",String.class,previousProposal));
            assertTrue(proposal.path("datos").path("campos").path("numeroLicitacionId").path("alternativas").get(0).path("evidencias").get(0).path("fragmento").asText().contains("991-1"));
            assertTrue(proposal.path("datos").path("documentosRelacionados").toString().contains("drive-no-proposal"));
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM expediente_propuesta WHERE id_analisis=? AND es_consolidada=TRUE AND id_proceso=?",Integer.class,started.analysisId(),target));
            assertThrows(org.springframework.dao.DataIntegrityViolationException.class,()->jdbc.update("INSERT INTO expediente_propuesta(id_propuesta,id_analisis,tipo,datos,id_proceso,es_consolidada) VALUES (?,?,'LICITACION','{}'::jsonb,?,TRUE)",UUID.randomUUID(),started.analysisId(),target));
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM expediente_proceso_documento WHERE id_analisis=? AND id_documento=? AND id_proceso=? AND estado_relacion='ASOCIACION_MANUAL' AND resultado_analisis='SIN_PROPUESTA'",Integer.class,started.analysisId(),noProposalDoc,target));
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM expediente_proceso_documento WHERE id_analisis=? AND id_documento=? AND id_proceso IS NULL",Integer.class,previousRun,noProposalDoc));
            assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM pg_constraint WHERE connamespace='public'::regnamespace AND NOT convalidated",Integer.class));
        } catch(InterruptedException e){Thread.currentThread().interrupt();fail(e);} finally {service.stopAnalysisExecutor();}
    }

    @Test void v23PreservesPreexistingV19AnalysesAndProposalsWhenAppliedAfterV20(){
        String url=System.getenv("RFCON_TEST_V19_JDBC_URL");org.junit.jupiter.api.Assumptions.assumeTrue("true".equals(System.getenv("RFCON_TEST_V19_DB_DISPOSABLE"))&&url!=null&&!url.isBlank(),"Set RFCON_TEST_V19_DB_DISPOSABLE=true and a disposable RFCON_TEST_V19_JDBC_URL");
        String user=System.getenv().getOrDefault("RFCON_TEST_DB_USER","postgres"),password=System.getenv().getOrDefault("RFCON_TEST_DB_PASSWORD","");
        var ds=new DriverManagerDataSource(url,user,password);var db=new JdbcTemplate(ds);
        String dbName=db.queryForObject("SELECT current_database()",String.class),version=db.queryForObject("SHOW server_version",String.class);
        org.junit.jupiter.api.Assumptions.assumeTrue(dbName!=null&&dbName.toLowerCase().matches(".*(test|integration|disposable|prueba).*")&&version!=null&&version.startsWith("18.6"),"Second database must be disposable and PostgreSQL 18.6");
        Flyway base=Flyway.configure().dataSource(ds).locations("classpath:db/migration").target(org.flywaydb.core.api.MigrationVersion.fromVersion("19")).load();base.migrate();
        Integer unit=db.queryForObject("INSERT INTO unidad_organizacional(nombre_unidad_org,tipo_nivel) VALUES ('DTI previo V19','Departamento') RETURNING id_unidad_org",Integer.class);
        String suffix=UUID.randomUUID().toString().substring(0,8);
        Integer emp=db.queryForObject("INSERT INTO funcionario(id_unidad_org,rut,primer_nombre,primer_apellido,correo_institucional,cargo,rol_sistema,vinculo_institucional,estado_operativo,fecha_ingreso) VALUES (?,?,'Eva','Previo',?,'Analista','PersonalDTI','CONTRATA','Activo',CURRENT_DATE) RETURNING id_funcionario",Integer.class,unit,suffix,"previo-"+suffix+"@gorearaucania.cl");
        Long expedition=db.queryForObject("INSERT INTO expediente_licitacion(drive_folder_id,url_expediente,nombre,id_funcionario_registro) VALUES (?,?, 'Expediente anterior',?) RETURNING id_expediente",Long.class,"v19-"+suffix,"https://drive.google.com/drive/folders/v19-"+suffix,emp);
        UUID run=UUID.randomUUID();db.update("INSERT INTO expediente_analisis(id_analisis,id_expediente,id_funcionario,proveedor_ia,modelo_ia,estado) VALUES (?,?,?,'old','old','COMPLETADO')",run,expedition,emp);
        Long doc=db.queryForObject("INSERT INTO expediente_documento(id_expediente,drive_file_id,nombre,estado) VALUES (?,?,'Anterior.pdf','EXTRAIDO') RETURNING id_documento",Long.class,expedition,"file-"+suffix);
        db.update("INSERT INTO expediente_analisis_documento(id_analisis,id_documento,estado) VALUES (?,?,'EXTRAIDO')",run,doc);
        UUID proposal=UUID.randomUUID();db.update("INSERT INTO expediente_propuesta(id_propuesta,id_analisis,tipo,datos,estado_revision) VALUES (?,?,'LICITACION','{\"campos\":{}}'::jsonb,'CORREGIDA')",proposal,run);
        Flyway v20=Flyway.configure().dataSource(ds).locations("classpath:db/migration").target(org.flywaydb.core.api.MigrationVersion.fromVersion("20")).load();v20.migrate();
        Long process=db.queryForObject("INSERT INTO expediente_proceso(id_expediente,clave_proceso,tipo_proceso,nombre,estado_identificacion,evidencia_identificacion) VALUES (?,'LIC:V19','LICITACION','Proceso previo','IDENTIFICADO','{}'::jsonb) RETURNING id_proceso",Long.class,expedition);
        db.update("INSERT INTO expediente_proceso_documento(id_analisis,id_proceso,id_documento,estado_relacion,evidencia) VALUES (?,?,?,'EVIDENCIA','{}'::jsonb)",run,process,doc);
        Flyway.configure().dataSource(ds).locations("classpath:db/migration").load().migrate();
        assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM expediente_propuesta WHERE id_propuesta=? AND estado_revision='CORREGIDA' AND es_consolidada=FALSE",Integer.class,proposal));
        assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM expediente_proceso_documento WHERE id_analisis=? AND id_proceso=? AND id_documento=? AND resultado_analisis='PROPUESTAS'",Integer.class,run,process,doc));
        assertEquals(61,db.queryForObject("SELECT COUNT(*) FROM flyway_schema_history WHERE success=TRUE AND version IS NOT NULL",Integer.class));
    }

    @Test void v23FailedExtractionKeepsLatestSuccessfulSnapshotAndVersionHistory(){
        Integer unit=jdbc.queryForObject("INSERT INTO unidad_organizacional(nombre_unidad_org,tipo_nivel) VALUES ('DTI snapshot','Departamento') RETURNING id_unidad_org",Integer.class);
        String suffix=UUID.randomUUID().toString().substring(0,8);
        Integer emp=jdbc.queryForObject("INSERT INTO funcionario(id_unidad_org,rut,primer_nombre,primer_apellido,correo_institucional,cargo,rol_sistema,vinculo_institucional,estado_operativo,fecha_ingreso) VALUES (?,?,'Sol','Snapshot',?,'Analista','PersonalDTI','CONTRATA','Activo',CURRENT_DATE) RETURNING id_funcionario",Integer.class,unit,"IS"+suffix,suffix+"@gorearaucania.cl");
        String folder="snapshot-"+suffix;
        var store=new ExpedienteDocumentStore(jpa,mapper);store.registerFolder(emp,folder,"snapshot");UUID sync=UUID.randomUUID();store.beginSync(emp,folder,sync);
        var entry=new DriveProcessingGateway.DriveEntry("file-"+suffix,"bases.txt","text/plain","12",true,"2026-11-25T10:00:00Z",null,null,folder);store.markDiscovered(emp,folder,sync,entry);
        String downloaded="2026-11-25T10:00:00Z",extracted="2026-11-25T10:00:05Z";
        store.save(emp,folder,sync,new ResultadoDocumento("file-"+suffix,"bases.txt","text/plain","12","EXTRAIDO","texto válido",1,List.of(),false,null,null,null,null,10L,"2026-11-25T10:00:00Z",null,null,downloaded,extracted));
        store.finishSync(emp,folder,sync,true,false,List.of("file-"+suffix));
        Long id=jdbc.queryForObject("SELECT id_documento FROM expediente_documento WHERE drive_file_id=?",Long.class,"file-"+suffix);
        String hash=jdbc.queryForObject("SELECT sha256_contenido FROM expediente_documento WHERE id_documento=?",String.class,id);
        String updatedExtracted="2026-11-25T11:00:05Z";UUID sync2=UUID.randomUUID();store.beginSync(emp,folder,sync2);
        store.markDiscovered(emp,folder,sync2,new DriveProcessingGateway.DriveEntry("file-"+suffix,"bases.txt","text/plain","13",true,"2026-11-25T11:00:00Z",null,null,folder));
        store.save(emp,folder,sync2,new ResultadoDocumento("file-"+suffix,"bases.txt","text/plain","13","EXTRAIDO","texto válido actualizado",1,List.of(),false,null,null,null,null,10L,"2026-11-25T11:00:00Z",null,null,"2026-11-25T11:00:00Z",updatedExtracted));
        store.finishSync(emp,folder,sync2,true,false,List.of("file-"+suffix));
        String updatedHash=jdbc.queryForObject("SELECT sha256_contenido FROM expediente_documento WHERE id_documento=?",String.class,id);
        assertNotEquals(hash,updatedHash);
        UUID sync3=UUID.randomUUID();store.beginSync(emp,folder,sync3);store.markDiscovered(emp,folder,sync3,new DriveProcessingGateway.DriveEntry("file-"+suffix,"bases.txt","text/plain","12",true,"2026-11-25T11:00:00Z",null,null,folder));
        store.save(emp,folder,sync3,new ResultadoDocumento("file-"+suffix,"bases.txt","text/plain","12","SIN_PERMISO",null,null,List.of(),false,"sin acceso",null,null,null,null,"2026-11-25T11:00:00Z",null,null,"2026-11-25T12:00:00Z",null));
        assertEquals("texto válido actualizado",jdbc.queryForObject("SELECT texto_extraido FROM expediente_documento WHERE id_documento=?",String.class,id));
        assertEquals(updatedHash,jdbc.queryForObject("SELECT sha256_contenido FROM expediente_documento WHERE id_documento=?",String.class,id));
        assertEquals("SIN_PERMISO",jdbc.queryForObject("SELECT estado FROM expediente_documento WHERE id_documento=?",String.class,id));
        assertEquals("PENDIENTE_ACTUALIZACION",jdbc.queryForObject("SELECT estado_sincronizacion FROM expediente_documento WHERE id_documento=?",String.class,id));
        assertEquals("EXTRAIDO",jdbc.queryForObject("SELECT estado_ultima_extraccion FROM expediente_documento WHERE id_documento=?",String.class,id));
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM expediente_documento_extraccion_version WHERE id_documento=?",Integer.class,id));
        assertEquals(3,jdbc.queryForObject("SELECT COUNT(*) FROM expediente_documento_intento WHERE id_documento=?",Integer.class,id));
        assertEquals("texto válido",jdbc.queryForObject("SELECT texto_extraido FROM expediente_documento_extraccion_version WHERE id_documento=? AND sha256_contenido=?",String.class,id,hash));
        assertEquals(Instant.parse(updatedExtracted),jdbc.queryForObject("SELECT fecha_ultima_extraccion FROM expediente_documento WHERE id_documento=?",(rs,n)->rs.getTimestamp(1).toInstant(),id));
    }

    @Test void v23CacheAbsenceReappearanceAndIncompleteTraversalPreserveVersionRules(){
        Integer unit=jdbc.queryForObject("INSERT INTO unidad_organizacional(nombre_unidad_org,tipo_nivel) VALUES ('DTI incremental','Departamento') RETURNING id_unidad_org",Integer.class);
        String suffix=UUID.randomUUID().toString().substring(0,8);
        Integer emp=jdbc.queryForObject("INSERT INTO funcionario(id_unidad_org,rut,primer_nombre,primer_apellido,correo_institucional,cargo,rol_sistema,vinculo_institucional,estado_operativo,fecha_ingreso) VALUES (?,?,'Max','Incremental',?,'Analista','PersonalDTI','CONTRATA','Activo',CURRENT_DATE) RETURNING id_funcionario",Integer.class,unit,"II"+suffix,suffix+"@gorearaucania.cl");
        String folder="incremental-"+suffix,file="file-"+suffix,text="texto de extracción persistida",modified="2026-11-25T10:00:00Z";
        var store=new ExpedienteDocumentStore(jpa,mapper);store.registerFolder(emp,folder,"incremental");
        var entry=new DriveProcessingGateway.DriveEntry(file,"bases.txt","text/plain",String.valueOf(text.length()),true,modified,null,null,folder);
        UUID first=UUID.randomUUID();store.beginSync(emp,folder,first);store.markDiscovered(emp,folder,first,entry);
        store.save(emp,folder,first,new ResultadoDocumento(file,"bases.txt","text/plain",String.valueOf(text.length()),"EXTRAIDO",text,1,List.of(),false,null,null,null,null,10L,modified,null,null,"2026-11-25T10:00:01Z","2026-11-25T10:00:02Z"));
        store.finishSync(emp,folder,first,true,false,List.of(file));
        Long id=jdbc.queryForObject("SELECT id_documento FROM expediente_documento WHERE drive_file_id=?",Long.class,file);
        var extractedAt=jdbc.queryForObject("SELECT fecha_ultima_extraccion FROM expediente_documento WHERE id_documento=?",(rs,n)->rs.getTimestamp(1).toInstant(),id);

        UUID unchanged=UUID.randomUUID();store.beginSync(emp,folder,unchanged);store.markDiscovered(emp,folder,unchanged,entry);
        assertNotNull(store.cached(emp,folder,unchanged,entry));
        store.recordCacheReuse(emp,folder,unchanged,new ResultadoDocumento(file,"bases.txt","text/plain",String.valueOf(text.length()),"EXTRAIDO",text,1,List.of(),false,null,null,null,null,10L,modified,null,null,null,null));
        store.finishSync(emp,folder,unchanged,true,false,List.of(file));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM expediente_documento_extraccion_version WHERE id_documento=?",Integer.class,id));
        assertEquals(extractedAt,jdbc.queryForObject("SELECT fecha_ultima_extraccion FROM expediente_documento WHERE id_documento=?",(rs,n)->rs.getTimestamp(1).toInstant(),id));

        UUID absent=UUID.randomUUID();store.beginSync(emp,folder,absent);store.finishSync(emp,folder,absent,true,false,List.of());
        assertEquals("NO_PRESENTE",jdbc.queryForObject("SELECT estado_sincronizacion FROM expediente_documento WHERE id_documento=?",String.class,id));
        assertNull(jdbc.queryForObject("SELECT texto_extraido FROM expediente_documento WHERE id_documento=?",String.class,id));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM expediente_documento_extraccion_version WHERE id_documento=?",Integer.class,id));

        UUID reappeared=UUID.randomUUID();store.beginSync(emp,folder,reappeared);store.markDiscovered(emp,folder,reappeared,entry);
        assertNull(store.cached(emp,folder,reappeared,entry));
        store.save(emp,folder,reappeared,new ResultadoDocumento(file,"bases.txt","text/plain",String.valueOf(text.length()),"EXTRAIDO",text,1,List.of(),false,null,null,null,null,10L,modified,null,null,"2026-11-25T11:00:01Z","2026-11-25T11:00:02Z"));
        store.finishSync(emp,folder,reappeared,true,false,List.of(file));
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM expediente_documento_extraccion_version WHERE id_documento=?",Integer.class,id));
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(DISTINCT id_sincronizacion) FROM expediente_documento_extraccion_version WHERE id_documento=?",Integer.class,id));

        UUID incomplete=UUID.randomUUID();store.beginSync(emp,folder,incomplete);store.finishSync(emp,folder,incomplete,false,true,List.of());
        assertEquals("texto de extracción persistida",jdbc.queryForObject("SELECT texto_extraido FROM expediente_documento WHERE id_documento=?",String.class,id));
        assertEquals("PRESENTE",jdbc.queryForObject("SELECT estado_sincronizacion FROM expediente_documento WHERE id_documento=?",String.class,id));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM expediente_licitacion WHERE drive_folder_id=? AND sincronizacion_completa=TRUE",Integer.class,folder));
    }

    @Test void persistedExtractionEndpointReadsPdfPagesAndTextSegmentsWithinOwnerFolderScope(){
        String suffix=UUID.randomUUID().toString().substring(0,8);
        Integer unit=jdbc.queryForObject("INSERT INTO unidad_organizacional(nombre_unidad_org,tipo_nivel) VALUES (?, 'Departamento') RETURNING id_unidad_org",Integer.class,"DTI extraction view "+suffix);
        Integer owner=jdbc.queryForObject("INSERT INTO funcionario(id_unidad_org,rut,primer_nombre,primer_apellido,correo_institucional,cargo,rol_sistema,vinculo_institucional,estado_operativo,fecha_ingreso) VALUES (?,?,'Vista','Extracción',?,'Analista','PersonalDTI','CONTRATA','Activo',CURRENT_DATE) RETURNING id_funcionario",Integer.class,unit,"EV"+suffix,suffix+"@gorearaucania.cl");
        String folder="extraction-view-"+suffix,modified="2026-11-25T10:00:00Z";
        var store=new ExpedienteDocumentStore(jpa,mapper);store.registerFolder(owner,folder,"extraction view fixture");
        UUID sync=UUID.randomUUID();store.beginSync(owner,folder,sync);
        String pdfId="pdf-"+suffix,textId="text-"+suffix;String text="Z".repeat(25_000);
        var pdfEntry=new DriveProcessingGateway.DriveEntry(pdfId,"bases.pdf","application/pdf","100",true,modified,null,null,folder);
        var textEntry=new DriveProcessingGateway.DriveEntry(textId,"resumen.txt","text/plain","25000",true,modified,null,null,folder);
        store.markDiscovered(owner,folder,sync,pdfEntry);store.markDiscovered(owner,folder,sync,textEntry);
        store.save(owner,folder,sync,new ResultadoDocumento(pdfId,"bases.pdf","application/pdf","100","EXTRAIDO","texto pdf completo",2,
                List.of(new ReferenciaPagina(1,"texto página uno","DIGITAL","EXTRAIDO",null),new ReferenciaPagina(2,"texto página dos","OCR_EXTRAIDO","OCR_EXTRAIDO",null)),false,null,null,null,null,5L,modified,null,null,null,"2026-11-25T10:01:00Z"));
        store.save(owner,folder,sync,new ResultadoDocumento(textId,"resumen.txt","text/plain","25000","EXTRAIDO",text,null,List.of(),false,null,null,null,null,5L,modified,null,null,null,"2026-11-25T10:01:00Z"));
        store.finishSync(owner,folder,sync,true,false,List.of(pdfId,textId));

        var service=new ExpedienteExtractionService(jpa,mapper);
        var firstPage=service.get(owner,folder,pdfId,0,1,0,100);
        var lastPage=service.get(owner,folder,pdfId,1,1,0,100);
        assertEquals("VIGENTE",firstPage.estadoExtraccion());assertEquals("PAGINAS",firstPage.tipoPaginacion());
        assertEquals("texto página uno",firstPage.paginas().getFirst().texto());assertTrue(firstPage.hayMas());
        assertEquals("texto página dos",lastPage.paginas().getFirst().texto());assertFalse(lastPage.hayMas());
        var laterText=service.get(owner,folder,textId,0,5,20_000,20_000);
        assertEquals("CARACTERES",laterText.tipoPaginacion());assertEquals("Z".repeat(5_000),laterText.texto());assertFalse(laterText.hayMas());
        var inaccessible=assertThrows(org.springframework.web.server.ResponseStatusException.class,
                ()->service.get(owner+1,folder,pdfId,0,5,0,100));
        assertEquals(404,inaccessible.getStatusCode().value());
    }

    private static Long insertDocument(Long expedition,String id,String name,String text){return jdbc.queryForObject("INSERT INTO expediente_documento(id_expediente,drive_file_id,nombre,tipo_mime,sha256_contenido,texto_extraido,estado,estado_ultima_extraccion,fecha_analisis_ia,sha256_analizado) VALUES (?,?,?,'text/plain',?,?, 'EXTRAIDO','EXTRAIDO',NOW(),?) RETURNING id_documento",Long.class,expedition,id,name,sha256(text),text,sha256(text));}
    private static void activateDocument(Long id,UUID sync,String folder){
        String modified="2026-11-25T10:00:00Z";
        Long version=jdbc.queryForObject("INSERT INTO expediente_documento_extraccion_version(id_documento,id_sincronizacion,sha256_contenido,drive_modified_time,texto_extraido,paginas_extraidas,estado,texto_truncado,fecha_extraccion) SELECT id_documento,?,sha256_contenido,?::timestamptz,texto_extraido,'[]'::jsonb,'EXTRAIDO',FALSE,NOW() FROM expediente_documento WHERE id_documento=? RETURNING id_version",Long.class,sync,modified,id);
        jdbc.update("UPDATE expediente_documento SET estado_sincronizacion='PRESENTE',id_sincronizacion_actual=?,tamano_drive_actual=COALESCE(tamano_bytes,0),modified_time_drive_actual=?::timestamptz,drive_parent_folder_actual=?,tamano_drive_extraido=COALESCE(tamano_bytes,0),modified_time_drive_extraido=?::timestamptz,id_version_activa=?,texto_truncado=FALSE,estado_ultima_extraccion='EXTRAIDO' WHERE id_documento=?",sync,modified,folder,modified,version,id);
    }
    private static String sha256(String text){try{return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(text.getBytes(java.nio.charset.StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}}
    private static JsonNode consolidatedLicenseResponse(){
        try{
            JsonNode source=mapper.readTree(sourceData("drive-source","Bases.pdf","Bases de la licitación número 991-1"));
            var response=mapper.createObjectNode();var license=response.putObject("licitacion");var fields=license.putObject("campos");
            List<String> names=List.of("nombreLicitacion","numeroLicitacionId","estadoLicitacion","fechaPublicacion","fechaCierre","fechaAdjudicacion","fechaResolucionAdjudicacion","numeroResolucionAdjudicacion","presupuestoEstimado","montoAdjudicado");
            for(String name:names){if("numeroLicitacionId".equals(name))fields.set(name,source.path("campos").path(name).deepCopy());else{var field=fields.putObject(name);field.put("estado","AUSENTE");field.putArray("alternativas");}}
            response.putArray("contratos");return response;
        }catch(Exception e){throw new IllegalStateException("Could not build consolidated integration fixture",e);}
    }
    private static String sourceData(String file,String name,String text){return "{\"tipo\":\"LICITACION\",\"sourceFileId\":\""+file+"\",\"sourceTextHash\":\""+sha256(text)+"\",\"sourceFileName\":\""+name+"\",\"campos\":{\"numeroLicitacionId\":{\"estado\":\"IDENTIFICADO\",\"alternativas\":[{\"valor\":\"991-1\",\"evidencias\":[{\"tipo\":\"EXPLICITA\",\"driveFileId\":\""+file+"\",\"nombreDocumento\":\""+name+"\",\"pagina\":1,\"ubicacion\":null,\"fragmento\":\"Bases de la licitación número 991-1\"}]}]}}}";}
    private static ResultadoDocumento result(String id,String name,String text){return new ResultadoDocumento(id,name,"text/plain",String.valueOf(text.length()),"EXTRAIDO",text,null,List.of(),false,null);}
    private static JsonNode byFile(List<JsonNode> docs,String id){return docs.stream().filter(d->id.equals(d.path("driveFileId").asText())).findFirst().orElseThrow();}
}

