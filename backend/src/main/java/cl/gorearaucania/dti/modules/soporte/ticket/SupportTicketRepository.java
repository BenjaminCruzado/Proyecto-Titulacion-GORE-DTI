package cl.gorearaucania.dti.modules.soporte.ticket;

import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketDtos.*;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class SupportTicketRepository {
    private static final Pattern MONTHLY_CODE=Pattern.compile("^TK([0-9]{4})([0-9]{2,})$");
    private final JdbcTemplate jdbc;
    public SupportTicketRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public long ensureConversation(String threadId) {
        ChannelLink known=jdbc.query("SELECT id_ticket,id_canal FROM public.ticket_canal_comunicacion WHERE gmail_thread_id=?",
                (rs,n)->new ChannelLink(rs.getLong(1),rs.getLong(2)),threadId).stream().findFirst().orElse(null);
        jdbc.update("""
                INSERT INTO public.ticket_conversacion_correo(gmail_thread_id,id_ticket,id_canal,estado)
                SELECT ?,ch.id_ticket,ch.id_canal,CASE WHEN ch.id_canal IS NULL THEN 'PENDIENTE' ELSE 'ASOCIADA' END
                FROM (SELECT 1) seed
                LEFT JOIN public.ticket_canal_comunicacion ch ON ch.gmail_thread_id=?
                ON CONFLICT (gmail_thread_id) DO NOTHING
                """,threadId,threadId);
        if(known!=null) {
            int linked=jdbc.update("""
                    UPDATE public.ticket_conversacion_correo SET id_ticket=?,id_canal=?,estado='ASOCIADA',motivo_revision=NULL,fecha_actualizacion=NOW()
                    WHERE gmail_thread_id=? AND (id_ticket IS NULL OR id_ticket=?) AND (id_canal IS NULL OR id_canal=?)
                    """,known.ticketId(),known.channelId(),threadId,known.ticketId(),known.channelId());
            if(linked==0)jdbc.update("""
                    UPDATE public.ticket_conversacion_correo SET estado='REVISION_MANUAL',motivo_revision='El hilo coincide con un canal, pero la conversación existente tiene otra asociación.',fecha_actualizacion=NOW()
                    WHERE gmail_thread_id=?
                    """,threadId);
        }
        return jdbc.queryForObject("SELECT id_conversacion FROM public.ticket_conversacion_correo WHERE gmail_thread_id=?",Long.class,threadId);
    }

    public boolean capture(long conversationId, String messageId, String outerSender, String originalSender,
            String to, String cc, String subject, Instant receivedAt, Instant sentAt, String body) {
        return jdbc.update("""
                INSERT INTO public.ticket_mensaje(gmail_message_id,id_conversacion,remitente_exterior,
                    remitente_original,destinatarios_to,destinatarios_cc,asunto,cuerpo,fecha_recepcion,fecha_envio_original)
                VALUES (?,?,?,?,?,?,?,?,?,?) ON CONFLICT (gmail_message_id) DO NOTHING
                """, messageId, conversationId, outerSender, originalSender,to,cc,subject == null ? "" : subject,
                body == null ? "" : body, toUtc(receivedAt), toUtc(sentAt)) == 1;
    }

    public boolean capture(long conversationId, String messageId, String outerSender, String originalSender,
            String to, String cc, String subject, Instant receivedAt, String body) {
        return capture(conversationId,messageId,outerSender,originalSender,to,cc,subject,receivedAt,null,body);
    }

    public List<ClaimedMessage> claimOne(String owner, int leaseSeconds) {
        return jdbc.query("""
                WITH candidate AS (
                    SELECT m.id_mensaje
                    FROM public.ticket_mensaje m
                    WHERE ((m.estado IN ('PENDIENTE','FALLIDO') AND
                              (m.siguiente_intento_en IS NULL OR m.siguiente_intento_en<=NOW()))
                           OR (m.estado='PROCESANDO' AND m.lease_until<=NOW()))
                      AND NOT EXISTS (
                          SELECT 1 FROM public.ticket_mensaje earlier
                          WHERE earlier.id_conversacion=m.id_conversacion
                            AND (COALESCE(earlier.fecha_recepcion,earlier.fecha_captura),earlier.gmail_message_id)
                                < (COALESCE(m.fecha_recepcion,m.fecha_captura),m.gmail_message_id)
                            AND earlier.estado NOT IN ('PROCESADO','IGNORADO','DESCARTADO','REVISION_MANUAL')
                      )
                    ORDER BY COALESCE(m.fecha_recepcion,m.fecha_captura),m.gmail_message_id
                    LIMIT 1 FOR UPDATE OF m SKIP LOCKED
                )
                UPDATE public.ticket_mensaje m SET estado='PROCESANDO',lease_owner=?,
                    lease_until=NOW()+(? * INTERVAL '1 second'),intentos=m.intentos+1,
                    fecha_actualizacion=NOW()
                FROM candidate c JOIN public.ticket_conversacion_correo conv
                    ON conv.id_conversacion=(SELECT id_conversacion FROM public.ticket_mensaje WHERE id_mensaje=c.id_mensaje)
                WHERE m.id_mensaje=c.id_mensaje
                RETURNING m.id_mensaje,m.gmail_message_id,m.id_conversacion,conv.gmail_thread_id,
                    m.remitente_exterior,m.remitente_original,m.destinatarios_to,m.destinatarios_cc,m.asunto,m.cuerpo,m.fecha_recepcion,m.fecha_envio_original,m.lease_owner,m.intentos,m.crear_ticket_confirmado
                """, (rs,n) -> claimed(rs), owner, Math.max(30, leaseSeconds));
    }

    private static ClaimedMessage claimed(ResultSet rs) throws SQLException {
        OffsetDateTime received = rs.getObject("fecha_recepcion", OffsetDateTime.class);
        OffsetDateTime sent = rs.getObject("fecha_envio_original", OffsetDateTime.class);
        return new ClaimedMessage(rs.getLong("id_mensaje"),rs.getString("gmail_message_id"),rs.getLong("id_conversacion"),
                rs.getString("gmail_thread_id"),rs.getString("remitente_exterior"),rs.getString("remitente_original"),
                rs.getString("destinatarios_to"),rs.getString("destinatarios_cc"),rs.getString("asunto"),rs.getString("cuerpo"),received == null ? null : received.toInstant(),sent == null ? null : sent.toInstant(),rs.getString("lease_owner"),rs.getInt("intentos"),rs.getBoolean("crear_ticket_confirmado"));
    }

    public Optional<ConversationLock> lockConversation(long id) {
        return jdbc.query("SELECT c.id_conversacion,c.gmail_thread_id,c.id_ticket,c.estado,c.motivo_revision,c.id_canal,ch.canal FROM public.ticket_conversacion_correo c LEFT JOIN public.ticket_canal_comunicacion ch ON ch.id_canal=c.id_canal WHERE c.id_conversacion=? FOR UPDATE OF c",
                (rs,n)->{long ticket=rs.getLong(3);boolean isNull=rs.wasNull();long channel=rs.getLong(6);boolean channelNull=rs.wasNull();return new ConversationLock(rs.getLong(1),rs.getString(2),isNull?null:ticket,rs.getString(4),rs.getString(5),channelNull?null:channel,rs.getString(7));},id).stream().findFirst();
    }
    public boolean lockClaimedMessage(long id,String owner) {
        return Boolean.TRUE.equals(jdbc.query("SELECT estado='PROCESANDO' AND lease_owner=? AND lease_until>NOW() FROM public.ticket_mensaje WHERE id_mensaje=? FOR UPDATE",
                rs->rs.next()&&rs.getBoolean(1),owner,id));
    }
    public void markMessage(long id, String owner, String status, String reason) {
        jdbc.update("UPDATE public.ticket_mensaje SET estado=?,motivo_resultado=COALESCE(?,motivo_resultado),crear_ticket_confirmado=CASE WHEN ?='PROCESADO' THEN FALSE ELSE crear_ticket_confirmado END,lease_owner=NULL,lease_until=NULL,siguiente_intento_en=NULL,fecha_actualizacion=NOW() WHERE id_mensaje=? AND estado='PROCESANDO' AND lease_owner=?",
                status,reason,status,id,owner);
    }
    public void markConversation(long id, Long ticketId, String status, String reason) {
        jdbc.update("UPDATE public.ticket_conversacion_correo SET id_ticket=?,estado=?,motivo_revision=?,fecha_actualizacion=NOW() WHERE id_conversacion=?",
                ticketId,status,reason,id);
    }
    public void retry(long id, String owner, String reason, int delaySeconds) {
        jdbc.update("UPDATE public.ticket_mensaje SET estado='FALLIDO',motivo_resultado=COALESCE(motivo_resultado,?),lease_owner=NULL,lease_until=NULL,siguiente_intento_en=NOW()+(? * INTERVAL '1 second'),fecha_actualizacion=NOW() WHERE id_mensaje=? AND lease_owner=?",
                safeReason(reason),Math.max(15,delaySeconds),id,owner);
    }
    public Long findTicketId(String code, boolean lock) {
        List<Long> rows=jdbc.query("SELECT id_ticket FROM public.ticket_soporte WHERE codigo_ticket=?"+(lock?" FOR UPDATE":""),(rs,n)->rs.getLong(1),code);
        return rows.isEmpty()?null:rows.getFirst();
    }
    public List<String> existingCodes(List<String> codes) {
        if(codes.isEmpty()) return List.of();
        String placeholders=String.join(",",java.util.Collections.nCopies(codes.size(),"?"));
        return jdbc.query("SELECT codigo_ticket FROM public.ticket_soporte WHERE codigo_ticket IN ("+placeholders+") ORDER BY codigo_ticket",
                (rs,n)->rs.getString(1),codes.toArray());
    }
    public long nextTicketSequence(String period) {
        jdbc.update("INSERT INTO public.ticket_secuencia_mensual(periodo,ultimo_correlativo) VALUES (?,0) ON CONFLICT(periodo) DO NOTHING",period);
        long next=jdbc.queryForObject("SELECT ultimo_correlativo FROM public.ticket_secuencia_mensual WHERE periodo=? FOR UPDATE",Long.class,period)+1;
        jdbc.update("UPDATE public.ticket_secuencia_mensual SET ultimo_correlativo=?,fecha_actualizacion=NOW() WHERE periodo=?",next,period);
        return next;
    }
    public String nextTicketCode() {
        String period=YearMonth.now(ZoneId.of("America/Santiago")).format(DateTimeFormatter.ofPattern("yyMM",Locale.ROOT));
        long sequence=nextTicketSequence(period);
        return "TK"+period+String.format(Locale.ROOT,"%02d",sequence);
    }
    public long createTicket(String code,String sender,String subject,String threadId) {
        return createTicket(code,sender,subject,threadId,null);
    }
    public long createTicket(String code,String sender,String subject,String threadId,Integer requesterId) {
        return jdbc.queryForObject("""
                INSERT INTO public.ticket_soporte(codigo_ticket,email_remitente,id_funcionario_solicitante,asunto,historial_mensajes,
                    url_correo_original,id_hilo_correo,estado_ticket,fecha_ingreso,fecha_ultima_actualizacion)
                VALUES (?,?,?,?, '',?,?,'Nuevo',NOW(),NOW()) RETURNING id_ticket
                """,Long.class,code,sender == null || sender.isBlank()?"desconocido":sender,requesterId,
                subject == null || subject.isBlank()?"(Sin asunto)":subject,
                "https://mail.google.com/mail/u/0/#all/"+threadId,threadId);
    }
    public Integer findUniqueRequesterId(String normalizedEmail) {
        List<Integer> ids=jdbc.query("SELECT id_funcionario FROM public.funcionario WHERE lower(btrim(correo_institucional))=? ORDER BY id_funcionario LIMIT 2",
                (rs,n)->rs.getInt(1),normalizedEmail);
        return ids.size()==1?ids.getFirst():null;
    }
    public boolean categoryExists(int id) {return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM public.categoria_soporte WHERE id_categoria=?)",Boolean.class,id));}
    public boolean funcionarioExists(int id) {return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM public.funcionario WHERE id_funcionario=?)",Boolean.class,id));}
    public boolean priorityExists(String value) {return value!=null&&Boolean.TRUE.equals(jdbc.queryForObject("SELECT ? IN (SELECT unnest(enum_range(NULL::public.sla_prioridad))::text)",Boolean.class,value));}
    public RequesterAssociationCounts requesterAssociationCounts() {
        return jdbc.queryForObject("""
                WITH normalized_employees AS (
                    SELECT lower(btrim(correo_institucional)) email,count(*) matches,min(id_funcionario) id_funcionario
                    FROM public.funcionario GROUP BY lower(btrim(correo_institucional))
                ), candidates AS (
                    SELECT t.id_funcionario_solicitante,lower(btrim(t.email_remitente)) email,
                           COALESCE(e.matches,0) matches
                    FROM public.ticket_soporte t
                    LEFT JOIN normalized_employees e ON e.email=lower(btrim(t.email_remitente))
                    WHERE lower(btrim(t.email_remitente)) ~ '^[^@[:space:]]+@gorearaucania\\.cl$'
                )
                SELECT count(*),count(*) FILTER(WHERE id_funcionario_solicitante IS NULL AND matches=1),
                       count(*) FILTER(WHERE id_funcionario_solicitante IS NULL AND matches=0),
                       count(*) FILTER(WHERE id_funcionario_solicitante IS NULL AND matches>1),
                       count(*) FILTER(WHERE id_funcionario_solicitante IS NOT NULL)
                FROM candidates
                """,(rs,n)->new RequesterAssociationCounts(rs.getLong(1),rs.getLong(2),rs.getLong(3),rs.getLong(4),rs.getLong(5)));
    }
    public void insertInitialAudit(long ticketId) {
        jdbc.update("INSERT INTO public.bitacora_ticket(id_ticket,tipo_evento,estado_anterior,estado_nuevo,nota_comentario) VALUES (?,'Ingesta_Automatica',NULL,'Nuevo','Ticket creado desde correo Gmail.')",ticketId);
    }
    public void insertManualCreationAudit(long ticketId,int actor,String gmailMessageId) {
        jdbc.update("""
                INSERT INTO public.bitacora_ticket(id_ticket,id_funcionario_ti_registro,tipo_evento,estado_anterior,estado_nuevo,nota_comentario)
                VALUES (?,?,'Creacion_Manual',NULL,'Nuevo',?)
                """,ticketId,actor,"Ticket creado manualmente desde revisión de correo Gmail (Message ID="+safeReason(gmailMessageId)+").");
    }
    public void lockTicket(long id) { jdbc.query("SELECT id_ticket FROM public.ticket_soporte WHERE id_ticket=? FOR UPDATE",rs->null,id); }
    public String ticketState(long id) { return jdbc.queryForObject("SELECT estado_ticket::text FROM public.ticket_soporte WHERE id_ticket=?",String.class,id); }
    public void touchTicket(long id) { jdbc.update("UPDATE public.ticket_soporte SET fecha_ultima_actualizacion=NOW() WHERE id_ticket=?",id); }
    public void insertAdditionalAudit(long ticketId,String sender,String subject,String messageId) {
        jdbc.update("INSERT INTO public.bitacora_ticket(id_ticket,tipo_evento,nota_comentario) VALUES (?,'Registro_Correo_Adicional',?)",
                ticketId,"Correo Gmail adicional registrado: id="+messageId+"; remitente="+safeReason(sender)+"; asunto="+safeReason(subject));
    }
    public boolean reconcileLegacy(String messageId,String threadId,String ticketCode) {
        Long ticketId=ticketCode==null||ticketCode.isBlank()?null:findTicketId(ticketCode,false);
        List<String> knownThreads=jdbc.query("SELECT c.gmail_thread_id FROM public.ticket_mensaje m JOIN public.ticket_conversacion_correo c USING(id_conversacion) WHERE m.gmail_message_id=?",(rs,n)->rs.getString(1),messageId);
        if(!knownThreads.isEmpty()&&!knownThreads.getFirst().equals(threadId))
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,"Un Gmail Message ID del manifiesto ya está asociado a otro hilo.");
        List<Long> existingTicket=jdbc.query("SELECT id_ticket FROM public.ticket_conversacion_correo WHERE gmail_thread_id=?",(rs,n)->{long id=rs.getLong(1);return rs.wasNull()?null:id;},threadId);
        if(ticketId!=null&&!existingTicket.isEmpty()&&existingTicket.getFirst()!=null&&!existingTicket.getFirst().equals(ticketId))
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,"El manifiesto propone un ticket distinto al ya asociado al hilo.");
        Long conversationId=jdbc.queryForObject("""
                INSERT INTO public.ticket_conversacion_correo(gmail_thread_id,id_ticket,estado,motivo_revision)
                VALUES (?,?,?,?) ON CONFLICT(gmail_thread_id) DO UPDATE SET
                  id_ticket=COALESCE(public.ticket_conversacion_correo.id_ticket,EXCLUDED.id_ticket),
                  estado=CASE WHEN public.ticket_conversacion_correo.id_ticket IS NOT NULL OR EXCLUDED.id_ticket IS NOT NULL
                              THEN 'ASOCIADA' ELSE 'LEGACY_SUPPRESSED' END,
                  fecha_actualizacion=NOW()
                RETURNING id_conversacion
                """,Long.class,threadId,ticketId,ticketId==null?"LEGACY_SUPPRESSED":"ASOCIADA",
                ticketId==null?"Mensaje procesado por Apps Script; ticket histórico no importado.":null);
        int inserted=jdbc.update("""
                INSERT INTO public.ticket_mensaje(gmail_message_id,id_conversacion,asunto,cuerpo,estado,direccion,motivo_resultado)
                VALUES (?,?, '', '', 'IGNORADO','ENTRANTE','ID histórico conciliado desde Apps Script')
                ON CONFLICT(gmail_message_id) DO NOTHING
                """,messageId,conversationId);
        if(ticketCode!=null) {
            var matcher=MONTHLY_CODE.matcher(ticketCode);
            if(matcher.matches()&&Integer.parseInt(ticketCode.substring(4,6))>=1&&Integer.parseInt(ticketCode.substring(4,6))<=12) {
                long n=Long.parseLong(matcher.group(2));
                jdbc.update("INSERT INTO public.ticket_secuencia_mensual(periodo,ultimo_correlativo) VALUES (?,?) ON CONFLICT(periodo) DO UPDATE SET ultimo_correlativo=GREATEST(public.ticket_secuencia_mensual.ultimo_correlativo,EXCLUDED.ultimo_correlativo),fecha_actualizacion=NOW()",
                        matcher.group(1),n);
            }
        }
        return inserted==1;
    }
    public boolean messageExists(String messageId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM public.ticket_mensaje WHERE gmail_message_id=?)",Boolean.class,messageId));
    }
    /** Exact-ID correlation only: a Gmail thread or SENT label is not evidence that two messages are the same. */
    public boolean isKnownOutgoingMessage(String gmailMessageId,String rfcMessageId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(
                    SELECT 1 FROM public.ticket_mensaje
                    WHERE gmail_message_id=? AND direccion='SALIENTE'
                ) OR EXISTS(
                    SELECT 1 FROM public.ticket_notificacion_outbox
                    WHERE gmail_message_id=? OR message_id=?
                )
                """,Boolean.class,gmailMessageId,gmailMessageId,rfcMessageId));
    }
    public int countTickets() { return jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_soporte",Integer.class); }
    public String checkpoint() { return jdbc.query("SELECT history_id_checkpoint FROM public.support_gmail_oauth_credential WHERE id=1",rs->rs.next()?rs.getString(1):null); }
    public int listCount(String q,String state) {return listCount(new TicketListFilters(q,state,null,null,null,null,null));}
    public List<Summary> list(String q,String state,int page,int size) {return list(new TicketListFilters(q,state,null,null,null,null,null),page,size);}
    public int listCount(TicketListFilters filters) {
        Query query=ticketListQuery(filters);
        return jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_soporte t "+query.joins()+query.where(),Integer.class,query.args().toArray());
    }
    public List<Summary> list(TicketListFilters filters,int page,int size) {
        Query query=ticketListQuery(filters);
        return jdbc.query("""
                SELECT t.id_ticket,t.codigo_ticket,t.email_remitente,t.asunto,t.estado_ticket::text,
                    (SELECT m.fecha_envio_original FROM public.ticket_conversacion_correo c
                     JOIN public.ticket_mensaje m USING(id_conversacion)
                     WHERE c.id_ticket=t.id_ticket AND m.estado='PROCESADO' AND m.direccion='ENTRANTE'
                     ORDER BY COALESCE(m.fecha_recepcion,m.fecha_captura),m.gmail_message_id LIMIT 1),
                    cat.nombre_categoria,COALESCE(t.prioridad_operativa::text,s.prioridad::text),t.id_funcionario_ti_asignado,
                    concat_ws(' ',f.primer_nombre,f.segundo_nombre,f.primer_apellido,f.segundo_apellido),
                    sol.id_funcionario,concat_ws(' ',sol.primer_nombre,sol.segundo_nombre,sol.primer_apellido,sol.segundo_apellido),sol.rut,sol.correo_institucional,unidad_sol.nombre_unidad_org,unidad_sol.sigla,
                    t.modo_comunicacion,t.id_categoria,t.solucion_aplicada,t.fecha_resolucion,
                    (SELECT NULLIF(btrim(b.nota_comentario),'') FROM public.bitacora_ticket b
                     WHERE b.id_ticket=t.id_ticket AND b.nota_comentario IS NOT NULL
                       AND b.tipo_evento<>'Resolucion'::public.ticket_evento
                     ORDER BY b.fecha_registro DESC,b.id_bitacora DESC LIMIT 1) AS ultimo_comentario
                FROM public.ticket_soporte t
                """+query.joins()+"""
                LEFT JOIN public.categoria_soporte cat ON cat.id_categoria=t.id_categoria
                LEFT JOIN public.funcionario f ON f.id_funcionario=t.id_funcionario_ti_asignado
                LEFT JOIN public.funcionario sol ON sol.id_funcionario=t.id_funcionario_solicitante
                LEFT JOIN public.unidad_organizacional unidad_sol ON unidad_sol.id_unidad_org=sol.id_unidad_org
                """+query.where()+" ORDER BY t.fecha_ingreso DESC,t.id_ticket DESC LIMIT ? OFFSET ?",
                (rs,n)->{int assigned=rs.getInt(9);Integer assignedId=rs.wasNull()?null:assigned;int requester=rs.getInt(11);Integer requesterId=rs.wasNull()?null:requester;
                    RequesterFuncionario requesterDto=requesterId==null?null:new RequesterFuncionario(requesterId,rs.getString(12),rs.getString(13),rs.getString(14),rs.getString(15),rs.getString(16));
                    int category=rs.getInt(18);Integer categoryId=rs.wasNull()?null:category;
                    return new Summary(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),instant(rs,6),rs.getString(7),rs.getString(8),assignedId,rs.getString(10),requesterDto,rs.getString(17),categoryId,rs.getString(19),instant(rs,20),rs.getString(21));},
                append(query.args(),size,page*size).toArray());
    }
    public int requesterTicketCount(int requesterId) {return jdbc.queryForObject("SELECT count(*) FROM public.ticket_soporte WHERE id_funcionario_solicitante=?",Integer.class,requesterId);}
    public List<RequesterTicketSummary> requesterTickets(int requesterId,int page,int size) {
        return jdbc.query("""
                SELECT t.id_ticket,t.codigo_ticket,t.asunto,t.estado_ticket::text,c.nombre_categoria,
                       COALESCE(t.prioridad_operativa::text,s.prioridad::text),t.fecha_ingreso,
                       t.id_funcionario_ti_asignado,concat_ws(' ',tech.primer_nombre,tech.segundo_nombre,tech.primer_apellido,tech.segundo_apellido)
                FROM public.ticket_soporte t
                LEFT JOIN public.categoria_soporte c ON c.id_categoria=t.id_categoria
                LEFT JOIN public.configuracion_sla s ON s.id_sla=t.id_sla
                LEFT JOIN public.funcionario tech ON tech.id_funcionario=t.id_funcionario_ti_asignado
                WHERE t.id_funcionario_solicitante=?
                ORDER BY t.fecha_ingreso DESC,t.id_ticket DESC LIMIT ? OFFSET ?
                """,(rs,n)->{int tech=rs.getInt(8);Integer techId=rs.wasNull()?null:tech;return new RequesterTicketSummary(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),rs.getString(6),instant(rs,7),techId,rs.getString(9));},requesterId,size,page*size);
    }
    private Query ticketListQuery(TicketListFilters filters) {
        StringBuilder joins=new StringBuilder(" LEFT JOIN public.funcionario requester ON requester.id_funcionario=t.id_funcionario_solicitante ");
        StringBuilder where=new StringBuilder(" WHERE TRUE ");List<Object> args=new java.util.ArrayList<>();
        String q=filters.q()==null?"":filters.q().trim();
        if(!q.isEmpty()) {
            String pattern="%"+q.replace("!","!!").replace("%","!%").replace("_","!_")+"%";
            where.append(" AND (t.codigo_ticket ILIKE ? ESCAPE '!' OR t.asunto ILIKE ? ESCAPE '!' OR t.email_remitente ILIKE ? ESCAPE '!' OR concat_ws(' ',requester.primer_nombre,requester.segundo_nombre,requester.primer_apellido,requester.segundo_apellido) ILIKE ? ESCAPE '!' OR requester.rut ILIKE ? ESCAPE '!')");
            for(int i=0;i<5;i++)args.add(pattern);
        }
        if("Pendientes".equals(filters.estado()))where.append(" AND t.estado_ticket::text IN ('Nuevo','En Progreso')");
        else if("Resueltos".equals(filters.estado()))where.append(" AND t.estado_ticket::text IN ('Resuelto','Descartado')");
        else if(filters.estado()!=null&&!filters.estado().isBlank()){where.append(" AND t.estado_ticket::text=?");args.add(filters.estado());}
        if(filters.categoriaId()!=null){where.append(" AND t.id_categoria=?");args.add(filters.categoriaId());}
        if(filters.tecnicoId()!=null){where.append(" AND t.id_funcionario_ti_asignado=?");args.add(filters.tecnicoId());}
        if(filters.prioridad()!=null&&!filters.prioridad().isBlank()){where.append(" AND COALESCE(t.prioridad_operativa::text,s.prioridad::text)=?");args.add(filters.prioridad());joins.append(" LEFT JOIN public.configuracion_sla s ON s.id_sla=t.id_sla ");}
        if(filters.creadoDesde()!=null){where.append(" AND t.fecha_ingreso>=?");args.add(toUtc(filters.creadoDesde()));}
        if(filters.creadoHasta()!=null){where.append(" AND t.fecha_ingreso<?");args.add(toUtc(filters.creadoHasta()));}
        if(filters.alertTicketIds()!=null){if(filters.alertTicketIds().isEmpty())where.append(" AND FALSE");else{where.append(" AND t.id_ticket IN (").append(String.join(",",java.util.Collections.nCopies(filters.alertTicketIds().size(),"?"))).append(")");args.addAll(filters.alertTicketIds());}}
        if(filters.prioridad()==null||filters.prioridad().isBlank())joins.append(" LEFT JOIN public.configuracion_sla s ON s.id_sla=t.id_sla ");
        return new Query(joins.toString(),where.toString(),args);
    }
    private static List<Object> append(List<Object> args,Object... values){List<Object> result=new java.util.ArrayList<>(args);java.util.Collections.addAll(result,values);return result;}
    private record Query(String joins,String where,List<Object> args) {}
    public Optional<Detail> detail(long id) {
        List<Detail> rows=jdbc.query("""
                SELECT t.id_ticket,t.codigo_ticket,t.email_remitente,t.asunto,t.estado_ticket::text,
                    (SELECT m.fecha_envio_original FROM public.ticket_conversacion_correo c
                     JOIN public.ticket_mensaje m USING(id_conversacion)
                     WHERE c.id_ticket=t.id_ticket AND m.estado='PROCESADO' AND m.direccion='ENTRANTE'
                     ORDER BY COALESCE(m.fecha_recepcion,m.fecha_captura),m.gmail_message_id LIMIT 1),
                    t.fecha_ingreso,t.id_categoria,cat.nombre_categoria,t.id_funcionario_ti_asignado,
                    concat_ws(' ',f.primer_nombre,f.segundo_nombre,f.primer_apellido,f.segundo_apellido),COALESCE(t.prioridad_operativa::text,s.prioridad::text),
                    t.modo_comunicacion,t.solucion_aplicada
                FROM public.ticket_soporte t LEFT JOIN public.categoria_soporte cat ON cat.id_categoria=t.id_categoria
                LEFT JOIN public.funcionario f ON f.id_funcionario=t.id_funcionario_ti_asignado
                LEFT JOIN public.configuracion_sla s ON s.id_sla=t.id_sla WHERE t.id_ticket=?
                """,(rs,n)->{int category=rs.getInt(8);Integer categoryId=rs.wasNull()?null:category;int assigned=rs.getInt(10);Integer assignedId=rs.wasNull()?null:assigned;
                    return new Detail(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),instant(rs,6),instant(rs,7),List.of(),categoryId,rs.getString(9),assignedId,rs.getString(11),rs.getString(12),rs.getString(13),rs.getString(14));},id);
        if(rows.isEmpty())return Optional.empty(); Detail d=rows.getFirst();
        List<Conversation> conversations=jdbc.query("SELECT id_conversacion,gmail_thread_id,fecha_creacion FROM public.ticket_conversacion_correo WHERE id_ticket=? ORDER BY fecha_creacion,id_conversacion",
                (rs,n)->new Conversation(rs.getLong(1),rs.getString(2),instant(rs,3)),id);
        return Optional.of(new Detail(d.idTicket(),d.codigoTicket(),d.emailRemitente(),d.asunto(),d.estadoTicket(),d.fechaEnvioCorreo(),d.fechaCreacionTicket(),conversations,d.idCategoria(),d.categoria(),d.idFuncionarioTecnico(),d.tecnicoResponsable(),d.prioridad(),d.modoComunicacion(),d.solucion()));
    }
    public int messageCount(long id) { return jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_mensaje m JOIN public.ticket_conversacion_correo c USING(id_conversacion) WHERE c.id_ticket=? AND m.estado='PROCESADO'",Integer.class,id); }
    public List<Message> messages(long id,int page,int size) {
        return jdbc.query("""
                SELECT m.id_mensaje,m.gmail_message_id,m.remitente_exterior,m.remitente_original,m.asunto,m.cuerpo,m.fecha_envio_original,m.direccion
                FROM public.ticket_mensaje m JOIN public.ticket_conversacion_correo c USING(id_conversacion)
                WHERE c.id_ticket=? AND m.estado='PROCESADO'
                ORDER BY m.fecha_recepcion NULLS LAST,m.gmail_message_id LIMIT ? OFFSET ?
                """,(rs,n)->new Message(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),rs.getString(6),instant(rs,7),rs.getString(8)),id,size,page*size);
    }
    private static Instant instant(ResultSet rs,int col) throws SQLException { OffsetDateTime d=rs.getObject(col,OffsetDateTime.class);return d==null?null:d.toInstant(); }
    private static OffsetDateTime toUtc(Instant value) { return value == null ? null : OffsetDateTime.ofInstant(value, java.time.ZoneOffset.UTC); }
    private static String safeReason(String value){if(value==null)return "Error no especificado";String s=value.replaceAll("[\\r\\n\\t]"," ");return s.substring(0,Math.min(480,s.length()));}
    public record ClaimedMessage(long id,String gmailId,long conversationId,String threadId,String sender,String originalSender,String to,String cc,String subject,String body,Instant receivedAt,Instant sentAt,String owner,int attempts,boolean createTicketConfirmed) {}
    public record ConversationLock(long id,String threadId,Long ticketId,String status,String reason,Long channelId,String channel) {}
    private record ChannelLink(long ticketId,long channelId) {}
}
