package cl.gorearaucania.dti.modules.contrato.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import cl.gorearaucania.dti.modules.contrato.repository.JpaNativeQueryExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Exclusive lease for every official record originating from one Drive folder. */
@Service
public class ExpedienteFolderLockService {
    private final JpaNativeQueryExecutor jpa;
    private final ExpedienteMaintenanceGate maintenanceGate;
    private final SecureRandom random = new SecureRandom();
    @Value("${rfcon01.folder-lock-ttl-seconds:300}") private int ttlSeconds = 300;

    public ExpedienteFolderLockService(JpaNativeQueryExecutor jpa,ExpedienteMaintenanceGate maintenanceGate) { this.jpa = jpa;this.maintenanceGate=maintenanceGate; }

    @Transactional
    public LockState acquire(Integer employeeId, long expeditionId) {
        String folderId = jpa.query("SELECT drive_folder_id FROM expediente_licitacion WHERE id_expediente=? AND id_funcionario_registro=?",
                rs -> rs.next() ? rs.getString(1) : null, expeditionId, employeeId);
        if (folderId == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No existe el expediente para este funcionario.");
        return acquireForFolder(employeeId, folderId);
    }

    @Transactional
    public LockState acquireForFolder(Integer employeeId, String folderId) {
      try(var write=maintenanceGate.enterWrite()) {
        String token = UUID.randomUUID() + UUID.randomUUID().toString().replace("-", "");
        String hash = hash(token);
        List<Long> acquired = jpa.query("""
                INSERT INTO expediente_bloqueo_carpeta(drive_folder_id,id_funcionario,token_hash,generacion,vence_en)
                VALUES (?,?,?,1,NOW()+(? * INTERVAL '1 second'))
                ON CONFLICT(drive_folder_id) DO UPDATE SET id_funcionario=EXCLUDED.id_funcionario,
                  token_hash=EXCLUDED.token_hash,generacion=expediente_bloqueo_carpeta.generacion+1,
                  adquirido_en=NOW(),renovado_en=NOW(),vence_en=EXCLUDED.vence_en
                WHERE expediente_bloqueo_carpeta.vence_en<=NOW()
                RETURNING generacion
                """, (rs,n)->rs.getLong(1), folderId, employeeId, hash, Math.max(60,ttlSeconds));
        if (acquired.isEmpty()) throw new ResponseStatusException(HttpStatus.CONFLICT, "La carpeta está siendo editada por otro funcionario.");
        return state(folderId, employeeId, token, acquired.getFirst());
      }
    }

    @Transactional
    public LockState renew(Integer employeeId, String folderId, String token, long generation) {
        int changed = jpa.update("UPDATE expediente_bloqueo_carpeta SET renovado_en=NOW(),vence_en=NOW()+(? * INTERVAL '1 second') WHERE drive_folder_id=? AND id_funcionario=? AND token_hash=? AND generacion=? AND vence_en>NOW()",
                Math.max(60,ttlSeconds), folderId, employeeId, hash(token), generation);
        if (changed != 1) throw new ResponseStatusException(HttpStatus.CONFLICT, "El bloqueo venció o ya no te pertenece. Vuelve a abrir la carpeta para editar.");
        return state(folderId, employeeId, token, generation);
    }

    @Transactional
    public void release(Integer employeeId, String folderId, String token, long generation) {
        jpa.update("DELETE FROM expediente_bloqueo_carpeta WHERE drive_folder_id=? AND id_funcionario=? AND token_hash=? AND generacion=?",
                folderId, employeeId, hash(token), generation);
    }

    @Transactional(readOnly = true)
    public LockState status(Integer employeeId, long expeditionId) {
        String folderId = folderId(employeeId,expeditionId);
        if (folderId == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No existe el expediente para este funcionario.");
        return state(folderId, employeeId, null, 0);
    }

    @Transactional(readOnly = true)
    public String folderId(Integer employeeId,long expeditionId){
        return jpa.query("SELECT drive_folder_id FROM expediente_licitacion WHERE id_expediente=? AND id_funcionario_registro=?",
                rs -> rs.next() ? rs.getString(1) : null, expeditionId, employeeId);
    }

    @Transactional(readOnly = true)
    public LockState statusForFolder(String folderId, Integer employeeId) { return state(folderId, employeeId, null, 0); }

    @Transactional(readOnly = true)
    public void requireLease(String folderId, Integer employeeId, String token, long generation) {
        if (token == null || token.isBlank() || generation < 1) throw new ResponseStatusException(HttpStatus.CONFLICT, "Se requiere el bloqueo vigente de la carpeta para guardar.");
        Boolean valid = jpa.queryForObject("SELECT EXISTS(SELECT 1 FROM expediente_bloqueo_carpeta WHERE drive_folder_id=? AND id_funcionario=? AND token_hash=? AND generacion=? AND vence_en>NOW())",
                Boolean.class, folderId, employeeId, hash(token), generation);
        if (!Boolean.TRUE.equals(valid)) throw new ResponseStatusException(HttpStatus.CONFLICT, "El bloqueo de edición venció o pertenece a otro funcionario.");
    }

    public void requireRunLease(UUID runId,Integer employeeId,String token,long generation){
        String folder=jpa.query("SELECT e.drive_folder_id FROM expediente_analisis a JOIN expediente_licitacion e USING(id_expediente) WHERE a.id_analisis=? AND e.id_funcionario_registro=?",
                rs->rs.next()?rs.getString(1):null,runId,employeeId);
        if(folder==null)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"No existe el análisis para este funcionario.");
        requireLease(folder,employeeId,token,generation);
    }

    public String folderForLicitacion(int id) {
        List<String> rows = jpa.query("SELECT e.drive_folder_id FROM licitacion l JOIN expediente_licitacion e ON e.id_expediente=l.id_expediente_origen WHERE l.id_licitacion=?",
                (rs,n)->rs.getString(1), id);
        return rows.isEmpty()?null:rows.getFirst();
    }

    public String folderForLicitacion(Integer id){return id==null?null:folderForLicitacion(id.intValue());}

    public String folderForContrato(int id) {
        List<String> rows = jpa.query("""
                SELECT DISTINCT e.drive_folder_id FROM contrato c
                LEFT JOIN expediente_licitacion e ON e.id_expediente=c.id_expediente_origen
                LEFT JOIN contrato origen ON origen.id_contrato=c.id_contrato_origen
                LEFT JOIN expediente_licitacion eo ON eo.id_expediente=origen.id_expediente_origen
                LEFT JOIN licitacion l ON l.id_licitacion=c.id_licitacion
                LEFT JOIN expediente_licitacion el ON el.id_expediente=l.id_expediente_origen
                WHERE c.id_contrato=? AND (e.drive_folder_id IS NOT NULL OR eo.drive_folder_id IS NOT NULL OR el.drive_folder_id IS NOT NULL)
                """,(rs,n)->rs.getString(1),id);
        if(rows.size()>1)throw new ResponseStatusException(HttpStatus.CONFLICT,"El contrato está vinculado a registros de más de una carpeta; no se puede editar desde un único bloqueo.");
        return rows.isEmpty()?null:rows.getFirst();
    }

    public String folderForContrato(Integer id){return id==null?null:folderForContrato(id.intValue());}

    public void requireLicitacionMutation(int id,Integer employeeId,String token,long generation){
        String folder=folderForLicitacion(id);if(folder!=null)requireLease(folder,employeeId,token,generation);
    }
    public void requireContratoMutation(int id,Integer employeeId,String token,long generation){
        String folder=folderForContrato(id);if(folder!=null)requireLease(folder,employeeId,token,generation);
    }

    private LockState state(String folderId,Integer employeeId,String token,long generation) {
        List<LockState> states = jpa.query("""
                SELECT b.id_funcionario,b.generacion,b.vence_en,
                  concat_ws(' ',f.primer_nombre,f.primer_apellido) nombre
                FROM expediente_bloqueo_carpeta b JOIN funcionario f USING(id_funcionario)
                WHERE b.drive_folder_id=? AND b.vence_en>NOW()
                """,(rs,n)->new LockState(folderId,true,rs.getInt(1)==employeeId,rs.getString(4),rs.getInstant(3),
                        rs.getInt(1)==employeeId?token:null,rs.getLong(2)),folderId);
        return states.isEmpty()?new LockState(folderId,false,false,null,null,null,0):states.getFirst();
    }

    private static String hash(String token) {
        if(token==null||token.isBlank())return "";
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8))); }
        catch(Exception e){throw new IllegalStateException("No se pudo proteger el token de bloqueo.",e);}
    }

    public record LockState(String driveFolderId,boolean bloqueada,boolean propia,String funcionario,Instant venceEn,String token,long generacion) {}
}
