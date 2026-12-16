package cl.gorearaucania.dti.modules.activo.repository;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.stream.Collectors;
import cl.gorearaucania.dti.modules.activo.repository.ActivoJpaQuery;
import cl.gorearaucania.dti.modules.activo.repository.ActivoJpaQuery.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class ActivoEquipamientoRepository {
    private final ActivoJpaQuery jpa;

    public ActivoEquipamientoRepository(ActivoJpaQuery jpa) {
        this.jpa = jpa;
    }

    public long contarPendientesRevision(Integer funcionarioId) {
        Long count = jpa.queryForObject("""
                SELECT COUNT(*)
                FROM public.asignacion_activo
                WHERE id_funcionario = ?
                  AND estado_custodia = 'Pendiente_Correccion'::public.asignacion_estado_custodia
                """, Long.class, funcionarioId);
        return count == null ? 0 : count;
    }

    public List<ActivoAsignadoRow> listarAsignacionesVigentes(Integer funcionarioId) {
        return jpa.query("""
                SELECT aa.id_asignacion, aa.fecha_entrega,
                       ai.id_activo, ai.identificador_visual,
                       te.nombre_tipo AS tipo_equipo, te.requiere_detalle_pc,
                       ai.categoria_equipo::text AS categoria,
                       ai.marca, ai.modelo, ai.numero_serie,
                       ai.estado_operativo::text AS estado_operativo,
                       ai.fecha_ingreso, ub.nombre_bodega AS ubicacion_bodega,
                       cp.marca AS marca_procesador, cp.modelo_familia AS modelo_familia_procesador,
                       cp.modelo_especifico AS modelo_especifico_procesador,
                       dc.id_activo AS id_detalle_computador,
                       dc.memoria_ram_gb, dc.almacenamiento_disco,
                       dc.sistema_operativo, dc.version_so, dc.antivirus
                FROM public.asignacion_activo aa
                JOIN public.activo_inventario ai ON ai.id_activo = aa.id_activo
                JOIN public.tipo_equipo te ON te.id_tipo_equipo = ai.id_tipo_equipo
                LEFT JOIN public.ubicacion_bodega ub ON ub.id_bodega = ai.id_bodega
                LEFT JOIN public.detalle_computador dc ON dc.id_activo = ai.id_activo
                LEFT JOIN public.cat_procesador cp ON cp.id_procesador = dc.id_procesador
                WHERE aa.id_funcionario = ?
                  AND aa.estado_custodia = 'Vigente'::public.asignacion_estado_custodia
                ORDER BY ai.categoria_equipo::text, te.nombre_tipo, ai.marca, ai.modelo,
                         ai.numero_serie NULLS LAST, ai.id_activo
                """, ASIGNACION_ROW_MAPPER, funcionarioId);
    }

    public List<InterfazRedRow> listarInterfaces(List<Integer> activoIds) {
        if (activoIds.isEmpty()) return List.of();
        String placeholders = activoIds.stream().map(ignored -> "?").collect(Collectors.joining(","));
        Object[] args = activoIds.toArray();
        return jpa.query("""
                SELECT id_activo, tipo_interfaz::text AS tipo_interfaz,
                       direccion_mac::text AS direccion_mac,
                       direccion_ip::text AS direccion_ip
                FROM public.interfaz_red
                WHERE id_activo IN (%s)
                ORDER BY id_activo, id_interfaz
                """.formatted(placeholders), INTERFAZ_ROW_MAPPER, args);
    }

    private static final RowMapper<ActivoAsignadoRow> ASIGNACION_ROW_MAPPER = (rs, rowNum) ->
            new ActivoAsignadoRow(
                    rs.getInt("id_asignacion"),
                    rs.getObject("fecha_entrega", OffsetDateTime.class),
                    rs.getInt("id_activo"),
                    rs.getString("identificador_visual"),
                    rs.getString("tipo_equipo"),
                    rs.getBoolean("requiere_detalle_pc"),
                    rs.getString("categoria"),
                    rs.getString("marca"),
                    rs.getString("modelo"),
                    rs.getString("numero_serie"),
                    rs.getString("estado_operativo"),
                    rs.getObject("fecha_ingreso", LocalDate.class),
                    rs.getString("ubicacion_bodega"),
                    rs.getString("marca_procesador"),
                    rs.getString("modelo_familia_procesador"),
                    rs.getString("modelo_especifico_procesador"),
                    rs.getObject("id_detalle_computador") != null,
                    (Integer) rs.getObject("memoria_ram_gb"),
                    (Integer) rs.getObject("almacenamiento_disco"),
                    rs.getString("sistema_operativo"),
                    rs.getString("version_so"),
                    rs.getString("antivirus"));

    private static final RowMapper<InterfazRedRow> INTERFAZ_ROW_MAPPER = (rs, rowNum) ->
            new InterfazRedRow(rs.getInt("id_activo"), rs.getString("tipo_interfaz"),
                    rs.getString("direccion_mac"), rs.getString("direccion_ip"));

    public record ActivoAsignadoRow(
            Integer idAsignacion,
            OffsetDateTime fechaEntrega,
            Integer idActivo,
            String identificadorVisual,
            String tipoEquipo,
            boolean requiereDetalleComputador,
            String categoria,
            String marca,
            String modelo,
            String numeroSerie,
            String estadoOperativo,
            LocalDate fechaIngreso,
            String ubicacionBodega,
            String marcaProcesador,
            String modeloFamiliaProcesador,
            String modeloEspecificoProcesador,
            boolean tieneDetalleComputador,
            Integer memoriaRamGb,
            Integer almacenamientoDisco,
            String sistemaOperativo,
            String versionSo,
            String antivirus) {}

    public record InterfazRedRow(Integer idActivo, String tipoInterfaz, String direccionMac, String direccionIp) {}
}
