package cl.gorearaucania.dti.modules.solicitud.repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class SolicitudDeshabilitacionRepository {
    private final JdbcTemplate jdbc;

    public SolicitudDeshabilitacionRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Optional<SolicitudRow> buscarSolicitud(int id, boolean bloquear) {
        String sql = """
                SELECT id_solicitud,codigo_solicitud,tipo_solicitud::text,estado_solicitud::text,
                       fecha_recepcion,datos_json_recibidos::text
                FROM public.solicitud_ficha WHERE id_solicitud=?
                """ + (bloquear ? " FOR UPDATE" : "");
        return jdbc.query(sql, (rs, n) -> new SolicitudRow(rs.getInt(1), rs.getString(2), rs.getString(3),
                rs.getString(4), rs.getObject(5, OffsetDateTime.class), rs.getString(6)), id).stream().findFirst();
    }

    public int marcarPendienteSiRecibida(int solicitudId) {
        return jdbc.update("""
                UPDATE public.solicitud_ficha
                SET estado_solicitud='Pendiente'::public.solicitud_ficha_estado
                WHERE id_solicitud=? AND estado_solicitud='Recibida'::public.solicitud_ficha_estado
                """, solicitudId);
    }

    public int contarRutNormalizado(String rutNormalizado) {
        Integer total = jdbc.queryForObject("""
                SELECT COUNT(*) FROM public.funcionario
                WHERE REGEXP_REPLACE(UPPER(rut), '[^0-9K]', '', 'g') = ?
                """, Integer.class, rutNormalizado);
        return total == null ? 0 : total;
    }

    public List<FuncionarioRow> buscarFuncionarioPorRut(String rutNormalizado, boolean bloquear) {
        String sql = """
                SELECT f.id_funcionario,f.rut,
                       CONCAT_WS(' ',NULLIF(BTRIM(f.primer_nombre),''),NULLIF(BTRIM(f.segundo_nombre),''),
                           NULLIF(BTRIM(f.primer_apellido),''),NULLIF(BTRIM(f.segundo_apellido),'')) AS nombre,
                       f.correo_institucional,u.nombre_unidad_org AS unidad,f.cargo,
                       f.estado_operativo::text AS estado_operativo
                FROM public.funcionario f
                JOIN public.unidad_organizacional u ON u.id_unidad_org=f.id_unidad_org
                WHERE REGEXP_REPLACE(UPPER(f.rut), '[^0-9K]', '', 'g')=?
                ORDER BY f.id_funcionario
                """ + (bloquear ? " FOR UPDATE OF f" : "");
        return jdbc.query(sql, (rs, n) -> new FuncionarioRow(rs.getInt("id_funcionario"), rs.getString("rut"),
                rs.getString("nombre"), rs.getString("correo_institucional"), rs.getString("unidad"),
                rs.getString("cargo"), rs.getString("estado_operativo")), rutNormalizado.replace("-",""));
    }

    public List<ActivoRow> listarActivosFuncionario(int funcionarioId) {
        return listarActivosFuncionario(funcionarioId,false);
    }
    public List<ActivoRow> listarActivosFuncionario(int funcionarioId,boolean bloquear) {
        if (bloquear) {
            // Orden compartido con asignaciones y correcciones: funcionario (bloqueado por el servicio),
            // luego activos por ID y finalmente asignaciones por ID.
            jdbc.query("""
                    SELECT ai.id_activo
                    FROM public.asignacion_activo aa
                    JOIN public.activo_inventario ai ON ai.id_activo=aa.id_activo
                    WHERE aa.id_funcionario=? AND aa.estado_custodia IN (
                        'Vigente'::public.asignacion_estado_custodia,
                        'Pendiente_Correccion'::public.asignacion_estado_custodia)
                    ORDER BY ai.id_activo FOR UPDATE OF ai
                    """,(rs,n)->rs.getInt(1),funcionarioId);
            jdbc.query("""
                    SELECT id_asignacion FROM public.asignacion_activo
                    WHERE id_funcionario=? AND estado_custodia IN (
                        'Vigente'::public.asignacion_estado_custodia,
                        'Pendiente_Correccion'::public.asignacion_estado_custodia)
                    ORDER BY id_asignacion FOR UPDATE
                    """,(rs,n)->rs.getInt(1),funcionarioId);
        }
        String sql="""
                SELECT aa.id_asignacion,ai.id_activo,ai.identificador_visual,te.nombre_tipo,
                       ai.marca,ai.modelo,ai.numero_serie,ai.estado_operativo::text AS estado_activo,
                       ai.id_bodega,aa.estado_custodia::text AS estado_custodia,
                       (SELECT COUNT(*) FROM public.asignacion_activo otra
                        WHERE otra.id_activo=ai.id_activo AND otra.estado_custodia IN (
                            'Vigente'::public.asignacion_estado_custodia,
                            'Pendiente_Correccion'::public.asignacion_estado_custodia)) AS custodias_vigentes,
                       EXISTS(SELECT 1 FROM public.solicitud_correccion sc
                        WHERE sc.id_asignacion=aa.id_asignacion
                          AND sc.estado_solicitud='Pendiente'::public.correccion_estado) AS correccion_pendiente
                FROM public.asignacion_activo aa
                JOIN public.activo_inventario ai ON ai.id_activo=aa.id_activo
                JOIN public.tipo_equipo te ON te.id_tipo_equipo=ai.id_tipo_equipo
                WHERE aa.id_funcionario=? AND aa.estado_custodia IN (
                    'Vigente'::public.asignacion_estado_custodia,
                    'Pendiente_Correccion'::public.asignacion_estado_custodia)
                ORDER BY ai.id_activo,aa.id_asignacion
                """;
        return jdbc.query(sql, (rs, n) -> new ActivoRow(rs.getInt("id_asignacion"), rs.getInt("id_activo"),
                rs.getString("identificador_visual"), rs.getString("nombre_tipo"), rs.getString("marca"),
                rs.getString("modelo"), rs.getString("numero_serie"), rs.getString("estado_activo"),
                (Integer) rs.getObject("id_bodega"), rs.getString("estado_custodia"),
                rs.getInt("custodias_vigentes"),rs.getBoolean("correccion_pendiente")), funcionarioId);
    }

    public List<AccesoRow> listarAccesosHabilitados(int funcionarioId) {
        return listarAccesosHabilitados(funcionarioId,false);
    }
    public List<AccesoRow> listarAccesosHabilitados(int funcionarioId,boolean bloquear) {
        String sql="""
                SELECT a.id_acceso,s.id_sistema,s.codigo_catalogo,s.grupo,s.subgrupo,s.nombre_sistema,
                       a.estado_acceso::text AS estado,a.permiso_carpeta::text AS permiso_carpeta,a.observaciones
                FROM public.acceso_funcionario a
                JOIN public.sistema_institucional s ON s.id_sistema=a.id_sistema
                WHERE a.id_funcionario=? AND a.estado_acceso='Habilitado'::public.acceso_estado
                ORDER BY s.grupo,s.subgrupo NULLS FIRST,s.nombre_sistema,s.id_sistema
                """ + (bloquear ? " FOR UPDATE OF a" : "");
        return jdbc.query(sql, (rs, n) -> new AccesoRow(rs.getInt("id_acceso"),rs.getInt("id_sistema"),
                rs.getString("codigo_catalogo"),rs.getString("grupo"),rs.getString("subgrupo"),
                rs.getString("nombre_sistema"),rs.getString("estado"),rs.getString("permiso_carpeta"),
                rs.getString("observaciones")), funcionarioId);
    }

    public List<GrupoCorreoRow> listarGruposHabilitados(int funcionarioId) {
        return listarGruposHabilitados(funcionarioId,false);
    }
    public List<GrupoCorreoRow> listarGruposHabilitados(int funcionarioId,boolean bloquear) {
        String sql="""
                SELECT gc.id_grupo_correo,gc.nombre,gc.correo,fgc.estado::text AS estado
                FROM public.funcionario_grupo_correo fgc
                JOIN public.grupo_correo gc ON gc.id_grupo_correo=fgc.id_grupo_correo
                WHERE fgc.id_funcionario=? AND fgc.estado='Habilitado'::public.acceso_estado
                ORDER BY gc.nombre,gc.correo,gc.id_grupo_correo
                """ + (bloquear ? " FOR UPDATE OF fgc" : "");
        return jdbc.query(sql,(rs,n)->new GrupoCorreoRow(rs.getInt(1),rs.getString(2),rs.getString(3),rs.getString(4)),funcionarioId);
    }

    public List<SubordinadoRow> listarSubordinados(int funcionarioId) {
        return listarSubordinados(funcionarioId,false);
    }
    public List<SubordinadoRow> listarSubordinados(int funcionarioId,boolean bloquear) {
        String sql="""
                SELECT id_funcionario,rut,CONCAT_WS(' ',NULLIF(BTRIM(primer_nombre),''),NULLIF(BTRIM(segundo_nombre),''),
                    NULLIF(BTRIM(primer_apellido),''),NULLIF(BTRIM(segundo_apellido),'')) AS nombre,cargo
                FROM public.funcionario WHERE id_jefe_directo=? ORDER BY primer_apellido,primer_nombre,id_funcionario
                """+(bloquear?" FOR UPDATE":"");
        return jdbc.query(sql,(rs,n)->new SubordinadoRow(rs.getInt(1),rs.getString(2),rs.getString(3),rs.getString(4)),funcionarioId);
    }

    public List<CorreccionPendienteRow> listarCorreccionesPendientes(int funcionarioId, boolean bloquear) {
        return jdbc.query("""
                SELECT sc.id_correccion,sc.id_asignacion,aa.id_activo,sc.id_funcionario_solicita,sc.motivo_correccion
                FROM public.solicitud_correccion sc
                JOIN public.asignacion_activo aa ON aa.id_asignacion=sc.id_asignacion
                WHERE aa.id_funcionario=? AND sc.estado_solicitud='Pendiente'::public.correccion_estado
                ORDER BY sc.id_correccion
                """ + (bloquear ? " FOR UPDATE OF sc" : ""),
                (rs,n)->new CorreccionPendienteRow(rs.getInt("id_correccion"),rs.getInt("id_asignacion"),
                        rs.getInt("id_activo"),rs.getInt("id_funcionario_solicita"),rs.getString("motivo_correccion")),
                funcionarioId);
    }

    public int cancelarCorreccion(int correccionId, int actorId) {
        return jdbc.update("""
                UPDATE public.solicitud_correccion
                SET estado_solicitud='Cancelada'::public.correccion_estado,
                    id_funcionario_aprueba=?,fecha_respuesta=NOW()
                WHERE id_correccion=? AND estado_solicitud='Pendiente'::public.correccion_estado
                """,actorId,correccionId);
    }

    public int quitarRelacionesJefatura(int jefeId) {
        return jdbc.update("""
                UPDATE public.funcionario SET id_jefe_directo=NULL,fecha_actualizacion=NOW()
                WHERE id_jefe_directo=?
                """,jefeId);
    }

    public List<String> solicitudesRelacionadas(String rutNormalizado, int solicitudActual) {
        return jdbc.query("""
                SELECT codigo_solicitud || ' · ' || estado_solicitud::text
                FROM public.solicitud_ficha
                WHERE id_solicitud<>? AND tipo_solicitud='Deshabilitacion'::public.solicitud_ficha_tipo
                  AND estado_solicitud IN ('Recibida'::public.solicitud_ficha_estado,
                    'Pendiente'::public.solicitud_ficha_estado,'En Proceso'::public.solicitud_ficha_estado)
                  AND REGEXP_REPLACE(UPPER(COALESCE(datos_json_recibidos #>> '{usuario,rut}',
                    datos_json_recibidos #>> '{funcionario,rut}','')), '[^0-9K]', '', 'g')=?
                ORDER BY id_solicitud
                """,(rs,n)->rs.getString(1),solicitudActual,rutNormalizado);
    }

    public int devolverEstadoOperativo(int funcionarioId, int responsableId) {
        return jdbc.update("""
                UPDATE public.funcionario SET estado_operativo='Desactivado'::public.funcionario_estado_operativo,
                    fecha_actualizacion=NOW()
                WHERE id_funcionario=? AND estado_operativo='Activo'::public.funcionario_estado_operativo
                """,funcionarioId);
    }

    public int deshabilitarAccesos(int funcionarioId, int responsableId) {
        return jdbc.update("""
                UPDATE public.acceso_funcionario SET estado_acceso='Deshabilitado'::public.acceso_estado,
                    id_funcionario_ti_registro=?,fecha_actualizacion=NOW()
                WHERE id_funcionario=? AND estado_acceso='Habilitado'::public.acceso_estado
                """,responsableId,funcionarioId);
    }

    public int deshabilitarGrupos(int funcionarioId) {
        return jdbc.update("""
                UPDATE public.funcionario_grupo_correo SET estado='Deshabilitado'::public.acceso_estado,
                    fecha_actualizacion=NOW()
                WHERE id_funcionario=? AND estado='Habilitado'::public.acceso_estado
                """,funcionarioId);
    }

    public AuditoriaRow insertarAuditoria(int solicitudId,int funcionarioId,int responsableId,String resumen) {
        return jdbc.queryForObject("""
                INSERT INTO public.auditoria_ficha(id_solicitud,id_funcionario,id_funcionario_ti_registro,
                    accion_realizada,resumen_cambios)
                VALUES (?, ?, ?, 'Aprobacion_Deshabilitacion'::public.auditoria_ficha_accion, CAST(? AS jsonb))
                RETURNING id_auditoria,fecha_procesamiento
                """,(rs,n)->new AuditoriaRow(rs.getInt(1),rs.getObject(2,OffsetDateTime.class)),
                solicitudId,funcionarioId,responsableId,resumen);
    }

    public int marcarProcesada(int solicitudId) {
        return jdbc.update("UPDATE public.solicitud_ficha SET estado_solicitud='Procesada'::public.solicitud_ficha_estado WHERE id_solicitud=? AND estado_solicitud IN ('Recibida'::public.solicitud_ficha_estado,'Pendiente'::public.solicitud_ficha_estado,'En Proceso'::public.solicitud_ficha_estado)",solicitudId);
    }

    public record SolicitudRow(int id,String codigo,String tipo,String estado,OffsetDateTime recepcion,String json) {}
    public record FuncionarioRow(int id,String rut,String nombre,String correoInstitucional,String unidad,String cargo,String estado) {}
    public record ActivoRow(int idAsignacion,int idActivo,String identificador,String tipo,String marca,String modelo,String serie,
            String estadoActivo,Integer idBodega,String estadoCustodia,int custodiasVigentes,boolean correccionPendiente) {}
    public record AccesoRow(int idAcceso,int idSistema,String codigo,String categoria,String subcategoria,String nombre,
            String estado,String permiso,String perfiles) {}
    public record GrupoCorreoRow(int id,String nombre,String correo,String estado) {}
    public record SubordinadoRow(int id,String rut,String nombre,String cargo) {}
    public record CorreccionPendienteRow(int idCorreccion,int idAsignacion,int idActivo,int idSolicitante,String motivo) {}
    public record AuditoriaRow(int id,OffsetDateTime fecha) {}
}
