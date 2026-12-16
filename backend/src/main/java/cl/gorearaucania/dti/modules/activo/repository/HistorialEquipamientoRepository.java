package cl.gorearaucania.dti.modules.activo.repository;

import java.time.OffsetDateTime;
import java.util.List;
import cl.gorearaucania.dti.modules.activo.repository.ActivoJpaQuery;
import cl.gorearaucania.dti.modules.activo.repository.ActivoJpaQuery.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class HistorialEquipamientoRepository {
    private final ActivoJpaQuery jpa;

    public HistorialEquipamientoRepository(ActivoJpaQuery jpa) {
        this.jpa = jpa;
    }

    public long contarEventos(Integer funcionarioId) {
        Long total = jpa.queryForObject("""
                SELECT COUNT(*)
                FROM public.historial_activo h
                WHERE h.id_funcionario = ?
                  AND h.tipo_movimiento IN (
                      'Asignacion'::public.activo_tipo_movimiento,
                      'Devolucion'::public.activo_tipo_movimiento,
                      'Ingreso_Bodega'::public.activo_tipo_movimiento)
                  AND NOT (h.tipo_movimiento='Asignacion'::public.activo_tipo_movimiento
                      AND EXISTS (SELECT 1 FROM public.solicitud_correccion sc
                          WHERE sc.id_asignacion=h.id_asignacion
                            AND sc.estado_solicitud='Aprobada'::public.correccion_estado))
                """, Long.class, funcionarioId);
        return total == null ? 0 : total;
    }

    public List<EventoRow> listarEventos(Integer funcionarioId, int limit, long offset) {
        return jpa.query("""
                SELECT h.id_historial_activo, h.fecha_movimiento,
                       h.tipo_movimiento::text AS tipo_movimiento,
                       CASE WHEN h.tipo_movimiento = 'Ingreso_Bodega'::public.activo_tipo_movimiento
                           THEN CONCAT_WS(CHR(10), NULLIF(h.observacion, ''),
                               CASE WHEN ub.nombre_bodega IS NOT NULL
                                   THEN 'Bodega de destino: ' || ub.nombre_bodega END)
                           ELSE h.observacion
                       END AS observacion,
                       ai.id_activo, ai.categoria_equipo::text AS categoria_equipo,
                       te.nombre_tipo AS tipo_equipo, ai.marca, ai.modelo,
                       ai.numero_serie, ai.identificador_visual,
                       responsable.id_funcionario AS responsable_id,
                       NULLIF(CONCAT_WS(' ',
                           NULLIF(BTRIM(responsable.primer_nombre), ''),
                           NULLIF(BTRIM(responsable.segundo_nombre), ''),
                           NULLIF(BTRIM(responsable.primer_apellido), ''),
                           NULLIF(BTRIM(responsable.segundo_apellido), '')
                       ), '') AS responsable_nombre,
                       responsable.rut AS responsable_rut
                FROM public.historial_activo h
                JOIN public.activo_inventario ai ON ai.id_activo = h.id_activo
                JOIN public.tipo_equipo te ON te.id_tipo_equipo = ai.id_tipo_equipo
                LEFT JOIN public.ubicacion_bodega ub ON ub.id_bodega = h.id_bodega
                LEFT JOIN public.funcionario responsable
                       ON responsable.id_funcionario = h.id_funcionario_ti_registro
                WHERE h.id_funcionario = ?
                  AND h.tipo_movimiento IN (
                      'Asignacion'::public.activo_tipo_movimiento,
                      'Devolucion'::public.activo_tipo_movimiento,
                      'Ingreso_Bodega'::public.activo_tipo_movimiento)
                  AND NOT (h.tipo_movimiento='Asignacion'::public.activo_tipo_movimiento
                      AND EXISTS (SELECT 1 FROM public.solicitud_correccion sc
                          WHERE sc.id_asignacion=h.id_asignacion
                            AND sc.estado_solicitud='Aprobada'::public.correccion_estado))
                ORDER BY h.fecha_movimiento DESC, h.id_historial_activo DESC
                LIMIT ? OFFSET ?
                """, EVENTO_ROW_MAPPER, funcionarioId, limit, offset);
    }

    private static final RowMapper<EventoRow> EVENTO_ROW_MAPPER = (rs, rowNum) ->
            new EventoRow(
                    rs.getInt("id_historial_activo"),
                    rs.getObject("fecha_movimiento", OffsetDateTime.class),
                    rs.getString("tipo_movimiento"),
                    rs.getString("observacion"),
                    rs.getInt("id_activo"),
                    rs.getString("categoria_equipo"),
                    rs.getString("tipo_equipo"),
                    rs.getString("marca"),
                    rs.getString("modelo"),
                    rs.getString("numero_serie"),
                    rs.getString("identificador_visual"),
                    (Integer) rs.getObject("responsable_id"),
                    rs.getString("responsable_nombre"),
                    rs.getString("responsable_rut"));

    public record EventoRow(
            Integer idHistorialActivo,
            OffsetDateTime fechaMovimiento,
            String tipoMovimiento,
            String observacion,
            Integer idActivo,
            String categoriaEquipo,
            String tipoEquipo,
            String marca,
            String modelo,
            String numeroSerie,
            String codigoInventario,
            Integer responsableId,
            String responsableNombre,
            String responsableRut) {}
}
