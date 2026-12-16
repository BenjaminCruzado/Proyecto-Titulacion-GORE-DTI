package cl.gorearaucania.dti.modules.activo.repository;

import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.EventoHistorialActivoDto;
import java.time.OffsetDateTime;
import java.util.List;
import cl.gorearaucania.dti.modules.activo.repository.ActivoJpaQuery;
import org.springframework.stereotype.Repository;

@Repository
public class HistorialActivoRepository {
    private final ActivoJpaQuery jpa;

    public HistorialActivoRepository(ActivoJpaQuery jpa) { this.jpa = jpa; }

    public boolean existeActivo(Integer idActivo) {
        Integer count = jpa.queryForObject("SELECT COUNT(*) FROM public.activo_inventario WHERE id_activo = ?",
                Integer.class, idActivo);
        return count != null && count > 0;
    }

    public void registrarMovimiento(Integer activoId, Integer actorId, Integer bodegaId, String tipo, String observacion) {
        registrarMovimiento(activoId, actorId, null, bodegaId, tipo, observacion);
    }

    public void registrarMovimiento(Integer activoId, Integer actorId, Integer funcionarioId,
                                    Integer bodegaId, String tipo, String observacion) {
        jpa.update("""
                INSERT INTO public.historial_activo
                    (id_activo, id_funcionario, id_funcionario_ti_registro, id_bodega, tipo_movimiento, observacion)
                VALUES (?, ?, ?, ?, CAST(? AS public.activo_tipo_movimiento), ?)
                """, activoId, funcionarioId, actorId, bodegaId, tipo, observacion);
    }

    public void registrarMovimiento(Integer activoId, Integer actorId, Integer funcionarioId,
                                    Integer bodegaId, Integer asignacionId, String tipo, String observacion) {
        jpa.update("""
                INSERT INTO public.historial_activo
                    (id_activo, id_funcionario, id_funcionario_ti_registro, id_bodega,
                     id_asignacion, tipo_movimiento, observacion)
                VALUES (?, ?, ?, ?, ?, CAST(? AS public.activo_tipo_movimiento), ?)
                """, activoId, funcionarioId, actorId, bodegaId, asignacionId, tipo, observacion);
    }

    public void registrarCorreccion(Integer activoId, Integer actorId, Integer funcionarioId,
                                    Integer asignacionId, Integer correccionId, String observacion) {
        jpa.update("""
                INSERT INTO public.historial_activo
                    (id_activo, id_funcionario, id_funcionario_ti_registro, id_asignacion,
                     id_correccion, tipo_movimiento, observacion)
                VALUES (?, ?, ?, ?, ?, 'Correccion_Admin'::public.activo_tipo_movimiento, ?)
                """, activoId, funcionarioId, actorId, asignacionId, correccionId, observacion);
    }

    public long contar(Integer idActivo) {
        Long total = jpa.queryForObject("SELECT COUNT(*) FROM public.historial_activo WHERE id_activo = ?",
                Long.class, idActivo);
        return total == null ? 0 : total;
    }

    public long contar(Integer idActivo, String clase) {
        String extra = filtroClase(clase);
        Long total = jpa.queryForObject("SELECT COUNT(*) FROM public.historial_activo h WHERE h.id_activo = ?" + extra,
                Long.class, idActivo);
        return total == null ? 0 : total;
    }

    public List<EventoHistorialActivoDto> listar(Integer idActivo, int limit, long offset) {
        return listar(idActivo, "todos", limit, offset);
    }

    public List<EventoHistorialActivoDto> listar(Integer idActivo, String clase, int limit, long offset) {
        String extra = filtroClase(clase);
        return jpa.query("""
                SELECT h.id_historial_activo, h.fecha_movimiento, h.tipo_movimiento::text AS tipo_movimiento,
                       h.observacion, h.id_bodega, ub.nombre_bodega AS ubicacion_bodega,
                       h.id_funcionario, NULLIF(CONCAT_WS(' ', f.primer_nombre, f.segundo_nombre,
                           f.primer_apellido, f.segundo_apellido), '') AS funcionario,
                       h.id_funcionario_ti_registro, NULLIF(CONCAT_WS(' ', a.primer_nombre, a.segundo_nombre,
                           a.primer_apellido, a.segundo_apellido), '') AS responsable,
                       ai.id_activo, ai.identificador_visual, te.nombre_tipo AS tipo_equipo,
                       ai.categoria_equipo::text AS categoria_equipo, ai.marca, ai.modelo, ai.numero_serie
                FROM public.historial_activo h
                JOIN public.activo_inventario ai ON ai.id_activo = h.id_activo
                JOIN public.tipo_equipo te ON te.id_tipo_equipo = ai.id_tipo_equipo
                LEFT JOIN public.ubicacion_bodega ub ON ub.id_bodega = h.id_bodega
                LEFT JOIN public.funcionario f ON f.id_funcionario = h.id_funcionario
                LEFT JOIN public.funcionario a ON a.id_funcionario = h.id_funcionario_ti_registro
                WHERE h.id_activo = ?
                """ + extra + """
                """ + ordenHistorial(clase) + """
                LIMIT ? OFFSET ?
                """, (rs, n) -> new EventoHistorialActivoDto(
                rs.getInt("id_historial_activo"), rs.getObject("fecha_movimiento", OffsetDateTime.class),
                etiquetaEvento(rs.getString("tipo_movimiento")), rs.getString("observacion"),
                (Integer) rs.getObject("id_bodega"), rs.getString("ubicacion_bodega"),
                (Integer) rs.getObject("id_funcionario"), rs.getString("funcionario"),
                (Integer) rs.getObject("id_funcionario_ti_registro"), rs.getString("responsable"),
                rs.getInt("id_activo"), rs.getString("identificador_visual"), rs.getString("tipo_equipo"),
                rs.getString("categoria_equipo"), rs.getString("marca"), rs.getString("modelo"),
                rs.getString("numero_serie")), idActivo, limit, offset);
    }

    private static String filtroClase(String clase) {
        return switch (clase == null ? "todos" : clase) {
            case "todos" -> " AND h.tipo_movimiento::text <> 'Mantencion' AND NOT (h.tipo_movimiento='Asignacion'::public.activo_tipo_movimiento AND EXISTS (SELECT 1 FROM public.solicitud_correccion sc WHERE sc.id_asignacion=h.id_asignacion AND sc.estado_solicitud='Aprobada'::public.correccion_estado))";
            case "movimientos" -> " AND h.tipo_movimiento::text <> 'Modificacion_Activo' AND NOT (h.tipo_movimiento='Asignacion'::public.activo_tipo_movimiento AND EXISTS (SELECT 1 FROM public.solicitud_correccion sc WHERE sc.id_asignacion=h.id_asignacion AND sc.estado_solicitud='Aprobada'::public.correccion_estado))";
            case "tecnicas" -> " AND h.tipo_movimiento::text = 'Modificacion_Activo'";
            case "funcionarios" -> " AND (h.tipo_movimiento::text = 'Registro_Inicial' OR (h.tipo_movimiento::text IN ('Asignacion','Devolucion','Ingreso_Bodega') AND h.id_funcionario IS NOT NULL)) AND NOT (h.tipo_movimiento='Asignacion'::public.activo_tipo_movimiento AND EXISTS (SELECT 1 FROM public.solicitud_correccion sc WHERE sc.id_asignacion=h.id_asignacion AND sc.estado_solicitud='Aprobada'::public.correccion_estado))";
            default -> throw new IllegalArgumentException("Clase de historial inválida");
        };
    }

    private static String ordenHistorial(String clase) {
        return " ORDER BY h.fecha_movimiento DESC, h.id_historial_activo DESC\n";
    }

    private static String etiquetaEvento(String value) {
        return switch (value) {
            case "Ingreso_Bodega" -> "Ingreso a bodega";
            case "Traslado_Bodega" -> "Traslado de bodega";
            case "Asignacion" -> "Asignación";
            case "Devolucion" -> "Devolución";
            case "Baja" -> "Baja definitiva";
            case "Correccion_Admin" -> "Corrección administrativa";
            case "Registro_Inicial" -> "Registro inicial";
            case "Salida_Stock" -> "Salida a stock";
            case "Modificacion_Activo" -> "Modificación técnica";
            default -> value;
        };
    }
}
