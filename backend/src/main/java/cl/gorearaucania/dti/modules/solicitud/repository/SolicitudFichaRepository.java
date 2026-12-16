package cl.gorearaucania.dti.modules.solicitud.repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import cl.gorearaucania.dti.modules.solicitud.entity.SolicitudFichaEntity;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

@Repository
public class SolicitudFichaRepository {
    private final SolicitudJpaQuery jpa;
    private final SolicitudFichaJpaRepository solicitudesJpa;

    @Autowired
    public SolicitudFichaRepository(SolicitudJpaQuery jpa, SolicitudFichaJpaRepository solicitudesJpa) {
        this.jpa = jpa;
        this.solicitudesJpa = solicitudesJpa;
    }

    public SolicitudFichaRepository(SolicitudJpaQuery jpa) {
        this(jpa, null);
    }

    public Optional<SolicitudPersistida> insertarSiNoExiste(String codigo, String tipo, String payloadJson) {
        List<SolicitudPersistida> insertadas = jpa.query("""
                INSERT INTO public.solicitud_ficha
                    (id_ticket, codigo_solicitud, tipo_solicitud,
                     datos_json_recibidos, estado_solicitud)
                VALUES (NULL, ?, CAST(? AS public.solicitud_ficha_tipo),
                        CAST(? AS jsonb), CAST('Recibida' AS public.solicitud_ficha_estado))
                ON CONFLICT (codigo_solicitud) DO NOTHING
                RETURNING id_solicitud, codigo_solicitud,
                          tipo_solicitud::text AS tipo_solicitud,
                          estado_solicitud::text AS estado_solicitud, fecha_recepcion
                """, SOLICITUD_ROW_MAPPER, codigo, tipo, payloadJson);
        return insertadas.stream().findFirst();
    }

    public Optional<SolicitudExistente> buscarPorCodigo(String codigo, String tipo, String payloadJson) {
        List<SolicitudExistente> existentes = jpa.query("""
                SELECT id_solicitud, codigo_solicitud,
                       tipo_solicitud::text AS tipo_solicitud,
                       estado_solicitud::text AS estado_solicitud, fecha_recepcion,
                       (tipo_solicitud = CAST(? AS public.solicitud_ficha_tipo)
                        AND datos_json_recibidos = CAST(? AS jsonb)) AS mismo_contenido
                FROM public.solicitud_ficha
                WHERE codigo_solicitud = ?
                """, SOLICITUD_EXISTENTE_ROW_MAPPER, tipo, payloadJson, codigo);
        return existentes.stream().findFirst();
    }

    public long contarSolicitudes(String busqueda, String tipo, boolean incluirProcesadas) {
        Long total = jpa.queryForObject("""
                SELECT COUNT(*)
                FROM public.solicitud_ficha sf
                WHERE ((?::boolean AND sf.estado_solicitud::text IN ('Procesada', 'Rechazado'))
                    OR (NOT ?::boolean AND sf.estado_solicitud::text IN ('Recibida', 'Pendiente')))
                  AND (?::text IS NULL OR sf.tipo_solicitud::text = ?)
                  AND (?::text IS NULL
                    OR regexp_replace(sf.codigo_solicitud, '[[:space:]-]', '', 'g') ILIKE ?
                    OR COALESCE(sf.datos_json_recibidos #>> '{usuario,rut}',
                                sf.datos_json_recibidos #>> '{funcionario,rut}', '') ILIKE ?
                    OR COALESCE(sf.datos_json_recibidos #>> '{usuario,nombre}',
                                sf.datos_json_recibidos #>> '{usuario,nombreCompleto}',
                                sf.datos_json_recibidos #>> '{funcionario,nombre}',
                                sf.datos_json_recibidos #>> '{funcionario,nombreCompleto}', '') ILIKE ?)
                """, Long.class, incluirProcesadas, incluirProcesadas, tipo, tipo, busqueda, patronCodigo(busqueda), patron(busqueda), patron(busqueda));
        return total == null ? 0 : total;
    }

    public long contarSolicitudes(String busqueda, String tipo) {
        return contarSolicitudes(busqueda, tipo, false);
    }

    public SolicitudEstadosResumen contarEstadosActivos() {
        return jpa.queryForObject("""
                SELECT COUNT(*) FILTER (WHERE estado_solicitud = 'Recibida'::public.solicitud_ficha_estado) AS recibidas,
                       COUNT(*) FILTER (WHERE estado_solicitud = 'Pendiente'::public.solicitud_ficha_estado) AS pendientes
                FROM public.solicitud_ficha
                """, (rs, rowNum) -> new SolicitudEstadosResumen(rs.getLong("recibidas"), rs.getLong("pendientes")));
    }

    public List<SolicitudResumenRow> listarSolicitudes(String busqueda, String tipo, boolean incluirProcesadas, int limite, long offset) {
        return jpa.query("""
                SELECT sf.id_solicitud, sf.codigo_solicitud,
                       sf.tipo_solicitud::text AS tipo_solicitud,
                       COALESCE(NULLIF(BTRIM(sf.datos_json_recibidos #>> '{usuario,rut}'), ''),
                                NULLIF(BTRIM(sf.datos_json_recibidos #>> '{funcionario,rut}'), '')) AS rut_funcionario,
                       COALESCE(NULLIF(BTRIM(sf.datos_json_recibidos #>> '{usuario,nombre}'), ''),
                                NULLIF(BTRIM(sf.datos_json_recibidos #>> '{usuario,nombreCompleto}'), ''),
                                NULLIF(BTRIM(sf.datos_json_recibidos #>> '{funcionario,nombre}'), ''),
                                NULLIF(BTRIM(sf.datos_json_recibidos #>> '{funcionario,nombreCompleto}'), '')) AS nombre_funcionario,
                       sf.estado_solicitud::text AS estado_solicitud,
                       sf.fecha_recepcion
                FROM public.solicitud_ficha sf
                WHERE ((?::boolean AND sf.estado_solicitud::text IN ('Procesada', 'Rechazado'))
                    OR (NOT ?::boolean AND sf.estado_solicitud::text IN ('Recibida', 'Pendiente')))
                  AND (?::text IS NULL OR sf.tipo_solicitud::text = ?)
                  AND (?::text IS NULL
                    OR regexp_replace(sf.codigo_solicitud, '[[:space:]-]', '', 'g') ILIKE ?
                    OR COALESCE(sf.datos_json_recibidos #>> '{usuario,rut}',
                                sf.datos_json_recibidos #>> '{funcionario,rut}', '') ILIKE ?
                    OR COALESCE(sf.datos_json_recibidos #>> '{usuario,nombre}',
                                sf.datos_json_recibidos #>> '{usuario,nombreCompleto}',
                                sf.datos_json_recibidos #>> '{funcionario,nombre}',
                                sf.datos_json_recibidos #>> '{funcionario,nombreCompleto}', '') ILIKE ?)
                ORDER BY sf.fecha_recepcion DESC, sf.id_solicitud DESC
                LIMIT ? OFFSET ?
                """, (rs, rowNum) -> new SolicitudResumenRow(
                        rs.getInt("id_solicitud"), rs.getString("codigo_solicitud"),
                        rs.getString("tipo_solicitud"), rs.getString("rut_funcionario"),
                        rs.getString("nombre_funcionario"), rs.getString("estado_solicitud"),
                        rs.getObject("fecha_recepcion", OffsetDateTime.class)),
                incluirProcesadas, incluirProcesadas, tipo, tipo, busqueda, patronCodigo(busqueda), patron(busqueda), patron(busqueda), limite, offset);
    }

    public List<SolicitudResumenRow> listarSolicitudes(String busqueda, String tipo, int limite, long offset) {
        return listarSolicitudes(busqueda, tipo, false, limite, offset);
    }

    public Optional<SolicitudDetalleRow> buscarPorId(Integer id) {
        return solicitudesJpa.findById(id).map(SolicitudFichaRepository::detalle);
    }

    public Optional<String> buscarPreparacion(Integer id) {
        return solicitudesJpa.findById(id).map(SolicitudFichaEntity::getDatosPreparacion)
                .filter(value -> value != null);
    }

    public Optional<SnapshotAprobacionRow> buscarSnapshotAprobacion(Integer id) {
        return jpa.query("""
                SELECT a.resumen_cambios::text AS resumen,
                       a.id_funcionario_ti_registro AS id_responsable,
                       NULLIF(CONCAT_WS(' ', NULLIF(BTRIM(f.primer_nombre), ''),
                                            NULLIF(BTRIM(f.segundo_nombre), ''),
                                            NULLIF(BTRIM(f.primer_apellido), ''),
                                            NULLIF(BTRIM(f.segundo_apellido), '')), '') AS responsable,
                       a.fecha_procesamiento
                FROM public.auditoria_ficha a
                LEFT JOIN public.funcionario f
                  ON f.id_funcionario = a.id_funcionario_ti_registro
                WHERE a.id_solicitud = ?
                  AND a.accion_realizada IN ('Aprobacion_Habilitacion'::public.auditoria_ficha_accion,
                                             'Aprobacion_Deshabilitacion'::public.auditoria_ficha_accion)
                ORDER BY a.fecha_procesamiento DESC, a.id_auditoria DESC
                LIMIT 1
                """, (rs, rowNum) -> new SnapshotAprobacionRow(
                    rs.getString("resumen"),
                    (Integer) rs.getObject("id_responsable"),
                    rs.getString("responsable"),
                    rs.getObject("fecha_procesamiento", OffsetDateTime.class)), id).stream().findFirst();
    }

    public Optional<PreparacionGuardada> actualizarPreparacion(Integer id, int revisionEsperada, String progresoJson) {
        List<PreparacionGuardada> resultados = jpa.query("""
                UPDATE public.solicitud_ficha
                SET datos_json_preparacion = jsonb_set(CAST(? AS jsonb), '{revision}', to_jsonb(?::integer), true),
                    estado_solicitud = CASE
                        WHEN estado_solicitud = 'Recibida'::public.solicitud_ficha_estado
                        THEN 'Pendiente'::public.solicitud_ficha_estado
                        ELSE estado_solicitud
                    END
                WHERE id_solicitud = ?
                  AND estado_solicitud NOT IN ('Procesada'::public.solicitud_ficha_estado,
                                               'Rechazado'::public.solicitud_ficha_estado)
                  AND COALESCE((datos_json_preparacion->>'revision')::integer, 0) = ?
                RETURNING datos_json_preparacion::text, estado_solicitud::text AS estado_solicitud
                """, (rs, rowNum) -> new PreparacionGuardada(rs.getString("datos_json_preparacion"),
                        rs.getString("estado_solicitud")), progresoJson, revisionEsperada + 1, id, revisionEsperada);
        return resultados.stream().findFirst();
    }

    public Optional<PreparacionGuardada> actualizarUsuarioPreparacion(Integer id, int revisionEsperada, String usuarioJson) {
        List<PreparacionGuardada> resultados = jpa.query("""
                UPDATE public.solicitud_ficha
                SET datos_json_preparacion = jsonb_set(
                    jsonb_set(COALESCE(datos_json_preparacion, '{"schemaVersion":2}'::jsonb),
                              '{usuario}', CAST(? AS jsonb), true),
                    '{revision}', to_jsonb(?::integer), true),
                    estado_solicitud = CASE
                        WHEN estado_solicitud = 'Recibida'::public.solicitud_ficha_estado
                        THEN 'Pendiente'::public.solicitud_ficha_estado
                        ELSE estado_solicitud
                    END
                WHERE id_solicitud = ?
                  AND estado_solicitud NOT IN ('Procesada'::public.solicitud_ficha_estado,
                                               'Rechazado'::public.solicitud_ficha_estado)
                  AND COALESCE((datos_json_preparacion->>'revision')::integer, 0) = ?
                RETURNING datos_json_preparacion::text, estado_solicitud::text AS estado_solicitud
                """, (rs, rowNum) -> new PreparacionGuardada(rs.getString("datos_json_preparacion"),
                        rs.getString("estado_solicitud")), usuarioJson, revisionEsperada + 1,
                id, revisionEsperada);
        return resultados.stream().findFirst();
    }


    public Optional<String> estadoSolicitud(Integer id) {
        return solicitudesJpa.findById(id).map(SolicitudFichaEntity::getEstado);
    }

    private static SolicitudDetalleRow detalle(SolicitudFichaEntity entity) {
        return new SolicitudDetalleRow(entity.getId(), entity.getCodigo(), entity.getTipo(), entity.getEstado(),
                entity.getFechaRecepcion(), entity.getDatosRecibidos());
    }

    public Optional<SolicitudProcesoRow> bloquearParaProceso(Integer id) {
        return jpa.query("""
                SELECT id_solicitud, codigo_solicitud, tipo_solicitud::text AS tipo_solicitud,
                       estado_solicitud::text AS estado_solicitud,
                       datos_json_recibidos::text AS datos_json_recibidos,
                       datos_json_preparacion::text AS datos_json_preparacion
                FROM public.solicitud_ficha
                WHERE id_solicitud = ?
                FOR UPDATE
                """, (rs, rowNum) -> new SolicitudProcesoRow(rs.getInt("id_solicitud"),
                rs.getString("codigo_solicitud"), rs.getString("tipo_solicitud"),
                rs.getString("estado_solicitud"), rs.getString("datos_json_recibidos"),
                rs.getString("datos_json_preparacion")), id).stream().findFirst();
    }

    public int marcarProcesada(Integer id) {
        return jpa.update("""
                UPDATE public.solicitud_ficha
                SET estado_solicitud = 'Procesada'::public.solicitud_ficha_estado
                WHERE id_solicitud = ?
                """, id);
    }

    public Optional<String> buscarSnapshotDeshabilitacion(Integer id) {
        return jpa.query("""
                SELECT resumen_cambios::text FROM public.auditoria_ficha
                WHERE id_solicitud=? AND accion_realizada='Aprobacion_Deshabilitacion'::public.auditoria_ficha_accion
                ORDER BY fecha_procesamiento DESC,id_auditoria DESC LIMIT 1
                """,(rs,n)->rs.getString(1),id).stream().findFirst();
    }

    private static String patron(String busqueda) {
        return busqueda == null ? null : "%" + busqueda.replace("\\", "\\\\")
                .replace("%", "\\%").replace("_", "\\_") + "%";
    }

    private static String patronCodigo(String busqueda) {
        if (busqueda == null) return null;
        String normalizado = busqueda.replaceAll("[\\s-]", "");
        return normalizado.isEmpty() ? null : patron(normalizado);
    }

    private static final SolicitudJpaQuery.RowMapper<SolicitudPersistida> SOLICITUD_ROW_MAPPER = (rs, rowNum) ->
            new SolicitudPersistida(
                    rs.getInt("id_solicitud"), rs.getString("codigo_solicitud"),
                    rs.getString("tipo_solicitud"), rs.getString("estado_solicitud"),
                    rs.getObject("fecha_recepcion", OffsetDateTime.class));

    private static final SolicitudJpaQuery.RowMapper<SolicitudExistente> SOLICITUD_EXISTENTE_ROW_MAPPER = (rs, rowNum) ->
            new SolicitudExistente(
                    new SolicitudPersistida(
                            rs.getInt("id_solicitud"), rs.getString("codigo_solicitud"),
                            rs.getString("tipo_solicitud"), rs.getString("estado_solicitud"),
                            rs.getObject("fecha_recepcion", OffsetDateTime.class)),
                    rs.getBoolean("mismo_contenido"));

    public record SolicitudPersistida(
            Integer idSolicitud,
            String codigoSolicitud,
            String tipoSolicitud,
            String estadoSolicitud,
            OffsetDateTime fechaRecepcion) {}

    public record SolicitudResumenRow(
            Integer idSolicitud,
            String codigoSolicitud,
            String tipoSolicitud,
            String rutFuncionario,
            String nombreFuncionario,
            String estadoSolicitud,
            OffsetDateTime fechaRecepcion) {}

    public record SolicitudDetalleRow(
            Integer idSolicitud,
            String codigoSolicitud,
            String tipoSolicitud,
            String estadoSolicitud,
            OffsetDateTime fechaRecepcion,
            String datosJsonRecibidos) {}

    public record SolicitudExistente(SolicitudPersistida solicitud, boolean mismoContenido) {}

    public record SolicitudProcesoRow(Integer idSolicitud, String codigoSolicitud, String tipoSolicitud,
                                      String estadoSolicitud, String datosJsonRecibidos,
                                      String datosJsonPreparacion) {}

    public record PreparacionGuardada(String datosJsonPreparacion, String estadoSolicitud) {}

    public record SolicitudEstadosResumen(long recibidas, long pendientes) {}

    public record SnapshotAprobacionRow(String resumenJson, Integer idFuncionarioResponsable,
                                        String nombreResponsable, OffsetDateTime fechaProcesamiento) {}
}
