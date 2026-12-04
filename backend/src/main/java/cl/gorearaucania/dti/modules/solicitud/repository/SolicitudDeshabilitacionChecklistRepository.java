package cl.gorearaucania.dti.modules.solicitud.repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class SolicitudDeshabilitacionChecklistRepository {
    private final JdbcTemplate jdbc;

    public SolicitudDeshabilitacionChecklistRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public void crearCabecera(int solicitudId) {
        jdbc.update("INSERT INTO public.solicitud_deshabilitacion_checklist(id_solicitud) VALUES (?) ON CONFLICT DO NOTHING", solicitudId);
    }

    public Optional<Cabecera> cabecera(int solicitudId, boolean bloquear) {
        return jdbc.query("SELECT revision,snapshot_hash FROM public.solicitud_deshabilitacion_checklist WHERE id_solicitud=?"
                        + (bloquear ? " FOR UPDATE" : ""),
                (rs, n) -> new Cabecera(rs.getLong(1), rs.getString(2).trim()), solicitudId).stream().findFirst();
    }

    public List<Tarea> tareas(int solicitudId, boolean bloquear) {
        return jdbc.query("""
                SELECT t.id_tarea,t.clave_tarea,t.tipo_relacion,t.id_relacion,t.categoria,t.titulo,t.detalle,
                       t.vigente,t.completada,t.version,t.huella_recurso,t.recurso_snapshot::text,
                       t.recurso_snapshot ->> 'tipo' AS tipo_activo,
                       t.recurso_snapshot ->> 'modelo' AS modelo_activo,
                       t.recurso_snapshot ->> 'serie' AS numero_serie,
                       t.id_funcionario_ultima_marca,t.fecha_ultima_marca,
                       NULLIF(CONCAT_WS(' ',NULLIF(BTRIM(f.primer_nombre),''),NULLIF(BTRIM(f.segundo_nombre),''),
                           NULLIF(BTRIM(f.primer_apellido),''),NULLIF(BTRIM(f.segundo_apellido),'')),'') AS ultima_marca_nombre
                FROM public.solicitud_deshabilitacion_tarea t
                LEFT JOIN public.funcionario f ON f.id_funcionario=t.id_funcionario_ultima_marca
                WHERE t.id_solicitud=? ORDER BY t.categoria,t.titulo,t.id_tarea
                """ + (bloquear ? " FOR UPDATE OF t" : ""), (rs, n) -> new Tarea(rs.getLong("id_tarea"),
                rs.getString("clave_tarea"), rs.getString("tipo_relacion"), rs.getInt("id_relacion"),
                rs.getString("categoria"), rs.getString("titulo"), rs.getString("detalle"), rs.getBoolean("vigente"),
                rs.getBoolean("completada"), rs.getLong("version"), rs.getString("huella_recurso").trim(),
                rs.getString("recurso_snapshot"),(Integer)rs.getObject("id_funcionario_ultima_marca"),
                rs.getString("ultima_marca_nombre"),rs.getObject("fecha_ultima_marca",OffsetDateTime.class),
                rs.getString("tipo_activo"),rs.getString("modelo_activo"),rs.getString("numero_serie")), solicitudId);
    }

    public void insertar(int solicitudId, NuevaTarea tarea) {
        jdbc.update("""
                INSERT INTO public.solicitud_deshabilitacion_tarea
                    (id_solicitud,clave_tarea,tipo_relacion,id_relacion,categoria,titulo,detalle,huella_recurso,recurso_snapshot)
                VALUES (?,?,?,?,?,?,?, ?,CAST(? AS jsonb)) ON CONFLICT (id_solicitud,clave_tarea) DO NOTHING
                """, solicitudId, tarea.clave(), tarea.tipoRelacion(), tarea.idRelacion(), tarea.categoria(), tarea.titulo(),
                tarea.detalle(), tarea.huella(), tarea.snapshot());
    }

    public void actualizarSnapshot(long taskId, NuevaTarea tarea) {
        jdbc.update("""
                UPDATE public.solicitud_deshabilitacion_tarea SET categoria=?,titulo=?,detalle=?,huella_recurso=?,
                       recurso_snapshot=CAST(? AS jsonb),completada=FALSE,vigente=TRUE,version=version+1,
                       fecha_actualizacion=NOW()
                WHERE id_tarea=?
                """, tarea.categoria(), tarea.titulo(), tarea.detalle(), tarea.huella(), tarea.snapshot(), taskId);
    }

    public void marcarDesaparecida(long taskId, boolean estabaVigente) {
        if (!estabaVigente) return;
        jdbc.update("UPDATE public.solicitud_deshabilitacion_tarea SET vigente=FALSE,version=version+1,fecha_actualizacion=NOW() WHERE id_tarea=?", taskId);
    }

    public int actualizarCabecera(int solicitudId, String snapshotHash, boolean incrementarRevision) {
        return jdbc.update("""
                UPDATE public.solicitud_deshabilitacion_checklist
                SET snapshot_hash=?,revision=revision+?,fecha_actualizacion=NOW() WHERE id_solicitud=?
                """, snapshotHash, incrementarRevision ? 1 : 0, solicitudId);
    }

    public Optional<Tarea> tarea(int solicitudId, long taskId, boolean bloquear) {
        return tareas(solicitudId, bloquear).stream().filter(t -> t.id() == taskId).findFirst();
    }

    public boolean marcar(int solicitudId, long taskId, long version, boolean completada, int actorId) {
        int changed = jdbc.update("""
                UPDATE public.solicitud_deshabilitacion_tarea SET completada=?,version=version+1,
                    id_funcionario_ultima_marca=?,fecha_ultima_marca=NOW(),fecha_actualizacion=NOW()
                WHERE id_solicitud=? AND id_tarea=? AND version=? AND vigente=TRUE
                """, completada, actorId, solicitudId, taskId, version);
        if (changed != 1) return false;
        jdbc.update("""
                INSERT INTO public.solicitud_deshabilitacion_tarea_evento
                    (id_tarea,tipo_evento,estado_anterior,estado_nuevo,id_funcionario_actor)
                VALUES (?, ?, ?, ?, ?)
                """,taskId,completada?"MARCADA_COMPLETA":"MARCADA_PENDIENTE",!completada,completada,actorId);
        jdbc.update("UPDATE public.solicitud_deshabilitacion_checklist SET revision=revision+1,fecha_actualizacion=NOW() WHERE id_solicitud=?", solicitudId);
        return true;
    }

    public record Cabecera(long revision, String snapshotHash) {}
    public record NuevaTarea(String clave, String tipoRelacion, int idRelacion, String categoria,
            String titulo, String detalle, String huella, String snapshot) {}
    public record Tarea(long id, String clave, String tipoRelacion, int idRelacion, String categoria,
            String titulo, String detalle, boolean vigente, boolean completada, long version,
            String huella, String snapshot,Integer idFuncionarioUltimaMarca,String ultimaMarcaNombre,
            OffsetDateTime fechaUltimaMarca, String tipoActivo, String modeloActivo, String numeroSerie) {}
}
