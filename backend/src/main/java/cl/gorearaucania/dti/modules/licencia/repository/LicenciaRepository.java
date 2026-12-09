package cl.gorearaucania.dti.modules.licencia.repository;

import cl.gorearaucania.dti.modules.licencia.dto.LicenciaDtos.EventoHistorialDto;
import cl.gorearaucania.dti.modules.licencia.dto.LicenciaDtos.LicenciaDto;
import cl.gorearaucania.dti.modules.licencia.dto.LicenciaDtos.ProveedorDto;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class LicenciaRepository {
    private final JdbcTemplate jdbc;
    public LicenciaRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    private static final String CALCULADAS = """
            WITH base AS (
                SELECT l.id_licencia,l.nombre_software,l.tipo_licencia,l.cantidad_total,
                       l.fecha_inicio,l.fecha_vencimiento,l.dias_alerta_previa,l.activa,
                       p.id_proveedor,p.rut_proveedor,p.razon_social,p.contacto_email,
                       l.fecha_vencimiento - CAST(? AS date) AS dias_restantes
                FROM public.licencia_suscripcion l
                JOIN public.proveedor p ON p.id_proveedor=l.id_proveedor
            ), calculadas AS (
                SELECT base.*,
                       CASE WHEN dias_restantes < 0 THEN 'Vencida'
                            WHEN dias_restantes < 14 THEN 'Alerta <14'
                            WHEN dias_restantes <= dias_alerta_previa THEN 'Por Vencer'
                            ELSE 'Vigente' END AS estado_calculado
                FROM base
            )
            """;

    public long contar(String q, String software, Integer proveedorId, String tipo, String estado, LocalDate hoy, boolean activa) {
        Query query = filtros(q, software, proveedorId, tipo, estado, hoy, activa);
        Long total = jdbc.queryForObject(CALCULADAS + " SELECT COUNT(*) FROM calculadas " + query.sql(),
                Long.class, query.args().toArray());
        return total == null ? 0 : total;
    }

    public List<LicenciaDto> listar(String q, String software, Integer proveedorId, String tipo,
                                    String estado, LocalDate hoy, boolean activa, int limit, long offset) {
        Query query = filtros(q, software, proveedorId, tipo, estado, hoy, activa);
        return jdbc.query(CALCULADAS + " SELECT * FROM calculadas " + query.sql()
                        + " ORDER BY dias_restantes ASC, nombre_software ASC, id_licencia ASC LIMIT ? OFFSET ?",
                (rs, n) -> mapLicencia(rs), append(query.args(), limit, offset).toArray());
    }

    public LicenciaDto obtener(Integer id, LocalDate hoy) {
        List<LicenciaDto> rows = jdbc.query(CALCULADAS + " SELECT * FROM calculadas WHERE id_licencia=?",
                (rs,n) -> mapLicencia(rs), hoy, id);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    public List<LicenciaDto> alertas(LocalDate hoy, int limit, long offset) {
        return jdbc.query(CALCULADAS + " SELECT * FROM calculadas WHERE activa=TRUE AND estado_calculado <> 'Vigente' "
                        + " ORDER BY CASE estado_calculado WHEN 'Vencida' THEN 0 ELSE 1 END, dias_restantes, nombre_software LIMIT ? OFFSET ?",
                (rs,n) -> mapLicencia(rs), hoy, limit, offset);
    }

    public long contarAlertas(LocalDate hoy) {
        Long count = jdbc.queryForObject(CALCULADAS + " SELECT COUNT(*) FROM calculadas WHERE activa=TRUE AND estado_calculado <> 'Vigente'",
                Long.class, hoy);
        return count == null ? 0 : count;
    }

    public List<ProveedorDto> buscarProveedores(String q, int limit) {
        String term = q == null ? "" : q.trim();
        return jdbc.query("""
                SELECT id_proveedor,rut_proveedor,razon_social,contacto_email
                FROM public.proveedor
                WHERE ?='' OR razon_social ILIKE ? OR rut_proveedor ILIKE ?
                ORDER BY razon_social,id_proveedor LIMIT ?
                """, (rs,n)->new ProveedorDto(rs.getInt(1),rs.getString(2),rs.getString(3),rs.getString(4)),
                term, "%"+term+"%", "%"+term+"%", limit);
    }

    public boolean existeProveedor(Integer id) {
        Boolean exists=jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM public.proveedor WHERE id_proveedor=?)",Boolean.class,id);
        return Boolean.TRUE.equals(exists);
    }

    public boolean rutExisteNormalizado(String rutNormalizado) {
        Boolean exists=jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM public.proveedor
                  WHERE regexp_replace(upper(btrim(rut_proveedor)), '[.[:space:]]', '', 'g')=?)
                """,Boolean.class,rutNormalizado);
        return Boolean.TRUE.equals(exists);
    }

    public ProveedorDto crearProveedor(String rut, String razonSocial, String correo) {
        return jdbc.queryForObject("""
                INSERT INTO public.proveedor(rut_proveedor,razon_social,contacto_email)
                VALUES (?,?,?) RETURNING id_proveedor,rut_proveedor,razon_social,contacto_email
                """,(rs,n)->new ProveedorDto(rs.getInt(1),rs.getString(2),rs.getString(3),rs.getString(4)),
                rut,razonSocial,correo);
    }

    public Integer crear(String nombre, String tipo, Integer proveedorId, int cantidad,
                         LocalDate inicio, LocalDate vencimiento, int dias, String estado) {
        return jdbc.queryForObject("""
                INSERT INTO public.licencia_suscripcion
                    (id_proveedor,nombre_software,tipo_licencia,cantidad_total,fecha_inicio,
                     fecha_vencimiento,dias_alerta_previa,estado_vigencia)
                VALUES (?,?,?,?,?,?,?,CAST(? AS public.licencia_estado_vigencia)) RETURNING id_licencia
                """,Integer.class,proveedorId,nombre,tipo,cantidad,inicio,vencimiento,dias,estado);
    }

    public LicenciaLock bloquear(Integer id) {
        List<LicenciaLock> rows=jdbc.query("""
                SELECT id_licencia,id_proveedor,nombre_software,tipo_licencia,cantidad_total,
                       fecha_inicio,fecha_vencimiento,dias_alerta_previa,estado_vigencia::text,activa
                FROM public.licencia_suscripcion WHERE id_licencia=? FOR UPDATE
                """,(rs,n)->new LicenciaLock(rs.getInt(1),rs.getInt(2),rs.getString(3),rs.getString(4),
                rs.getInt(5),rs.getObject(6,LocalDate.class),rs.getObject(7,LocalDate.class),rs.getInt(8),rs.getString(9),rs.getBoolean(10)),id);
        return rows.isEmpty()?null:rows.getFirst();
    }

    public List<LicenciaLock> bloquearTodas() {
        return jdbc.query("""
                SELECT id_licencia,id_proveedor,nombre_software,tipo_licencia,cantidad_total,
                       fecha_inicio,fecha_vencimiento,dias_alerta_previa,estado_vigencia::text,activa
                FROM public.licencia_suscripcion WHERE activa=TRUE ORDER BY id_licencia FOR UPDATE
                """,(rs,n)->new LicenciaLock(rs.getInt(1),rs.getInt(2),rs.getString(3),rs.getString(4),
                rs.getInt(5),rs.getObject(6,LocalDate.class),rs.getObject(7,LocalDate.class),rs.getInt(8),rs.getString(9),rs.getBoolean(10)));
    }

    public int actualizar(Integer id, String nombre, String tipo, Integer proveedorId, int cantidad,
                          LocalDate inicio, LocalDate vencimiento, int dias, String estado) {
        return jdbc.update("""
                UPDATE public.licencia_suscripcion SET id_proveedor=?,nombre_software=?,tipo_licencia=?,
                    cantidad_total=?,fecha_inicio=?,fecha_vencimiento=?,dias_alerta_previa=?,
                    estado_vigencia=CAST(? AS public.licencia_estado_vigencia) WHERE id_licencia=?
                """,proveedorId,nombre,tipo,cantidad,inicio,vencimiento,dias,estado,id);
    }

    public int actualizarEstado(Integer id, String estado) {
        return jdbc.update("UPDATE public.licencia_suscripcion SET estado_vigencia=CAST(? AS public.licencia_estado_vigencia) WHERE id_licencia=?",
                estado,id);
    }

    public int inactivar(Integer id) {
        return jdbc.update("UPDATE public.licencia_suscripcion SET activa=FALSE WHERE id_licencia=? AND activa=TRUE",id);
    }

    public int reactivar(Integer id, int cantidad, LocalDate inicio, LocalDate vencimiento, int dias, String estado) {
        return jdbc.update("""
                UPDATE public.licencia_suscripcion SET activa=TRUE,cantidad_total=?,fecha_inicio=?,
                    fecha_vencimiento=?,dias_alerta_previa=?,estado_vigencia=CAST(? AS public.licencia_estado_vigencia)
                WHERE id_licencia=? AND activa=FALSE
                """,cantidad,inicio,vencimiento,dias,estado,id);
    }

    public int actualizarDiasEstado(Integer id, int dias, String estado) {
        return jdbc.update("UPDATE public.licencia_suscripcion SET dias_alerta_previa=?,estado_vigencia=CAST(? AS public.licencia_estado_vigencia) WHERE id_licencia=?",
                dias,estado,id);
    }

    public List<Integer> ids() {
        return jdbc.query("SELECT id_licencia FROM public.licencia_suscripcion WHERE activa=TRUE ORDER BY id_licencia",
                (rs,n)->rs.getInt(1));
    }

    public void historial(Integer licenciaId, Integer actorId, String tipoEvento, String observacion) {
        jdbc.update("""
                INSERT INTO public.historial_licencia
                    (id_licencia,id_funcionario_ti_registro,tipo_evento,detalle_observacion)
                VALUES (?, ?, CAST(? AS public.licencia_tipo_evento), ?)
                """,licenciaId,actorId,tipoEvento,observacion);
    }

    public List<EventoHistorialDto> historial(Integer licenciaId, int limit, long offset) {
        return jdbc.query("""
                SELECT h.id_historial_licencia,h.fecha_evento,h.tipo_evento::text,h.detalle_observacion,
                       h.id_funcionario_ti_registro,
                       NULLIF(CONCAT_WS(' ',f.primer_nombre,f.segundo_nombre,f.primer_apellido,f.segundo_apellido),'') funcionario
                FROM public.historial_licencia h
                LEFT JOIN public.funcionario f ON f.id_funcionario=h.id_funcionario_ti_registro
                WHERE h.id_licencia=? ORDER BY h.fecha_evento DESC,h.id_historial_licencia DESC LIMIT ? OFFSET ?
                """,(rs,n)->new EventoHistorialDto(rs.getInt(1),rs.getObject(2,java.time.OffsetDateTime.class),
                rs.getString(3),rs.getString(4),(Integer)rs.getObject(5),rs.getString(6)),licenciaId,limit,offset);
    }

    public long contarHistorial(Integer licenciaId) {
        Long count=jdbc.queryForObject("SELECT COUNT(*) FROM public.historial_licencia WHERE id_licencia=?",Long.class,licenciaId);
        return count==null?0:count;
    }

    private static Query filtros(String q, String software, Integer proveedorId, String tipo, String estado, LocalDate hoy, boolean activa) {
        StringBuilder sql=new StringBuilder(" WHERE 1=1");
        sql.append(activa?" AND activa=TRUE":" AND activa=FALSE");
        List<Object> args=new ArrayList<>(List.of(hoy));
        if(q!=null&&!q.isBlank()){
            sql.append(" AND (translate(lower(nombre_software), 'áéíóúüñ', 'aeiouun') LIKE translate(lower(?), 'áéíóúüñ', 'aeiouun')"
                    + " OR translate(lower(tipo_licencia), 'áéíóúüñ', 'aeiouun') LIKE translate(lower(?), 'áéíóúüñ', 'aeiouun')"
                    + " OR translate(lower(razon_social), 'áéíóúüñ', 'aeiouun') LIKE translate(lower(?), 'áéíóúüñ', 'aeiouun')"
                    + " OR translate(lower(rut_proveedor), 'áéíóúüñ', 'aeiouun') LIKE translate(lower(?), 'áéíóúüñ', 'aeiouun'))");
            String pattern="%"+q.trim()+"%";args.add(pattern);args.add(pattern);args.add(pattern);args.add(pattern);
        }
        if(software!=null&&!software.isBlank()){
            sql.append(" AND translate(lower(nombre_software), 'áéíóúüñ', 'aeiouun') LIKE translate(lower(?), 'áéíóúüñ', 'aeiouun')");
            args.add("%"+software.trim()+"%");
        }
        if(proveedorId!=null){sql.append(" AND id_proveedor=?");args.add(proveedorId);}
        if(tipo!=null&&!tipo.isBlank()){
            sql.append(" AND translate(lower(tipo_licencia), 'áéíóúüñ', 'aeiouun') LIKE translate(lower(?), 'áéíóúüñ', 'aeiouun')");
            args.add("%"+tipo.trim()+"%");
        }
        if(estado!=null&&!estado.isBlank()){sql.append(" AND estado_calculado=?");args.add(estado);}
        return new Query(sql.toString(),args);
    }
    private static List<Object> append(List<Object> source,Object... tail){List<Object> result=new ArrayList<>(source);java.util.Collections.addAll(result,tail);return result;}
    private static LicenciaDto mapLicencia(java.sql.ResultSet rs)throws java.sql.SQLException{
        return new LicenciaDto(rs.getInt("id_licencia"),rs.getString("nombre_software"),rs.getString("tipo_licencia"),
                rs.getInt("cantidad_total"),rs.getObject("fecha_inicio",LocalDate.class),rs.getObject("fecha_vencimiento",LocalDate.class),
                rs.getInt("dias_alerta_previa"),rs.getInt("dias_restantes"),rs.getString("estado_calculado"),rs.getBoolean("activa"),
                new ProveedorDto(rs.getInt("id_proveedor"),rs.getString("rut_proveedor"),rs.getString("razon_social"),rs.getString("contacto_email")));
    }
    public record LicenciaLock(Integer id,Integer proveedorId,String nombre,String tipo,Integer cantidad,
                               LocalDate inicio,LocalDate vencimiento,Integer dias,String estadoAlmacenado,boolean activa) {}
    private record Query(String sql,List<Object> args) {}
}
