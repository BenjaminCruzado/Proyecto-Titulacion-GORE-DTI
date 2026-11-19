package cl.gorearaucania.dti.modules.activo.repository;

import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.ConteoDto;
import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.UbicacionDto;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class BodegaRepository {
    private final JdbcTemplate jdbc;

    public BodegaRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    private static final RowMapper<ActivoRow> ACTIVO_MAPPER = (rs, n) -> new ActivoRow(
            rs.getInt("id_activo"), rs.getString("identificador_visual"), rs.getString("tipo_equipo"),
            rs.getBoolean("requiere_detalle_pc"), rs.getString("categoria_equipo"), rs.getString("marca"),
            rs.getString("modelo"), rs.getString("numero_serie"), rs.getString("estado_operativo"),
            rs.getObject("fecha_ingreso", LocalDate.class), (Integer) rs.getObject("id_bodega"),
            rs.getString("ubicacion_bodega"), rs.getString("numero_resolucion_baja"),
            rs.getObject("fecha_resolucion_baja", LocalDate.class), rs.getString("marca_procesador"),
            rs.getString("modelo_familia_procesador"), rs.getString("modelo_especifico_procesador"),
            (Integer) rs.getObject("memoria_ram_gb"), (Integer) rs.getObject("almacenamiento_disco"),
            rs.getString("sistema_operativo"), rs.getString("version_so"), rs.getString("antivirus"),
            rs.getObject("id_detalle_computador") != null);

    private static final String ACTIVO_SELECT = """
            SELECT ai.id_activo, ai.identificador_visual, te.nombre_tipo AS tipo_equipo,
                   te.requiere_detalle_pc, ai.categoria_equipo::text AS categoria_equipo,
                   ai.marca, ai.modelo, ai.numero_serie, ai.estado_operativo::text AS estado_operativo,
                   ai.fecha_ingreso, ai.id_bodega, ub.nombre_bodega AS ubicacion_bodega,
                   ai.numero_resolucion_baja, ai.fecha_resolucion_baja,
                   cp.marca AS marca_procesador, cp.modelo_familia AS modelo_familia_procesador,
                   cp.modelo_especifico AS modelo_especifico_procesador,
                   dc.memoria_ram_gb, dc.almacenamiento_disco, dc.sistema_operativo,
                   dc.version_so, dc.antivirus, dc.id_activo AS id_detalle_computador
            FROM public.activo_inventario ai
            JOIN public.tipo_equipo te ON te.id_tipo_equipo = ai.id_tipo_equipo
            LEFT JOIN public.ubicacion_bodega ub ON ub.id_bodega = ai.id_bodega
            LEFT JOIN public.detalle_computador dc ON dc.id_activo = ai.id_activo
            LEFT JOIN public.cat_procesador cp ON cp.id_procesador = dc.id_procesador
            """;

    public List<ActivoRow> listar(int ubicacionId, String categoria, String estado, String q, int limit, long offset) {
        Query query = filtros(ubicacionId, categoria, estado, q);
        return jdbc.query(ACTIVO_SELECT + query.where + " ORDER BY ai.id_activo DESC LIMIT ? OFFSET ?",
                ACTIVO_MAPPER, append(query.args, limit, offset));
    }

    public long contar(int ubicacionId, String categoria, String estado, String q) {
        Query query = filtros(ubicacionId, categoria, estado, q);
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM public.activo_inventario ai " +
                "JOIN public.tipo_equipo te ON te.id_tipo_equipo = ai.id_tipo_equipo " + query.where,
                Long.class, query.args.toArray());
        return count == null ? 0 : count;
    }

    public List<CandidatoIngresoRow> candidatosIngreso(String q, int limit) {
        String search = q == null ? "" : q.trim();
        return jdbc.query("""
                WITH asignaciones_vigentes AS (
                    SELECT aa.id_asignacion, aa.id_activo, aa.id_funcionario,
                           COUNT(*) OVER (PARTITION BY aa.id_activo) AS cantidad_vigentes,
                           ROW_NUMBER() OVER (PARTITION BY aa.id_activo ORDER BY aa.id_asignacion) AS orden
                    FROM public.asignacion_activo aa
                    WHERE aa.estado_custodia = 'Vigente'::public.asignacion_estado_custodia
                )
                SELECT ai.id_activo, ai.identificador_visual, te.nombre_tipo AS tipo_equipo,
                       ai.marca, ai.modelo, ai.numero_serie,
                       ai.estado_operativo::text AS estado_operativo, aa.cantidad_vigentes,
                       aa.id_funcionario,
                       NULLIF(CONCAT_WS(' ', NULLIF(BTRIM(f.primer_nombre), ''),
                           NULLIF(BTRIM(f.segundo_nombre), ''), NULLIF(BTRIM(f.primer_apellido), ''),
                           NULLIF(BTRIM(f.segundo_apellido), '')), '') AS funcionario_actual,
                       (aa.id_asignacion IS NOT NULL) AS asignado,
                       CASE WHEN aa.id_asignacion IS NOT NULL
                           THEN aa.cantidad_vigentes = 1 AND ai.estado_operativo::text = 'Asignado'
                           ELSE ai.estado_operativo::text = 'Disponible'
                       END AS asignacion_consistente
                FROM public.activo_inventario ai
                JOIN public.tipo_equipo te ON te.id_tipo_equipo = ai.id_tipo_equipo
                LEFT JOIN asignaciones_vigentes aa ON aa.id_activo = ai.id_activo AND aa.orden = 1
                LEFT JOIN public.funcionario f ON f.id_funcionario = aa.id_funcionario
                WHERE ai.id_bodega IS NULL
                  AND ai.estado_operativo::text <> 'En Mantención'
                  AND (ai.estado_operativo::text = 'Disponible' OR aa.id_asignacion IS NOT NULL)
                  AND (? = '' OR CONCAT_WS(' ', ai.id_activo::text, ai.identificador_visual,
                      ai.numero_serie, ai.marca, ai.modelo, te.nombre_tipo) ILIKE ?)
                ORDER BY ai.id_activo DESC
                LIMIT ?
                """, (rs, n) -> new CandidatoIngresoRow(
                rs.getInt("id_activo"), rs.getString("identificador_visual"), rs.getString("tipo_equipo"),
                rs.getString("marca"), rs.getString("modelo"), rs.getString("numero_serie"),
                rs.getString("estado_operativo"), (Integer) rs.getObject("id_funcionario"),
                rs.getString("funcionario_actual"), rs.getBoolean("asignado"),
                rs.getBoolean("asignacion_consistente")), search, "%" + search + "%", limit);
    }

    public ActivoRow obtener(Integer id) {
        List<ActivoRow> rows = jdbc.query(ACTIVO_SELECT + " WHERE ai.id_activo = ?", ACTIVO_MAPPER, id);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    public ActivoLock bloquear(Integer id) {
        List<ActivoLock> rows = jdbc.query("""
                SELECT estado_operativo::text AS estado_operativo, id_bodega
                FROM public.activo_inventario WHERE id_activo = ? FOR UPDATE
                """, (rs, n) -> new ActivoLock(rs.getString("estado_operativo"),
                (Integer) rs.getObject("id_bodega")), id);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    public List<AsignacionVigente> bloquearAsignacionesVigentes(Integer idActivo) {
        return jdbc.query("""
                SELECT aa.id_asignacion, aa.id_funcionario,
                       NULLIF(CONCAT_WS(' ', NULLIF(BTRIM(f.primer_nombre), ''),
                           NULLIF(BTRIM(f.segundo_nombre), ''), NULLIF(BTRIM(f.primer_apellido), ''),
                           NULLIF(BTRIM(f.segundo_apellido), '')), '') AS funcionario
                FROM public.asignacion_activo aa
                JOIN public.funcionario f ON f.id_funcionario = aa.id_funcionario
                WHERE aa.id_activo = ?
                  AND aa.estado_custodia = 'Vigente'::public.asignacion_estado_custodia
                ORDER BY aa.id_asignacion
                FOR UPDATE OF aa
                """, (rs, n) -> new AsignacionVigente(rs.getInt("id_asignacion"),
                rs.getInt("id_funcionario"), rs.getString("funcionario")), idActivo);
    }

    public int marcarAsignacionDevuelta(Integer idAsignacion) {
        return jdbc.update("""
                UPDATE public.asignacion_activo
                SET estado_custodia = 'Devuelto'::public.asignacion_estado_custodia
                WHERE id_asignacion = ?
                  AND estado_custodia = 'Vigente'::public.asignacion_estado_custodia
                """, idAsignacion);
    }

    public boolean existeBodega(Integer id) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM public.ubicacion_bodega WHERE id_bodega = ?", Integer.class, id);
        return count != null && count > 0;
    }

    public boolean tieneAsignacionVigente(Integer idActivo) {
        Boolean value = jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM public.asignacion_activo
                               WHERE id_activo = ? AND estado_custodia = 'Vigente')
                """, Boolean.class, idActivo);
        return Boolean.TRUE.equals(value);
    }

    public int actualizarEstadoUbicacion(Integer idActivo, String estado, Integer bodega) {
        return jdbc.update("""
                UPDATE public.activo_inventario
                SET estado_operativo = CAST(? AS public.activo_estado_operativo), id_bodega = ?
                WHERE id_activo = ?
                """, estado, bodega, idActivo);
    }

    public int registrarResolucionBaja(Integer idActivo, String numero, LocalDate fecha) {
        return jdbc.update("""
                UPDATE public.activo_inventario
                SET estado_operativo = 'Dado de Baja'::public.activo_estado_operativo,
                    id_bodega = NULL, numero_resolucion_baja = ?, fecha_resolucion_baja = ?
                WHERE id_activo = ?
                """, numero, fecha, idActivo);
    }

    public List<UbicacionDto> listarUbicaciones() {
        return jdbc.query("""
                SELECT id_bodega, nombre_bodega, descripcion_ubicacion
                FROM public.ubicacion_bodega ORDER BY nombre_bodega
                """, (rs, n) -> new UbicacionDto(rs.getInt("id_bodega"), rs.getString("nombre_bodega"),
                rs.getString("descripcion_ubicacion")));
    }

    public List<cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.InterfazRedDto> listarInterfaces(Integer idActivo) {
        return jdbc.query("""
                SELECT tipo_interfaz::text AS tipo_interfaz, direccion_mac::text AS direccion_mac,
                       direccion_ip::text AS direccion_ip
                FROM public.interfaz_red WHERE id_activo = ? ORDER BY id_interfaz
                """, (rs, n) -> new cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.InterfazRedDto(
                rs.getString("tipo_interfaz"), rs.getString("direccion_mac"), rs.getString("direccion_ip")), idActivo);
    }

    public List<String> listarCategorias() {
        return jdbc.query("SELECT unnest(enum_range(NULL::public.activo_categoria_equipo))::text",
                (rs, n) -> rs.getString(1));
    }

    public List<ConteoDto> conteoUbicacion() {
        return jdbc.query("""
                SELECT ub.nombre_bodega AS nombre, COUNT(ai.id_activo) AS cantidad
                FROM public.ubicacion_bodega ub
                LEFT JOIN public.activo_inventario ai ON ai.id_bodega = ub.id_bodega
                GROUP BY ub.id_bodega, ub.nombre_bodega ORDER BY ub.nombre_bodega
                """, CONTEO_MAPPER);
    }

    public List<ConteoDto> conteoCategoria() {
        return jdbc.query("""
                SELECT ai.categoria_equipo::text AS nombre, COUNT(*) AS cantidad
                FROM public.activo_inventario ai WHERE ai.id_bodega IS NOT NULL
                GROUP BY ai.categoria_equipo ORDER BY cantidad DESC, nombre
                """, CONTEO_MAPPER);
    }

    public List<ConteoDto> conteoMarca() {
        return jdbc.query("""
                SELECT ai.marca AS nombre, COUNT(*) AS cantidad
                FROM public.activo_inventario ai WHERE ai.id_bodega IS NOT NULL
                GROUP BY ai.marca ORDER BY cantidad DESC, nombre
                """, CONTEO_MAPPER);
    }

    public long contarEnReparacion() { return contarEstado("En Mantención"); }

    public long contarStockOperativo() {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM public.activo_inventario ai
                WHERE ai.estado_operativo = 'Disponible'::public.activo_estado_operativo
                  AND ai.id_bodega IS NULL
                  AND NOT EXISTS (SELECT 1 FROM public.asignacion_activo aa
                                  WHERE aa.id_activo = ai.id_activo AND aa.estado_custodia = 'Vigente')
                """, Long.class);
        return count == null ? 0 : count;
    }

    private long contarEstado(String estado) {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM public.activo_inventario WHERE estado_operativo::text = ?",
                Long.class, estado);
        return count == null ? 0 : count;
    }

    private static final RowMapper<ConteoDto> CONTEO_MAPPER = (rs, n) ->
            new ConteoDto(rs.getString("nombre"), rs.getLong("cantidad"));

    private static Query filtros(int ubicacionId, String categoria, String estado, String q) {
        boolean consultaBajas = "Dado de Baja".equals(estado);
        StringBuilder where = new StringBuilder(consultaBajas
                ? " WHERE ai.estado_operativo::text = 'Dado de Baja'"
                : " WHERE ai.id_bodega IS NOT NULL AND ai.estado_operativo::text <> 'Dado de Baja'");
        List<Object> args = new ArrayList<>();
        // Las bajas salen físicamente de la bodega y conservan id_bodega = NULL.
        // La ubicación no aplica a esa vista; categoría y búsqueda siguen disponibles.
        if (!consultaBajas && ubicacionId > 0) { where.append(" AND ai.id_bodega = ?"); args.add(ubicacionId); }
        if (categoria != null && !categoria.isBlank()) { where.append(" AND ai.categoria_equipo::text = ?"); args.add(categoria); }
        if (estado != null && !estado.isBlank()) { where.append(" AND ai.estado_operativo::text = ?"); args.add(estado); }
        if (q != null && !q.isBlank()) {
            where.append(" AND CONCAT_WS(' ', ai.identificador_visual, ai.numero_serie, ai.marca, ai.modelo, te.nombre_tipo) ILIKE ?");
            args.add("%" + q.trim() + "%");
        }
        return new Query(where.toString(), args);
    }

    private static Object[] append(List<Object> values, Object... extra) {
        List<Object> all = new ArrayList<>(values);
        all.addAll(List.of(extra));
        return all.toArray();
    }

    private record Query(String where, List<Object> args) {}
    public record ActivoLock(String estado, Integer idBodega) {}
    public record AsignacionVigente(Integer idAsignacion, Integer idFuncionario, String funcionario) {}
    public record CandidatoIngresoRow(Integer idActivo, String identificadorVisual, String tipoEquipo,
            String marca, String modelo, String numeroSerie, String estadoOperativo,
            Integer idFuncionario, String funcionarioActual, boolean asignado,
            boolean asignacionConsistente) {}
    public record ActivoRow(Integer idActivo, String identificadorVisual, String tipoEquipo,
            boolean requiereDetalleComputador, String categoriaEquipo, String marca, String modelo,
            String numeroSerie, String estadoOperativo, LocalDate fechaIngreso, Integer idBodega,
            String ubicacionBodega, String numeroResolucionBaja, LocalDate fechaResolucionBaja,
            String marcaProcesador, String modeloFamiliaProcesador, String modeloEspecificoProcesador,
            Integer memoriaRamGb, Integer almacenamientoDisco, String sistemaOperativo, String versionSo,
            String antivirus, boolean tieneDetalleComputador) {}
}
