package cl.gorearaucania.dti.modules.activo.repository;

import cl.gorearaucania.dti.modules.activo.dto.CorreccionDtos.SolicitudDto;
import cl.gorearaucania.dti.modules.activo.dto.CorreccionDtos.PeriodoCustodiaDto;
import java.time.OffsetDateTime;
import java.util.List;
import cl.gorearaucania.dti.modules.activo.repository.ActivoJpaQuery;
import cl.gorearaucania.dti.modules.activo.repository.ActivoJpaQuery.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class CorreccionRepository {
    private final ActivoJpaQuery jpa;
    public CorreccionRepository(ActivoJpaQuery jpa) { this.jpa = jpa; }

    public Integer activoIdAsignacion(Integer id) {
        List<Integer> rows=jpa.query("SELECT id_activo FROM public.asignacion_activo WHERE id_asignacion=?",
                (rs,n)->rs.getInt(1),id);
        return rows.isEmpty()?null:rows.getFirst();
    }
    public ReferenciaAsignacion referenciaAsignacion(Integer id) {
        List<ReferenciaAsignacion> rows=jpa.query("""
                SELECT id_asignacion,id_activo,id_funcionario
                FROM public.asignacion_activo WHERE id_asignacion=?
                """,(rs,n)->new ReferenciaAsignacion(rs.getInt(1),rs.getInt(2),rs.getInt(3)),id);
        return rows.isEmpty()?null:rows.getFirst();
    }
    public Integer funcionarioDeCorreccion(Integer id) {
        List<Integer> rows=jpa.query("""
                SELECT aa.id_funcionario FROM public.solicitud_correccion sc
                JOIN public.asignacion_activo aa ON aa.id_asignacion=sc.id_asignacion
                WHERE sc.id_correccion=?
                """,(rs,n)->rs.getInt(1),id);
        return rows.isEmpty()?null:rows.getFirst();
    }
    public String bloquearFuncionario(Integer id) {
        List<String> rows=jpa.query("""
                SELECT estado_operativo::text FROM public.funcionario
                WHERE id_funcionario=? FOR UPDATE
                """,(rs,n)->rs.getString(1),id);
        return rows.isEmpty()?null:rows.getFirst();
    }
    public SolicitudBase bloquearAsignacion(Integer id) {
        List<SolicitudBase> rows = jpa.query("""
                SELECT aa.id_asignacion, aa.id_activo, aa.id_funcionario, aa.estado_custodia::text,
                       ai.estado_operativo::text, ai.id_bodega
                FROM public.asignacion_activo aa
                JOIN public.activo_inventario ai ON ai.id_activo=aa.id_activo
                WHERE aa.id_asignacion=? FOR UPDATE OF aa
                """, (rs,n) -> new SolicitudBase(rs.getInt(1), rs.getInt(2), rs.getInt(3),
                rs.getString(4), rs.getString(5), (Integer)rs.getObject(6)), id);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    public boolean tienePendiente(Integer idAsignacion) {
        Boolean result = jpa.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM public.solicitud_correccion
                 WHERE id_asignacion=? AND estado_solicitud='Pendiente'::public.correccion_estado)
                """, Boolean.class, idAsignacion);
        return Boolean.TRUE.equals(result);
    }

    public Integer crearSolicitud(Integer idAsignacion, Integer requester, String motivo) {
        return jpa.queryForObject("""
                INSERT INTO public.solicitud_correccion
                    (id_asignacion,id_funcionario_solicita,estado_solicitud,fecha_solicitud,motivo_correccion)
                VALUES (?,?,'Pendiente'::public.correccion_estado,NOW(),?) RETURNING id_correccion
                """, Integer.class, idAsignacion, requester, motivo.trim());
    }

    public SolicitudLock bloquearSolicitud(Integer id) {
        List<SolicitudLock> rows = jpa.query("""
                SELECT sc.id_correccion, sc.id_asignacion, aa.id_activo, aa.id_funcionario,
                       sc.id_funcionario_solicita, sc.estado_solicitud::text, sc.motivo_correccion
                FROM public.solicitud_correccion sc
                JOIN public.asignacion_activo aa ON aa.id_asignacion=sc.id_asignacion
                WHERE sc.id_correccion=? FOR UPDATE OF sc
                """, (rs,n)->new SolicitudLock(rs.getInt(1),rs.getInt(2),rs.getInt(3),rs.getInt(4),
                rs.getInt(5),rs.getString(6),rs.getString(7)), id);
        return rows.isEmpty()?null:rows.getFirst();
    }

    public void bloquearActivo(Integer id) {
        jpa.query("SELECT id_activo FROM public.activo_inventario WHERE id_activo=? FOR UPDATE",
                (rs,n)->rs.getInt(1), id);
    }
    public List<AsignacionActual> asignacionesVigentes(Integer idActivo) {
        return jpa.query("""
                SELECT id_asignacion,id_funcionario FROM public.asignacion_activo
                WHERE id_activo=? AND estado_custodia='Vigente'::public.asignacion_estado_custodia
                ORDER BY id_asignacion FOR UPDATE
                """, (rs,n)->new AsignacionActual(rs.getInt(1),rs.getInt(2)), idActivo);
    }
    public int cerrarAdministrativamente(Integer idAsignacion) {
        return jpa.update("""
                UPDATE public.asignacion_activo SET estado_custodia='Devuelto'::public.asignacion_estado_custodia
                WHERE id_asignacion=? AND estado_custodia='Vigente'::public.asignacion_estado_custodia
                """, idAsignacion);
    }
    public int devolverActivoAStock(Integer idActivo) {
        return jpa.update("""
                UPDATE public.activo_inventario SET estado_operativo='Disponible'::public.activo_estado_operativo,
                    id_bodega=NULL WHERE id_activo=? AND estado_operativo='Asignado'::public.activo_estado_operativo
                """, idActivo);
    }
    public int resolver(Integer id, String estado, Integer actor) {
        return jpa.update("""
                UPDATE public.solicitud_correccion
                SET estado_solicitud=CAST(? AS public.correccion_estado),
                    id_funcionario_aprueba=?, fecha_respuesta=NOW()
                WHERE id_correccion=? AND estado_solicitud='Pendiente'::public.correccion_estado
                """, estado, actor, id);
    }
    private static final String SELECT = """
            SELECT sc.id_correccion, sc.id_asignacion, aa.id_activo, te.nombre_tipo,
                   ai.categoria_equipo::text AS categoria, ai.marca, ai.modelo, ai.numero_serie,
                   ai.identificador_visual, aa.id_funcionario, NULLIF(CONCAT_WS(' ',
                       NULLIF(BTRIM(f.primer_nombre),''),NULLIF(BTRIM(f.segundo_nombre),''),
                       NULLIF(BTRIM(f.primer_apellido),''),NULLIF(BTRIM(f.segundo_apellido),'')),'') AS funcionario,
                   f.rut, sc.id_funcionario_solicita,
                   NULLIF(CONCAT_WS(' ',NULLIF(BTRIM(s.primer_nombre),''),NULLIF(BTRIM(s.segundo_nombre),''),
                       NULLIF(BTRIM(s.primer_apellido),''),NULLIF(BTRIM(s.segundo_apellido),'')),'') AS solicitante,
                   sc.fecha_solicitud,sc.motivo_correccion,sc.estado_solicitud::text AS estado,
                   sc.id_funcionario_aprueba,
                   NULLIF(CONCAT_WS(' ',NULLIF(BTRIM(r.primer_nombre),''),NULLIF(BTRIM(r.segundo_nombre),''),
                       NULLIF(BTRIM(r.primer_apellido),''),NULLIF(BTRIM(r.segundo_apellido),'')),'') AS resolutor,
                   sc.fecha_respuesta,
                   CASE WHEN sc.estado_solicitud='Rechazada'::public.correccion_estado
                        THEN NULLIF(split_part(h.observacion, CHR(10)||'Motivo de rechazo: ', 2),'')
                        WHEN sc.estado_solicitud='Cancelada'::public.correccion_estado
                        THEN h.observacion END AS observacion_resolucion
            FROM public.solicitud_correccion sc
            JOIN public.asignacion_activo aa ON aa.id_asignacion=sc.id_asignacion
            JOIN public.activo_inventario ai ON ai.id_activo=aa.id_activo
            JOIN public.tipo_equipo te ON te.id_tipo_equipo=ai.id_tipo_equipo
            JOIN public.funcionario f ON f.id_funcionario=aa.id_funcionario
            JOIN public.funcionario s ON s.id_funcionario=sc.id_funcionario_solicita
            LEFT JOIN public.funcionario r ON r.id_funcionario=sc.id_funcionario_aprueba
            LEFT JOIN public.historial_activo h ON h.id_correccion=sc.id_correccion
            """;
    private static final RowMapper<SolicitudDto> MAPPER = (rs,n)->new SolicitudDto(
            rs.getInt("id_correccion"),rs.getInt("id_asignacion"),rs.getInt("id_activo"),rs.getString("nombre_tipo"),
            rs.getString("categoria"),rs.getString("marca"),rs.getString("modelo"),rs.getString("numero_serie"),
            rs.getString("identificador_visual"),rs.getInt("id_funcionario"),rs.getString("funcionario"),rs.getString("rut"),
            rs.getInt("id_funcionario_solicita"),rs.getString("solicitante"),rs.getObject("fecha_solicitud",OffsetDateTime.class),
            rs.getString("motivo_correccion"),rs.getString("estado"),(Integer)rs.getObject("id_funcionario_aprueba"),
            rs.getString("resolutor"),rs.getObject("fecha_respuesta",OffsetDateTime.class),rs.getString("observacion_resolucion"));

    public long contar(String estado) {
        Long n=jpa.queryForObject("SELECT COUNT(*) FROM public.solicitud_correccion WHERE estado_solicitud=CAST(? AS public.correccion_estado)",Long.class,estado);
        return n==null?0:n;
    }
    public List<SolicitudDto> listar(String estado,int limit,long offset) {
        return jpa.query(SELECT+" WHERE sc.estado_solicitud=CAST(? AS public.correccion_estado) ORDER BY sc.fecha_solicitud DESC,sc.id_correccion DESC LIMIT ? OFFSET ?",MAPPER,estado,limit,offset);
    }
    public SolicitudDto obtener(Integer id) {
        List<SolicitudDto> rows=jpa.query(SELECT+" WHERE sc.id_correccion=?",MAPPER,id);
        return rows.isEmpty()?null:rows.getFirst();
    }
    public long contarResueltos() {
        Long n=jpa.queryForObject("SELECT COUNT(*) FROM public.solicitud_correccion WHERE estado_solicitud IN ('Aprobada'::public.correccion_estado,'Rechazada'::public.correccion_estado,'Cancelada'::public.correccion_estado)",Long.class);
        return n==null?0:n;
    }
    public List<SolicitudDto> listarResueltos(int limit,long offset) {
        return jpa.query(SELECT+" WHERE sc.estado_solicitud IN ('Aprobada'::public.correccion_estado,'Rechazada'::public.correccion_estado,'Cancelada'::public.correccion_estado) ORDER BY sc.fecha_respuesta DESC NULLS LAST,sc.id_correccion DESC LIMIT ? OFFSET ?",MAPPER,limit,offset);
    }
    public List<PeriodoCustodiaDto> hojaVida(Integer idActivo) {
        return jpa.query("""
                SELECT aa.id_asignacion,aa.id_activo,
                       NULLIF(CONCAT_WS(' ',NULLIF(BTRIM(f.primer_nombre),''),NULLIF(BTRIM(f.segundo_nombre),''),
                           NULLIF(BTRIM(f.primer_apellido),''),NULLIF(BTRIM(f.segundo_apellido),'')),'') AS funcionario,
                       f.rut,aa.fecha_entrega,
                       (SELECT h.fecha_movimiento FROM public.historial_activo h
                        WHERE h.id_asignacion=aa.id_asignacion AND h.tipo_movimiento IN
                            ('Devolucion'::public.activo_tipo_movimiento,'Ingreso_Bodega'::public.activo_tipo_movimiento)
                        ORDER BY h.fecha_movimiento DESC,h.id_historial_activo DESC LIMIT 1) AS fecha_termino,
                       aa.estado_custodia='Vigente'::public.asignacion_estado_custodia AS vigente
                FROM public.asignacion_activo aa JOIN public.funcionario f ON f.id_funcionario=aa.id_funcionario
                WHERE aa.id_activo=?
                  AND NOT EXISTS (SELECT 1 FROM public.solicitud_correccion sc
                    WHERE sc.id_asignacion=aa.id_asignacion AND sc.estado_solicitud='Aprobada'::public.correccion_estado)
                ORDER BY aa.fecha_entrega DESC,aa.id_asignacion DESC
                """,(rs,n)->new PeriodoCustodiaDto(rs.getInt("id_asignacion"),rs.getInt("id_activo"),
                rs.getString("funcionario"),rs.getString("rut"),rs.getObject("fecha_entrega",OffsetDateTime.class),
                rs.getObject("fecha_termino",OffsetDateTime.class),rs.getBoolean("vigente")),idActivo);
    }
    public String tipoComputador(Integer idActivo) {
        List<String> rows=jpa.query("SELECT te.nombre_tipo FROM public.activo_inventario ai JOIN public.tipo_equipo te ON te.id_tipo_equipo=ai.id_tipo_equipo WHERE ai.id_activo=? AND te.requiere_detalle_pc",(rs,n)->rs.getString(1),idActivo);
        return rows.isEmpty()?null:rows.getFirst();
    }

    public record ReferenciaAsignacion(Integer idAsignacion,Integer idActivo,Integer idFuncionario) {}
    public record SolicitudBase(Integer idAsignacion,Integer idActivo,Integer idFuncionario,String estadoCustodia,String estadoActivo,Integer idBodega) {}
    public record SolicitudLock(Integer idCorreccion,Integer idAsignacion,Integer idActivo,Integer idFuncionario,Integer idSolicitante,String estado,String motivo) {}
    public record AsignacionActual(Integer idAsignacion,Integer idFuncionario) {}
}
