package cl.gorearaucania.dti.modules.activo.repository;

import cl.gorearaucania.dti.modules.activo.dto.AsignacionDtos.AsignacionVigenteDto;
import java.util.List;
import cl.gorearaucania.dti.modules.activo.repository.ActivoJpaQuery;
import org.springframework.stereotype.Repository;

@Repository
public class AsignacionRepository {
    private final ActivoJpaQuery jpa;

    public AsignacionRepository(ActivoJpaQuery jpa) { this.jpa = jpa; }

    public String bloquearEstadoFuncionario(Integer id) {
        List<String> estados = jpa.query("SELECT estado_operativo::text FROM public.funcionario WHERE id_funcionario=? FOR UPDATE",
                (rs, n) -> rs.getString(1), id);
        return estados.isEmpty() ? null : estados.getFirst();
    }

    public RegistroActivo bloquearActivo(Integer id) {
        List<RegistroActivo> filas = jpa.query("""
                SELECT id_activo, estado_operativo::text, id_bodega
                FROM public.activo_inventario WHERE id_activo=? FOR UPDATE
                """, (rs, n) -> new RegistroActivo(rs.getInt(1), rs.getString(2), (Integer) rs.getObject(3)), id);
        return filas.isEmpty() ? null : filas.getFirst();
    }

    public List<AsignacionLock> bloquearAsignaciones(Integer idActivo) {
        return bloquearAsignaciones(idActivo,false);
    }

    public List<AsignacionLock> bloquearAsignaciones(Integer idActivo,boolean incluirEnCorreccion) {
        return jpa.query("""
                SELECT id_asignacion, id_funcionario
                FROM public.asignacion_activo
                WHERE id_activo=? AND estado_custodia IN (
                    'Vigente'::public.asignacion_estado_custodia,
                    CASE WHEN ? THEN 'Pendiente_Correccion'::public.asignacion_estado_custodia
                         ELSE 'Vigente'::public.asignacion_estado_custodia END)
                ORDER BY id_asignacion FOR UPDATE
                """, (rs, n) -> new AsignacionLock(rs.getInt(1), rs.getInt(2)), idActivo,incluirEnCorreccion);
    }

    public boolean tieneCorreccionPendiente(Integer idAsignacion) {
        Boolean pendiente=jpa.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM public.solicitud_correccion
                WHERE id_asignacion=? AND estado_solicitud='Pendiente'::public.correccion_estado)
                """,Boolean.class,idAsignacion);
        return Boolean.TRUE.equals(pendiente);
    }

    public AsignacionLock buscarAsignacion(Integer idAsignacion) {
        List<AsignacionLock> rows = jpa.query("SELECT id_asignacion,id_funcionario FROM public.asignacion_activo WHERE id_asignacion=?",
                (rs, n) -> new AsignacionLock(rs.getInt(1), rs.getInt(2)), idAsignacion);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    public Integer activoIdDeAsignacion(Integer idAsignacion) {
        List<Integer> ids = jpa.query("SELECT id_activo FROM public.asignacion_activo WHERE id_asignacion=?",
                (rs, n) -> rs.getInt(1), idAsignacion);
        return ids.isEmpty() ? null : ids.getFirst();
    }

    public int actualizarActivo(Integer idActivo, String estado, Integer idBodega) {
        return jpa.update("""
                UPDATE public.activo_inventario
                SET estado_operativo=CAST(? AS public.activo_estado_operativo), id_bodega=?
                WHERE id_activo=?
                """, estado, idBodega, idActivo);
    }

    public Integer crearAsignacion(Integer idFuncionario, Integer idActivo, Integer actor) {
        return jpa.queryForObject("""
                INSERT INTO public.asignacion_activo
                    (id_funcionario,id_activo,id_funcionario_ti_registro,estado_custodia)
                VALUES (?, ?, ?, 'Vigente'::public.asignacion_estado_custodia)
                RETURNING id_asignacion
                """, Integer.class, idFuncionario, idActivo, actor);
    }

    public int cerrarAsignacion(Integer idAsignacion) {
        return cerrarAsignacion(idAsignacion,false);
    }

    public int cerrarAsignacion(Integer idAsignacion,boolean incluirEnCorreccion) {
        return jpa.update("""
                UPDATE public.asignacion_activo SET estado_custodia='Devuelto'::public.asignacion_estado_custodia
                WHERE id_asignacion=? AND estado_custodia IN (
                    'Vigente'::public.asignacion_estado_custodia,
                    CASE WHEN ? THEN 'Pendiente_Correccion'::public.asignacion_estado_custodia
                         ELSE 'Vigente'::public.asignacion_estado_custodia END)
                """, idAsignacion,incluirEnCorreccion);
    }

    public List<AsignacionVigenteDto> listarVigentes(String q, int limit, long offset) {
        return listarVigentes(q, false, limit, offset);
    }

    public List<AsignacionVigenteDto> listarVigentes(String q, boolean soloComputadores, int limit, long offset) {
        String term = q == null ? "" : q.trim();
        String rutTerm = term.replaceAll("[.\\s-]", "").toUpperCase(java.util.Locale.ROOT);
        if (!rutTerm.matches("[0-9K]+") || rutTerm.chars().noneMatch(Character::isDigit)) rutTerm = "";
        return jpa.query("""
                SELECT aa.id_asignacion, ai.id_activo, ai.identificador_visual, te.nombre_tipo AS tipo_equipo,
                       ai.categoria_equipo::text AS categoria_equipo, ai.marca, ai.modelo, ai.numero_serie,
                       f.id_funcionario,
                       NULLIF(CONCAT_WS(' ', NULLIF(BTRIM(f.primer_nombre), ''), NULLIF(BTRIM(f.segundo_nombre), ''),
                           NULLIF(BTRIM(f.primer_apellido), ''), NULLIF(BTRIM(f.segundo_apellido), '')), '') AS funcionario,
                       f.rut, ai.estado_operativo::text AS estado_operativo, aa.fecha_entrega
                FROM public.asignacion_activo aa
                JOIN public.activo_inventario ai ON ai.id_activo=aa.id_activo
                JOIN public.tipo_equipo te ON te.id_tipo_equipo=ai.id_tipo_equipo
                JOIN public.funcionario f ON f.id_funcionario=aa.id_funcionario
                WHERE aa.estado_custodia='Vigente'::public.asignacion_estado_custodia
                  AND (NOT ? OR te.requiere_detalle_pc)
                  AND (?='' OR CONCAT_WS(' ', aa.id_asignacion::text, ai.id_activo::text,
                      ai.identificador_visual, ai.numero_serie, ai.marca, ai.modelo, te.nombre_tipo,
                      f.rut, f.primer_nombre, f.segundo_nombre, f.primer_apellido, f.segundo_apellido) ILIKE ?
                      OR (?<>'' AND REPLACE(REPLACE(UPPER(f.rut), '.', ''), '-', '') ILIKE ?))
                ORDER BY aa.fecha_entrega DESC, aa.id_asignacion DESC
                LIMIT ? OFFSET ?
                """, (rs, n) -> new AsignacionVigenteDto(rs.getInt("id_asignacion"), rs.getInt("id_activo"),
                rs.getString("identificador_visual"), rs.getString("tipo_equipo"), rs.getString("categoria_equipo"),
                rs.getString("marca"), rs.getString("modelo"), rs.getString("numero_serie"),
                rs.getInt("id_funcionario"), rs.getString("funcionario"), rs.getString("rut"),
                rs.getString("estado_operativo"), rs.getObject("fecha_entrega", java.time.OffsetDateTime.class)),
                soloComputadores, term, "%" + term + "%", rutTerm, "%" + rutTerm + "%", limit, offset);
    }

    public long contarVigentes(String q) {
        return contarVigentes(q, false);
    }

    public long contarVigentes(String q, boolean soloComputadores) {
        String term = q == null ? "" : q.trim();
        String rutTerm = term.replaceAll("[.\\s-]", "").toUpperCase(java.util.Locale.ROOT);
        if (!rutTerm.matches("[0-9K]+") || rutTerm.chars().noneMatch(Character::isDigit)) rutTerm = "";
        Long count = jpa.queryForObject("""
                SELECT COUNT(*) FROM public.asignacion_activo aa
                JOIN public.activo_inventario ai ON ai.id_activo=aa.id_activo
                JOIN public.tipo_equipo te ON te.id_tipo_equipo=ai.id_tipo_equipo
                JOIN public.funcionario f ON f.id_funcionario=aa.id_funcionario
                WHERE aa.estado_custodia='Vigente'::public.asignacion_estado_custodia
                  AND (NOT ? OR te.requiere_detalle_pc)
                  AND (?='' OR CONCAT_WS(' ', aa.id_asignacion::text, ai.id_activo::text,
                      ai.identificador_visual, ai.numero_serie, ai.marca, ai.modelo, te.nombre_tipo,
                      f.rut, f.primer_nombre, f.segundo_nombre, f.primer_apellido, f.segundo_apellido) ILIKE ?
                      OR (?<>'' AND REPLACE(REPLACE(UPPER(f.rut), '.', ''), '-', '') ILIKE ?))
                """, Long.class, soloComputadores, term, "%" + term + "%", rutTerm, "%" + rutTerm + "%");
        return count == null ? 0 : count;
    }

    public record RegistroActivo(Integer idActivo, String estado, Integer idBodega) {}
    public record AsignacionLock(Integer id, Integer idFuncionario) {}
}
