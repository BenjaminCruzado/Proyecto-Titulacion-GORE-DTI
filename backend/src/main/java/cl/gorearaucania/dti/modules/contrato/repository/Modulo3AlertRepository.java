package cl.gorearaucania.dti.modules.contrato.repository;

import cl.gorearaucania.dti.modules.contrato.dto.Modulo3Dtos.Alerta;
import cl.gorearaucania.dti.modules.contrato.dto.Modulo3Dtos.ConfiguracionAlertas;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Repository;

@Repository
public class Modulo3AlertRepository {
    public record Evento(String tipo,String categoria,String prioridad,Integer licitacion,Integer contrato,Integer garantia,
                         LocalDate fecha,String titulo,String motivo) {}
    private final JpaNativeQueryExecutor jpa;
    public Modulo3AlertRepository(JpaNativeQueryExecutor jpa){this.jpa=jpa;}

    public int diasCierre(){return jpa.queryForObject("SELECT dias_anticipacion_cierre_licitacion FROM configuracion_alerta_modulo3 WHERE id_configuracion=1",Integer.class);}
    public ConfiguracionAlertas configuracion(){return jpa.queryForObject("SELECT dias_anticipacion_cierre_licitacion,actualizado_en FROM configuracion_alerta_modulo3 WHERE id_configuracion=1",
            (r,n)->new ConfiguracionAlertas(r.getInt(1),r.getInstant(2)));}
    public void actualizarConfiguracion(int dias,int actor){jpa.update("UPDATE configuracion_alerta_modulo3 SET dias_anticipacion_cierre_licitacion=?,actualizado_en=NOW(),actualizado_por=? WHERE id_configuracion=1",dias,actor);}

    public List<Evento> eventos(LocalDate hoy,int diasCierre){
        return jpa.query("""
                SELECT 'LICITACION_CIERRE' tipo,'LICITACION' categoria,
                  CASE WHEN l.fecha_cierre<((CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date) OR l.fecha_cierre=((CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date) THEN 'ALTA' WHEN l.fecha_cierre<=((CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date)+7 THEN 'MEDIA' ELSE 'BAJA' END prioridad,
                  l.id_licitacion id_licitacion,NULL::INT id_contrato,NULL::INT id_garantia,l.fecha_cierre fecha,
                  CASE WHEN l.fecha_cierre<((CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date) THEN 'Revisar licitación con cierre vencido' WHEN l.fecha_cierre=((CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date) THEN 'La licitación cierra hoy' ELSE 'Próximo cierre de licitación' END titulo,
                  'Licitación '||l.numero_licitacion_id||' · '||l.nombre_licitacion||' · cierre '||l.fecha_cierre motivo
                FROM licitacion l WHERE l.fecha_cierre IS NOT NULL AND l.fecha_cierre<=((CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date)+?
                UNION ALL
                SELECT 'CONTRATO_VENCIMIENTO','CONTRATO',
                  CASE WHEN c.fecha_termino<=((CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date) THEN 'ALTA' WHEN c.fecha_termino<=((CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date)+7 THEN 'MEDIA' ELSE 'BAJA' END,
                  NULL::INT,c.id_contrato,NULL::INT,c.fecha_termino,
                  CASE WHEN c.fecha_termino<((CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date) THEN 'Contrato vencido' WHEN c.fecha_termino=((CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date) THEN 'Contrato vence hoy' ELSE 'Próximo vencimiento de contrato' END,
                  'Contrato '||c.numero_contrato||' · '||c.nombre_contrato||' · término '||c.fecha_termino
                FROM contrato c WHERE c.fecha_termino<=((CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date)+c.dias_alerta_contrato
                  AND c.estado_contrato::text NOT IN ('Finalizado','Renovado','Rescindido')
                UNION ALL
                SELECT 'CONTRATO_RENOVACION','CONTRATO',
                  CASE WHEN c.fecha_termino<=((CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date)+7 THEN 'MEDIA' ELSE 'BAJA' END,
                  NULL::INT,c.id_contrato,NULL::INT,c.fecha_termino,
                  'Evaluar renovación de contrato',
                  'Contrato '||c.numero_contrato||' permite renovación y finaliza el '||c.fecha_termino
                FROM contrato c WHERE c.permite_renovacion AND c.fecha_termino BETWEEN ((CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date) AND ((CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date)+c.dias_alerta_contrato
                  AND c.estado_contrato::text NOT IN ('Finalizado','Renovado','Rescindido')
                UNION ALL
                SELECT 'GARANTIA_VENCIMIENTO','GARANTIA',
                  CASE WHEN g.fecha_vencimiento<=((CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date) THEN 'ALTA' WHEN g.fecha_vencimiento<=((CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date)+7 THEN 'MEDIA' ELSE 'BAJA' END,
                  NULL::INT,NULL::INT,g.id_garantia,g.fecha_vencimiento,
                  CASE WHEN g.fecha_vencimiento<((CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date) THEN 'Garantía vencida' WHEN g.fecha_vencimiento=((CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date) THEN 'Garantía vence hoy' ELSE 'Próximo vencimiento de garantía' END,
                  'Garantía '||g.codigo_documento||' · contrato '||c.numero_contrato||' · vencimiento '||g.fecha_vencimiento
                FROM boleta_garantia g JOIN contrato c ON c.id_contrato=g.id_contrato
                WHERE g.fecha_vencimiento<=((CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date)+g.dias_alerta_garantia
                  AND g.estado_garantia::text NOT IN ('Devuelta','Liberada','Cobrada')
                """,(r,n)->new Evento(r.getString("tipo"),r.getString("categoria"),r.getString("prioridad"),
                        (Integer)r.getObject("id_licitacion"),(Integer)r.getObject("id_contrato"),(Integer)r.getObject("id_garantia"),
                        r.getObject("fecha",LocalDate.class),r.getString("titulo"),r.getString("motivo")),diasCierre);
    }
    public void upsert(Evento e){
        String target="id_licitacion IS NOT DISTINCT FROM ? AND id_contrato IS NOT DISTINCT FROM ? AND id_garantia IS NOT DISTINCT FROM ?";
        int updated=jpa.update("UPDATE alerta_modulo3 SET categoria=?,prioridad=?,titulo=?,motivo=? WHERE tipo_evento=? AND "+target+" AND fecha_referencia=? AND estado='ACTIVA'",
                e.categoria(),e.prioridad(),e.titulo(),e.motivo(),e.tipo(),e.licitacion(),e.contrato(),e.garantia(),e.fecha());
        if(updated==0)jpa.update("""
                INSERT INTO alerta_modulo3(tipo_evento,categoria,prioridad,id_licitacion,id_contrato,id_garantia,fecha_referencia,titulo,motivo)
                VALUES (?,?,?,?,?,?,?,?,?) ON CONFLICT DO NOTHING
                """,e.tipo(),e.categoria(),e.prioridad(),e.licitacion(),e.contrato(),e.garantia(),e.fecha(),e.titulo(),e.motivo());
    }
    public void cerrarEventosCaducados(int diasCierre){
        jpa.update("""
                UPDATE alerta_modulo3 a SET estado='RESUELTA',resuelta_en=NOW(),
                  nota_resolucion=COALESCE(nota_resolucion,'Condición de alerta ya no vigente.')
                WHERE a.estado='ACTIVA' AND NOT (
                  (a.id_licitacion IS NOT NULL AND EXISTS (SELECT 1 FROM licitacion l WHERE l.id_licitacion=a.id_licitacion
                    AND l.fecha_cierre=a.fecha_referencia AND l.fecha_cierre<=((CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date)+?))
                  OR (a.id_contrato IS NOT NULL AND a.tipo_evento='CONTRATO_VENCIMIENTO' AND EXISTS (SELECT 1 FROM contrato c
                    WHERE c.id_contrato=a.id_contrato AND c.fecha_termino=a.fecha_referencia
                    AND c.fecha_termino<=((CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date)+c.dias_alerta_contrato AND c.estado_contrato::text NOT IN ('Finalizado','Renovado','Rescindido')))
                  OR (a.id_contrato IS NOT NULL AND a.tipo_evento='CONTRATO_RENOVACION' AND EXISTS (SELECT 1 FROM contrato c
                    WHERE c.id_contrato=a.id_contrato AND c.fecha_termino=a.fecha_referencia AND c.permite_renovacion
                    AND c.fecha_termino BETWEEN ((CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date) AND ((CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date)+c.dias_alerta_contrato
                    AND c.estado_contrato::text NOT IN ('Finalizado','Renovado','Rescindido')))
                  OR (a.id_garantia IS NOT NULL AND EXISTS (SELECT 1 FROM boleta_garantia g WHERE g.id_garantia=a.id_garantia
                    AND g.fecha_vencimiento=a.fecha_referencia AND g.fecha_vencimiento<=((CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date)+g.dias_alerta_garantia
                    AND g.estado_garantia::text NOT IN ('Devuelta','Liberada','Cobrada')))
                )
                """,diasCierre);
    }
    public long contar(String categoria,String tipo,String estado){
        Filtros filtros=filtros(categoria,tipo,estado);
        return jpa.queryForObject("SELECT count(*) FROM alerta_modulo3 a "+filtros.where(),Long.class,filtros.parametros().toArray());
    }
    public List<Alerta> listar(String categoria,String tipo,String estado,int limit,int offset){
        Filtros filtros=filtros(categoria,tipo,estado);
        List<Object> parametros=new ArrayList<>(filtros.parametros());
        parametros.add(limit);
        parametros.add(offset);
        return jpa.query("""
                SELECT a.id_alerta,a.tipo_evento,a.categoria,a.prioridad,a.id_licitacion,l.numero_licitacion_id,
                  COALESCE(a.id_contrato,g.id_contrato) id_contrato,c.numero_contrato,a.id_garantia,g.codigo_documento,a.fecha_referencia,a.fecha_generacion,
                  a.titulo,a.motivo,a.estado,a.revisada_en,a.resuelta_en,a.nota_resolucion
                FROM alerta_modulo3 a LEFT JOIN licitacion l ON l.id_licitacion=a.id_licitacion
                LEFT JOIN boleta_garantia g ON g.id_garantia=a.id_garantia
                LEFT JOIN contrato c ON c.id_contrato=COALESCE(a.id_contrato,g.id_contrato)
                """+filtros.where()+"""
                ORDER BY CASE a.estado WHEN 'ACTIVA' THEN 0 ELSE 1 END,
                  CASE a.prioridad WHEN 'ALTA' THEN 0 WHEN 'MEDIA' THEN 1 ELSE 2 END,a.fecha_referencia,a.id_alerta DESC LIMIT ? OFFSET ?
                """,(r,n)->new Alerta(r.getLong("id_alerta"),r.getString("tipo_evento"),r.getString("categoria"),r.getString("prioridad"),
                nullableInt(r,"id_licitacion"),r.getString("numero_licitacion_id"),nullableInt(r,"id_contrato"),r.getString("numero_contrato"),
                nullableInt(r,"id_garantia"),r.getString("codigo_documento"),r.getObject("fecha_referencia",LocalDate.class),r.getInstant("fecha_generacion"),
                r.getString("titulo"),r.getString("motivo"),r.getString("estado"),r.getInstant("revisada_en"),r.getInstant("resuelta_en"),r.getString("nota_resolucion")),
                parametros.toArray());
    }
    public boolean revisar(long id,int actor){return jpa.update("UPDATE alerta_modulo3 SET revisada_en=COALESCE(revisada_en,NOW()),revisada_por=COALESCE(revisada_por,?) WHERE id_alerta=? AND estado='ACTIVA'",actor,id)>0;}
    public boolean resolver(long id,int actor,String nota){return jpa.update("UPDATE alerta_modulo3 SET estado='RESUELTA',resuelta_en=NOW(),resuelta_por=?,nota_resolucion=? WHERE id_alerta=? AND estado='ACTIVA'",actor,nota,id)>0;}
    public boolean existe(long id){return Boolean.TRUE.equals(jpa.queryForObject("SELECT EXISTS(SELECT 1 FROM alerta_modulo3 WHERE id_alerta=?)",Boolean.class,id));}
    private static Filtros filtros(String categoria,String tipo,String estado){
        StringBuilder where=new StringBuilder(" WHERE 1=1");
        List<Object> parametros=new ArrayList<>();
        if(categoria!=null){where.append(" AND a.categoria=?");parametros.add(categoria);}
        if(tipo!=null){where.append(" AND a.tipo_evento=?");parametros.add(tipo);}
        if(estado!=null){where.append(" AND a.estado=?");parametros.add(estado);}
        where.append(' ');
        return new Filtros(where.toString(),parametros);
    }
    private record Filtros(String where,List<Object> parametros){}
    private static Integer nullableInt(JpaNativeQueryExecutor.NativeRow r,String col){Integer value=r.getObject(col,Integer.class);return value;}
}
