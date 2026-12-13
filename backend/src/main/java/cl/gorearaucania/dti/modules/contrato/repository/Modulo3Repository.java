package cl.gorearaucania.dti.modules.contrato.repository;

import cl.gorearaucania.dti.modules.contrato.dto.Modulo3Dtos.*;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class Modulo3Repository {
    private final JdbcTemplate jdbc;
    public Modulo3Repository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<CatalogoEstado> estadosLicitacion() {
        return jdbc.query("SELECT id_estado_licitacion,nombre_estado,orden_flujo FROM cat_estado_licitacion ORDER BY orden_flujo,nombre_estado",
                (r,n)->new CatalogoEstado(r.getInt(1),r.getString(2),r.getInt(3)));
    }
    public List<CatalogoTipoContrato> tiposContrato() {
        return jdbc.query("SELECT id_tipo_contrato,nombre_tipo,descripcion_normativa,activo FROM cat_tipo_contrato WHERE activo ORDER BY nombre_tipo",
                (r,n)->new CatalogoTipoContrato(r.getInt(1),r.getString(2),r.getString(3),r.getBoolean(4)));
    }
    public List<String> estadosContrato() {
        return jdbc.query("SELECT unnest(enum_range(NULL::contrato_estado))::text ORDER BY 1",(r,n)->r.getString(1));
    }
    public List<String> tiposGarantia(){return jdbc.query("SELECT unnest(enum_range(NULL::garantia_tipo))::text ORDER BY 1",(r,n)->r.getString(1));}
    public boolean existeEstado(Integer id) { return id!=null && Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM cat_estado_licitacion WHERE id_estado_licitacion=?)",Boolean.class,id)); }
    public boolean existeTipo(Integer id) { return id!=null && Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM cat_tipo_contrato WHERE id_tipo_contrato=? AND activo)",Boolean.class,id)); }
    public boolean existeProveedor(Integer id) { return id!=null && Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM proveedor WHERE id_proveedor=?)",Boolean.class,id)); }
    public boolean existeRutProveedorNormalizado(String rut) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM proveedor WHERE regexp_replace(upper(btrim(rut_proveedor)), '[.[:space:]-]', '', 'g')=?)",Boolean.class,rut));
    }
    public ProveedorM3Dto crearProveedor(String rut,String razonSocial,String correo) {
        return jdbc.queryForObject("INSERT INTO proveedor(rut_proveedor,razon_social,contacto_email) VALUES (?,?,?) RETURNING id_proveedor,rut_proveedor,razon_social,contacto_email",
                (r,n)->new ProveedorM3Dto(r.getInt(1),r.getString(2),r.getString(3),r.getString(4)),rut,razonSocial,correo);
    }
    public boolean existeLicitacion(Integer id) { return id!=null && Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM licitacion WHERE id_licitacion=?)",Boolean.class,id)); }
    public boolean existeContrato(Integer id) { return id!=null && Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM contrato WHERE id_contrato=?)",Boolean.class,id)); }
    public boolean esDescendiente(int ancestor,int candidate) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                WITH RECURSIVE descendientes(id) AS (
                    SELECT id_contrato FROM contrato WHERE id_contrato_origen=?
                    UNION SELECT c.id_contrato FROM contrato c JOIN descendientes d ON c.id_contrato_origen=d.id
                ) SELECT EXISTS(SELECT 1 FROM descendientes WHERE id=?)
                """,Boolean.class,ancestor,candidate));
    }

    public long contarLicitaciones(String q,Integer estado,Boolean conContrato) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM licitacion l
                WHERE (? IS NULL OR l.id_estado_licitacion=?)
                  AND (? IS NULL OR EXISTS(SELECT 1 FROM contrato c WHERE c.id_licitacion=l.id_licitacion)=?)
                  AND (? IS NULL OR l.numero_licitacion_id ILIKE '%'||?||'%' OR l.nombre_licitacion ILIKE '%'||?||'%')
                """,Long.class,estado,estado,conContrato,conContrato,q,q,q);
    }
    public List<Licitacion> listarLicitaciones(String q,Integer estado,Boolean conContrato,int limit,int offset) {
        List<Licitacion> rows=jdbc.query("""
                SELECT l.id_licitacion,l.numero_licitacion_id,l.nombre_licitacion,e.id_estado_licitacion,e.nombre_estado,
                       l.url_expediente_digital,l.fecha_publicacion,l.fecha_cierre,l.fecha_adjudicacion,
                       l.fecha_resolucion_adjudicacion,l.numero_resolucion_adjudicacion,l.presupuesto_estimado,
                       l.monto_adjudicado,l.id_funcionario_ti_registro,l.fecha_registro,c.id_contrato,c.numero_contrato,l.id_expediente_origen
                FROM licitacion l JOIN cat_estado_licitacion e ON e.id_estado_licitacion=l.id_estado_licitacion
                LEFT JOIN LATERAL (SELECT c0.id_contrato,c0.numero_contrato FROM contrato c0 WHERE c0.id_licitacion=l.id_licitacion ORDER BY c0.id_contrato LIMIT 1) c ON TRUE
                WHERE (? IS NULL OR l.id_estado_licitacion=?)
                  AND (? IS NULL OR EXISTS(SELECT 1 FROM contrato c0 WHERE c0.id_licitacion=l.id_licitacion)=?)
                  AND (? IS NULL OR l.numero_licitacion_id ILIKE '%'||?||'%' OR l.nombre_licitacion ILIKE '%'||?||'%')
                ORDER BY l.fecha_registro DESC,l.id_licitacion DESC LIMIT ? OFFSET ?
                """,this::licitacion,q,estado,conContrato,conContrato,q,q,q,limit,offset);
        return rows.stream().map(row->withContratos(row,contratosLicitacion(row.id()))).toList();
    }
    public Licitacion obtenerLicitacion(int id) {
        List<Licitacion> rows=jdbc.query("""
                SELECT l.id_licitacion,l.numero_licitacion_id,l.nombre_licitacion,e.id_estado_licitacion,e.nombre_estado,
                       l.url_expediente_digital,l.fecha_publicacion,l.fecha_cierre,l.fecha_adjudicacion,
                       l.fecha_resolucion_adjudicacion,l.numero_resolucion_adjudicacion,l.presupuesto_estimado,
                       l.monto_adjudicado,l.id_funcionario_ti_registro,l.fecha_registro,c.id_contrato,c.numero_contrato,l.id_expediente_origen
                FROM licitacion l JOIN cat_estado_licitacion e ON e.id_estado_licitacion=l.id_estado_licitacion
                LEFT JOIN LATERAL (SELECT c0.id_contrato,c0.numero_contrato FROM contrato c0 WHERE c0.id_licitacion=l.id_licitacion ORDER BY c0.id_contrato LIMIT 1) c ON TRUE WHERE l.id_licitacion=?
                """,this::licitacion,id);
        return rows.stream().findFirst().map(row->withContratos(row,contratosLicitacion(id))).orElse(null);
    }
    private List<ContratoRelacionado> contratosLicitacion(int id){
        return jdbc.query("SELECT id_contrato,numero_contrato,nombre_contrato,fecha_inicio,fecha_termino,estado_contrato::text FROM contrato WHERE id_licitacion=? ORDER BY fecha_inicio,id_contrato",
                (r,n)->new ContratoRelacionado(r.getInt(1),r.getString(2),r.getString(3),r.getObject(4,java.time.LocalDate.class),r.getObject(5,java.time.LocalDate.class),r.getString(6)),id);
    }
    private Licitacion withContratos(Licitacion x,List<ContratoRelacionado> contratos){
        ContratoRelacionado first=contratos.isEmpty()?null:contratos.getFirst();
        return new Licitacion(x.id(),x.numeroLicitacionId(),x.nombreLicitacion(),x.estado(),x.idEstadoLicitacion(),x.urlExpedienteDigital(),
                x.fechaPublicacion(),x.fechaCierre(),x.fechaAdjudicacion(),x.fechaResolucionAdjudicacion(),x.numeroResolucionAdjudicacion(),
                x.presupuestoEstimado(),x.montoAdjudicado(),x.idFuncionarioRegistro(),x.fechaRegistro(),first==null?null:first.id(),
                first==null?null:first.numeroContrato(),x.idExpedienteOrigen(),contratos);
    }
    private Licitacion licitacion(ResultSet r,int n)throws SQLException {
        return new Licitacion(r.getInt("id_licitacion"),r.getString("numero_licitacion_id"),r.getString("nombre_licitacion"),
                r.getString("nombre_estado"),r.getInt("id_estado_licitacion"),r.getString("url_expediente_digital"),
                r.getObject("fecha_publicacion",java.time.LocalDate.class),r.getObject("fecha_cierre",java.time.LocalDate.class),
                r.getObject("fecha_adjudicacion",java.time.LocalDate.class),r.getObject("fecha_resolucion_adjudicacion",java.time.LocalDate.class),
                r.getString("numero_resolucion_adjudicacion"),r.getBigDecimal("presupuesto_estimado"),r.getBigDecimal("monto_adjudicado"),
                r.getInt("id_funcionario_ti_registro"),instant(r,"fecha_registro"),nullableInt(r,"id_contrato"),r.getString("numero_contrato"),nullableLong(r,"id_expediente_origen"),List.of());
    }
    public int crearLicitacion(LicitacionRequest x,int actor) {
        return jdbc.queryForObject("""
                INSERT INTO licitacion(id_funcionario_ti_registro,numero_licitacion_id,nombre_licitacion,url_expediente_digital,
                  id_estado_licitacion,fecha_publicacion,fecha_cierre,fecha_adjudicacion,fecha_resolucion_adjudicacion,
                  numero_resolucion_adjudicacion,presupuesto_estimado,monto_adjudicado)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?) RETURNING id_licitacion
                """,Integer.class,actor,x.numeroLicitacionId(),x.nombreLicitacion(),x.urlExpedienteDigital(),x.idEstadoLicitacion(),
                x.fechaPublicacion(),x.fechaCierre(),x.fechaAdjudicacion(),x.fechaResolucionAdjudicacion(),x.numeroResolucionAdjudicacion(),
                x.presupuestoEstimado(),x.montoAdjudicado());
    }
    public int asociarLicitacionExpediente(int id,long expedienteId){return jdbc.update("UPDATE licitacion SET id_expediente_origen=? WHERE id_licitacion=?",expedienteId,id);}
    public int editarLicitacion(int id,LicitacionRequest x) {
        return jdbc.update("""
                UPDATE licitacion SET numero_licitacion_id=?,nombre_licitacion=?,url_expediente_digital=?,id_estado_licitacion=?,
                  fecha_publicacion=?,fecha_cierre=?,fecha_adjudicacion=?,fecha_resolucion_adjudicacion=?,
                  numero_resolucion_adjudicacion=?,presupuesto_estimado=?,monto_adjudicado=? WHERE id_licitacion=?
                """,x.numeroLicitacionId(),x.nombreLicitacion(),x.urlExpedienteDigital(),x.idEstadoLicitacion(),x.fechaPublicacion(),
                x.fechaCierre(),x.fechaAdjudicacion(),x.fechaResolucionAdjudicacion(),x.numeroResolucionAdjudicacion(),
                x.presupuestoEstimado(),x.montoAdjudicado(),id);
    }

    private static final String CONTRATO_SELECT="""
            SELECT c.id_contrato,c.numero_contrato,c.nombre_contrato,c.id_tipo_contrato,t.nombre_tipo,c.id_proveedor,
                   p.rut_proveedor,p.razon_social,p.contacto_email,c.monto_total,c.fecha_inicio,c.fecha_termino,
                   c.id_licitacion,l.numero_licitacion_id,l.nombre_licitacion,c.id_contrato_origen,o.numero_contrato numero_origen,c.tipo_relacion_origen,
                   c.permite_renovacion,c.dias_alerta_contrato,c.estado_contrato::text estado_contrato,
                   c.id_funcionario_ti_registro,c.fecha_registro,COALESCE(c.id_expediente_origen,o.id_expediente_origen,l.id_expediente_origen) id_expediente_origen
            FROM contrato c JOIN cat_tipo_contrato t ON t.id_tipo_contrato=c.id_tipo_contrato
            JOIN proveedor p ON p.id_proveedor=c.id_proveedor LEFT JOIN licitacion l ON l.id_licitacion=c.id_licitacion
            LEFT JOIN contrato o ON o.id_contrato=c.id_contrato_origen
            """;
    public long contarContratos(String q,Integer proveedor,Integer estadoTipo,String estado,Integer licitacionId) {
        return jdbc.queryForObject(CONTRATO_SELECT+" WHERE (? IS NULL OR c.id_proveedor=?) AND (? IS NULL OR c.id_tipo_contrato=?) AND (? IS NULL OR c.estado_contrato::text=?) AND (? IS NULL OR c.id_licitacion=?) AND (? IS NULL OR c.numero_contrato ILIKE '%'||?||'%' OR c.nombre_contrato ILIKE '%'||?||'%' OR p.razon_social ILIKE '%'||?||'%' OR p.rut_proveedor ILIKE '%'||?||'%')",
                Long.class,proveedor,proveedor,estadoTipo,estadoTipo,estado,estado,licitacionId,licitacionId,q,q,q,q,q);
    }
    public List<Contrato> listarContratos(String q,Integer proveedor,Integer tipo,String estado,Integer licitacionId,int limit,int offset) {
        return jdbc.query(CONTRATO_SELECT+" WHERE (? IS NULL OR c.id_proveedor=?) AND (? IS NULL OR c.id_tipo_contrato=?) AND (? IS NULL OR c.estado_contrato::text=?) AND (? IS NULL OR c.id_licitacion=?) AND (? IS NULL OR c.numero_contrato ILIKE '%'||?||'%' OR c.nombre_contrato ILIKE '%'||?||'%' OR p.razon_social ILIKE '%'||?||'%' OR p.rut_proveedor ILIKE '%'||?||'%' ) ORDER BY c.fecha_termino,c.id_contrato DESC LIMIT ? OFFSET ?",
                this::contrato,proveedor,proveedor,tipo,tipo,estado,estado,licitacionId,licitacionId,q,q,q,q,q,limit,offset);
    }
    public Contrato obtenerContrato(int id) {
        List<Contrato> rows=jdbc.query(CONTRATO_SELECT+" WHERE c.id_contrato=?",this::contrato,id);
        if(rows.isEmpty())return null;
        Contrato x=rows.getFirst();
        return withPosteriores(x,contratosPosteriores(id));
    }
    private Contrato contrato(ResultSet r,int n)throws SQLException {
        return new Contrato(r.getInt("id_contrato"),r.getString("numero_contrato"),r.getString("nombre_contrato"),r.getInt("id_tipo_contrato"),
                r.getString("nombre_tipo"),r.getInt("id_proveedor"),r.getString("rut_proveedor"),r.getString("razon_social"),r.getString("contacto_email"),
                r.getBigDecimal("monto_total"),r.getObject("fecha_inicio",java.time.LocalDate.class),r.getObject("fecha_termino",java.time.LocalDate.class),
                nullableInt(r,"id_licitacion"),r.getString("numero_licitacion_id"),r.getString("nombre_licitacion"),nullableInt(r,"id_contrato_origen"),
                r.getString("numero_origen"),r.getString("tipo_relacion_origen"),r.getBoolean("permite_renovacion"),r.getInt("dias_alerta_contrato"),r.getString("estado_contrato"),
                r.getInt("id_funcionario_ti_registro"),instant(r,"fecha_registro"),List.of(),nullableLong(r,"id_expediente_origen"));
    }
    private Contrato withPosteriores(Contrato x,List<ContratoRelacionado> posteriores) {
        return new Contrato(x.id(),x.numeroContrato(),x.nombreContrato(),x.idTipoContrato(),x.tipoContrato(),x.idProveedor(),x.rutProveedor(),
                x.razonSocialProveedor(),x.correoProveedor(),x.montoTotal(),x.fechaInicio(),x.fechaTermino(),x.idLicitacion(),x.numeroLicitacionId(),
                x.nombreLicitacion(),x.idContratoOrigen(),x.numeroContratoOrigen(),x.tipoRelacionOrigen(),x.permiteRenovacion(),x.diasAlertaContrato(),x.estadoContrato(),
                x.idFuncionarioRegistro(),x.fechaRegistro(),posteriores,x.idExpedienteOrigen());
    }
    public List<ContratoRelacionado> contratosPosteriores(int id) {
        return jdbc.query("SELECT id_contrato,numero_contrato,nombre_contrato,fecha_inicio,fecha_termino,estado_contrato::text FROM contrato WHERE id_contrato_origen=? ORDER BY fecha_inicio,id_contrato",
                (r,n)->new ContratoRelacionado(r.getInt(1),r.getString(2),r.getString(3),r.getObject(4,java.time.LocalDate.class),r.getObject(5,java.time.LocalDate.class),r.getString(6)),id);
    }
    public int crearContrato(ContratoRequest x,int actor) {
        return jdbc.queryForObject("""
                INSERT INTO contrato(id_contrato_origen,tipo_relacion_origen,id_licitacion,id_proveedor,id_funcionario_ti_registro,numero_contrato,nombre_contrato,
                  id_tipo_contrato,monto_total,fecha_inicio,fecha_termino,permite_renovacion,estado_contrato,dias_alerta_contrato)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,CAST(? AS contrato_estado),?) RETURNING id_contrato
                """,Integer.class,x.idContratoOrigen(),x.tipoRelacionOrigen(),x.idLicitacion(),x.idProveedor(),actor,x.numeroContrato(),x.nombreContrato(),x.idTipoContrato(),
                x.montoTotal(),x.fechaInicio(),x.fechaTermino(),Boolean.TRUE.equals(x.permiteRenovacion()),
                x.estadoContrato()==null?"En Ejecucion":x.estadoContrato(),x.diasAlertaContrato()==null?60:x.diasAlertaContrato());
    }
    public int asociarContratoExpediente(int id,long expedienteId){return jdbc.update("UPDATE contrato SET id_expediente_origen=?,url_expediente_digital=(SELECT url_expediente FROM expediente_licitacion WHERE id_expediente=?) WHERE id_contrato=?",expedienteId,expedienteId,id);}
    public int editarContrato(int id,ContratoRequest x) {
        return jdbc.update("""
                UPDATE contrato SET id_contrato_origen=?,tipo_relacion_origen=?,id_licitacion=?,id_proveedor=?,numero_contrato=?,nombre_contrato=?,id_tipo_contrato=?,
                  monto_total=?,fecha_inicio=?,fecha_termino=?,permite_renovacion=?,estado_contrato=CAST(? AS contrato_estado),dias_alerta_contrato=?
                WHERE id_contrato=?
                """,x.idContratoOrigen(),x.tipoRelacionOrigen(),x.idLicitacion(),x.idProveedor(),x.numeroContrato(),x.nombreContrato(),x.idTipoContrato(),x.montoTotal(),
                x.fechaInicio(),x.fechaTermino(),Boolean.TRUE.equals(x.permiteRenovacion()),x.estadoContrato(),x.diasAlertaContrato(),id);
    }

    public List<Garantia> listarGarantias(int contratoId) {
        return jdbc.query("SELECT id_garantia,id_contrato,tipo_garantia::text,otro_instrumento,codigo_documento,banco_emisor,monto_garantizado,fecha_vencimiento,dias_alerta_garantia,estado_garantia::text,(fecha_vencimiento-((CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date)) dias_restantes FROM boleta_garantia WHERE id_contrato=? ORDER BY fecha_vencimiento,id_garantia",
                this::garantia,contratoId);
    }
    public Garantia obtenerGarantia(int id) {
        List<Garantia> rows=jdbc.query("SELECT id_garantia,id_contrato,tipo_garantia::text,otro_instrumento,codigo_documento,banco_emisor,monto_garantizado,fecha_vencimiento,dias_alerta_garantia,estado_garantia::text,(fecha_vencimiento-((CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date)) dias_restantes FROM boleta_garantia WHERE id_garantia=?",this::garantia,id);
        return rows.stream().findFirst().orElse(null);
    }
    private Garantia garantia(ResultSet r,int n)throws SQLException {
        return new Garantia(r.getInt("id_garantia"),r.getInt("id_contrato"),r.getString("tipo_garantia"),r.getString("otro_instrumento"),
                r.getString("codigo_documento"),r.getString("banco_emisor"),r.getBigDecimal("monto_garantizado"),
                r.getObject("fecha_vencimiento",java.time.LocalDate.class),r.getInt("dias_alerta_garantia"),r.getString("estado_garantia"),r.getLong("dias_restantes"));
    }
    public int crearGarantia(int contratoId,GarantiaRequest x) {
        return jdbc.queryForObject("INSERT INTO boleta_garantia(id_contrato,tipo_garantia,otro_instrumento,codigo_documento,banco_emisor,monto_garantizado,fecha_vencimiento,dias_alerta_garantia,estado_garantia) VALUES (?,CAST(? AS garantia_tipo),?,?,?,?,?,?,CAST(? AS garantia_estado)) RETURNING id_garantia",
                Integer.class,contratoId,x.tipoGarantia(),x.otroInstrumento(),x.codigoDocumento(),x.entidadEmisora(),x.montoGarantizado(),x.fechaVencimiento(),x.diasAlertaGarantia(),x.estadoGarantia());
    }
    public int editarGarantia(int id,GarantiaRequest x) {
        return jdbc.update("UPDATE boleta_garantia SET tipo_garantia=CAST(? AS garantia_tipo),otro_instrumento=?,codigo_documento=?,banco_emisor=?,monto_garantizado=?,fecha_vencimiento=?,dias_alerta_garantia=?,estado_garantia=CAST(? AS garantia_estado) WHERE id_garantia=?",
                x.tipoGarantia(),x.otroInstrumento(),x.codigoDocumento(),x.entidadEmisora(),x.montoGarantizado(),x.fechaVencimiento(),x.diasAlertaGarantia(),x.estadoGarantia(),id);
    }
    public int sincronizarEstadosGarantia(){
        return jdbc.update("""
                UPDATE boleta_garantia SET estado_garantia=CASE
                  WHEN fecha_vencimiento < (CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date THEN 'Vencida'::garantia_estado
                  ELSE 'Vigente'::garantia_estado END
                WHERE estado_garantia::text IN ('Vigente','Por Vencer','Vencida')
                  AND estado_garantia::text IS DISTINCT FROM CASE
                    WHEN fecha_vencimiento < (CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date THEN 'Vencida'
                    ELSE 'Vigente' END
                """);
    }

    private static Integer nullableInt(ResultSet r,String column)throws SQLException { int value=r.getInt(column);return r.wasNull()?null:value; }
    private static Long nullableLong(ResultSet r,String column)throws SQLException { long value=r.getLong(column);return r.wasNull()?null:value; }
    private static java.time.Instant instant(ResultSet r,String column)throws SQLException { var value=r.getTimestamp(column);return value==null?null:value.toInstant(); }
}
