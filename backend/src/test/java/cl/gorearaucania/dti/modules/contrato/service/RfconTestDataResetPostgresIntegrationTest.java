package cl.gorearaucania.dti.modules.contrato.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.transaction.support.TransactionTemplate;

/** Destructive reset tests are restricted to an explicitly named disposable PostgreSQL 18.6 database. */
@EnabledIfEnvironmentVariable(named="RFCON_TEST_DB_DISPOSABLE",matches="true")
class RfconTestDataResetPostgresIntegrationTest {
    private static JdbcTemplate jdbc;
    private static Modulo3JpaIntegrationSupport jpaSupport;

    @BeforeAll static void connectOnlyToDisposableDatabase(){
        String url=System.getenv("RFCON_TEST_JDBC_URL");
        if(url==null||!url.matches("jdbc:postgresql:.*"))throw new IllegalStateException("RFCON_TEST_JDBC_URL must point to a disposable PostgreSQL test database");
        String user=System.getenv().getOrDefault("RFCON_TEST_DB_USER","postgres"),password=System.getenv().getOrDefault("RFCON_TEST_DB_PASSWORD","");
        var source=new DriverManagerDataSource(url,user,password);var probe=new JdbcTemplate(source);
        String database=probe.queryForObject("SELECT current_database()",String.class);
        String version=probe.queryForObject("SHOW server_version",String.class);
        if(database==null||!database.toLowerCase().matches(".*(test|integration|disposable|prueba).*"))throw new IllegalStateException("Refusing reset test: database name must identify a disposable database");
        if(version==null||!version.startsWith("18.6"))throw new IllegalStateException("Reset integration tests require PostgreSQL 18.6");
        Flyway.configure().dataSource(source).locations("classpath:db/migration").load().migrate();jdbc=probe;jpaSupport=Modulo3JpaIntegrationSupport.open(source);
    }

    @AfterAll static void closeJpa(){if(jpaSupport!=null)jpaSupport.close();}

    @Test void removesWorkDataAndPreservesOfficialTenderContractCatalogsAndFolderReferences(){
        Fixture f=fixture("complete");
        long process=jdbc.queryForObject("INSERT INTO expediente_proceso(id_expediente,clave_proceso,tipo_proceso,nombre,estado_identificacion,evidencia_identificacion) VALUES (?,?,'MIXTO','Fixture proceso','IDENTIFICADO','{}'::jsonb) RETURNING id_proceso",Long.class,f.expediente,"PROC-"+f.suffix);
        long document=jdbc.queryForObject("INSERT INTO expediente_documento(id_expediente,drive_file_id,nombre,estado,sha256_contenido,texto_extraido) VALUES (?,?,'Bases.pdf','EXTRAIDO','hash-fixture','texto fixture') RETURNING id_documento",Long.class,f.expediente,"FILE-"+f.suffix);
        UUID sync=UUID.randomUUID();Long version=jdbc.queryForObject("INSERT INTO expediente_documento_extraccion_version(id_documento,id_sincronizacion,sha256_contenido,texto_extraido,estado,fecha_extraccion) VALUES (?,?, 'hash-fixture','texto fixture','EXTRAIDO',NOW()) RETURNING id_version",Long.class,document,sync);
        jdbc.update("UPDATE expediente_documento SET id_version_activa=? WHERE id_documento=?",version,document);
        jdbc.update("INSERT INTO expediente_documento_intento(id_documento,estado,nombre) VALUES (?,'ERROR','Bases.pdf')",document);
        jdbc.update("INSERT INTO expediente_analisis_documento(id_analisis,id_documento,estado) VALUES (?,?, 'EXTRAIDO')",f.analysis,document);
        UUID proposal=UUID.randomUUID();jdbc.update("INSERT INTO expediente_propuesta(id_propuesta,id_analisis,tipo,datos,id_proceso,es_consolidada) VALUES (?,?,'LICITACION','{}'::jsonb,?,TRUE)",proposal,f.analysis,process);
        jdbc.update("INSERT INTO expediente_cambio_campo(id_propuesta,tipo_registro,id_registro,campo,decision,id_funcionario_decision) VALUES (?,'LICITACION',?,'nombre','ACEPTADA',?)",proposal,f.licitacion,f.employee);
        jdbc.update("INSERT INTO expediente_proceso_documento(id_analisis,id_proceso,id_documento,estado_relacion,evidencia) VALUES (?,?,?,'EVIDENCIA','{}'::jsonb)",f.analysis,process,document);
        jdbc.update("INSERT INTO expediente_asociacion_manual(id_expediente,drive_file_id,id_proceso_destino,id_funcionario_decision) VALUES (?,?,?,?)",f.expediente,"FILE-"+f.suffix,process,f.employee);
        jdbc.update("INSERT INTO expediente_analisis_resultado_ia(id_analisis,resultado) VALUES (?,'{}'::jsonb)",f.analysis);
        jdbc.update("INSERT INTO expediente_analisis_contexto(id_analisis,estado) VALUES (?,'VALIDADO')",f.analysis);
        jdbc.update("INSERT INTO expediente_analisis_interaccion(id_analisis,secuencia,estado) VALUES (?,1,'VALIDADA')",f.analysis);
        jdbc.update("INSERT INTO expediente_analisis_error(id_analisis,etapa,codigo_error,mensaje_usuario,accion_sugerida,tipo_excepcion,detalle_tecnico_saneado,intento_analisis,id_correlacion) VALUES (?,'FINALIZACION','FIXTURE','error','acción','RuntimeException','saneado',1,?)",f.analysis,UUID.randomUUID());
        long save=jdbc.queryForObject("INSERT INTO expediente_resultado_guardado(id_expediente,id_analisis,id_funcionario) VALUES (?,?,?) RETURNING id_guardado",Long.class,f.expediente,f.analysis,f.employee);
        jdbc.update("INSERT INTO expediente_resultado_guardado_registro(id_guardado,tipo_registro,id_licitacion,datos_finales) VALUES (?,'LICITACION',?,'{}'::jsonb)",save,f.licitacion);
        jdbc.update("INSERT INTO expediente_resultado_guardado_registro(id_guardado,tipo_registro,id_contrato,datos_finales) VALUES (?,'CONTRATO',?,'{}'::jsonb)",save,f.contrato);
        jdbc.update("INSERT INTO expediente_bloqueo_carpeta(drive_folder_id,id_funcionario,token_hash,adquirido_en,renovado_en,vence_en) VALUES (?,?,?,NOW()-INTERVAL '2 minutes',NOW()-INTERVAL '2 minutes',NOW()-INTERVAL '1 minute')","FOLDER-"+f.suffix,f.employee,"0".repeat(64));
        int providerCount=jdbc.queryForObject("SELECT COUNT(*) FROM proveedor WHERE id_proveedor=?",Integer.class,f.proveedor);
        int stateCount=jdbc.queryForObject("SELECT COUNT(*) FROM cat_estado_licitacion WHERE id_estado_licitacion=?",Integer.class,f.estado);
        int typeCount=jdbc.queryForObject("SELECT COUNT(*) FROM cat_tipo_contrato WHERE id_tipo_contrato=?",Integer.class,f.tipoContrato);

        var result=resetService().reset();

        assertEquals(0,result.expedientesEliminados());assertEquals(1,result.expedientesConRegistrosOficialesConservados());
        assertEquals(1,result.expedientesReiniciados());assertEquals(1,result.documentosEliminados());assertEquals(1,result.versionesExtraccionEliminadas());
        assertEquals(1,result.analisisEliminados());assertEquals(1,result.propuestasEliminadas());assertEquals(1,result.interaccionesEliminadas());
        assertEquals(1,result.erroresEliminados());assertEquals(1,result.asociacionesManualesEliminadas());assertEquals(1,result.snapshotsGuardadoEliminados());
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM expediente_licitacion WHERE id_expediente=?",Integer.class,f.expediente));
        assertNull(jdbc.queryForObject("SELECT id_sincronizacion_actual FROM expediente_licitacion WHERE id_expediente=?",UUID.class,f.expediente));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM licitacion WHERE id_licitacion=? AND id_expediente_origen=? AND numero_licitacion_id=?",Integer.class,f.licitacion,f.expediente,"LIC-"+f.suffix));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM contrato WHERE id_contrato=? AND id_expediente_origen=? AND numero_contrato=?",Integer.class,f.contrato,f.expediente,"CON-"+f.suffix));
        assertEquals(providerCount,jdbc.queryForObject("SELECT COUNT(*) FROM proveedor WHERE id_proveedor=?",Integer.class,f.proveedor));
        assertEquals(stateCount,jdbc.queryForObject("SELECT COUNT(*) FROM cat_estado_licitacion WHERE id_estado_licitacion=?",Integer.class,f.estado));
        assertEquals(typeCount,jdbc.queryForObject("SELECT COUNT(*) FROM cat_tipo_contrato WHERE id_tipo_contrato=?",Integer.class,f.tipoContrato));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM expediente_documento WHERE id_documento=?",Integer.class,document));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM expediente_analisis WHERE id_analisis=?",Integer.class,f.analysis));
    }

    @Test void rollsBackAllEarlierDeletesWhenOneDeleteFails(){
        Fixture f=fixture("rollback");
        long document=jdbc.queryForObject("INSERT INTO expediente_documento(id_expediente,drive_file_id,nombre,estado) VALUES (?,?,'Rollback fixture.pdf','EXTRAIDO') RETURNING id_documento",Long.class,f.expediente,"FILE-"+f.suffix);
        jdbc.update("INSERT INTO expediente_analisis_documento(id_analisis,id_documento,estado) VALUES (?,?,'EXTRAIDO')",f.analysis,document);
        String trigger="rfcon_fail_document_delete_"+f.suffix.toLowerCase().replace("-","");
        String function=trigger+"_fn";
        jdbc.execute("CREATE FUNCTION public."+function+"() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'test-only deletion failure'; END $$");
        jdbc.execute("CREATE TRIGGER "+trigger+" BEFORE DELETE ON expediente_documento FOR EACH ROW EXECUTE FUNCTION public."+function+"()");
        try{
            assertThrows(RuntimeException.class,()->resetService().reset());
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM expediente_licitacion WHERE id_expediente=?",Integer.class,f.expediente));
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM expediente_analisis WHERE id_analisis=?",Integer.class,f.analysis));
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM expediente_analisis_documento WHERE id_analisis=?",Integer.class,f.analysis));
        }finally{
            jdbc.execute("DROP TRIGGER IF EXISTS "+trigger+" ON expediente_documento");
            jdbc.execute("DROP FUNCTION IF EXISTS public."+function+"()");
        }
    }

    private static ExpedienteTestDataResetService resetService(){
        var transactions=jpaSupport.transactionTemplate();
        var environment=new MockEnvironment().withProperty("spring.profiles.active","test");environment.setActiveProfiles("test");
        return new ExpedienteTestDataResetService(jpaSupport.queries,environment,mock(GoogleDriveProcessingJobService.class),new ExpedienteMaintenanceGate(),transactions,true);
    }

    private static Fixture fixture(String label){
        String suffix=label+"-"+UUID.randomUUID().toString().substring(0,8);
        Integer unit=jdbc.queryForObject("INSERT INTO unidad_organizacional(nombre_unidad_org,tipo_nivel) VALUES (?, 'Departamento') RETURNING id_unidad_org",Integer.class,"Reset " + suffix);
        String rut=UUID.randomUUID().toString().replace("-", "").substring(0, 9);
        Integer employee=jdbc.queryForObject("INSERT INTO funcionario(id_unidad_org,rut,primer_nombre,primer_apellido,correo_institucional,cargo,rol_sistema,vinculo_institucional,estado_operativo,fecha_ingreso) VALUES (?,?,'Test','Reset',?,'Analista','PersonalDTI','CONTRATA','Activo',CURRENT_DATE) RETURNING id_funcionario",Integer.class,unit,rut,suffix+"@example.invalid");
        Long expedition=jdbc.queryForObject("INSERT INTO expediente_licitacion(drive_folder_id,url_expediente,nombre,id_funcionario_registro,id_sincronizacion_actual,sincronizacion_completa) VALUES (?,?,?, ?,?,TRUE) RETURNING id_expediente",Long.class,"FOLDER-"+suffix,"https://drive.google.com/drive/folders/FOLDER-"+suffix,"Reset " + suffix,employee,UUID.randomUUID());
        Integer status=jdbc.queryForObject("INSERT INTO cat_estado_licitacion(nombre_estado,orden_flujo) VALUES (?,1) RETURNING id_estado_licitacion",Integer.class,"Reset " + suffix);
        Integer contractType=jdbc.queryForObject("INSERT INTO cat_tipo_contrato(nombre_tipo,activo) VALUES (?,TRUE) RETURNING id_tipo_contrato",Integer.class,"Reset " + suffix);
        Integer provider=jdbc.queryForObject("INSERT INTO proveedor(rut_proveedor,razon_social,contacto_email) VALUES (?,?,?) RETURNING id_proveedor",Integer.class,"RST-"+suffix,"Reset Provider " + suffix,suffix+"@provider.example");
        Integer tender=jdbc.queryForObject("INSERT INTO licitacion(id_funcionario_ti_registro,numero_licitacion_id,nombre_licitacion,url_expediente_digital,id_estado_licitacion,id_expediente_origen) VALUES (?,?,?,?,?,?) RETURNING id_licitacion",Integer.class,employee,"LIC-"+suffix,"Official tender " + suffix,"https://drive.google.com/drive/folders/FOLDER-"+suffix,status,expedition);
        Integer contract=jdbc.queryForObject("INSERT INTO contrato(id_proveedor,id_funcionario_ti_registro,numero_contrato,nombre_contrato,id_tipo_contrato,monto_total,fecha_inicio,fecha_termino,id_expediente_origen,url_expediente_digital) VALUES (?,?,?,?,?,100,CURRENT_DATE,CURRENT_DATE+1,?,?) RETURNING id_contrato",Integer.class,provider,employee,"CON-"+suffix,"Official contract " + suffix,contractType,expedition,"https://drive.google.com/drive/folders/FOLDER-"+suffix);
        UUID analysis=UUID.randomUUID();jdbc.update("INSERT INTO expediente_analisis(id_analisis,id_expediente,id_funcionario,proveedor_ia,modelo_ia,estado) VALUES (?,?,?,'fixture','fixture','COMPLETADO')",analysis,expedition,employee);
        return new Fixture(suffix,expedition,employee,tender,contract,provider,status,contractType,analysis);
    }

    private record Fixture(String suffix,long expediente,int employee,int licitacion,int contrato,int proveedor,int estado,int tipoContrato,UUID analysis) { }
}
