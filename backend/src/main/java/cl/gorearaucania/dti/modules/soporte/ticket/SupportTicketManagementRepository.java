package cl.gorearaucania.dti.modules.soporte.ticket;

import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketDtos.*;
import cl.gorearaucania.dti.common.persistence.JpaQueryExecutor.NativeRow;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import cl.gorearaucania.dti.common.persistence.JpaQueryExecutor;
import org.springframework.stereotype.Repository;

@Repository
public class SupportTicketManagementRepository {
    private final JpaQueryExecutor jpa;
    public SupportTicketManagementRepository(JpaQueryExecutor jpa) { this.jpa = jpa; }

    public List<Category> categories() {
        return jpa.query("SELECT id_categoria,nombre_categoria FROM public.categoria_soporte WHERE activo=true ORDER BY nombre_categoria",
                (rs,n)->new Category(rs.getInt(1),rs.getString(2)));
    }
    public List<Priority> priorities() {
        return jpa.query("SELECT unnest(enum_range(NULL::public.sla_prioridad))::text",
                (rs,n)->new Priority(rs.getString(1)));
    }
    public List<Technician> technicians() {
        return jpa.query("""
                SELECT id_funcionario,concat_ws(' ',primer_nombre,segundo_nombre,primer_apellido,segundo_apellido),
                       correo_institucional,rol_sistema::text
                FROM public.funcionario WHERE estado_operativo='Activo'::public.funcionario_estado_operativo
                  AND id_unidad_org=10 AND rol_sistema::text IN ('PersonalDTI','JefeDTI')
                ORDER BY primer_apellido,primer_nombre,id_funcionario
                """,(rs,n)->new Technician(rs.getInt(1),rs.getString(2),rs.getString(3),rs.getString(4)));
    }
    public Optional<Ticket> lockTicket(long id) {
        return jpa.query("""
                SELECT t.id_ticket,t.codigo_ticket,t.estado_ticket::text,t.id_categoria,c.nombre_categoria,
                       t.id_funcionario_ti_asignado,concat_ws(' ',f.primer_nombre,f.segundo_nombre,f.primer_apellido,f.segundo_apellido) tecnico,
                       t.id_sla,COALESCE(t.prioridad_operativa::text,s.prioridad::text) AS prioridad,t.modo_comunicacion,t.email_remitente,t.asunto,t.solucion_aplicada,
                       COALESCE(normal_channel.gmail_thread_id,t.id_hilo_correo) thread_id
                FROM public.ticket_soporte t
                LEFT JOIN public.categoria_soporte c ON c.id_categoria=t.id_categoria
                LEFT JOIN public.funcionario f ON f.id_funcionario=t.id_funcionario_ti_asignado
                LEFT JOIN public.configuracion_sla s ON s.id_sla=t.id_sla
                LEFT JOIN public.ticket_canal_comunicacion normal_channel ON normal_channel.id_ticket=t.id_ticket AND normal_channel.canal='NORMAL'
                WHERE t.id_ticket=? FOR UPDATE OF t
                """,(rs,n)->ticket(rs),id).stream().findFirst();
    }
    private static Ticket ticket(NativeRow rs)  {
        return new Ticket(rs.getLong("id_ticket"),rs.getString("codigo_ticket"),rs.getString("estado_ticket"),
                nullableInt(rs,"id_categoria"),rs.getString("nombre_categoria"),nullableInt(rs,"id_funcionario_ti_asignado"),
                rs.getString("tecnico"),nullableInt(rs,"id_sla"),rs.getString("prioridad"),rs.getString("modo_comunicacion"),
                rs.getString("email_remitente"),rs.getString("asunto"),rs.getString("solucion_aplicada"),rs.getString("thread_id"));
    }
    private static Integer nullableInt(NativeRow rs,String name)  { int value=rs.getInt(name);return rs.wasNull()?null:value; }
    public boolean categoryActive(int id) { return Boolean.TRUE.equals(jpa.queryForObject("SELECT EXISTS(SELECT 1 FROM public.categoria_soporte WHERE id_categoria=? AND activo=true)",Boolean.class,id)); }
    public boolean priorityExists(String value) { return Boolean.TRUE.equals(jpa.queryForObject("SELECT ? IN (SELECT unnest(enum_range(NULL::public.sla_prioridad))::text)",Boolean.class,value)); }
    public Optional<Technician> technician(int id) {
        return jpa.query("""
                SELECT id_funcionario,concat_ws(' ',primer_nombre,segundo_nombre,primer_apellido,segundo_apellido),correo_institucional,rol_sistema::text
                FROM public.funcionario WHERE id_funcionario=? AND estado_operativo='Activo'::public.funcionario_estado_operativo
                  AND id_unidad_org=10 AND rol_sistema::text IN ('PersonalDTI','JefeDTI')
                """,(rs,n)->new Technician(rs.getInt(1),rs.getString(2),rs.getString(3),rs.getString(4)),id).stream().findFirst();
    }
    /** Returns the technician currently recorded on a ticket even if their operational status changed. */
    public Optional<Technician> assignedTechnician(int id) {
        return jpa.query("""
                SELECT id_funcionario,concat_ws(' ',primer_nombre,segundo_nombre,primer_apellido,segundo_apellido),correo_institucional,rol_sistema::text
                FROM public.funcionario WHERE id_funcionario=?
                """,(rs,n)->new Technician(rs.getInt(1),rs.getString(2),rs.getString(3),rs.getString(4)),id).stream().findFirst();
    }
    public void updateCategory(long id,Integer category) { jpa.update("UPDATE public.ticket_soporte SET id_categoria=?,fecha_ultima_actualizacion=NOW() WHERE id_ticket=?",category,id); }
    public void updatePriority(long id,String priority) { jpa.update("""
            UPDATE public.ticket_soporte SET prioridad_operativa=CAST(? AS public.sla_prioridad),
              id_sla=(SELECT id_sla FROM public.configuracion_sla WHERE prioridad=CAST(? AS public.sla_prioridad)),
              fecha_ultima_actualizacion=NOW() WHERE id_ticket=?
            """,priority,priority,id); }
    public void updateAssignment(long id,Integer technician,String mode,boolean start) {
        jpa.update("""
                UPDATE public.ticket_soporte SET id_funcionario_ti_asignado=?,modo_comunicacion=?,
                  estado_ticket=CASE WHEN ? THEN 'En Progreso'::public.ticket_estado ELSE estado_ticket END,
                  fecha_asignacion=CASE WHEN ? THEN COALESCE(fecha_asignacion,NOW()) ELSE fecha_asignacion END,
                  fecha_ultima_actualizacion=NOW() WHERE id_ticket=?
                """,technician,mode,start,start,id);
    }
    public void updateCommunicationMode(long id,String mode) {
        jpa.update("UPDATE public.ticket_soporte SET modo_comunicacion=?,fecha_ultima_actualizacion=NOW() WHERE id_ticket=?",mode,id);
    }
    public void updateState(long id,String state,String solution) {
        jpa.update("""
                UPDATE public.ticket_soporte SET estado_ticket=CAST(? AS public.ticket_estado),
                  solucion_aplicada=CASE WHEN ?='Resuelto' THEN ? ELSE solucion_aplicada END,
                  fecha_resolucion=CASE WHEN ?='Resuelto' THEN NOW() WHEN ?='En Progreso' THEN NULL ELSE fecha_resolucion END,
                  fecha_ultima_actualizacion=NOW() WHERE id_ticket=?
                """,state,state,solution,state,state,id);
    }
    public void audit(long ticketId,int actor,String event,String oldValue,String newValue,String comment) {
        audit(ticketId,actor,event,oldValue,newValue,comment,null,null);
    }
    public void audit(long ticketId,int actor,String event,String oldValue,String newValue,String comment,String mode,String publicDetail) {
        audit(ticketId,actor,event,oldValue,newValue,comment,mode,publicDetail,null);
    }
    public void audit(long ticketId,int actor,String event,String oldValue,String newValue,String comment,String mode,String publicDetail,String responsible) {
        jpa.update("""
                INSERT INTO public.bitacora_ticket(id_ticket,id_funcionario_ti_registro,tipo_evento,estado_anterior,estado_nuevo,nota_comentario,modo_comunicacion,detalle_publico,responsable_publico)
                VALUES (?, ?, CAST(? AS public.ticket_evento), ?, ?, ?, ?, ?, ?)
                """,ticketId,actor,event,oldValue,newValue,comment,mode,publicDetail,responsible);
    }
    public void auditAssignment(long ticketId,int actor,String event,String oldValue,String newValue,String comment,String mode,int technicianId) {
        jpa.update("""
                WITH inserted AS (
                    INSERT INTO public.bitacora_ticket(id_ticket,id_funcionario_ti_registro,tipo_evento,estado_anterior,
                        estado_nuevo,nota_comentario,modo_comunicacion)
                    VALUES (?, ?, CAST(? AS public.ticket_evento), ?, ?, ?, ?)
                    RETURNING id_ticket,id_bitacora,fecha_registro
                )
                INSERT INTO public.ticket_asignacion_historial(id_ticket,id_bitacora,id_funcionario_tecnico,fecha_asignacion)
                SELECT id_ticket,id_bitacora,?,fecha_registro FROM inserted
                """,ticketId,actor,event,oldValue,newValue,comment,mode,technicianId);
    }
    public void auditResolution(long ticketId,int actor,String oldState,String newState,String comment,String mode,
            String solution,Integer responsibleId,String responsibleName) {
        jpa.update("""
                INSERT INTO public.bitacora_ticket(id_ticket,id_funcionario_ti_registro,tipo_evento,estado_anterior,
                    estado_nuevo,nota_comentario,modo_comunicacion,detalle_publico,responsable_publico,
                    id_funcionario_responsable,fecha_asignacion_responsable)
                SELECT ?, ?, 'Resolucion'::public.ticket_evento, ?, ?, ?, ?, ?, ?, ?,
                       CASE
                         WHEN EXISTS (SELECT 1 FROM public.ticket_asignacion_historial h WHERE h.id_ticket=t.id_ticket)
                           THEN (SELECT h.fecha_asignacion FROM public.ticket_asignacion_historial h
                                 WHERE h.id_ticket=t.id_ticket ORDER BY h.fecha_asignacion DESC,h.id_bitacora DESC LIMIT 1)
                         WHEN NOT EXISTS (SELECT 1 FROM public.bitacora_ticket b WHERE b.id_ticket=t.id_ticket
                                          AND b.tipo_evento='Reasignacion_Tecnico'::public.ticket_evento)
                           THEN t.fecha_asignacion
                         ELSE NULL
                       END
                FROM public.ticket_soporte t WHERE t.id_ticket=?
                """,ticketId,actor,oldState,newState,comment,mode,solution,responsibleName,responsibleId,ticketId);
    }
    public ChannelEnsure ensureNormalChannel(long ticketId,String threadId) {
        ChannelEnsure existing=findChannel(ticketId,"NORMAL");
        if(existing!=null)return existing;
        if(threadId==null||threadId.isBlank()) {
            jpa.update("INSERT INTO public.ticket_canal_comunicacion(id_ticket,canal,estado,ultimo_error) VALUES (?,'NORMAL','FALLIDO','No hay hilo Gmail original disponible.') ON CONFLICT(id_ticket,canal) DO NOTHING",ticketId);
            return findChannel(ticketId,"NORMAL");
        }
        jpa.update("INSERT INTO public.ticket_canal_comunicacion(id_ticket,canal,gmail_thread_id,estado) VALUES (?,'NORMAL',?,'CREANDO') ON CONFLICT(id_ticket,canal) DO NOTHING",ticketId,threadId);
        ChannelEnsure channel=findChannel(ticketId,"NORMAL");
        if(!threadId.equals(channel.gmailThreadId()))return channel;
        jpa.update("INSERT INTO public.ticket_conversacion_correo(gmail_thread_id,id_ticket,estado) VALUES (?,?,'ASOCIADA') ON CONFLICT(gmail_thread_id) DO NOTHING",threadId,ticketId);
        List<Long> conversation=jpa.query("SELECT id_conversacion FROM public.ticket_conversacion_correo WHERE gmail_thread_id=? AND (id_ticket=? OR id_ticket IS NULL) AND (id_canal IS NULL OR id_canal=?)",(rs,n)->rs.getLong(1),threadId,ticketId,channel.id());
        if(conversation.isEmpty()) {
            jpa.update("UPDATE public.ticket_canal_comunicacion SET estado='FALLIDO',ultimo_error='El hilo original ya está asociado a otro ticket; requiere revisión.',fecha_actualizacion=NOW() WHERE id_canal=?",channel.id());
            return findChannel(ticketId,"NORMAL");
        }
        long conversationId=conversation.getFirst();
        jpa.update("UPDATE public.ticket_conversacion_correo SET id_ticket=?,estado='ASOCIADA',id_canal=? WHERE id_conversacion=? AND (id_ticket IS NULL OR id_ticket=?)",ticketId,channel.id(),conversationId,ticketId);
        jpa.update("UPDATE public.ticket_canal_comunicacion SET id_conversacion=?,estado='ACTIVO',ultimo_error=NULL,fecha_actualizacion=NOW() WHERE id_canal=?",conversationId,channel.id());
        return findChannel(ticketId,"NORMAL");
    }
    public ChannelEnsure ensureInternalChannel(long ticketId) {
        int inserted=jpa.update("INSERT INTO public.ticket_canal_comunicacion(id_ticket,canal,estado) VALUES (?,'INTERNO','CREANDO') ON CONFLICT(id_ticket,canal) DO NOTHING",ticketId);
        ChannelEnsure current=findChannel(ticketId,"INTERNO");
        return new ChannelEnsure(current.id(),current.ticketId(),current.channel(),current.gmailThreadId(),current.conversationId(),current.status(),current.lastError(),inserted==1);
    }
    public ChannelEnsure findChannel(long ticketId,String channel) {
        return jpa.query("SELECT id_canal,id_ticket,canal,gmail_thread_id,id_conversacion,estado,ultimo_error FROM public.ticket_canal_comunicacion WHERE id_ticket=? AND canal=?",
                (rs,n)->new ChannelEnsure(rs.getLong(1),rs.getLong(2),rs.getString(3),rs.getString(4),nullableLong(rs,5),rs.getString(6),rs.getString(7),false),ticketId,channel).stream().findFirst().orElse(null);
    }
    public List<CommunicationChannel> communicationChannels(long ticketId) {
        return jpa.query("SELECT id_canal,canal,gmail_thread_id,estado,ultimo_error,fecha_actualizacion FROM public.ticket_canal_comunicacion WHERE id_ticket=? ORDER BY CASE canal WHEN 'NORMAL' THEN 0 ELSE 1 END",
                (rs,n)->new CommunicationChannel(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),instant(rs,6)),ticketId);
    }
    public List<GmailChannelMessage> channelMessages(long ticketId,String channel,int page,int size) {
        return jpa.query("""
                SELECT m.id_mensaje,m.gmail_message_id,COALESCE(m.remitente_original,m.remitente_exterior),m.destinatarios_to,m.destinatarios_cc,
                       m.asunto,m.cuerpo,m.fecha_envio_original,m.direccion
                FROM public.ticket_mensaje m JOIN public.ticket_conversacion_correo c USING(id_conversacion)
                JOIN public.ticket_canal_comunicacion ch ON ch.id_canal=c.id_canal
                WHERE ch.id_ticket=? AND ch.canal=? AND m.estado='PROCESADO'
                ORDER BY COALESCE(m.fecha_envio_original,m.fecha_recepcion) NULLS LAST,m.id_mensaje
                LIMIT ? OFFSET ?
                """,(rs,n)->new GmailChannelMessage(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),rs.getString(6),rs.getString(7),instant(rs,8),rs.getString(9)),ticketId,channel,size,page*size);
    }
    public GmailChannelMessage originalIncomingMessage(long ticketId) {
        return jpa.query("""
                SELECT m.id_mensaje,m.gmail_message_id,COALESCE(m.remitente_original,m.remitente_exterior),
                       m.destinatarios_to,m.destinatarios_cc,m.asunto,m.cuerpo,m.fecha_envio_original,m.direccion
                FROM public.ticket_mensaje m
                JOIN public.ticket_conversacion_correo c USING(id_conversacion)
                WHERE c.id_ticket=? AND c.estado='ASOCIADA' AND m.direccion='ENTRANTE' AND m.estado='PROCESADO'
                ORDER BY COALESCE(m.fecha_envio_original,m.fecha_recepcion,m.fecha_captura),m.id_mensaje
                LIMIT 1
                """,(rs,n)->new GmailChannelMessage(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),
                rs.getString(5),rs.getString(6),rs.getString(7),instant(rs,8),rs.getString(9)),ticketId)
                .stream().findFirst().orElse(null);
    }
    public int channelMessageCount(long ticketId,String channel) {
        return jpa.queryForObject("SELECT count(*) FROM public.ticket_mensaje m JOIN public.ticket_conversacion_correo c USING(id_conversacion) JOIN public.ticket_canal_comunicacion ch ON ch.id_canal=c.id_canal WHERE ch.id_ticket=? AND ch.canal=? AND m.estado='PROCESADO'",Integer.class,ticketId,channel);
    }
    private static final String TIMELINE_CTE = """
            WITH timeline AS (
              SELECT 'M:'||m.id_mensaje::text AS item_id,
                     COALESCE(m.fecha_envio_original,m.fecha_recepcion) AS occurred_at,
                     'MENSAJE'::text AS kind,
                     COALESCE(NULLIF(m.remitente_original,''),NULLIF(m.remitente_exterior,''),
                              CASE WHEN m.direccion='SALIENTE' THEN 'Mesa de Soporte' END,'Remitente desconocido') AS actor,
                     concat_ws(E'\\n',NULLIF(n.evento,''),NULLIF(m.asunto,''),NULLIF(m.cuerpo,'')) AS description,
                     COALESCE(ch.canal,'SIN_CANAL_HISTORICO') AS channel,
                     m.direccion AS direction,
                     n.estado AS notification_status,
                     1 AS source_order,m.id_mensaje AS source_id
              FROM public.ticket_mensaje m
              JOIN public.ticket_conversacion_correo c USING(id_conversacion)
              LEFT JOIN public.ticket_canal_comunicacion ch ON ch.id_canal=c.id_canal
              LEFT JOIN public.ticket_notificacion_outbox n ON n.gmail_message_id=m.gmail_message_id
                  AND n.id_ticket=?
              WHERE c.id_ticket=? AND m.estado='PROCESADO'
              UNION ALL
              SELECT 'A:'||b.id_bitacora::text,b.fecha_registro,'AUDITORIA',
                     COALESCE(NULLIF(concat_ws(' ',f.primer_nombre,f.segundo_nombre,f.primer_apellido,f.segundo_apellido),''),'Sistema'),
                     concat_ws(E'\\n',b.tipo_evento::text,
                       CASE WHEN b.estado_anterior IS NOT NULL OR b.estado_nuevo IS NOT NULL
                            THEN COALESCE(b.estado_anterior,'—')||' → '||COALESCE(b.estado_nuevo,'—') END,
                       NULLIF(b.nota_comentario,'')),
                     COALESCE(b.modo_comunicacion,'SIN_CANAL_HISTORICO'),NULL,
                     CASE WHEN h.estado_evento IS NOT NULL THEN CASE WHEN h.estado_evento='VINCULADO' THEN n.estado ELSE h.estado_evento END
                          WHEN b.modo_comunicacion='INTERNO' AND b.tipo_evento IN ('Asignacion_Tecnico','Reasignacion_Tecnico','Resolucion') THEN 'PENDIENTE'
                          ELSE NULL END,2,b.id_bitacora
              FROM public.bitacora_ticket b LEFT JOIN public.funcionario f ON f.id_funcionario=b.id_funcionario_ti_registro
              LEFT JOIN public.ticket_notificacion_historica_evento h ON h.id_bitacora=b.id_bitacora
              LEFT JOIN public.ticket_notificacion_outbox n ON n.id_ticket=h.id_ticket AND n.id_notificacion=h.id_notificacion
              WHERE b.id_ticket=?
              UNION ALL
              SELECT 'N:'||n.id_notificacion::text,COALESCE(n.fecha_envio,n.fecha_creacion),'NOTIFICACION',
                     'Mesa de Soporte',concat_ws(E'\\n',n.evento,n.asunto,
                       'Para: '||n.destinatario,CASE WHEN n.copia IS NOT NULL THEN 'CC: '||n.copia END,n.cuerpo),
                     COALESCE(ch.canal,'SIN_CANAL_HISTORICO'),NULL,n.estado,3,n.id_notificacion
              FROM public.ticket_notificacion_outbox n LEFT JOIN public.ticket_canal_comunicacion ch ON ch.id_canal=n.id_canal
              WHERE n.id_ticket=? AND NOT EXISTS (
                SELECT 1 FROM public.ticket_mensaje m JOIN public.ticket_conversacion_correo c USING(id_conversacion)
                WHERE m.gmail_message_id=n.gmail_message_id AND c.id_ticket=n.id_ticket AND n.gmail_message_id IS NOT NULL
              )
            )
            """;
    public long timelineCount(long ticketId) {
        return jpa.queryForObject(TIMELINE_CTE+"SELECT count(*) FROM timeline",Long.class,ticketId,ticketId,ticketId,ticketId);
    }
    public List<TimelineItem> timeline(long ticketId,int page,int size) {
        return jpa.query(TIMELINE_CTE+"""
                SELECT item_id,occurred_at,kind,actor,description,channel,direction,notification_status
                FROM timeline ORDER BY occurred_at NULLS LAST,source_order,source_id
                LIMIT ? OFFSET ?
                """,(rs,n)->new TimelineItem(rs.getString(1),instant(rs,2),rs.getString(3),rs.getString(4),
                rs.getString(5),rs.getString(6),rs.getString(7),rs.getString(8)),ticketId,ticketId,ticketId,ticketId,size,page*size);
    }
    public String originalRequestExcerpt(long ticketId,int maxCharacters) {
        return jpa.query("""
                SELECT m.cuerpo FROM public.ticket_mensaje m
                JOIN public.ticket_conversacion_correo c USING(id_conversacion)
                JOIN public.ticket_canal_comunicacion ch ON ch.id_canal=c.id_canal
                WHERE ch.id_ticket=? AND ch.canal='NORMAL' AND m.direccion='ENTRANTE' AND m.estado='PROCESADO'
                ORDER BY COALESCE(m.fecha_envio_original,m.fecha_recepcion,m.fecha_captura),m.id_mensaje LIMIT 1
                """,(rs,n)->rs.getString(1),ticketId).stream().findFirst()
                .map(body->{String clean=body==null?"":body.trim();if(clean.length()<=maxCharacters)return clean;return clean.substring(0,maxCharacters).trim()+"\n[Extracto truncado; el correo original se conserva en el canal externo.]";})
                .orElse("");
    }
    public long enqueue(long ticketId,String event,String key,String to,String cc,String subject,String body,String threadId,Long channelId) {
        return enqueue(ticketId,event,key,to,cc,subject,body,threadId,channelId,"PENDIENTE");
    }
    public long enqueue(long ticketId,String event,String key,String to,String cc,String subject,String body,String threadId,Long channelId,String initialStatus) {
        String messageId="<"+UUID.randomUUID()+"@support.gorearaucania.cl>";
        jpa.update("""
                INSERT INTO public.ticket_notificacion_outbox(id_ticket,id_canal,clave_idempotencia,evento,destinatario,copia,asunto,cuerpo,gmail_thread_id,message_id,estado)
                VALUES (?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT(clave_idempotencia) DO NOTHING
                """,ticketId,channelId,key,event,to,cc,subject,body,threadId,messageId,initialStatus);
        return jpa.queryForObject("SELECT id_notificacion FROM public.ticket_notificacion_outbox WHERE clave_idempotencia=?",Long.class,key);
    }
    public long notificationIdByKey(String key) { return jpa.queryForObject("SELECT id_notificacion FROM public.ticket_notificacion_outbox WHERE clave_idempotencia=?",Long.class,key); }
    public long enqueue(long ticketId,String event,String key,String to,String cc,String subject,String body,String threadId) {
        return enqueue(ticketId,event,key,to,cc,subject,body,threadId,null);
    }
    public List<HistoricalFact> lockEligibleHistoricalEvents(long ticketId,List<Long> ids) {
        if(ids.isEmpty())return List.of();
        String marks=String.join(",",java.util.Collections.nCopies(ids.size(),"?"));
        Object[] args=new Object[ids.size()+1];args[0]=ticketId;for(int i=0;i<ids.size();i++)args[i+1]=ids.get(i);
        String sql="""
                SELECT b.id_bitacora,b.tipo_evento::text,
                       COALESCE(NULLIF(trim(concat_ws(' ',f.primer_nombre,f.segundo_nombre,f.primer_apellido,f.segundo_apellido)),''),'Sistema'),
                       b.estado_anterior,b.estado_nuevo,b.fecha_registro,b.detalle_publico,b.modo_comunicacion,b.responsable_publico
                FROM public.bitacora_ticket b LEFT JOIN public.funcionario f ON f.id_funcionario=b.id_funcionario_ti_registro
                LEFT JOIN public.ticket_notificacion_historica_evento h ON h.id_bitacora=b.id_bitacora
                WHERE b.id_ticket=? AND b.id_bitacora IN (%s) AND b.modo_comunicacion='INTERNO'
                  AND b.tipo_evento IN ('Asignacion_Tecnico'::public.ticket_evento,'Reasignacion_Tecnico'::public.ticket_evento,'Resolucion'::public.ticket_evento)
                  AND (h.id_bitacora IS NULL OR h.estado_evento='VINCULADO')
                  AND NOT EXISTS (SELECT 1 FROM public.ticket_notificacion_historica_evento later_h
                    JOIN public.bitacora_ticket later_b ON later_b.id_bitacora=later_h.id_bitacora AND later_b.id_ticket=later_h.id_ticket
                    JOIN public.ticket_notificacion_outbox later_n ON later_n.id_notificacion=later_h.id_notificacion AND later_n.id_ticket=later_h.id_ticket
                    WHERE later_b.id_ticket=b.id_ticket AND later_h.estado_evento='VINCULADO' AND later_n.estado='ENVIADA'
                      AND (later_b.fecha_registro>b.fecha_registro OR (later_b.fecha_registro=b.fecha_registro AND later_b.id_bitacora>b.id_bitacora)))
                ORDER BY b.fecha_registro,b.id_bitacora FOR UPDATE OF b
                """.formatted(marks);
        return jpa.query(sql,(rs,n)->new HistoricalFact(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),instant(rs,6),rs.getString(7),rs.getString(8),rs.getString(9)),args);
    }
    public List<HistoricalEvent> historicalEvents(long ticketId) {
        return jpa.query("""
                SELECT b.id_bitacora,b.tipo_evento::text,
                       COALESCE(NULLIF(trim(concat_ws(' ',f.primer_nombre,f.segundo_nombre,f.primer_apellido,f.segundo_apellido)),''),'Sistema'),
                       b.estado_anterior,b.estado_nuevo,b.fecha_registro,b.detalle_publico,b.responsable_publico,
                       n.id_notificacion,n.estado,COALESCE(n.intentos,0),n.siguiente_intento_en,n.ultimo_error,n.fecha_envio,
                       CASE WHEN h.estado_evento IS NOT NULL THEN h.estado_evento
                         WHEN EXISTS (SELECT 1 FROM public.ticket_notificacion_historica_evento later_h
                           JOIN public.bitacora_ticket later_b ON later_b.id_bitacora=later_h.id_bitacora AND later_b.id_ticket=later_h.id_ticket
                           JOIN public.ticket_notificacion_outbox later_n ON later_n.id_notificacion=later_h.id_notificacion AND later_n.id_ticket=later_h.id_ticket
                           WHERE later_b.id_ticket=b.id_ticket AND later_h.estado_evento='VINCULADO' AND later_n.estado='ENVIADA'
                             AND (later_b.fecha_registro>b.fecha_registro OR (later_b.fecha_registro=b.fecha_registro AND later_b.id_bitacora>b.id_bitacora)))
                         THEN 'SUPERADO' ELSE 'PENDIENTE' END
                FROM public.bitacora_ticket b
                LEFT JOIN public.funcionario f ON f.id_funcionario=b.id_funcionario_ti_registro
                LEFT JOIN public.ticket_notificacion_historica_evento h ON h.id_bitacora=b.id_bitacora
                LEFT JOIN public.ticket_notificacion_outbox n ON n.id_notificacion=h.id_notificacion
                WHERE b.id_ticket=? AND b.modo_comunicacion='INTERNO'
                  AND b.tipo_evento IN ('Asignacion_Tecnico'::public.ticket_evento,'Reasignacion_Tecnico'::public.ticket_evento,'Resolucion'::public.ticket_evento)
                  AND (h.id_bitacora IS NULL OR h.estado_evento='SUPERADO' OR n.estado<>'ENVIADA')
                ORDER BY b.fecha_registro,b.id_bitacora
                """,(rs,n)->new HistoricalEvent(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),instant(rs,6),rs.getString(7),rs.getString(8),nullableLong(rs,9),rs.getString(10),rs.getInt(11),instant(rs,12),rs.getString(13),instant(rs,14),rs.getString(15)),ticketId);
    }
    public List<HistoricalFact> pendingHistoricalEvents(long ticketId) {
        return jpa.query("""
                SELECT b.id_bitacora,b.tipo_evento::text,
                       COALESCE(NULLIF(trim(concat_ws(' ',f.primer_nombre,f.segundo_nombre,f.primer_apellido,f.segundo_apellido)),''),'Sistema'),
                       b.estado_anterior,b.estado_nuevo,b.fecha_registro,b.detalle_publico,b.modo_comunicacion,b.responsable_publico
                FROM public.bitacora_ticket b LEFT JOIN public.funcionario f ON f.id_funcionario=b.id_funcionario_ti_registro
                LEFT JOIN public.ticket_notificacion_historica_evento h ON h.id_bitacora=b.id_bitacora
                WHERE b.id_ticket=? AND b.modo_comunicacion='INTERNO'
                  AND b.tipo_evento IN ('Asignacion_Tecnico'::public.ticket_evento,'Reasignacion_Tecnico'::public.ticket_evento,'Resolucion'::public.ticket_evento)
                  AND h.id_bitacora IS NULL
                ORDER BY b.fecha_registro,b.id_bitacora FOR UPDATE OF b
                """,(rs,n)->new HistoricalFact(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),instant(rs,6),rs.getString(7),rs.getString(8),rs.getString(9)),ticketId);
    }
    public int supersedeChronologicallyIneligibleEvents(long ticketId,Integer actor) {
        return jpa.update("""
                INSERT INTO public.ticket_notificacion_historica_evento(id_ticket,id_bitacora,id_notificacion,id_funcionario_informa,estado_evento)
                SELECT b.id_ticket,b.id_bitacora,reported.id_notificacion,?, 'SUPERADO'
                FROM public.bitacora_ticket b
                LEFT JOIN public.ticket_notificacion_historica_evento h ON h.id_bitacora=b.id_bitacora
                JOIN LATERAL (
                    SELECT later_h.id_notificacion
                    FROM public.ticket_notificacion_historica_evento later_h
                    JOIN public.bitacora_ticket later_b ON later_b.id_bitacora=later_h.id_bitacora AND later_b.id_ticket=later_h.id_ticket
                    JOIN public.ticket_notificacion_outbox later_n ON later_n.id_notificacion=later_h.id_notificacion AND later_n.id_ticket=later_h.id_ticket
                    WHERE later_b.id_ticket=b.id_ticket AND later_h.estado_evento='VINCULADO' AND later_n.estado='ENVIADA'
                      AND (later_b.fecha_registro>b.fecha_registro OR (later_b.fecha_registro=b.fecha_registro AND later_b.id_bitacora>b.id_bitacora))
                    ORDER BY later_b.fecha_registro,later_b.id_bitacora LIMIT 1
                ) reported ON TRUE
                WHERE b.id_ticket=? AND h.id_bitacora IS NULL AND b.modo_comunicacion='INTERNO'
                  AND b.tipo_evento IN ('Asignacion_Tecnico'::public.ticket_evento,'Reasignacion_Tecnico'::public.ticket_evento,'Resolucion'::public.ticket_evento)
                ON CONFLICT(id_bitacora) DO NOTHING
                """,actor,ticketId);
    }
    public List<HistoricalFact> pendingHistoricalEventsBefore(long ticketId,HistoricalFact upperBound,List<Long> selectedIds) {
        if(upperBound==null)return List.of();
        String marks=String.join(",",java.util.Collections.nCopies(selectedIds.size(),"?"));
        OffsetDateTime upper=OffsetDateTime.ofInstant(upperBound.occurredAt(),java.time.ZoneOffset.UTC);
        List<Object> args=new ArrayList<>();args.add(ticketId);args.add(upper);args.add(upper);args.add(upperBound.id());args.addAll(selectedIds);
        return jpa.query("""
                SELECT b.id_bitacora,b.tipo_evento::text,
                       COALESCE(NULLIF(trim(concat_ws(' ',f.primer_nombre,f.segundo_nombre,f.primer_apellido,f.segundo_apellido)),''),'Sistema'),
                       b.estado_anterior,b.estado_nuevo,b.fecha_registro,b.detalle_publico,b.modo_comunicacion,b.responsable_publico
                FROM public.bitacora_ticket b LEFT JOIN public.funcionario f ON f.id_funcionario=b.id_funcionario_ti_registro
                LEFT JOIN public.ticket_notificacion_historica_evento h ON h.id_bitacora=b.id_bitacora
                WHERE b.id_ticket=? AND b.modo_comunicacion='INTERNO'
                  AND b.tipo_evento IN ('Asignacion_Tecnico'::public.ticket_evento,'Reasignacion_Tecnico'::public.ticket_evento,'Resolucion'::public.ticket_evento)
                  AND h.id_bitacora IS NULL AND (b.fecha_registro<? OR (b.fecha_registro=? AND b.id_bitacora<?))
                  AND b.id_bitacora NOT IN (%s)
                ORDER BY b.fecha_registro,b.id_bitacora FOR UPDATE OF b
                """.formatted(marks),(rs,n)->new HistoricalFact(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),instant(rs,6),rs.getString(7),rs.getString(8),rs.getString(9)),args.toArray());
    }
    public boolean hasReportedHistoricalEventAfter(long ticketId,HistoricalFact fact) {
        return Boolean.TRUE.equals(jpa.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM public.ticket_notificacion_historica_evento h
                  JOIN public.bitacora_ticket b ON b.id_bitacora=h.id_bitacora AND b.id_ticket=h.id_ticket
                  JOIN public.ticket_notificacion_outbox n ON n.id_notificacion=h.id_notificacion AND n.id_ticket=h.id_ticket
                  WHERE h.id_ticket=? AND h.estado_evento='VINCULADO' AND n.estado='ENVIADA'
                    AND (b.fecha_registro>? OR (b.fecha_registro=? AND b.id_bitacora>?)))
                """,Boolean.class,ticketId,OffsetDateTime.ofInstant(fact.occurredAt(),java.time.ZoneOffset.UTC),OffsetDateTime.ofInstant(fact.occurredAt(),java.time.ZoneOffset.UTC),fact.id()));
    }
    public Map<Long,Long> historicalNotificationIds(List<Long> eventIds) {
        if(eventIds.isEmpty())return Map.of();String marks=String.join(",",java.util.Collections.nCopies(eventIds.size(),"?"));
        List<Map.Entry<Long,Long>> entries = jpa.query("SELECT id_bitacora,id_notificacion FROM public.ticket_notificacion_historica_evento WHERE id_bitacora IN ("+marks+") ORDER BY id_bitacora",
                (rsMap,rowNum)->Map.entry(rsMap.getLong(1),rsMap.getLong(2)),eventIds.toArray());
        return entries.stream().collect(java.util.stream.Collectors.toMap(Map.Entry::getKey,Map.Entry::getValue));
    }
    public int linkedHistoricalEventCount(long notificationId) {
        return jpa.queryForObject("SELECT count(*) FROM public.ticket_notificacion_historica_evento WHERE id_notificacion=?",Integer.class,notificationId);
    }
    public void linkHistoricalEvents(long ticketId,List<Long> eventIds,long notificationId,int actor) {
        linkHistoricalEvents(ticketId,eventIds,notificationId,actor,"VINCULADO");
    }
    public void linkHistoricalEvents(long ticketId,List<Long> eventIds,long notificationId,int actor,String status) {
        String sql = "INSERT INTO public.ticket_notificacion_historica_evento(id_ticket,id_bitacora,id_notificacion,id_funcionario_informa,estado_evento) VALUES (?,?,?,?,?)";
        for (Long eventId : eventIds) jpa.update(sql, ticketId, eventId, notificationId, actor, status);
    }
    public void reserveHistoricalEvents(long ticketId,List<Long> eventIds,long notificationId,int actor) {
        linkHistoricalEvents(ticketId,eventIds,notificationId,actor,"RESERVADO");
    }
    public void supersedeHistoricalEvents(long ticketId,List<Long> eventIds,long notificationId,int actor) {
        linkHistoricalEvents(ticketId,eventIds,notificationId,actor,"SUPERADO");
    }
    public List<HistoricalFact> reservedHistoricalEvents(long ticketId,long notificationId) {
        return jpa.query("""
                SELECT b.id_bitacora,b.tipo_evento::text,
                       COALESCE(NULLIF(trim(concat_ws(' ',f.primer_nombre,f.segundo_nombre,f.primer_apellido,f.segundo_apellido)),''),'Sistema'),
                       b.estado_anterior,b.estado_nuevo,b.fecha_registro,b.detalle_publico,b.modo_comunicacion,b.responsable_publico
                FROM public.ticket_notificacion_historica_evento h
                JOIN public.bitacora_ticket b ON b.id_bitacora=h.id_bitacora AND b.id_ticket=h.id_ticket
                LEFT JOIN public.funcionario f ON f.id_funcionario=b.id_funcionario_ti_registro
                WHERE h.id_ticket=? AND h.id_notificacion=? AND h.estado_evento='RESERVADO'
                ORDER BY b.fecha_registro,b.id_bitacora FOR UPDATE OF b
                """,(rs,n)->new HistoricalFact(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),instant(rs,6),rs.getString(7),rs.getString(8),rs.getString(9)),ticketId,notificationId);
    }
    public DecisionNotification lockHistoricalDecision(long ticketId,long notificationId) {
        return jpa.query("SELECT estado,cuerpo FROM public.ticket_notificacion_outbox WHERE id_ticket=? AND id_notificacion=? AND estado='ESPERA_DECISION' AND id_canal IS NOT NULL FOR UPDATE",
                (rs,n)->new DecisionNotification(rs.getString(1),rs.getString(2)),ticketId,notificationId).stream().findFirst().orElse(null);
    }
    public boolean resolveHistoricalDecision(long ticketId,long notificationId,int actor,boolean includeEarlier,String body) {
        return jpa.update("""
                UPDATE public.ticket_notificacion_outbox
                SET estado='PENDIENTE',cuerpo=CASE WHEN ? THEN ? ELSE cuerpo END,
                    decision_historica_resuelta_por=?,decision_historica_resuelta_en=NOW(),decision_historica_incluye=?,
                    siguiente_intento_en=NOW(),fecha_actualizacion=NOW(),ultimo_error=NULL
                WHERE id_ticket=? AND id_notificacion=? AND estado='ESPERA_DECISION'
                """,includeEarlier,body,actor,includeEarlier,ticketId,notificationId)==1;
    }
    public void resolveReservedHistoricalEvents(long ticketId,long notificationId,int actor,boolean includeEarlier) {
        List<Long> includedIds=includeEarlier?reservedHistoricalEvents(ticketId,notificationId).stream().map(HistoricalFact::id).toList():List.of();
        resolveReservedHistoricalEvents(ticketId,notificationId,actor,includedIds);
    }
    public void resolveReservedHistoricalEvents(long ticketId,long notificationId,int actor,List<Long> includedEventIds) {
        String stateExpression="'SUPERADO'";
        List<Object> params=new ArrayList<>();
        if(!includedEventIds.isEmpty()) {
            String placeholders=String.join(",",java.util.Collections.nCopies(includedEventIds.size(),"?"));
            stateExpression="CASE WHEN id_bitacora IN ("+placeholders+") THEN 'VINCULADO' ELSE 'SUPERADO' END";
            params.addAll(includedEventIds);
        }
        params.add(actor);params.add(ticketId);params.add(notificationId);
        jpa.update("UPDATE public.ticket_notificacion_historica_evento SET estado_evento="+stateExpression+
                ",id_funcionario_informa=? WHERE id_ticket=? AND id_notificacion=? AND estado_evento='RESERVADO'",params.toArray());
    }
    public OutboxStatus historicalNotification(long ticketId,long notificationId) {
        return jpa.query("""
                SELECT n.id_notificacion,n.estado,n.intentos,n.siguiente_intento_en,n.ultimo_error,n.fecha_envio,
                       (SELECT count(*) FROM public.ticket_notificacion_historica_evento h WHERE h.id_notificacion=n.id_notificacion)
                FROM public.ticket_notificacion_outbox n WHERE n.id_ticket=? AND n.id_notificacion=? AND n.evento='INFORMACION_HISTORICA'
                  AND EXISTS (SELECT 1 FROM public.ticket_notificacion_historica_evento h JOIN public.bitacora_ticket b USING(id_bitacora)
                              WHERE h.id_notificacion=n.id_notificacion AND b.id_ticket=n.id_ticket)
                """,(rs,n)->new OutboxStatus(rs.getLong(1),rs.getString(2),rs.getInt(3),instant(rs,4),rs.getString(5),instant(rs,6),rs.getInt(7)),ticketId,notificationId)
                .stream().findFirst().orElseThrow(()->new org.springframework.dao.EmptyResultDataAccessException(1));
    }
    public boolean retryFailedHistoricalNotification(long ticketId,long notificationId,int actor) {
        int updated=jpa.update("""
                UPDATE public.ticket_notificacion_outbox n SET estado='PENDIENTE',siguiente_intento_en=NOW(),ultimo_error=NULL,
                    fecha_actualizacion=NOW(),lease_owner=NULL,lease_until=NULL
                WHERE n.id_ticket=? AND n.id_notificacion=? AND n.evento='INFORMACION_HISTORICA' AND n.estado='FALLIDA'
                  AND EXISTS (SELECT 1 FROM public.ticket_notificacion_historica_evento h JOIN public.bitacora_ticket b USING(id_bitacora)
                              WHERE h.id_notificacion=n.id_notificacion AND b.id_ticket=?)
                """,ticketId,notificationId,ticketId);
        if(updated==1)jpa.update("UPDATE public.ticket_notificacion_historica_evento SET id_funcionario_reintento=?,fecha_reintento_manual=NOW() WHERE id_notificacion=?",actor,notificationId);
        return updated==1;
    }
    public List<Audit> audit(long id) {
        return jpa.query("""
                SELECT b.id_bitacora,b.tipo_evento::text,COALESCE(concat_ws(' ',f.primer_nombre,f.segundo_nombre,f.primer_apellido,f.segundo_apellido),'Sistema'),
                       b.estado_anterior,b.estado_nuevo,b.nota_comentario,b.fecha_registro
                FROM public.bitacora_ticket b LEFT JOIN public.funcionario f ON f.id_funcionario=b.id_funcionario_ti_registro
                WHERE b.id_ticket=? ORDER BY b.fecha_registro,b.id_bitacora
                """,(rs,n)->new Audit(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),rs.getString(6),instant(rs,7)),id);
    }
    public List<Notification> notifications(long id) {
        return jpa.query("""
                SELECT n.id_notificacion,n.evento,n.destinatario,n.copia,ch.canal,n.estado,n.intentos,n.ultimo_error,n.fecha_creacion,n.fecha_envio
                FROM public.ticket_notificacion_outbox n LEFT JOIN public.ticket_canal_comunicacion ch ON ch.id_canal=n.id_canal
                WHERE n.id_ticket=? ORDER BY n.fecha_creacion DESC,n.id_notificacion DESC
                """,(rs,n)->new Notification(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),rs.getString(6),rs.getInt(7),rs.getString(8),instant(rs,9),instant(rs,10)),id);
    }
    private static Long nullableLong(NativeRow rs,int column)  {long value=rs.getLong(column);return rs.wasNull()?null:value;}
    public List<OutboxItem> claim(String owner) {
        return jpa.query("""
                WITH candidate AS (
                  SELECT id_notificacion FROM public.ticket_notificacion_outbox
                  WHERE ((estado IN ('PENDIENTE','FALLIDA') AND siguiente_intento_en<=NOW()) OR (estado='PROCESANDO' AND lease_until<NOW()))
                  ORDER BY id_notificacion LIMIT 1 FOR UPDATE SKIP LOCKED
                )
                UPDATE public.ticket_notificacion_outbox n SET estado='PROCESANDO',lease_owner=?,lease_until=NOW()+INTERVAL '10 minutes',
                    intentos=n.intentos+1,fecha_actualizacion=NOW()
                FROM candidate c WHERE n.id_notificacion=c.id_notificacion
                RETURNING n.id_notificacion,n.id_ticket,n.destinatario,n.copia,n.asunto,n.cuerpo,n.gmail_thread_id,n.message_id,n.intentos
                """,(rs,n)->new OutboxItem(rs.getLong(1),rs.getLong(2),rs.getString(3),rs.getString(4),rs.getString(5),rs.getString(6),rs.getString(7),rs.getString(8),rs.getInt(9)),owner);
    }
    public List<DispatchItem> claimNext(String owner) {
        return jpa.query("""
                WITH candidate AS (
                  SELECT n.id_notificacion FROM public.ticket_notificacion_outbox n
                  LEFT JOIN public.ticket_canal_comunicacion ch ON ch.id_canal=n.id_canal
                  WHERE ((n.estado IN ('PENDIENTE','FALLIDA') AND n.siguiente_intento_en<=NOW())
                         OR (n.estado='PROCESANDO' AND n.lease_until<NOW()))
                    AND (n.id_canal IS NULL OR n.evento='INICIALIZACION_INTERNA' OR ch.estado='ACTIVO')
                    AND (n.id_canal IS NULL OR NOT EXISTS (
                         SELECT 1 FROM public.ticket_notificacion_outbox earlier
                         WHERE earlier.id_canal=n.id_canal AND earlier.id_notificacion<n.id_notificacion
                           AND earlier.estado<>'ENVIADA'))
                  ORDER BY n.id_notificacion LIMIT 1 FOR UPDATE OF n SKIP LOCKED
                )
                UPDATE public.ticket_notificacion_outbox n SET estado='PROCESANDO',lease_owner=?,lease_until=NOW()+INTERVAL '10 minutes',
                    intentos=n.intentos+1,fecha_actualizacion=NOW()
                FROM candidate c LEFT JOIN public.ticket_canal_comunicacion ch ON ch.id_canal=(SELECT id_canal FROM public.ticket_notificacion_outbox WHERE id_notificacion=c.id_notificacion)
                WHERE n.id_notificacion=c.id_notificacion
                RETURNING n.id_notificacion,n.id_ticket,n.id_canal,n.evento,n.destinatario,n.copia,n.asunto,n.cuerpo,
                          COALESCE(n.gmail_thread_id,ch.gmail_thread_id),n.message_id,n.gmail_message_id,n.intentos
                """,(rs,n)->new DispatchItem(rs.getLong(1),rs.getLong(2),nullableLong(rs,3),rs.getString(4),rs.getString(5),rs.getString(6),rs.getString(7),rs.getString(8),rs.getString(9),rs.getString(10),rs.getString(11),rs.getInt(12)),owner);
    }
    public void sent(DispatchItem item,String owner,String gmailMessageId,String gmailThreadId,String mailbox) {
        Long channelId=item.channelId();
        boolean bootstrap="INICIALIZACION_INTERNA".equals(item.event());
        if(channelId!=null&&(bootstrap||gmailThreadId!=null)) {
            if(gmailThreadId==null||gmailThreadId.isBlank())throw new IllegalStateException("Gmail no devolvió gmail_thread_id para el mensaje enviado.");
            if(!bootstrap&&(item.threadId()==null||!item.threadId().equals(gmailThreadId)))
                throw new IllegalStateException("Gmail devolvió un hilo distinto del canal asignado; se requiere revisión antes de asociar el mensaje.");
            long conversationId=ensureSentConversation(item.ticketId(),channelId,gmailThreadId);
            if(bootstrap)jpa.update("UPDATE public.ticket_canal_comunicacion SET gmail_thread_id=?,id_conversacion=?,estado='ACTIVO',ultimo_error=NULL,fecha_actualizacion=NOW() WHERE id_canal=?",gmailThreadId,conversationId,channelId);
            jpa.update("UPDATE public.ticket_notificacion_outbox SET gmail_thread_id=? WHERE id_notificacion=? AND lease_owner=?",gmailThreadId,item.id(),owner);
            jpa.update("""
                    INSERT INTO public.ticket_mensaje(gmail_message_id,id_conversacion,remitente_exterior,destinatarios_to,destinatarios_cc,
                        asunto,cuerpo,fecha_envio_original,direccion,estado)
                    VALUES (?,?,?,?,?,?,?,NOW(),'SALIENTE','PROCESADO') ON CONFLICT(gmail_message_id) DO NOTHING
                    """,gmailMessageId,conversationId,mailbox,item.to(),item.cc(),item.subject(),item.body());
        }
        int updated=jpa.update("UPDATE public.ticket_notificacion_outbox SET estado='ENVIADA',gmail_message_id=?,gmail_thread_id=COALESCE(?,gmail_thread_id),fecha_envio=NOW(),fecha_actualizacion=NOW(),lease_owner=NULL,lease_until=NULL,ultimo_error=NULL WHERE id_notificacion=? AND estado='PROCESANDO' AND lease_owner=?",
                gmailMessageId,gmailThreadId,item.id(),owner);
        if(updated==1)supersedeChronologicallyIneligibleEvents(item.ticketId(),null);
    }
    private long ensureSentConversation(long ticketId,long channelId,String threadId) {
        List<Long> existing=jpa.query("SELECT id_conversacion FROM public.ticket_conversacion_correo WHERE gmail_thread_id=? AND (id_ticket IS NULL OR id_ticket=?) AND (id_canal IS NULL OR id_canal=?)",(rs,n)->rs.getLong(1),threadId,ticketId,channelId);
        long conversationId;
        if(existing.isEmpty()) {
            jpa.update("INSERT INTO public.ticket_conversacion_correo(gmail_thread_id,id_ticket,id_canal,estado) VALUES (?,?,?,'ASOCIADA') ON CONFLICT(gmail_thread_id) DO NOTHING",threadId,ticketId,channelId);
            existing=jpa.query("SELECT id_conversacion FROM public.ticket_conversacion_correo WHERE gmail_thread_id=? AND (id_ticket IS NULL OR id_ticket=?) AND (id_canal IS NULL OR id_canal=?)",(rs,n)->rs.getLong(1),threadId,ticketId,channelId);
        }
        if(existing.isEmpty())throw new IllegalStateException("El hilo Gmail ya está asociado a otro ticket; se requiere revisión.");
        conversationId=existing.getFirst();
        jpa.update("UPDATE public.ticket_conversacion_correo SET id_ticket=?,id_canal=?,estado='ASOCIADA' WHERE id_conversacion=? AND (id_ticket IS NULL OR id_ticket=?) AND (id_canal IS NULL OR id_canal=?)",ticketId,channelId,conversationId,ticketId,channelId);
        return conversationId;
    }
    public void uncertain(long id,String owner,String reason) {
        jpa.update("UPDATE public.ticket_notificacion_outbox SET estado='RESULTADO_INCIERTO',ultimo_error=?,fecha_actualizacion=NOW(),lease_owner=NULL,lease_until=NULL WHERE id_notificacion=? AND estado='PROCESANDO' AND lease_owner=?",safe(reason),id,owner);
    }
    public void restoreClaimAfterFound(long id,String owner) {
        jpa.update("UPDATE public.ticket_notificacion_outbox SET estado='PENDIENTE',lease_owner=?,lease_until=NOW()+INTERVAL '10 minutes' WHERE id_notificacion=? AND estado='PROCESANDO' AND lease_owner=?",owner,id,owner);
    }
    public void recoverUncertainAsFailed(long id) {
        jpa.update("UPDATE public.ticket_notificacion_outbox SET estado='FALLIDA',siguiente_intento_en=NOW(),ultimo_error='Gmail no encuentra el Message-ID; requiere confirmación para reintentar.',fecha_actualizacion=NOW() WHERE id_notificacion=? AND estado='RESULTADO_INCIERTO'",id);
    }
    public OutboxRecovery recoveryItem(long ticketId,String channel) {
        return jpa.query("SELECT n.id_notificacion,n.message_id,n.estado,n.id_canal FROM public.ticket_notificacion_outbox n JOIN public.ticket_canal_comunicacion c ON c.id_canal=n.id_canal WHERE n.id_ticket=? AND c.canal=? AND n.evento='INICIALIZACION_INTERNA' ORDER BY n.id_notificacion LIMIT 1",
                (rs,n)->new OutboxRecovery(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getLong(4)),ticketId,channel).stream().findFirst().orElse(null);
    }
    public DispatchItem claimOutboxRecovery(long ticketId,long notificationId,String owner) {
        return jpa.query("""
                UPDATE public.ticket_notificacion_outbox n SET estado='PROCESANDO',lease_owner=?,lease_until=NOW()+INTERVAL '10 minutes',fecha_actualizacion=NOW()
                WHERE n.id_notificacion=(SELECT id_notificacion FROM public.ticket_notificacion_outbox
                    WHERE id_ticket=? AND id_notificacion=? AND estado IN ('RESULTADO_INCIERTO','FALLIDA')
                    ORDER BY id_notificacion LIMIT 1 FOR UPDATE SKIP LOCKED)
                RETURNING n.id_notificacion,n.id_ticket,n.id_canal,n.evento,n.destinatario,n.copia,n.asunto,n.cuerpo,n.gmail_thread_id,n.message_id,n.gmail_message_id,n.intentos
                """,(rs,n)->new DispatchItem(rs.getLong(1),rs.getLong(2),nullableLong(rs,3),rs.getString(4),rs.getString(5),rs.getString(6),rs.getString(7),rs.getString(8),rs.getString(9),rs.getString(10),rs.getString(11),rs.getInt(12)),owner,ticketId,notificationId).stream().findFirst().orElse(null);
    }
    public boolean sent(long id,String owner) { return jpa.update("UPDATE public.ticket_notificacion_outbox SET estado='ENVIADA',fecha_envio=NOW(),fecha_actualizacion=NOW(),lease_owner=NULL,lease_until=NULL,ultimo_error=NULL WHERE id_notificacion=? AND estado='PROCESANDO' AND lease_owner=?",id,owner)==1; }
    public void failed(long id,String owner,String error,int retryDelay) {
        jpa.update("UPDATE public.ticket_notificacion_outbox SET estado='FALLIDA',ultimo_error=?,siguiente_intento_en=NOW()+(? * INTERVAL '1 second'),fecha_actualizacion=NOW(),lease_owner=NULL,lease_until=NULL WHERE id_notificacion=? AND estado='PROCESANDO' AND lease_owner=?",
                safe(error),Math.max(30,retryDelay),id,owner);
    }
    public void failed(DispatchItem item,String owner,String error,int retryDelay) {
        failed(item.id(),owner,error,retryDelay);
        if("INICIALIZACION_INTERNA".equals(item.event())&&item.channelId()!=null)
            jpa.update("UPDATE public.ticket_canal_comunicacion SET estado='FALLIDO',ultimo_error=?,fecha_actualizacion=NOW() WHERE id_canal=? AND estado<>'ACTIVO'",safe(error),item.channelId());
    }
    public void channelCreating(long channelId) {
        jpa.update("UPDATE public.ticket_canal_comunicacion SET estado='CREANDO',ultimo_error=NULL,fecha_actualizacion=NOW() WHERE id_canal=? AND estado<>'ACTIVO'",channelId);
    }
    public void uncertain(DispatchItem item,String owner,String reason) {
        uncertain(item.id(),owner,reason);
        if(item.channelId()!=null&&"INICIALIZACION_INTERNA".equals(item.event()))
            jpa.update("UPDATE public.ticket_canal_comunicacion SET estado='CREANDO',ultimo_error=?,fecha_actualizacion=NOW() WHERE id_canal=? AND estado<>'ACTIVO'",safe(reason),item.channelId());
    }
    private static String safe(String value) { if(value==null)return "Error de envío";String s=value.replaceAll("[\\r\\n\\t]"," ");return s.substring(0,Math.min(480,s.length())); }
    private static java.time.Instant instant(NativeRow rs,int i)  { OffsetDateTime d=rs.getObject(i,OffsetDateTime.class);return d==null?null:d.toInstant(); }
    public record Ticket(long id,String code,String state,Integer categoryId,String category,Integer technicianId,String technician,Integer slaId,String priority,String mode,String sender,String subject,String solution,String threadId) {}
    public record OutboxItem(long id,long ticketId,String to,String cc,String subject,String body,String threadId,String messageId,int attempts) {}
    public record DispatchItem(long id,long ticketId,Long channelId,String event,String to,String cc,String subject,String body,String threadId,String messageId,String gmailMessageId,int attempts) {}
    public record ChannelEnsure(long id,long ticketId,String channel,String gmailThreadId,Long conversationId,String status,String lastError,boolean created) {}
    public record OutboxRecovery(long id,String messageId,String status,long channelId) {}
    public record DecisionNotification(String status,String body) {}
    public record HistoricalFact(long id,String event,String actor,String oldValue,String newValue,java.time.Instant occurredAt,String publicDetail,String mode,String technicalOwner) {
        public HistoricalFact(long id,String event,String actor,String oldValue,String newValue,java.time.Instant occurredAt,String publicDetail,String mode){this(id,event,actor,oldValue,newValue,occurredAt,publicDetail,mode,null);}
    }
    public record OutboxStatus(long id,String status,int attempts,java.time.Instant nextAttemptAt,String lastError,java.time.Instant sentAt,int eventCount) {}
}
