package cl.gorearaucania.dti.modules.solicitud.repository;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class SolicitudAprobacionRepository {
    private final JdbcTemplate jdbc;

    public SolicitudAprobacionRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<SistemaRow> buscarSistemas(List<String> codigos) {
        if (codigos.isEmpty()) return List.of();
        String marks = codigos.stream().map(ignored -> "?").collect(Collectors.joining(","));
        return jdbc.query("""
                SELECT codigo_catalogo, id_sistema, nombre_sistema, estado::text AS estado,
                       grupo, subgrupo
                FROM public.sistema_institucional
                WHERE codigo_catalogo IN (%s)
                """.formatted(marks), (rs, n) -> new SistemaRow(rs.getString("codigo_catalogo"),
                rs.getInt("id_sistema"), rs.getString("nombre_sistema"), rs.getString("estado"),
                rs.getString("grupo"), rs.getString("subgrupo")), codigos.toArray());
    }

    public List<SistemaRow> listarMethasys() {
        return jdbc.query("""
                SELECT codigo_catalogo, id_sistema, nombre_sistema, estado::text AS estado,
                       grupo, subgrupo
                FROM public.sistema_institucional
                WHERE LOWER(BTRIM(grupo)) = 'methasys'
                  AND subgrupo IS NOT NULL AND BTRIM(subgrupo) <> ''
                ORDER BY grupo, subgrupo, nombre_sistema, id_sistema
                """, (rs, n) -> new SistemaRow(rs.getString("codigo_catalogo"),
                rs.getInt("id_sistema"), rs.getString("nombre_sistema"), rs.getString("estado"),
                rs.getString("grupo"), rs.getString("subgrupo")));
    }

    public List<SistemaRow> buscarMethasysHabilitados(Integer funcionarioId) {
        return jdbc.query("""
                SELECT s.codigo_catalogo, s.id_sistema, s.nombre_sistema, s.estado::text AS estado,
                       s.grupo, s.subgrupo
                FROM public.acceso_funcionario a
                JOIN public.sistema_institucional s ON s.id_sistema = a.id_sistema
                WHERE a.id_funcionario = ?
                  AND LOWER(BTRIM(s.grupo)) = 'methasys'
                  AND s.estado = 'Activo'::public.sistema_estado
                  AND a.estado_acceso = 'Habilitado'::public.acceso_estado
                ORDER BY s.subgrupo, s.nombre_sistema, s.id_sistema
                """, (rs, n) -> new SistemaRow(rs.getString("codigo_catalogo"), rs.getInt("id_sistema"),
                rs.getString("nombre_sistema"), rs.getString("estado"), rs.getString("grupo"), rs.getString("subgrupo")), funcionarioId);
    }

    public List<GrupoCorreoRow> buscarGruposCorreo(List<String> correos) {
        if (correos.isEmpty()) return List.of();
        String marks = correos.stream().map(ignored -> "LOWER(BTRIM(?))").collect(Collectors.joining(","));
        return jdbc.query("""
                SELECT id_grupo_correo, nombre, correo
                FROM public.grupo_correo
                WHERE LOWER(correo) IN (%s)
                """.formatted(marks), (rs, n) -> new GrupoCorreoRow(rs.getInt("id_grupo_correo"),
                rs.getString("nombre"), rs.getString("correo")), correos.toArray());
    }

    public List<GrupoCorreoRow> buscarGruposCorreoPorIds(List<Integer> ids) {
        if (ids.isEmpty()) return List.of();
        String marks = ids.stream().map(ignored -> "?").collect(Collectors.joining(","));
        return jdbc.query("SELECT id_grupo_correo, nombre, correo FROM public.grupo_correo WHERE id_grupo_correo IN (%s)".formatted(marks),
                (rs, n) -> new GrupoCorreoRow(rs.getInt("id_grupo_correo"), rs.getString("nombre"), rs.getString("correo")), ids.toArray());
    }

    public int contarPorRut(String rut) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM public.funcionario
                WHERE REGEXP_REPLACE(UPPER(rut), '[^0-9K]', '', 'g') =
                      REGEXP_REPLACE(UPPER(?), '[^0-9K]', '', 'g')
                """, Integer.class, rut);
        return count == null ? 0 : count;
    }

    public int contarPorCorreoInstitucional(String correo) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM public.funcionario WHERE LOWER(correo_institucional) = LOWER(?)",
                Integer.class, correo);
        return count == null ? 0 : count;
    }

    public int contarUnidad(Integer id) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM public.unidad_organizacional WHERE id_unidad_org = ?",
                Integer.class, id);
        return count == null ? 0 : count;
    }

    public int contarFuncionario(Integer id) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM public.funcionario WHERE id_funcionario = ?",
                Integer.class, id);
        return count == null ? 0 : count;
    }

    public UnidadSnapshot buscarUnidadSnapshot(Integer id) {
        return jdbc.query("SELECT nombre_unidad_org AS nombre, tipo_nivel::text AS tipo_nivel FROM public.unidad_organizacional WHERE id_unidad_org = ?",
                (rs, n) -> new UnidadSnapshot(rs.getString("nombre"), rs.getString("tipo_nivel")), id)
                .stream().findFirst().orElse(null);
    }

    public FuncionarioSnapshot buscarFuncionarioSnapshot(Integer id) {
        return jdbc.query("""
                SELECT rut, CONCAT_WS(' ', NULLIF(primer_nombre, ''), NULLIF(segundo_nombre, ''),
                    NULLIF(primer_apellido, ''), NULLIF(segundo_apellido, '')) AS nombre_completo, cargo
                FROM public.funcionario WHERE id_funcionario = ?
                """, (rs, n) -> new FuncionarioSnapshot(rs.getString("rut"),
                rs.getString("nombre_completo"), rs.getString("cargo")), id).stream().findFirst().orElse(null);
    }

    public Integer crearFuncionario(FuncionarioNuevo f) {
        return jdbc.queryForObject("""
                INSERT INTO public.funcionario (
                    id_unidad_org, id_jefe_directo, rut, primer_nombre, segundo_nombre,
                    primer_apellido, segundo_apellido, telefono_personal, correo_personal,
                    correo_institucional, cargo, vinculo_institucional, estado_operativo,
                    fecha_ingreso, piso_ubicacion, codigo_methasys
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                    CAST(? AS public.funcionario_vinculo), 'Activo'::public.funcionario_estado_operativo, ?, ?, ?)
                RETURNING id_funcionario
                """, Integer.class, f.idUnidad(), f.idJefeDirecto(), f.rut(), f.primerNombre(),
                f.segundoNombre(), f.primerApellido(), f.segundoApellido(), f.telefonoPersonal(),
                f.correoPersonal(), f.correoInstitucional(), f.cargo(), f.vinculo(), f.fechaIngreso(),
                f.pisoUbicacion(), f.codigoMethasys());
    }

    public void crearAcceso(Integer funcionarioId, Integer sistemaId, Integer responsableId,
                            String observaciones, String permiso) {
        jdbc.update("""
                INSERT INTO public.acceso_funcionario
                    (id_funcionario, id_sistema, id_funcionario_ti_registro,
                     estado_acceso, observaciones, permiso_carpeta)
                VALUES (?, ?, ?, 'Habilitado'::public.acceso_estado, ?,
                        CAST(? AS public.permiso_carpeta))
                """, funcionarioId, sistemaId, responsableId, observaciones, permiso);
    }

    public void crearRelacionGrupo(Integer funcionarioId, Integer grupoId) {
        jdbc.update("""
                INSERT INTO public.funcionario_grupo_correo (id_funcionario, id_grupo_correo, estado)
                VALUES (?, ?, 'Habilitado'::public.acceso_estado)
                """, funcionarioId, grupoId);
    }

    public AuditoriaRow crearAuditoria(Integer solicitudId, Integer funcionarioId, Integer responsableId,
                                       String resumen) {
        return jdbc.queryForObject("""
                INSERT INTO public.auditoria_ficha
                    (id_solicitud, id_funcionario, id_funcionario_ti_registro,
                     accion_realizada, resumen_cambios)
                VALUES (?, ?, ?, 'Aprobacion_Habilitacion'::public.auditoria_ficha_accion, CAST(? AS jsonb))
                RETURNING id_auditoria, fecha_procesamiento
                """, (rs, n) -> new AuditoriaRow(rs.getInt("id_auditoria"),
                rs.getObject("fecha_procesamiento", OffsetDateTime.class)),
                solicitudId, funcionarioId, responsableId, resumen);
    }

    public record SistemaRow(String codigo, Integer id, String nombre, String estado, String grupo, String subgrupo) {}
    public record GrupoCorreoRow(Integer id, String nombre, String correo) {}
    public record FuncionarioNuevo(Integer idUnidad, Integer idJefeDirecto, String rut, String primerNombre,
                                   String segundoNombre, String primerApellido, String segundoApellido,
                                   String telefonoPersonal, String correoPersonal, String correoInstitucional,
                                   String cargo, String vinculo, LocalDate fechaIngreso,
                                   String pisoUbicacion, Integer codigoMethasys) {}
    public record AuditoriaRow(Integer id, OffsetDateTime fecha) {}
    public record FuncionarioSnapshot(String rut, String nombreCompleto, String cargo) {}
    public record UnidadSnapshot(String nombre, String tipoNivel) {}
}
