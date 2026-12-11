package cl.gorearaucania.dti.modules.soporte.ticket;

import static cl.gorearaucania.dti.modules.soporte.ticket.SupportSlaDtos.*;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class SupportSlaRepository {
    private static final List<String> PRIORITIES=List.of("Baja","Media","Alta","Critica");
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    public SupportSlaRepository(JdbcTemplate jdbc,ObjectMapper mapper){this.jdbc=jdbc;this.mapper=mapper;}

    public Configuration configuration(){return load(false);}
    public Configuration lockConfiguration(){return load(true);}
    private Configuration load(boolean lock){
        String sql="SELECT horas_maximas_asignacion,porcentaje_alerta_preventiva,fecha_actualizacion FROM public.configuracion_sla_alertas WHERE id_configuracion=1"+(lock?" FOR UPDATE":"");
        ConfigurationRow row=jdbc.queryForObject(sql,(rs,n)->new ConfigurationRow(rs.getInt(1),rs.getInt(2),instant(rs,3)));
        Map<String,Integer> hours=new LinkedHashMap<>();
        jdbc.query("SELECT prioridad::text,horas_maximas_resolucion FROM public.configuracion_sla ORDER BY prioridad",
                (org.springframework.jdbc.core.RowCallbackHandler)rs->hours.put(rs.getString(1),rs.getInt(2)));
        for(String priority:PRIORITIES)if(!hours.containsKey(priority))throw new IllegalStateException("Falta una configuración SLA para prioridad "+priority+".");
        return new Configuration(row.assignmentHours(),row.warningPercent(),Map.copyOf(hours),row.updatedAt());
    }
    public void update(ConfigurationUpdate update,int actor){
        jdbc.update("UPDATE public.configuracion_sla_alertas SET horas_maximas_asignacion=?,porcentaje_alerta_preventiva=?,id_funcionario_actualizacion=?,fecha_actualizacion=NOW() WHERE id_configuracion=1",
                update.horasMaximasAsignacion(),update.porcentajeAlertaPreventiva(),actor);
        jdbc.update("UPDATE public.configuracion_sla SET horas_maximas_resolucion=? WHERE prioridad='Baja'::public.sla_prioridad",update.horasResolucionBaja());
        jdbc.update("UPDATE public.configuracion_sla SET horas_maximas_resolucion=? WHERE prioridad='Media'::public.sla_prioridad",update.horasResolucionMedia());
        jdbc.update("UPDATE public.configuracion_sla SET horas_maximas_resolucion=? WHERE prioridad='Alta'::public.sla_prioridad",update.horasResolucionAlta());
        jdbc.update("UPDATE public.configuracion_sla SET horas_maximas_resolucion=? WHERE prioridad='Critica'::public.sla_prioridad",update.horasResolucionCritica());
    }
    public void audit(int actor,Configuration before,Configuration after){
        try{jdbc.update("INSERT INTO public.bitacora_configuracion_sla(id_funcionario,configuracion_anterior,configuracion_nueva) VALUES (?,?::jsonb,?::jsonb)",actor,mapper.writeValueAsString(snapshot(before)),mapper.writeValueAsString(snapshot(after)));}
        catch(Exception ex){throw new IllegalStateException("No se pudo registrar la auditoría de configuración SLA.",ex);}
    }
    public List<Audit> audit(){
        return jdbc.query("""
                SELECT a.id_auditoria,a.id_funcionario,
                       concat_ws(' ',f.primer_nombre,f.segundo_nombre,f.primer_apellido,f.segundo_apellido) AS funcionario,
                       a.configuracion_anterior::text,a.configuracion_nueva::text,a.fecha_registro
                FROM public.bitacora_configuracion_sla a JOIN public.funcionario f USING(id_funcionario)
                ORDER BY a.fecha_registro DESC,a.id_auditoria DESC LIMIT 100
                """,(rs,n)->new Audit(rs.getLong(1),rs.getInt(2),rs.getString(3),read(rs.getString(4)),read(rs.getString(5)),instant(rs,6)));
    }
    public List<AlertCandidate> activeCandidates(){
        return jdbc.query("""
                SELECT t.id_ticket,t.codigo_ticket,t.asunto,t.estado_ticket::text,
                       COALESCE(t.prioridad_operativa::text,s.prioridad::text) AS prioridad,
                       COALESCE((SELECT MIN(m.fecha_recepcion)
                                 FROM public.ticket_conversacion_correo c
                                 JOIN public.ticket_mensaje m ON m.id_conversacion=c.id_conversacion
                                 WHERE c.id_ticket=t.id_ticket AND c.estado='ASOCIADA'
                                   AND m.direccion='ENTRANTE' AND m.fecha_recepcion IS NOT NULL),t.fecha_ingreso) AS assignment_started_at,
                       (SELECT MIN(h.fecha_asignacion)
                        FROM public.ticket_asignacion_historial h
                        JOIN public.bitacora_ticket b ON b.id_ticket=h.id_ticket AND b.id_bitacora=h.id_bitacora
                        WHERE h.id_ticket=t.id_ticket AND b.tipo_evento='Asignacion_Tecnico'::public.ticket_evento) AS primera_asignacion,
                       (SELECT MAX(b.fecha_registro) FROM public.bitacora_ticket b
                        WHERE b.id_ticket=t.id_ticket AND b.tipo_evento='Reapertura'::public.ticket_evento
                          AND b.estado_nuevo='En Progreso') AS ultima_reapertura,
                       (t.id_funcionario_ti_asignado IS NULL) AS sin_asignar
                FROM public.ticket_soporte t
                LEFT JOIN public.configuracion_sla s ON s.id_sla=t.id_sla
                WHERE t.estado_ticket IN ('Nuevo','En Progreso')
                ORDER BY t.fecha_ingreso,t.id_ticket
                """,(rs,n)->new AlertCandidate(rs.getLong("id_ticket"),rs.getString("codigo_ticket"),rs.getString("asunto"),
                rs.getString("estado_ticket"),rs.getString("prioridad"),instant(rs,"assignment_started_at"),
                instant(rs,"primera_asignacion"),instant(rs,"ultima_reapertura"),rs.getBoolean("sin_asignar")));
    }
    private static Map<String,Object> snapshot(Configuration value){
        Map<String,Object> snapshot=new LinkedHashMap<>();snapshot.put("horasMaximasAsignacion",value.horasMaximasAsignacion());
        snapshot.put("porcentajeAlertaPreventiva",value.porcentajeAlertaPreventiva());snapshot.put("horasMaximasResolucion",value.horasMaximasResolucion());
        snapshot.put("fechaActualizacion",value.fechaActualizacion()==null?null:value.fechaActualizacion().toString());return snapshot;
    }
    private Configuration read(String json){
        try{
            JsonNode node=mapper.readTree(json);JsonNode hours=node.path("horasMaximasResolucion");Map<String,Integer> values=new LinkedHashMap<>();
            hours.properties().forEach(entry->values.put(entry.getKey(),entry.getValue().asInt()));
            String updated=node.path("fechaActualizacion").asString(null);
            return new Configuration(node.path("horasMaximasAsignacion").asInt(),node.path("porcentajeAlertaPreventiva").asInt(),
                    Map.copyOf(values),updated==null?null:java.time.Instant.parse(updated));
        }catch(Exception ex){throw new IllegalStateException("No se pudo leer la auditoría SLA.",ex);}
    }
    private static java.time.Instant instant(ResultSet rs,int index)throws SQLException{OffsetDateTime value=rs.getObject(index,OffsetDateTime.class);return value==null?null:value.toInstant();}
    private static java.time.Instant instant(ResultSet rs,String name)throws SQLException{OffsetDateTime value=rs.getObject(name,OffsetDateTime.class);return value==null?null:value.toInstant();}
    private record ConfigurationRow(int assignmentHours,int warningPercent,java.time.Instant updatedAt){}
    public record AlertCandidate(long id,String code,String subject,String state,String priority,java.time.Instant assignmentStartedAt,
            java.time.Instant firstAssignmentAt,java.time.Instant lastReopenedAt,boolean unassigned){}
}
