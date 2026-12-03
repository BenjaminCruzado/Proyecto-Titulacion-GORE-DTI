package cl.gorearaucania.dti.modules.acceso.repository;

import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.CambioAccesoDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.GrupoCorreoFuncionarioDto;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class AccesoRepository {
    private final JdbcTemplate jdbc;

    public AccesoRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean existeFuncionario(Integer id) {
        Boolean existe = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM public.funcionario WHERE id_funcionario = ?)",
                Boolean.class, id);
        return Boolean.TRUE.equals(existe);
    }

    public String bloquearEstadoFuncionario(Integer id) {
        List<String> estados = jdbc.query("SELECT estado_operativo::text FROM public.funcionario WHERE id_funcionario=? FOR UPDATE",
                (rs, rowNum) -> rs.getString(1), id);
        return estados.isEmpty() ? null : estados.getFirst();
    }

    public List<MethasysAsignadoRow> buscarMethasysHabilitados(Integer funcionarioId) {
        return jdbc.query("""
                SELECT s.id_sistema, s.codigo_catalogo, s.subgrupo, s.nombre_sistema,
                       s.estado::text AS estado_sistema
                FROM public.acceso_funcionario a
                JOIN public.sistema_institucional s ON s.id_sistema = a.id_sistema
                WHERE a.id_funcionario = ?
                  AND s.grupo = 'Methasys'
                  AND s.estado = 'Activo'::public.sistema_estado
                  AND a.estado_acceso = 'Habilitado'::public.acceso_estado
                ORDER BY s.subgrupo NULLS FIRST, s.nombre_sistema, s.id_sistema
                """, (rs, rowNum) -> new MethasysAsignadoRow(rs.getInt("id_sistema"),
                rs.getString("codigo_catalogo"), rs.getString("subgrupo"),
                rs.getString("nombre_sistema"), rs.getString("estado_sistema")), funcionarioId);
    }

    public List<SistemaAccesoRow> listarSistemas(Integer funcionarioId, boolean incluirDeshabilitados) {
        return jdbc.query("""
                SELECT a.id_acceso, s.id_sistema, s.codigo_catalogo, s.grupo, s.subgrupo,
                       s.nombre_sistema, s.descripcion, s.estado::text AS estado_sistema,
                       COALESCE(a.estado_acceso::text, 'Deshabilitado') AS estado_acceso,
                       a.observaciones,
                       a.permiso_carpeta::text AS permiso_carpeta,
                       (s.grupo = 'Carpetas compartidas en Drive') AS es_carpeta_compartida
                FROM public.sistema_institucional s
                LEFT JOIN public.acceso_funcionario a
                  ON a.id_sistema = s.id_sistema AND a.id_funcionario = ?
                WHERE (? = TRUE OR a.estado_acceso = 'Habilitado'::public.acceso_estado
                       OR (a.observaciones IS NOT NULL AND btrim(a.observaciones) <> '')
                       OR s.grupo = 'Carpetas compartidas en Drive')
                ORDER BY s.grupo, s.subgrupo NULLS FIRST, s.nombre_sistema, s.id_sistema
                """, SISTEMA_ROW_MAPPER, funcionarioId, incluirDeshabilitados);
    }

    public List<GrupoCorreoFuncionarioDto> listarGruposCorreo(Integer funcionarioId, boolean incluirDeshabilitados) {
        return jdbc.query("""
                SELECT gc.id_grupo_correo, gc.nombre, gc.correo,
                       COALESCE(fgc.estado::text, 'Deshabilitado') AS estado_acceso
                FROM public.grupo_correo gc
                LEFT JOIN public.funcionario_grupo_correo fgc
                  ON fgc.id_grupo_correo = gc.id_grupo_correo AND fgc.id_funcionario = ?
                WHERE ? = TRUE OR fgc.estado = 'Habilitado'::public.acceso_estado
                ORDER BY gc.nombre, gc.correo, gc.id_grupo_correo
                """, (rs, rowNum) -> new GrupoCorreoFuncionarioDto(rs.getInt("id_grupo_correo"),
                rs.getString("nombre"), rs.getString("correo"), rs.getString("estado_acceso")),
                funcionarioId, incluirDeshabilitados);
    }

    public int habilitarGrupoCorreo(Integer funcionarioId, Integer grupoId) {
        return jdbc.update("""
                INSERT INTO public.funcionario_grupo_correo (id_funcionario, id_grupo_correo, estado)
                VALUES (?, ?, 'Habilitado'::public.acceso_estado)
                ON CONFLICT (id_funcionario, id_grupo_correo) DO UPDATE
                SET estado = 'Habilitado'::public.acceso_estado, fecha_actualizacion = NOW()
                WHERE funcionario_grupo_correo.estado = 'Deshabilitado'::public.acceso_estado
                """, funcionarioId, grupoId);
    }

    public int deshabilitarGrupoCorreo(Integer funcionarioId, Integer grupoId) {
        return jdbc.update("""
                UPDATE public.funcionario_grupo_correo
                SET estado = 'Deshabilitado'::public.acceso_estado, fecha_actualizacion = NOW()
                WHERE id_funcionario = ? AND id_grupo_correo = ?
                  AND estado = 'Habilitado'::public.acceso_estado
                """, funcionarioId, grupoId);
    }

    public Map<Integer, AccesoActualRow> obtenerAccesos(Integer funcionarioId, List<Integer> sistemaIds) {
        if (sistemaIds.isEmpty()) return Map.of();
        String placeholders = sistemaIds.stream().map(ignored -> "?").collect(Collectors.joining(","));
        Object[] args = new Object[sistemaIds.size() + 1];
        args[0] = funcionarioId;
        for (int i = 0; i < sistemaIds.size(); i++) args[i + 1] = sistemaIds.get(i);
        return jdbc.query("""
                SELECT id_acceso, id_sistema, estado_acceso::text AS estado_acceso
                FROM public.acceso_funcionario
                WHERE id_funcionario = ? AND id_sistema IN (%s)
                """.formatted(placeholders), rs -> {
            java.util.Map<Integer, AccesoActualRow> result = new java.util.HashMap<>();
            while (rs.next()) {
                result.put(rs.getInt("id_sistema"), new AccesoActualRow(
                        rs.getInt("id_acceso"), rs.getString("estado_acceso")));
            }
            return result;
        }, args);
    }

    public int actualizar(Integer idAcceso, Integer responsableId, String estado) {
        return jdbc.update("""
                UPDATE public.acceso_funcionario
                SET estado_acceso = CAST(? AS public.acceso_estado),
                    id_funcionario_ti_registro = ?,
                    fecha_actualizacion = NOW()
                WHERE id_acceso = ?
                """, estado, responsableId, idAcceso);
    }

    public int actualizarPermisoCarpeta(Integer funcionarioId, Integer idAcceso,
                                        String permisoAnterior, String permisoNuevo) {
        return jdbc.update("""
                UPDATE public.acceso_funcionario
                SET permiso_carpeta = CAST(? AS public.permiso_carpeta)
                WHERE id_acceso = ?
                  AND id_funcionario = ?
                  AND estado_acceso = 'Habilitado'::public.acceso_estado
                  AND permiso_carpeta IS NOT NULL
                  AND permiso_carpeta = CAST(? AS public.permiso_carpeta)
                """, permisoNuevo, idAcceso, funcionarioId, permisoAnterior);
    }

    public int actualizarEstadoPermisoCarpeta(Integer funcionarioId, Integer idAcceso, Integer responsableId,
                                               String estadoAnterior, String estadoNuevo,
                                               String permisoAnterior, String permisoNuevo) {
        return jdbc.update("""
                UPDATE public.acceso_funcionario
                SET estado_acceso = CAST(? AS public.acceso_estado),
                    permiso_carpeta = CAST(? AS public.permiso_carpeta),
                    id_funcionario_ti_registro = ?,
                    fecha_actualizacion = NOW()
                WHERE id_acceso = ? AND id_funcionario = ?
                  AND estado_acceso = CAST(? AS public.acceso_estado)
                  AND permiso_carpeta IS NOT DISTINCT FROM CAST(? AS public.permiso_carpeta)
                """, estadoNuevo, permisoNuevo, responsableId, idAcceso, funcionarioId,
                estadoAnterior, permisoAnterior);
    }

    public Integer crearCarpetaCompartida(Integer funcionarioId, Integer sistemaId, Integer responsableId,
                                           String permiso) {
        return jdbc.queryForObject("""
                INSERT INTO public.acceso_funcionario
                    (id_funcionario, id_sistema, id_funcionario_ti_registro, estado_acceso, permiso_carpeta)
                VALUES (?, ?, ?, 'Habilitado'::public.acceso_estado, CAST(? AS public.permiso_carpeta))
                RETURNING id_acceso
                """, Integer.class, funcionarioId, sistemaId, responsableId, permiso);
    }

    public int crear(Integer funcionarioId, Integer sistemaId, Integer responsableId, String estado) {
        return jdbc.update("""
                INSERT INTO public.acceso_funcionario
                    (id_funcionario, id_sistema, id_funcionario_ti_registro, estado_acceso)
                VALUES (?, ?, ?, CAST(? AS public.acceso_estado))
                """, funcionarioId, sistemaId, responsableId, estado);
    }

    public int actualizarPerfiles(Integer funcionarioId, Integer sistemaId, Integer responsableId,
                                  String observacionesAnteriores, String observacionesNuevas) {
        return jdbc.update("""
                INSERT INTO public.acceso_funcionario
                    (id_funcionario, id_sistema, id_funcionario_ti_registro, estado_acceso, observaciones)
                VALUES (?, ?, ?, 'Deshabilitado'::public.acceso_estado, ?)
                ON CONFLICT (id_funcionario, id_sistema) DO UPDATE
                SET observaciones = EXCLUDED.observaciones,
                    id_funcionario_ti_registro = EXCLUDED.id_funcionario_ti_registro,
                    fecha_actualizacion = NOW()
                WHERE acceso_funcionario.observaciones IS NOT DISTINCT FROM ?
                """, funcionarioId, sistemaId, responsableId, observacionesNuevas, observacionesAnteriores);
    }

    public AuditoriaInsertada insertarAuditoria(Integer funcionarioId, Integer responsableId, String jsonCambios) {
        return jdbc.queryForObject("""
                INSERT INTO public.auditoria_ficha
                    (id_solicitud, id_funcionario, id_funcionario_ti_registro,
                     accion_realizada, resumen_cambios)
                VALUES (NULL, ?, ?, CAST('Edicion_Directa' AS public.auditoria_ficha_accion), CAST(? AS jsonb))
                RETURNING id_auditoria, fecha_procesamiento
                """, (rs, rowNum) -> new AuditoriaInsertada(
                rs.getInt("id_auditoria"), rs.getObject("fecha_procesamiento", OffsetDateTime.class)),
                funcionarioId, responsableId, jsonCambios);
    }

    public long contarEventosHistorial(Integer funcionarioId) {
        Long total = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM public.auditoria_ficha
                WHERE id_funcionario = ?
                  AND (
                    (accion_realizada = 'Edicion_Directa'::public.auditoria_ficha_accion
                     AND resumen_cambios ->> 'tipo' = 'ActualizacionAccesos')
                    OR accion_realizada = 'Aprobacion_Habilitacion'::public.auditoria_ficha_accion
                    OR accion_realizada = 'Aprobacion_Deshabilitacion'::public.auditoria_ficha_accion
                  )
                """, Long.class, funcionarioId);
        return total == null ? 0 : total;
    }

    public List<HistorialRawRow> listarHistorial(Integer funcionarioId, int limit, long offset) {
        return jdbc.query("""
                SELECT a.id_auditoria, a.fecha_procesamiento,
                       a.id_funcionario_ti_registro,
                       concat_ws(' ', t.primer_nombre, t.segundo_nombre,
                                     t.primer_apellido, t.segundo_apellido) AS tecnico,
                       a.accion_realizada::text AS accion,
                       sf.codigo_solicitud,
                       sf.tipo_solicitud::text AS tipo_solicitud,
                       a.resumen_cambios::text AS resumen,
                       COALESCE(grupos.items::text, '[]') AS grupos_correo
                FROM public.auditoria_ficha a
                LEFT JOIN public.funcionario t ON t.id_funcionario = a.id_funcionario_ti_registro
                LEFT JOIN public.solicitud_ficha sf ON sf.id_solicitud = a.id_solicitud
                LEFT JOIN LATERAL (
                    SELECT jsonb_agg(jsonb_build_object(
                               'idGrupoCorreo', ids.id_text::integer,
                               'nombre', gc.nombre,
                               'correo', gc.correo
                           ) ORDER BY ids.ordinalidad) AS items
                    FROM jsonb_array_elements_text(
                        CASE
                            WHEN jsonb_typeof(a.resumen_cambios -> 'gruposCorreoIds') = 'array'
                            THEN a.resumen_cambios -> 'gruposCorreoIds'
                            ELSE '[]'::jsonb
                        END
                    ) WITH ORDINALITY AS ids(id_text, ordinalidad)
                    LEFT JOIN public.grupo_correo gc
                      ON gc.id_grupo_correo = CASE
                          WHEN ids.id_text ~ '^[0-9]+$' THEN ids.id_text::integer
                          ELSE NULL
                      END
                ) grupos ON TRUE
                WHERE a.id_funcionario = ?
                  AND (
                    (a.accion_realizada = 'Edicion_Directa'::public.auditoria_ficha_accion
                     AND a.resumen_cambios ->> 'tipo' = 'ActualizacionAccesos')
                    OR a.accion_realizada = 'Aprobacion_Habilitacion'::public.auditoria_ficha_accion
                    OR a.accion_realizada = 'Aprobacion_Deshabilitacion'::public.auditoria_ficha_accion
                  )
                ORDER BY a.fecha_procesamiento DESC, a.id_auditoria DESC
                LIMIT ? OFFSET ?
                """, (rs, rowNum) -> new HistorialRawRow(rs.getInt("id_auditoria"),
                rs.getObject("fecha_procesamiento", OffsetDateTime.class),
                rs.getInt("id_funcionario_ti_registro"), rs.getString("tecnico"),
                rs.getString("accion"), rs.getString("codigo_solicitud"), rs.getString("tipo_solicitud"),
                rs.getString("resumen"), rs.getString("grupos_correo")),
                funcionarioId, limit, offset);
    }

    public Map<Integer, String> buscarNombresSistemas(List<Integer> ids) {
        if (ids.isEmpty()) return Map.of();
        String placeholders = ids.stream().map(ignored -> "?").collect(Collectors.joining(","));
        return jdbc.query("""
                SELECT id_sistema, nombre_sistema
                FROM public.sistema_institucional
                WHERE id_sistema IN (%s)
                """.formatted(placeholders), rs -> {
            Map<Integer, String> nombres = new java.util.HashMap<>();
            while (rs.next()) nombres.put(rs.getInt("id_sistema"), rs.getString("nombre_sistema"));
            return nombres;
        }, ids.toArray());
    }

    private static final RowMapper<SistemaAccesoRow> SISTEMA_ROW_MAPPER = (rs, rowNum) -> new SistemaAccesoRow(
            rs.getObject("id_acceso", Integer.class), rs.getInt("id_sistema"),
            rs.getString("codigo_catalogo"), rs.getString("grupo"),
            rs.getString("subgrupo"), rs.getString("nombre_sistema"), rs.getString("descripcion"),
            rs.getString("estado_sistema"), rs.getString("estado_acceso"), rs.getString("observaciones"),
            rs.getString("permiso_carpeta"), rs.getBoolean("es_carpeta_compartida"));

    public record SistemaAccesoRow(Integer idAcceso, Integer idSistema, String codigoCatalogo, String grupo, String subgrupo,
                                   String nombreSistema, String descripcion, String estadoSistema,
                                   String estadoAcceso, String observaciones, String permisoCarpeta,
                                   boolean esCarpetaCompartida) {
        public SistemaAccesoRow(Integer idAcceso, Integer idSistema, String codigoCatalogo, String grupo,
                                String subgrupo, String nombreSistema, String descripcion, String estadoSistema,
                                String estadoAcceso, String observaciones, String permisoCarpeta) {
            this(idAcceso, idSistema, codigoCatalogo, grupo, subgrupo, nombreSistema, descripcion,
                    estadoSistema, estadoAcceso, observaciones, permisoCarpeta, permisoCarpeta != null);
        }
        public SistemaAccesoRow(Integer idSistema, String codigoCatalogo, String grupo, String subgrupo,
                                String nombreSistema, String descripcion, String estadoSistema,
                                String estadoAcceso, String observaciones, String permisoCarpeta) {
            this(null, idSistema, codigoCatalogo, grupo, subgrupo, nombreSistema, descripcion,
                    estadoSistema, estadoAcceso, observaciones, permisoCarpeta, permisoCarpeta != null);
        }
        public SistemaAccesoRow(Integer idSistema, String codigoCatalogo, String grupo, String subgrupo,
                                String nombreSistema, String descripcion, String estadoSistema,
                                String estadoAcceso) {
            this(null, idSistema, codigoCatalogo, grupo, subgrupo, nombreSistema, descripcion,
                    estadoSistema, estadoAcceso, null, null, false);
        }
    }
    public record MethasysAsignadoRow(Integer idSistema, String codigoCatalogo, String subgrupo,
                                      String nombreSistema, String estadoSistema) {}
    public record AccesoActualRow(Integer idAcceso, String estadoAcceso) {}
    public record AuditoriaInsertada(Integer idAuditoria, OffsetDateTime fecha) {}
    public record HistorialRawRow(Integer idAuditoria, OffsetDateTime fecha, Integer idFuncionarioTecnico,
                                  String funcionarioTecnico, String accion, String codigoSolicitud,
                                  String tipoSolicitud, String resumenJson, String gruposCorreoJson) {}
}
