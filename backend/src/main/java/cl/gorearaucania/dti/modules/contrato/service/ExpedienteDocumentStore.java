package cl.gorearaucania.dti.modules.contrato.service;

import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ReferenciaPagina;
import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ResultadoDocumento;
import cl.gorearaucania.dti.modules.contrato.service.DriveProcessingGateway.DriveEntry;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos;

/** Durable extraction cache. Metadata equality prevents needless downloads after a process restart. */
@Repository
public class ExpedienteDocumentStore {
    private final JdbcTemplate jdbc; private final ObjectMapper mapper;
    public ExpedienteDocumentStore(JdbcTemplate jdbc,ObjectMapper mapper){this.jdbc=jdbc;this.mapper=mapper;}

    public long registerFolder(Integer owner,String folderId,String name){
        return jdbc.queryForObject("INSERT INTO expediente_licitacion(drive_folder_id,url_expediente,nombre,id_funcionario_registro,ultima_sincronizacion) VALUES (?,?,?,?,NOW()) ON CONFLICT(drive_folder_id,id_funcionario_registro) DO UPDATE SET nombre=EXCLUDED.nombre,estado='ACTIVO',ultima_sincronizacion=NOW() RETURNING id_expediente",
                Long.class,folderId,"https://drive.google.com/drive/folders/"+folderId,name,owner);
    }

    @Transactional
    public void beginSync(Integer owner,String folderId,UUID syncId){
        int changed=jdbc.update("UPDATE expediente_licitacion SET id_sincronizacion_actual=?,sincronizacion_completa=FALSE,sincronizacion_incompleta=FALSE WHERE id_funcionario_registro=? AND drive_folder_id=? AND id_analisis_bloqueado IS NULL",syncId,owner,folderId);
        if(changed!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"El expediente está siendo analizado o no está disponible para sincronización.");
    }

    @Transactional
    public int finishSync(Integer owner,String folderId,UUID syncId,boolean complete,boolean incomplete,List<String> seenIds){
        requireWritableSync(owner,folderId,syncId);
        if(!complete||incomplete){
            jdbc.update("UPDATE expediente_licitacion SET sincronizacion_completa=FALSE,sincronizacion_incompleta=TRUE WHERE id_funcionario_registro=? AND drive_folder_id=? AND id_sincronizacion_actual=?",owner,folderId,syncId);
            return 0;
        }
        int removed=jdbc.update("UPDATE expediente_documento SET eliminado=TRUE,estado='NO_PRESENTE',estado_sincronizacion='NO_PRESENTE',id_sincronizacion_actual=?,tamano_drive_actual=NULL,modified_time_drive_actual=NULL,drive_parent_folder_actual=NULL,tamano_drive_extraido=NULL,modified_time_drive_extraido=NULL,id_version_activa=NULL,sha256_contenido=NULL,texto_extraido=NULL,paginas_extraidas=NULL,estado_ultima_extraccion=NULL,sha256_analizado=NULL,fecha_analisis_ia=NULL,mensaje_error=NULL WHERE id_expediente=(SELECT id_expediente FROM expediente_licitacion WHERE id_funcionario_registro=? AND drive_folder_id=? AND id_sincronizacion_actual=?) AND eliminado=FALSE AND (id_sincronizacion_actual IS DISTINCT FROM ?)",syncId,owner,folderId,syncId,syncId);
        int marked=jdbc.update("UPDATE expediente_licitacion SET sincronizacion_completa=TRUE,sincronizacion_incompleta=FALSE WHERE id_funcionario_registro=? AND drive_folder_id=? AND id_sincronizacion_actual=?",owner,folderId,syncId);
        if(marked!=1)throw staleSync();
        return removed;
    }

    @Transactional
    public void markDiscovered(Integer owner,String folderId,UUID syncId,DriveEntry entry){
        requireWritableSync(owner,folderId,syncId);
        Long id=jdbc.queryForObject("""
                INSERT INTO expediente_documento(id_expediente,drive_file_id,nombre,tipo_mime,tamano_bytes,estado,eliminado,
                  estado_sincronizacion,id_sincronizacion_actual,tamano_drive_actual,modified_time_drive_actual,drive_parent_folder_actual)
                SELECT e.id_expediente,?,?,?,?,'PENDIENTE',FALSE,'PENDIENTE_ACTUALIZACION',?,?,?::timestamptz,?
                FROM expediente_licitacion e WHERE e.id_funcionario_registro=? AND e.drive_folder_id=? AND e.id_sincronizacion_actual=?
                ON CONFLICT(id_expediente,drive_file_id) DO UPDATE SET
                  estado=CASE WHEN expediente_documento.eliminado THEN 'PENDIENTE' ELSE expediente_documento.estado END,
                  nombre=EXCLUDED.nombre,tipo_mime=EXCLUDED.tipo_mime,eliminado=FALSE,
                  estado_sincronizacion=CASE WHEN expediente_documento.eliminado
                    OR expediente_documento.id_sincronizacion_actual IS NULL
                    OR expediente_documento.estado_sincronizacion<>'PRESENTE'
                    OR expediente_documento.id_version_activa IS NULL
                    OR expediente_documento.modified_time_drive_extraido IS DISTINCT FROM EXCLUDED.modified_time_drive_actual
                    OR expediente_documento.tamano_drive_extraido IS DISTINCT FROM EXCLUDED.tamano_drive_actual
                    OR expediente_documento.estado_ultima_extraccion NOT IN ('EXTRAIDO','OCR_EXTRAIDO')
                    OR expediente_documento.texto_truncado
                    THEN 'PENDIENTE_ACTUALIZACION' ELSE 'PRESENTE' END,
                  id_sincronizacion_actual=EXCLUDED.id_sincronizacion_actual,
                  tamano_drive_actual=EXCLUDED.tamano_drive_actual,modified_time_drive_actual=EXCLUDED.modified_time_drive_actual,
                  drive_parent_folder_actual=EXCLUDED.drive_parent_folder_actual,
                  sha256_contenido=CASE WHEN expediente_documento.eliminado THEN NULL ELSE expediente_documento.sha256_contenido END,
                  texto_extraido=CASE WHEN expediente_documento.eliminado THEN NULL ELSE expediente_documento.texto_extraido END,
                  paginas_extraidas=CASE WHEN expediente_documento.eliminado THEN NULL ELSE expediente_documento.paginas_extraidas END,
                  estado_ultima_extraccion=CASE WHEN expediente_documento.eliminado THEN NULL ELSE expediente_documento.estado_ultima_extraccion END,
                  sha256_analizado=CASE WHEN expediente_documento.eliminado THEN NULL ELSE expediente_documento.sha256_analizado END,
                  fecha_analisis_ia=CASE WHEN expediente_documento.eliminado THEN NULL ELSE expediente_documento.fecha_analisis_ia END,
                  id_version_activa=CASE WHEN expediente_documento.eliminado THEN NULL ELSE expediente_documento.id_version_activa END
                RETURNING id_documento
                """,Long.class,entry.id(),entry.name()==null?"(sin nombre)":entry.name(),entry.mimeType(),number(entry.size()),syncId,number(entry.size()),entry.modifiedTime(),entry.parentFolderId(),owner,folderId,syncId);
        if(id==null)throw staleSync();
    }

    public ResultadoDocumento cached(Integer owner,String folderId,UUID syncId,DriveEntry entry){
        var rows=jdbc.query("SELECT d.nombre,d.tipo_mime,d.tamano_bytes,d.drive_modified_time,d.drive_revision_id,d.drive_md5,d.estado_ultima_extraccion,d.texto_extraido,d.paginas_extraidas::text,d.sha256_contenido,d.texto_truncado,d.fecha_descarga,d.fecha_ultima_extraccion FROM expediente_documento d JOIN expediente_licitacion e USING(id_expediente) WHERE e.id_funcionario_registro=? AND e.drive_folder_id=? AND e.id_sincronizacion_actual=? AND d.drive_file_id=? AND d.id_sincronizacion_actual=? AND d.estado_sincronizacion='PRESENTE' AND d.eliminado=FALSE AND d.id_version_activa IS NOT NULL AND d.tamano_drive_extraido IS NOT DISTINCT FROM d.tamano_drive_actual AND d.modified_time_drive_extraido IS NOT DISTINCT FROM d.modified_time_drive_actual AND d.tamano_drive_actual IS NOT DISTINCT FROM ? AND d.modified_time_drive_actual IS NOT DISTINCT FROM ?::timestamptz",
                (rs,n)->new Object[]{rs.getString(1),rs.getString(2),rs.getObject(3,Long.class),rs.getTimestamp(4),rs.getString(5),rs.getString(6),rs.getString(7),rs.getString(8),rs.getString(9),rs.getString(10),rs.getBoolean(11),rs.getTimestamp(12),rs.getTimestamp(13)},owner,folderId,syncId,entry.id(),syncId,number(entry.size()),entry.modifiedTime());
        if(rows.isEmpty())return null; Object[] r=rows.getFirst();
        String state=(String)r[6];String text=(String)r[7];
        if(state==null||!List.of("EXTRAIDO","OCR_EXTRAIDO").contains(state)||text==null||Boolean.TRUE.equals(r[10]))return null;
        List<ReferenciaPagina> pages=readPages((String)r[8]);
        return new ResultadoDocumento(entry.id(),entry.name(),entry.mimeType(),entry.size(),state,text,null,pages,false,null,null,null,
                (String)r[9],null,entry.modifiedTime(),entry.revisionId(),entry.md5Checksum(),instant((java.sql.Timestamp)r[11]),instant((java.sql.Timestamp)r[12]));
    }

    @Transactional
    public void save(Integer owner,String folderId,UUID syncId,ResultadoDocumento d){
        requireWritableSync(owner,folderId,syncId);
        String text=d.texto();boolean successful=validSuccessful(d);String extractedAt=successful?(d.fechaExtraccion()==null?Instant.now().toString():d.fechaExtraccion()):null;
        Long documentId=jdbc.query("""
                SELECT d.id_documento FROM expediente_documento d JOIN expediente_licitacion e USING(id_expediente)
                WHERE e.id_funcionario_registro=? AND e.drive_folder_id=? AND e.id_sincronizacion_actual=?
                  AND d.id_sincronizacion_actual=? AND d.drive_file_id=? AND d.eliminado=FALSE
                  AND d.modified_time_drive_actual IS NOT DISTINCT FROM ?::timestamptz
                """,rs->rs.next()?rs.getLong(1):null,owner,folderId,syncId,syncId,d.id(),d.fechaModificacionDrive());
        if(documentId==null)throw staleSync();
        Long versionId=null;
        if(successful){
            String hash=sha256(text);String pages=writePages(d.paginas());
            versionId=jdbc.queryForObject("""
                    INSERT INTO expediente_documento_extraccion_version(id_documento,id_sincronizacion,sha256_contenido,drive_modified_time,drive_revision_id,drive_md5,
                      texto_extraido,paginas_extraidas,estado,texto_truncado,fecha_descarga,fecha_extraccion)
                    SELECT ?,?, ?,d.modified_time_drive_actual,?,?,?,CAST(? AS jsonb),?,FALSE,?::timestamptz,?::timestamptz
                    FROM expediente_documento d WHERE d.id_documento=? AND d.id_sincronizacion_actual=?
                    ON CONFLICT(id_documento,id_sincronizacion) WHERE id_sincronizacion IS NOT NULL
                    DO UPDATE SET sha256_contenido=EXCLUDED.sha256_contenido,drive_modified_time=EXCLUDED.drive_modified_time,
                      drive_revision_id=EXCLUDED.drive_revision_id,drive_md5=EXCLUDED.drive_md5,texto_extraido=EXCLUDED.texto_extraido,
                      paginas_extraidas=EXCLUDED.paginas_extraidas,estado=EXCLUDED.estado,texto_truncado=FALSE,
                      fecha_descarga=EXCLUDED.fecha_descarga,fecha_extraccion=EXCLUDED.fecha_extraccion
                    RETURNING id_version
                    """,Long.class,documentId,syncId,hash,d.revisionDrive(),d.md5Drive(),text,pages,d.estado(),d.fechaDescarga(),extractedAt,documentId,syncId);
            int updated=jdbc.update("""
                    UPDATE expediente_documento SET nombre=?,tipo_mime=?,tamano_bytes=?,drive_modified_time=modified_time_drive_actual,
                      drive_revision_id=?,drive_md5=?,tamano_drive_extraido=tamano_drive_actual,modified_time_drive_extraido=modified_time_drive_actual,
                      sha256_contenido=?,texto_extraido=?,paginas_extraidas=CAST(? AS jsonb),estado=?,estado_ultima_extraccion=?,
                      texto_truncado=FALSE,mensaje_error=NULL,eliminado=FALSE,estado_sincronizacion='PRESENTE',id_version_activa=?,
                      fecha_descarga=COALESCE(?::timestamptz,fecha_descarga),fecha_extraccion=?::timestamptz,
                      fecha_ultima_extraccion=?::timestamptz,fecha_ultimo_intento=NOW()
                    WHERE id_documento=? AND id_sincronizacion_actual=? AND estado_sincronizacion<>'NO_PRESENTE' AND eliminado=FALSE
                    """,d.nombre()==null?"(sin nombre)":d.nombre(),d.tipoMime(),number(d.tamanoBytes()),d.revisionDrive(),d.md5Drive(),hash,text,pages,d.estado(),d.estado(),versionId,d.fechaDescarga(),extractedAt,extractedAt,documentId,syncId);
            if(updated!=1)throw staleSync();
        }else{
            jdbc.update("UPDATE expediente_documento SET estado=?,estado_sincronizacion='PENDIENTE_ACTUALIZACION',mensaje_error=?,fecha_descarga=COALESCE(?::timestamptz,fecha_descarga),fecha_ultimo_intento=NOW() WHERE id_documento=? AND id_sincronizacion_actual=? AND eliminado=FALSE",
                    d.estado(),d.mensajeError(),d.fechaDescarga(),documentId,syncId);
        }
        jdbc.update("INSERT INTO expediente_documento_intento(id_documento,id_sincronizacion,estado,mensaje,fecha_descarga,id_version,nombre,tipo_mime,tamano_bytes,drive_modified_time,drive_revision_id,drive_md5,drive_parent_folder_actual) VALUES (?,?,?, ?,?::timestamptz,?,?,?,?,?::timestamptz,?,?,(SELECT drive_parent_folder_actual FROM expediente_documento WHERE id_documento=?))",
                documentId,syncId,d.estado(),d.mensajeError(),d.fechaDescarga(),versionId,d.nombre(),d.tipoMime(),number(d.tamanoBytes()),d.fechaModificacionDrive(),d.revisionDrive(),d.md5Drive(),documentId);
    }

    @Transactional
    public void recordCacheReuse(Integer owner,String folderId,UUID syncId,ResultadoDocumento d){
        requireWritableSync(owner,folderId,syncId);
        Long id=jdbc.query("""
                UPDATE expediente_documento d SET estado='SIN_CAMBIOS',mensaje_error=NULL,fecha_ultimo_intento=NOW()
                FROM expediente_licitacion e WHERE d.id_expediente=e.id_expediente AND e.id_funcionario_registro=? AND e.drive_folder_id=?
                  AND e.id_sincronizacion_actual=? AND d.id_sincronizacion_actual=? AND d.drive_file_id=? AND d.eliminado=FALSE
                  AND d.estado_sincronizacion='PRESENTE' AND d.id_version_activa IS NOT NULL
                  AND d.tamano_drive_extraido IS NOT DISTINCT FROM d.tamano_drive_actual
                  AND d.modified_time_drive_extraido IS NOT DISTINCT FROM d.modified_time_drive_actual
                RETURNING d.id_documento
                """,rs->rs.next()?rs.getLong(1):null,owner,folderId,syncId,syncId,d.id());
        if(id==null)throw staleSync();
        Long versionId=jdbc.queryForObject("SELECT id_version_activa FROM expediente_documento WHERE id_documento=?",Long.class,id);
        jdbc.update("INSERT INTO expediente_documento_intento(id_documento,id_sincronizacion,estado,mensaje,fecha_descarga,id_version,nombre,tipo_mime,tamano_bytes,drive_modified_time,drive_revision_id,drive_md5,drive_parent_folder_actual) VALUES (?,?,?,'Extracción válida reutilizada desde caché',NULL,?,?,?, ?,?::timestamptz,?,? ,(SELECT drive_parent_folder_actual FROM expediente_documento WHERE id_documento=?))",
                id,syncId,"SIN_CAMBIOS",versionId,d.nombre(),d.tipoMime(),number(d.tamanoBytes()),d.fechaModificacionDrive(),d.revisionDrive(),d.md5Drive(),id);
    }

    private static boolean validSuccessful(ResultadoDocumento d){return d.texto()!=null&&!d.textoTruncado()&&List.of("EXTRAIDO","OCR_EXTRAIDO").contains(d.estado());}

    public List<ResultadoDocumento> loadForRetry(long folderPk) {
        return jdbc.query("SELECT d.drive_file_id,d.nombre,d.tipo_mime,d.tamano_bytes,COALESCE(d.estado_ultima_extraccion,d.estado),d.texto_extraido,d.paginas_extraidas::text,d.texto_truncado,d.mensaje_error,d.sha256_contenido,d.drive_modified_time,d.drive_revision_id,d.drive_md5,d.fecha_descarga,d.fecha_ultima_extraccion FROM expediente_documento d JOIN expediente_licitacion e USING(id_expediente) WHERE d.id_expediente=? AND e.sincronizacion_completa=TRUE AND e.sincronizacion_incompleta=FALSE AND d.id_sincronizacion_actual=e.id_sincronizacion_actual AND d.estado_sincronizacion='PRESENTE' AND d.eliminado=FALSE AND d.id_version_activa IS NOT NULL AND d.tamano_drive_extraido IS NOT DISTINCT FROM d.tamano_drive_actual AND d.modified_time_drive_extraido IS NOT DISTINCT FROM d.modified_time_drive_actual AND d.estado_ultima_extraccion IN ('EXTRAIDO','OCR_EXTRAIDO') AND d.texto_truncado=FALSE AND d.texto_extraido IS NOT NULL AND d.sha256_contenido IS NOT NULL ORDER BY d.drive_file_id",
                (rs,n)->new ResultadoDocumento(rs.getString(1),rs.getString(2),rs.getString(3),rs.getObject(4)==null?null:rs.getObject(4).toString(),
                        rs.getString(5),rs.getString(6),null,readPages(rs.getString(7)),rs.getBoolean(8),rs.getString(9),null,null,
                        rs.getString(10),null,rs.getTimestamp(11)==null?null:rs.getTimestamp(11).toInstant().toString(),rs.getString(12),rs.getString(13),
                        instant(rs.getTimestamp(14)),instant(rs.getTimestamp(15))),folderPk);
    }

    /** Loads the complete current persisted extraction snapshot, bypassing the in-memory job response cap. */
    public List<ResultadoDocumento> loadForAnalysisSnapshot(Integer owner,String folderId,UUID syncId){
        return jdbc.query("""
                SELECT d.drive_file_id,d.nombre,d.tipo_mime,d.tamano_drive_actual::text,COALESCE(d.estado_ultima_extraccion,d.estado),
                  CASE WHEN e.sincronizacion_completa AND NOT e.sincronizacion_incompleta AND d.estado_sincronizacion='PRESENTE'
                    AND d.id_version_activa=v.id_version AND d.estado_ultima_extraccion IN ('EXTRAIDO','OCR_EXTRAIDO')
                    AND NOT d.texto_truncado AND NOT v.texto_truncado AND v.estado=d.estado_ultima_extraccion
                    AND d.sha256_contenido IS NOT NULL AND v.sha256_contenido=d.sha256_contenido
                    AND d.drive_revision_id IS NOT DISTINCT FROM v.drive_revision_id AND d.drive_md5 IS NOT DISTINCT FROM v.drive_md5
                    AND d.tamano_drive_extraido IS NOT DISTINCT FROM d.tamano_drive_actual
                    AND d.modified_time_drive_extraido IS NOT DISTINCT FROM d.modified_time_drive_actual THEN v.texto_extraido ELSE NULL END,
                  CASE WHEN e.sincronizacion_completa AND NOT e.sincronizacion_incompleta AND d.estado_sincronizacion='PRESENTE'
                    AND d.id_version_activa=v.id_version AND d.estado_ultima_extraccion IN ('EXTRAIDO','OCR_EXTRAIDO')
                    AND NOT d.texto_truncado AND NOT v.texto_truncado AND v.estado=d.estado_ultima_extraccion
                    AND d.sha256_contenido IS NOT NULL AND v.sha256_contenido=d.sha256_contenido
                    AND d.drive_revision_id IS NOT DISTINCT FROM v.drive_revision_id AND d.drive_md5 IS NOT DISTINCT FROM v.drive_md5
                    AND d.tamano_drive_extraido IS NOT DISTINCT FROM d.tamano_drive_actual
                    AND d.modified_time_drive_extraido IS NOT DISTINCT FROM d.modified_time_drive_actual THEN v.paginas_extraidas::text ELSE NULL END,
                  d.texto_truncado,d.mensaje_error,d.sha256_contenido,d.modified_time_drive_actual,d.drive_revision_id,d.drive_md5,
                  d.fecha_descarga,d.fecha_ultima_extraccion,d.tamano_drive_extraido IS NOT DISTINCT FROM d.tamano_drive_actual,
                  d.modified_time_drive_extraido IS NOT DISTINCT FROM d.modified_time_drive_actual,
                  d.id_version_activa=v.id_version AND v.id_version IS NOT NULL,
                  d.drive_revision_id IS NOT DISTINCT FROM v.drive_revision_id AND d.drive_md5 IS NOT DISTINCT FROM v.drive_md5 AND NOT v.texto_truncado AND v.estado=d.estado_ultima_extraccion
                FROM expediente_documento d JOIN expediente_licitacion e USING(id_expediente)
                LEFT JOIN expediente_documento_extraccion_version v ON v.id_documento=d.id_documento AND v.id_version=d.id_version_activa
                WHERE e.id_funcionario_registro=? AND e.drive_folder_id=? AND e.id_sincronizacion_actual=?
                  AND d.id_sincronizacion_actual=? AND d.eliminado=FALSE AND d.estado_sincronizacion IN ('PRESENTE','PENDIENTE_ACTUALIZACION')
                ORDER BY d.drive_file_id
                """,(rs,n)->new ResultadoDocumento(rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),rs.getString(6),
                    pageCount(rs.getString(7)),readPages(rs.getString(7)),rs.getBoolean(8),rs.getString(9),null,null,rs.getString(10),null,
                    instant(rs.getTimestamp(11)),rs.getString(12),rs.getString(13),instant(rs.getTimestamp(14)),instant(rs.getTimestamp(15))),owner,folderId,syncId,syncId);
    }

    /** Loads only documents persisted as selected; postponed and unknown catalog entries never block a retry. */
    public List<ResultadoDocumento> loadSelectedForRetry(long folderPk,UUID runId){
        String query="""
                SELECT s.drive_file_id,s.nombre_documento,s.sha256_extraccion,d.id_documento IS NOT NULL,
                  d.id_sincronizacion_actual,d.estado_sincronizacion,d.eliminado,
                  d.estado_ultima_extraccion,d.texto_truncado,d.tamano_drive_extraido IS NOT DISTINCT FROM d.tamano_drive_actual,
                  d.modified_time_drive_extraido IS NOT DISTINCT FROM d.modified_time_drive_actual,d.sha256_contenido,
                  v.sha256_contenido,v.texto_extraido,v.paginas_extraidas::text,d.tamano_drive_actual::text,d.tipo_mime,
                  d.modified_time_drive_actual,d.drive_revision_id,d.drive_md5,d.tamano_bytes,d.fecha_descarga,d.fecha_ultima_extraccion,
                  d.id_version_activa=v.id_version AND v.id_version IS NOT NULL,
                  d.drive_revision_id IS NOT DISTINCT FROM v.drive_revision_id
                    AND d.drive_md5 IS NOT DISTINCT FROM v.drive_md5
                    AND NOT v.texto_truncado AND v.estado=d.estado_ultima_extraccion,
                  c.drive_file_id IS NULL OR (c.enviado_a_groq=TRUE AND c.clasificacion IS NOT DISTINCT FROM s.clasificacion)
                FROM expediente_analisis_seleccion_documento s
                JOIN expediente_analisis a USING(id_analisis) JOIN expediente_licitacion e USING(id_expediente)
                LEFT JOIN expediente_analisis_catalogo_documento c ON c.id_analisis=s.id_analisis AND c.drive_file_id=s.drive_file_id
                LEFT JOIN expediente_documento d ON d.id_documento=s.id_documento AND d.id_expediente=e.id_expediente
                LEFT JOIN expediente_documento_extraccion_version v ON v.id_documento=d.id_documento AND v.id_version=d.id_version_activa
                WHERE s.id_analisis=? AND s.clasificacion='SELECCIONADO'
                ORDER BY s.secuencia,s.drive_file_id
                """;
        List<SelectedSnapshot> snapshots=jdbc.query(query,(rs,n)->mapRetrySnapshot(rs),runId);
        List<ResultadoDocumento> result=new java.util.ArrayList<>();
        for(SelectedSnapshot s:snapshots){
            String reason=!s.manifestMatchesSelection()?"La clasificación del manifiesto no coincide con la selección inicial persistida.":retrySnapshotFailure(s,folderPk);
            if(reason!=null)throw selectedIntegrityConflict(s.fileId(),s.name(),reason);
            result.add(new ResultadoDocumento(s.fileId(),s.name(),s.mime(),s.size(),s.extractionState(),s.text(),pageCount(s.pagesJson()),readPages(s.pagesJson()),false,null,null,null,s.textHash(),null,s.modifiedTime(),s.revision(),s.md5(),s.downloadedAt(),s.extractedAt()));
        }
        return List.copyOf(result);
    }

    /** Loads only unclassified documents in persisted incomplete selection batches. */
    public List<ResultadoDocumento> loadPendingSelectionForRetry(long folderPk,UUID runId){
        Boolean duplicated=jdbc.queryForObject("""
                SELECT EXISTS(
                  SELECT f.drive_file_id
                  FROM expediente_analisis_seleccion_lote b
                  CROSS JOIN LATERAL jsonb_array_elements_text(b.documentos_drive_ids) f(drive_file_id)
                  WHERE b.id_analisis=? AND b.estado IN ('PENDIENTE','ERROR','EN_PROCESO')
                  GROUP BY f.drive_file_id HAVING COUNT(*)>1)
                """,Boolean.class,runId);
        if(Boolean.TRUE.equals(duplicated))throw new ResponseStatusException(HttpStatus.CONFLICT,"Una o más tandas incompletas contienen IDs de documento duplicados; no se volverán a clasificar automáticamente.");
        String query="""
                WITH pending_batch_docs AS (
                  SELECT DISTINCT ON (f.drive_file_id) f.drive_file_id,b.numero_lote,f.ordinality
                  FROM expediente_analisis_seleccion_lote b
                  CROSS JOIN LATERAL jsonb_array_elements_text(b.documentos_drive_ids) WITH ORDINALITY f(drive_file_id,ordinality)
                  WHERE b.id_analisis=? AND b.estado IN ('PENDIENTE','ERROR','EN_PROCESO')
                  ORDER BY f.drive_file_id,b.numero_lote,f.ordinality
                )
                SELECT p.drive_file_id,c.nombre_documento,c.sha256_extraccion,d.id_documento IS NOT NULL,
                  d.id_sincronizacion_actual,d.estado_sincronizacion,d.eliminado,
                  d.estado_ultima_extraccion,d.texto_truncado,d.tamano_drive_extraido IS NOT DISTINCT FROM d.tamano_drive_actual,
                  d.modified_time_drive_extraido IS NOT DISTINCT FROM d.modified_time_drive_actual,d.sha256_contenido,
                  v.sha256_contenido,v.texto_extraido,v.paginas_extraidas::text,d.tamano_drive_actual::text,d.tipo_mime,
                  d.modified_time_drive_actual,d.drive_revision_id,d.drive_md5,d.tamano_bytes,d.fecha_descarga,d.fecha_ultima_extraccion,
                  d.id_version_activa=v.id_version AND v.id_version IS NOT NULL,
                  d.drive_revision_id IS NOT DISTINCT FROM v.drive_revision_id
                    AND d.drive_md5 IS NOT DISTINCT FROM v.drive_md5
                    AND NOT v.texto_truncado AND v.estado=d.estado_ultima_extraccion,
                  c.drive_file_id IS NOT NULL AND c.enviado_a_groq=TRUE AND c.sha256_extraccion IS NOT NULL
                    AND c.clasificacion IS NULL AND c.estado_catalogo IN ('ENVIADO','ERROR')
                    AND s.drive_file_id IS NULL
                FROM pending_batch_docs p
                LEFT JOIN expediente_analisis_catalogo_documento c ON c.id_analisis=? AND c.drive_file_id=p.drive_file_id
                LEFT JOIN expediente_analisis_seleccion_documento s ON s.id_analisis=? AND s.drive_file_id=p.drive_file_id
                JOIN expediente_analisis a ON a.id_analisis=?
                JOIN expediente_licitacion e ON e.id_expediente=a.id_expediente
                LEFT JOIN expediente_documento d ON d.id_documento=c.id_documento AND d.id_expediente=e.id_expediente
                LEFT JOIN expediente_documento_extraccion_version v ON v.id_documento=d.id_documento AND v.id_version=d.id_version_activa
                ORDER BY p.numero_lote,p.ordinality,p.drive_file_id
                """;
        List<SelectedSnapshot> snapshots=jdbc.query(query,(rs,n)->mapRetrySnapshot(rs),runId,runId,runId,runId);
        List<ResultadoDocumento> result=new ArrayList<>(snapshots.size());
        for(SelectedSnapshot s:snapshots){
            String reason=!s.manifestMatchesSelection()?"La tanda incompleta ya no coincide con un documento sin clasificar del manifiesto original.":retrySnapshotFailure(s,folderPk);
            if(reason!=null)throw pendingSelectionConflict(s.fileId(),s.name(),reason);
            result.add(new ResultadoDocumento(s.fileId(),s.name(),s.mime(),s.size(),s.extractionState(),s.text(),pageCount(s.pagesJson()),readPages(s.pagesJson()),false,null,null,null,s.textHash(),null,s.modifiedTime(),s.revision(),s.md5(),s.downloadedAt(),s.extractedAt()));
        }
        return List.copyOf(result);
    }

    private SelectedSnapshot mapRetrySnapshot(ResultSet rs)throws SQLException{
        return new SelectedSnapshot(rs.getString(1),rs.getString(2),rs.getString(3),rs.getBoolean(4),rs.getObject(5,UUID.class),rs.getString(6),rs.getBoolean(7),rs.getString(8),rs.getBoolean(9),rs.getBoolean(10),rs.getBoolean(11),rs.getString(12),rs.getString(13),rs.getString(14),rs.getString(15),rs.getString(16),rs.getString(17),instant(rs.getTimestamp(18)),rs.getString(19),rs.getString(20),rs.getString(21),instant(rs.getTimestamp(22)),instant(rs.getTimestamp(23)),rs.getBoolean(24),rs.getBoolean(25),rs.getBoolean(26));
    }

    private String retrySnapshotFailure(SelectedSnapshot s,long folderPk){
        if(!s.documentExists())return "El documento ya no tiene un registro persistido asociado.";
        if(s.syncId()==null||!s.syncId().equals(currentSync(folderPk)))return "La sincronización vigente cambió desde la persistencia de la tanda.";
        if(!"PRESENTE".equals(s.syncState())||s.deleted())return "El documento dejó de estar presente en la sincronización vigente.";
        if(!List.of("EXTRAIDO","OCR_EXTRAIDO").contains(s.extractionState())||s.truncated()||s.text()==null||s.text().isBlank())return "El documento ya no tiene una extracción vigente, íntegra y utilizable.";
        if(!s.sizeMatches()||!s.modifiedMatches())return "Cambió el tamaño o la fecha de modificación del documento en Drive.";
        if(!s.versionMatches())return "Cambió o falta la versión de extracción activa del documento.";
        if(!s.metadataMatches())return "La versión activa ya no coincide con la revisión o metadatos del documento en Drive.";
        if(s.textHash()==null||!s.textHash().equals(s.selectedHash()))return "El hash de extracción cambió desde que se persistió la tanda.";
        if(!java.util.Objects.equals(s.versionHash(),s.textHash()))return "El hash de la versión de extracción activa no coincide con el texto vigente.";
        return null;
    }

    private ResponseStatusException selectedIntegrityConflict(String fileId,String name,String reason){
        return new ResponseStatusException(HttpStatus.CONFLICT,"No se puede reanudar el análisis. "+reason+" Documento: "+safeDocumentLabel(name)+" (Drive ID: "+fileId+"). Inicia un análisis nuevo para clasificar un catálogo actualizado.");
    }

    private ResponseStatusException pendingSelectionConflict(String fileId,String name,String reason){
        return new ResponseStatusException(HttpStatus.CONFLICT,"No se puede reanudar la selección inicial por lotes. "+reason+" Documento: "+safeDocumentLabel(name)+" (Drive ID: "+fileId+"). La extracción vigente debe coincidir con la del manifiesto original.");
    }

    private static String safeDocumentLabel(String name){
        if(name==null||name.isBlank())return "sin nombre";
        String label=name.replaceAll("[\\p{Cntrl}]"," ").trim();
        return label.substring(0,Math.min(label.length(),160));
    }

    private UUID currentSync(long folderPk){return jdbc.queryForObject("SELECT id_sincronizacion_actual FROM expediente_licitacion WHERE id_expediente=?",UUID.class,folderPk);}
    private Integer pageCount(String pages){return pages==null?0:readPages(pages).size();}
    private record SelectedSnapshot(String fileId,String name,String selectedHash,boolean documentExists,UUID syncId,String syncState,boolean deleted,String extractionState,boolean truncated,boolean sizeMatches,boolean modifiedMatches,String textHash,String versionHash,String text,String pagesJson,String size,String mime,String modifiedTime,String revision,String md5,String rawSize,String downloadedAt,String extractedAt,boolean versionMatches,boolean metadataMatches,boolean manifestMatchesSelection){}

    /** Retry analysis only when the complete current Drive snapshot has usable, non-truncated extractions. */
    public boolean hasCompleteSuccessfulSnapshot(long folderPk){
        Boolean complete=jdbc.queryForObject("""
                SELECT NOT EXISTS(
                  SELECT 1 FROM expediente_documento d JOIN expediente_licitacion e USING(id_expediente)
                  WHERE d.id_expediente=? AND d.id_sincronizacion_actual=e.id_sincronizacion_actual
                    AND d.estado_sincronizacion<>'NO_PRESENTE' AND d.eliminado=FALSE
                    AND (d.estado_sincronizacion<>'PRESENTE' OR d.id_version_activa IS NULL
                      OR d.estado_ultima_extraccion NOT IN ('EXTRAIDO','OCR_EXTRAIDO') OR d.texto_truncado
                      OR d.texto_extraido IS NULL OR d.sha256_contenido IS NULL
                      OR d.tamano_drive_extraido IS DISTINCT FROM d.tamano_drive_actual
                      OR d.modified_time_drive_extraido IS DISTINCT FROM d.modified_time_drive_actual)
                ) AND EXISTS(SELECT 1 FROM expediente_licitacion e WHERE e.id_expediente=? AND e.sincronizacion_completa=TRUE AND e.sincronizacion_incompleta=FALSE)
                """,Boolean.class,folderPk,folderPk);
        return Boolean.TRUE.equals(complete);
    }

    public DriveEntry currentDriveEntry(Integer owner,String folderId,UUID syncId,String fileId){
        return jdbc.query("""
                SELECT d.drive_file_id,d.nombre,d.tipo_mime,d.tamano_drive_actual::text,d.modified_time_drive_actual,
                  d.drive_revision_id,d.drive_md5,d.drive_parent_folder_actual
                FROM expediente_documento d JOIN expediente_licitacion e USING(id_expediente)
                WHERE e.id_funcionario_registro=? AND e.drive_folder_id=? AND e.id_sincronizacion_actual=?
                  AND d.id_sincronizacion_actual=? AND d.drive_file_id=? AND d.eliminado=FALSE
                  AND d.estado_sincronizacion IN ('PRESENTE','PENDIENTE_ACTUALIZACION')
                """,rs->rs.next()?new DriveEntry(rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4),true,
                        rs.getTimestamp(5)==null?null:rs.getTimestamp(5).toInstant().toString(),rs.getString(6),rs.getString(7),rs.getString(8)):null,
                owner,folderId,syncId,syncId,fileId);
    }

    public boolean isCurrentSync(Integer owner,String folderId,UUID syncId){
        Boolean current=jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM expediente_licitacion WHERE id_funcionario_registro=? AND drive_folder_id=? AND id_sincronizacion_actual=? AND sincronizacion_completa=TRUE AND sincronizacion_incompleta=FALSE)",Boolean.class,owner,folderId,syncId);
        return Boolean.TRUE.equals(current);
    }

    public boolean claimAnalysis(Integer owner,String folderId,UUID syncId,UUID runId){
        return jdbc.update("UPDATE expediente_licitacion SET id_analisis_bloqueado=? WHERE id_funcionario_registro=? AND drive_folder_id=? AND id_sincronizacion_actual=? AND sincronizacion_completa=TRUE AND sincronizacion_incompleta=FALSE AND id_analisis_bloqueado IS NULL",runId,owner,folderId,syncId)==1;
    }

    public void releaseAnalysis(UUID runId){jdbc.update("UPDATE expediente_licitacion SET id_analisis_bloqueado=NULL WHERE id_analisis_bloqueado=?",runId);}

    public boolean isCurrentForAnalysis(Integer owner,long folderPk,UUID syncId,UUID runId,ResultadoDocumento d,String textHash){
        Boolean valid=jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM expediente_documento d JOIN expediente_licitacion e USING(id_expediente)
                JOIN expediente_documento_extraccion_version v ON v.id_version=d.id_version_activa AND v.id_documento=d.id_documento
                WHERE e.id_expediente=? AND e.id_funcionario_registro=? AND e.id_sincronizacion_actual=?
                  AND e.sincronizacion_completa=TRUE AND e.sincronizacion_incompleta=FALSE AND e.id_analisis_bloqueado=?
                  AND d.drive_file_id=? AND d.id_sincronizacion_actual=? AND d.estado_sincronizacion='PRESENTE' AND d.eliminado=FALSE
                  AND d.estado_ultima_extraccion IN ('EXTRAIDO','OCR_EXTRAIDO') AND d.texto_truncado=FALSE AND v.texto_truncado=FALSE AND v.estado=d.estado_ultima_extraccion
                  AND d.sha256_contenido=? AND v.sha256_contenido=d.sha256_contenido AND d.texto_extraido IS NOT NULL
                  AND d.drive_revision_id IS NOT DISTINCT FROM v.drive_revision_id AND d.drive_md5 IS NOT DISTINCT FROM v.drive_md5
                  AND d.tamano_drive_extraido IS NOT DISTINCT FROM d.tamano_drive_actual
                  AND d.modified_time_drive_extraido IS NOT DISTINCT FROM d.modified_time_drive_actual
                  AND d.modified_time_drive_actual IS NOT DISTINCT FROM ?::timestamptz)
                """,Boolean.class,folderPk,owner,syncId,runId,d.id(),syncId,textHash,d.fechaModificacionDrive());
        return Boolean.TRUE.equals(valid);
    }

    private boolean isWritableSync(Integer owner,String folderId,UUID syncId){
        Long current=jdbc.query("SELECT id_expediente FROM expediente_licitacion WHERE id_funcionario_registro=? AND drive_folder_id=? AND id_sincronizacion_actual=? AND id_analisis_bloqueado IS NULL FOR UPDATE",
                rs->rs.next()?rs.getLong(1):null,owner,folderId,syncId);
        return current!=null;
    }
    private void requireWritableSync(Integer owner,String folderId,UUID syncId){if(!isWritableSync(owner,folderId,syncId))throw staleSync();}
    private static ResponseStatusException staleSync(){return new ResponseStatusException(HttpStatus.CONFLICT,"La sincronización cambió o el documento ya no está vigente; inicia un procesamiento nuevo.");}
    private static String instant(java.sql.Timestamp t){return t==null?null:t.toInstant().toString();}
    private List<ReferenciaPagina> readPages(String json){try{return json==null?List.of():mapper.readValue(json,new TypeReference<List<ReferenciaPagina>>(){});}catch(Exception e){return List.of();}}
    private String writePages(List<ReferenciaPagina> pages){try{return mapper.writeValueAsString(pages==null?List.of():pages);}catch(Exception e){throw new IllegalStateException(e);}}
    private static Long number(String n){try{return n==null?null:Long.valueOf(n);}catch(Exception e){return null;}}
    private static String sha256(String text){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}}
}
