package cl.gorearaucania.dti.modules.soporte.ticket;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class SupportTicketLabelSyncRepository {
    private final JdbcTemplate jdbc;
    public SupportTicketLabelSyncRepository(JdbcTemplate jdbc){this.jdbc=jdbc;}

    public int enqueueMessage(long messageId,String desired) {
        return jdbc.update("""
                INSERT INTO public.ticket_mensaje_etiqueta_sync(id_mensaje,etiqueta_deseada)
                SELECT m.id_mensaje,? FROM public.ticket_mensaje m
                WHERE m.id_mensaje=? AND m.direccion='ENTRANTE' AND
                    (?='SIN_ETIQUETA_SOPORTE' OR m.estado='PROCESADO' OR (m.estado='DESCARTADO' AND ?='DESCARTADO'))
                ON CONFLICT(id_mensaje) DO UPDATE SET etiqueta_deseada=EXCLUDED.etiqueta_deseada,
                    generacion=public.ticket_mensaje_etiqueta_sync.generacion+1,generacion_aplicada=NULL,
                    estado=CASE WHEN public.ticket_mensaje_etiqueta_sync.estado='PROCESANDO' THEN 'PROCESANDO' ELSE 'PENDIENTE' END,
                    intentos=CASE WHEN public.ticket_mensaje_etiqueta_sync.estado='PROCESANDO' THEN public.ticket_mensaje_etiqueta_sync.intentos ELSE 0 END,
                    siguiente_intento_en=CASE WHEN public.ticket_mensaje_etiqueta_sync.estado='PROCESANDO' THEN public.ticket_mensaje_etiqueta_sync.siguiente_intento_en ELSE NOW() END,
                    lease_owner=CASE WHEN public.ticket_mensaje_etiqueta_sync.estado='PROCESANDO' THEN public.ticket_mensaje_etiqueta_sync.lease_owner ELSE NULL END,
                    lease_until=CASE WHEN public.ticket_mensaje_etiqueta_sync.estado='PROCESANDO' THEN public.ticket_mensaje_etiqueta_sync.lease_until ELSE NULL END,
                    ultimo_error=NULL,fecha_sincronizacion=NULL,fecha_actualizacion=NOW()
                WHERE public.ticket_mensaje_etiqueta_sync.etiqueta_deseada IS DISTINCT FROM EXCLUDED.etiqueta_deseada
                """,desired,messageId,desired,desired);
    }

    public int enqueueTicket(long ticketId,String desired) {
        return enqueueTicket(ticketId,desired,false);
    }

    public int enqueueTicket(long ticketId,String desired,boolean forceRefresh) {
        return jdbc.update("""
                INSERT INTO public.ticket_mensaje_etiqueta_sync(id_mensaje,etiqueta_deseada)
                SELECT m.id_mensaje,? FROM public.ticket_mensaje m
                JOIN public.ticket_conversacion_correo c USING(id_conversacion)
                WHERE c.id_ticket IS NOT NULL AND c.id_ticket=?
                ON CONFLICT(id_mensaje) DO UPDATE SET etiqueta_deseada=EXCLUDED.etiqueta_deseada,
                    generacion=public.ticket_mensaje_etiqueta_sync.generacion+1,generacion_aplicada=NULL,
                    estado=CASE WHEN public.ticket_mensaje_etiqueta_sync.estado='PROCESANDO' THEN 'PROCESANDO' ELSE 'PENDIENTE' END,
                    intentos=CASE WHEN public.ticket_mensaje_etiqueta_sync.estado='PROCESANDO' THEN public.ticket_mensaje_etiqueta_sync.intentos ELSE 0 END,
                    siguiente_intento_en=CASE WHEN public.ticket_mensaje_etiqueta_sync.estado='PROCESANDO' THEN public.ticket_mensaje_etiqueta_sync.siguiente_intento_en ELSE NOW() END,
                    lease_owner=CASE WHEN public.ticket_mensaje_etiqueta_sync.estado='PROCESANDO' THEN public.ticket_mensaje_etiqueta_sync.lease_owner ELSE NULL END,
                    lease_until=CASE WHEN public.ticket_mensaje_etiqueta_sync.estado='PROCESANDO' THEN public.ticket_mensaje_etiqueta_sync.lease_until ELSE NULL END,
                    ultimo_error=NULL,fecha_sincronizacion=NULL,fecha_actualizacion=NOW()
                WHERE ? OR public.ticket_mensaje_etiqueta_sync.etiqueta_deseada IS DISTINCT FROM EXCLUDED.etiqueta_deseada
                """,desired,ticketId,forceRefresh);
    }

    /** Reconciles old Gmail state once without resetting work already queued for the same desired label. */
    public int enqueueTicketForReconciliation(long ticketId,String desired) {
        return jdbc.update("""
                INSERT INTO public.ticket_mensaje_etiqueta_sync(id_mensaje,etiqueta_deseada)
                SELECT m.id_mensaje,? FROM public.ticket_mensaje m
                JOIN public.ticket_conversacion_correo c USING(id_conversacion)
                WHERE c.id_ticket=?
                ON CONFLICT(id_mensaje) DO UPDATE SET etiqueta_deseada=EXCLUDED.etiqueta_deseada,
                    generacion=public.ticket_mensaje_etiqueta_sync.generacion+1,generacion_aplicada=NULL,
                    estado=CASE WHEN public.ticket_mensaje_etiqueta_sync.estado='PROCESANDO' THEN 'PROCESANDO' ELSE 'PENDIENTE' END,
                    intentos=CASE WHEN public.ticket_mensaje_etiqueta_sync.estado='PROCESANDO' THEN public.ticket_mensaje_etiqueta_sync.intentos ELSE 0 END,
                    siguiente_intento_en=CASE WHEN public.ticket_mensaje_etiqueta_sync.estado='PROCESANDO' THEN public.ticket_mensaje_etiqueta_sync.siguiente_intento_en ELSE NOW() END,
                    lease_owner=CASE WHEN public.ticket_mensaje_etiqueta_sync.estado='PROCESANDO' THEN public.ticket_mensaje_etiqueta_sync.lease_owner ELSE NULL END,
                    lease_until=CASE WHEN public.ticket_mensaje_etiqueta_sync.estado='PROCESANDO' THEN public.ticket_mensaje_etiqueta_sync.lease_until ELSE NULL END,
                    ultimo_error=NULL,fecha_sincronizacion=NULL,fecha_actualizacion=NOW()
                WHERE public.ticket_mensaje_etiqueta_sync.etiqueta_deseada IS DISTINCT FROM EXCLUDED.etiqueta_deseada
                   OR public.ticket_mensaje_etiqueta_sync.estado IN ('SINCRONIZADA','NO_SINCRONIZABLE')
                """,desired,ticketId);
    }

    public List<Long> nextTicketIds(long afterId,int limit){
        return jdbc.query("SELECT id_ticket FROM public.ticket_soporte WHERE id_ticket>? ORDER BY id_ticket LIMIT ?",
                (rs,n)->rs.getLong(1),afterId,limit);
    }
    public int ticketCount(){return jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_soporte",Integer.class);}
    public int ticketMessageCount(long ticketId){return jdbc.queryForObject("""
            SELECT COUNT(*) FROM public.ticket_mensaje m JOIN public.ticket_conversacion_correo c USING(id_conversacion)
            WHERE c.id_ticket=?
            """,Integer.class,ticketId);}
    public Optional<String> lockTicketState(long ticketId){
        return jdbc.query("SELECT estado_ticket::text FROM public.ticket_soporte WHERE id_ticket=? FOR UPDATE",
                rs->rs.next()?Optional.of(rs.getString(1)):Optional.empty(),ticketId);
    }

    public Optional<LabelWork> claimOne(String owner,int leaseSeconds){
        List<LabelWork> rows=jdbc.query("""
                WITH candidate AS (
                  SELECT s.id_mensaje FROM public.ticket_mensaje_etiqueta_sync s
                  JOIN public.ticket_mensaje m USING(id_mensaje)
                  JOIN public.ticket_conversacion_correo c USING(id_conversacion)
                  WHERE ((s.estado IN ('PENDIENTE','REINTENTO','CONFIGURACION_REQUERIDA') AND s.siguiente_intento_en<=NOW())
                     OR (s.estado='PROCESANDO' AND s.lease_until<NOW()))
                    AND (s.etiqueta_deseada='SIN_ETIQUETA_SOPORTE' OR
                         (c.id_ticket IS NOT NULL AND s.etiqueta_deseada IN ('PROCESADO','RESUELTO','DESCARTADO')) OR
                         (m.direccion='ENTRANTE' AND m.estado='PROCESADO') OR
                         (m.direccion='ENTRANTE' AND m.estado='DESCARTADO' AND s.etiqueta_deseada='DESCARTADO'))
                    AND NOT EXISTS (
                        SELECT 1 FROM public.ticket_mensaje_etiqueta_sync active
                        JOIN public.ticket_mensaje active_message USING(id_mensaje)
                        JOIN public.ticket_conversacion_correo active_conversation USING(id_conversacion)
                        WHERE c.id_ticket IS NOT NULL AND active_conversation.id_ticket=c.id_ticket
                          AND active_conversation.gmail_thread_id=c.gmail_thread_id
                          AND active.id_mensaje<>s.id_mensaje AND active.estado='PROCESANDO' AND active.lease_until>NOW()
                    )
                  ORDER BY s.siguiente_intento_en,s.id_mensaje LIMIT 1 FOR UPDATE OF s,c SKIP LOCKED
                )
                UPDATE public.ticket_mensaje_etiqueta_sync s SET estado='PROCESANDO',lease_owner=?,
                    lease_until=NOW()+(? * INTERVAL '1 second'),intentos=s.intentos+1,fecha_actualizacion=NOW()
                FROM candidate c JOIN public.ticket_mensaje m ON m.id_mensaje=c.id_mensaje
                JOIN public.ticket_conversacion_correo conv USING(id_conversacion)
                LEFT JOIN public.ticket_soporte ticket ON ticket.id_ticket=conv.id_ticket
                WHERE s.id_mensaje=c.id_mensaje
                RETURNING s.id_mensaje,m.gmail_message_id,conv.gmail_thread_id,conv.id_ticket,m.estado,m.direccion,
                          s.etiqueta_deseada,s.generacion,s.intentos,
                          (ticket.id_ticket IS NOT NULL AND (m.direccion='SALIENTE' OR m.estado='PROCESADO')
                              AND s.etiqueta_deseada IN ('PROCESADO','RESUELTO','DESCARTADO')) AS thread_scoped,
                          s.fecha_actualizacion
                """,(rs,n)->new LabelWork(rs.getLong(1),rs.getString(2),rs.getString(3),nullableLong(rs,4),rs.getString(5),rs.getString(6),rs.getString(7),rs.getLong(8),rs.getInt(9),rs.getBoolean(10),instant(rs,11)),owner,Math.max(60,leaseSeconds));
        return rows.stream().findFirst();
    }
    public void synchronizedWork(LabelWork work,String owner){
        jdbc.update("""
                UPDATE public.ticket_mensaje_etiqueta_sync SET
                    estado=CASE WHEN generacion=? THEN 'SINCRONIZADA' ELSE 'PENDIENTE' END,
                    generacion_aplicada=CASE WHEN generacion=? THEN ? ELSE generacion_aplicada END,
                    siguiente_intento_en=NOW(),lease_owner=NULL,lease_until=NULL,ultimo_error=NULL,
                    fecha_sincronizacion=CASE WHEN generacion=? THEN NOW() ELSE fecha_sincronizacion END,fecha_actualizacion=NOW()
                WHERE id_mensaje=? AND estado='PROCESANDO' AND lease_owner=?
                """,work.generation(),work.generation(),work.generation(),work.generation(),work.messageId(),owner);
    }
    public void synchronizedThreadWork(LabelWork work,String owner){
        jdbc.update("""
                UPDATE public.ticket_mensaje_etiqueta_sync s SET estado='SINCRONIZADA',generacion_aplicada=s.generacion,
                    siguiente_intento_en=NOW(),lease_owner=NULL,lease_until=NULL,ultimo_error=NULL,
                    fecha_sincronizacion=NOW(),fecha_actualizacion=NOW()
                FROM public.ticket_mensaje m JOIN public.ticket_conversacion_correo c USING(id_conversacion)
                WHERE s.id_mensaje=m.id_mensaje AND c.gmail_thread_id=? AND c.id_ticket=?
                  AND s.etiqueta_deseada=? AND s.estado NOT IN ('SINCRONIZADA','PROCESANDO') AND m.fecha_captura<=?
                """,work.gmailThreadId(),work.ticketId(),work.desired(),Timestamp.from(work.claimedAt()));
        jdbc.update("""
                UPDATE public.ticket_mensaje_etiqueta_sync s SET
                    estado=CASE WHEN s.etiqueta_deseada=? AND m.fecha_captura<=? THEN 'SINCRONIZADA' ELSE 'PENDIENTE' END,
                    generacion_aplicada=CASE WHEN s.etiqueta_deseada=? AND m.fecha_captura<=? THEN s.generacion ELSE s.generacion_aplicada END,
                    siguiente_intento_en=NOW(),lease_owner=NULL,lease_until=NULL,ultimo_error=NULL,
                    fecha_sincronizacion=CASE WHEN s.etiqueta_deseada=? AND m.fecha_captura<=? THEN NOW() ELSE s.fecha_sincronizacion END,
                    fecha_actualizacion=NOW()
                FROM public.ticket_mensaje m JOIN public.ticket_conversacion_correo c USING(id_conversacion)
                WHERE s.id_mensaje=m.id_mensaje AND s.id_mensaje=? AND c.gmail_thread_id=? AND c.id_ticket=?
                  AND s.estado='PROCESANDO' AND s.lease_owner=?
                """,work.desired(),Timestamp.from(work.claimedAt()),work.desired(),Timestamp.from(work.claimedAt()),work.desired(),Timestamp.from(work.claimedAt()),
                work.messageId(),work.gmailThreadId(),work.ticketId(),owner);
    }
    public void retry(LabelWork work,String owner,String error,int delaySeconds,boolean configuration){
        jdbc.update("""
                UPDATE public.ticket_mensaje_etiqueta_sync SET
                    estado=CASE WHEN generacion<>? THEN 'PENDIENTE' WHEN ? THEN 'CONFIGURACION_REQUERIDA' ELSE 'REINTENTO' END,
                    siguiente_intento_en=CASE WHEN generacion<>? THEN NOW() ELSE NOW()+(? * INTERVAL '1 second') END,
                    lease_owner=NULL,lease_until=NULL,ultimo_error=?,fecha_actualizacion=NOW()
                WHERE id_mensaje=? AND estado='PROCESANDO' AND lease_owner=?
                """,work.generation(),configuration,work.generation(),Math.max(15,delaySeconds),safe(error),work.messageId(),owner);
    }
    public void notSyncable(LabelWork work,String owner,String error){
        jdbc.update("""
                UPDATE public.ticket_mensaje_etiqueta_sync SET estado='NO_SINCRONIZABLE',ultimo_error=?,
                    lease_owner=NULL,lease_until=NULL,fecha_actualizacion=NOW()
                WHERE id_mensaje=? AND estado='PROCESANDO' AND lease_owner=?
                """,safe(error),work.messageId(),owner);
    }
    public void retryThread(LabelWork work,String owner,String error,int delaySeconds,boolean configuration){
        jdbc.update("""
                UPDATE public.ticket_mensaje_etiqueta_sync s SET
                    estado=CASE WHEN ? THEN 'CONFIGURACION_REQUERIDA' ELSE 'REINTENTO' END,
                    intentos=GREATEST(s.intentos,?),siguiente_intento_en=NOW()+(? * INTERVAL '1 second'),
                    lease_owner=NULL,lease_until=NULL,ultimo_error=?,fecha_actualizacion=NOW()
                FROM public.ticket_mensaje m JOIN public.ticket_conversacion_correo c USING(id_conversacion)
                WHERE s.id_mensaje=m.id_mensaje AND c.gmail_thread_id=? AND c.id_ticket=?
                  AND s.etiqueta_deseada=? AND s.estado IN ('PENDIENTE','PROCESANDO','REINTENTO','CONFIGURACION_REQUERIDA')
                """,configuration,work.attempts(),Math.max(15,delaySeconds),safe(error),work.gmailThreadId(),work.ticketId(),work.desired());
        jdbc.update("""
                UPDATE public.ticket_mensaje_etiqueta_sync SET estado='PENDIENTE',siguiente_intento_en=NOW(),
                    lease_owner=NULL,lease_until=NULL,fecha_actualizacion=NOW()
                WHERE id_mensaje=? AND estado='PROCESANDO' AND lease_owner=?
                """,work.messageId(),owner);
    }
    public void notSyncableThread(LabelWork work,String owner,String error){
        jdbc.update("""
                UPDATE public.ticket_mensaje_etiqueta_sync s SET estado='NO_SINCRONIZABLE',ultimo_error=?,
                    lease_owner=NULL,lease_until=NULL,fecha_actualizacion=NOW()
                FROM public.ticket_mensaje m JOIN public.ticket_conversacion_correo c USING(id_conversacion)
                WHERE s.id_mensaje=m.id_mensaje AND c.gmail_thread_id=? AND c.id_ticket=?
                  AND s.etiqueta_deseada=? AND s.estado<>'SINCRONIZADA'
                """,safe(error),work.gmailThreadId(),work.ticketId(),work.desired());
        jdbc.update("""
                UPDATE public.ticket_mensaje_etiqueta_sync SET estado='PENDIENTE',siguiente_intento_en=NOW(),
                    lease_owner=NULL,lease_until=NULL,fecha_actualizacion=NOW()
                WHERE id_mensaje=? AND estado='PROCESANDO' AND lease_owner=?
                """,work.messageId(),owner);
    }

    public boolean claimReconciliation(String owner,int leaseSeconds){
        return jdbc.update("""
                UPDATE public.ticket_gmail_label_reconciliation SET fase='EN_CURSO',
                    fecha_inicio=COALESCE(fecha_inicio,NOW()),lease_owner=?,lease_until=NOW()+(? * INTERVAL '1 second'),
                    ultimo_error=NULL,fecha_actualizacion=NOW()
                WHERE id=1 AND fase<>'COMPLETADA' AND (lease_until IS NULL OR lease_until<NOW() OR lease_owner=?)
                """,owner,Math.max(60,leaseSeconds),owner)==1;
    }
    public ReconciliationCursor reconciliationCursor(){
        return jdbc.queryForObject("SELECT cursor_ticket_id FROM public.ticket_gmail_label_reconciliation WHERE id=1",
                (rs,n)->new ReconciliationCursor(rs.getLong(1)));
    }
    public void advanceReconciliation(String owner,long cursor,int reviewed,int eligible,int omitted){
        jdbc.update("""
                UPDATE public.ticket_gmail_label_reconciliation SET cursor_ticket_id=?,tickets_revisados=tickets_revisados+?,
                    mensajes_elegibles=mensajes_elegibles+?,mensajes_omitidos=mensajes_omitidos+?,
                    lease_owner=NULL,lease_until=NULL,ultimo_error=NULL,fecha_actualizacion=NOW()
                WHERE id=1 AND fase='EN_CURSO' AND lease_owner=?
                """,cursor,reviewed,eligible,omitted,owner);
    }
    public void completeReconciliation(String owner){
        jdbc.update("UPDATE public.ticket_gmail_label_reconciliation SET fase='COMPLETADA',fecha_termino=NOW(),lease_owner=NULL,lease_until=NULL,ultimo_error=NULL,fecha_actualizacion=NOW() WHERE id=1 AND lease_owner=?",owner);
    }
    public void reconciliationError(String owner,String reason){
        jdbc.update("UPDATE public.ticket_gmail_label_reconciliation SET errores=errores+1,ultimo_error=?,lease_owner=NULL,lease_until=NULL,fecha_actualizacion=NOW() WHERE id=1 AND lease_owner=?",safe(reason),owner);
    }
    public SyncStatus syncStatus(){
        ReconciliationStatus run=jdbc.queryForObject("""
                SELECT r.fase,r.cursor_ticket_id,r.tickets_revisados,r.mensajes_elegibles,r.mensajes_omitidos,r.errores,r.ultimo_error,r.fecha_inicio,r.fecha_termino,
                       (SELECT COUNT(*) FROM public.ticket_soporte)
                FROM public.ticket_gmail_label_reconciliation r WHERE r.id=1
                """,(rs,n)->new ReconciliationStatus(rs.getString(1),rs.getLong(2),rs.getLong(3),rs.getLong(4),rs.getLong(5),rs.getLong(6),rs.getString(7),instant(rs,8),instant(rs,9),rs.getLong(10)));
        java.util.Map<String,Long> counts=new java.util.LinkedHashMap<>();
        jdbc.query("SELECT estado,COUNT(*) FROM public.ticket_mensaje_etiqueta_sync GROUP BY estado",rs->{counts.put(rs.getString(1),rs.getLong(2));});
        List<SyncError> errors=jdbc.query("SELECT id_mensaje,estado,intentos,ultimo_error,fecha_actualizacion FROM public.ticket_mensaje_etiqueta_sync WHERE estado IN ('REINTENTO','CONFIGURACION_REQUERIDA','NO_SINCRONIZABLE') ORDER BY fecha_actualizacion DESC,id_mensaje LIMIT 10",
                (rs,n)->new SyncError(rs.getLong(1),rs.getString(2),rs.getInt(3),rs.getString(4),instant(rs,5)));
        return new SyncStatus(run,counts,errors);
    }

    public List<ReviewMessage> reviewMessages(int page,int size){
        return jdbc.query("""
                SELECT m.id_mensaje,m.gmail_message_id,m.estado,m.fecha_captura,m.fecha_recepcion,COALESCE(m.remitente_original,m.remitente_exterior),
                    m.asunto,m.cuerpo,CASE WHEN m.estado='REVISION_MANUAL' THEN COALESCE(c.motivo_revision,m.motivo_resultado) ELSE COALESCE(m.motivo_resultado,c.motivo_revision) END,m.intentos,c.id_ticket,t.codigo_ticket,c.estado,
                    (COALESCE(m.motivo_resultado,'') LIKE '%varios códigos TK existentes%' OR COALESCE(c.motivo_revision,'') LIKE '%varios códigos TK existentes%'),
                    (COALESCE(m.motivo_resultado,'') LIKE '%varios códigos TK existentes%' OR COALESCE(c.motivo_revision,'') LIKE '%varios códigos TK existentes%' OR c.motivo_revision ILIKE '%asociación%')
                FROM public.ticket_mensaje m JOIN public.ticket_conversacion_correo c USING(id_conversacion)
                LEFT JOIN public.ticket_soporte t ON t.id_ticket=c.id_ticket
                WHERE m.direccion='ENTRANTE' AND (m.estado IN ('FALLIDO','REVISION_MANUAL') OR (c.estado='LEGACY_SUPPRESSED' AND m.estado NOT IN ('IGNORADO','DESCARTADO')
                    AND NOT EXISTS(SELECT 1 FROM public.ticket_mensaje_revision_evento e WHERE e.id_mensaje=m.id_mensaje AND e.tipo_decision='OMITIR_LEGACY')))
                ORDER BY m.fecha_captura,m.id_mensaje LIMIT ? OFFSET ?
                """,(rs,n)->{long ticket=rs.getLong(11);Long ticketId=rs.wasNull()?null:ticket;return new ReviewMessage(rs.getLong(1),rs.getString(2),rs.getString(3),instant(rs,4),instant(rs,5),rs.getString(6),rs.getString(7),rs.getString(8),rs.getString(9),rs.getInt(10),ticketId,rs.getString(12),rs.getString(13),rs.getBoolean(14),rs.getBoolean(15));},size,page*size);
    }
    public long reviewMessageCount(){return jdbc.queryForObject("SELECT COUNT(*) FROM public.ticket_mensaje m JOIN public.ticket_conversacion_correo c USING(id_conversacion) WHERE m.direccion='ENTRANTE' AND (m.estado IN ('FALLIDO','REVISION_MANUAL') OR (c.estado='LEGACY_SUPPRESSED' AND m.estado NOT IN ('IGNORADO','DESCARTADO') AND NOT EXISTS(SELECT 1 FROM public.ticket_mensaje_revision_evento e WHERE e.id_mensaje=m.id_mensaje AND e.tipo_decision='OMITIR_LEGACY'))) ",Long.class);}
    public Optional<ReviewLock> lockReviewMessage(long id){
        return jdbc.query("""
                SELECT m.id_mensaje,m.gmail_message_id,m.id_conversacion,m.estado,m.motivo_resultado,m.intentos,
                       c.estado,c.id_ticket,c.motivo_revision,m.direccion,m.asunto,m.cuerpo,m.remitente_original,m.remitente_exterior,c.gmail_thread_id,m.fecha_recepcion,
                       (COALESCE(m.motivo_resultado,'') LIKE '%varios códigos TK existentes%' OR COALESCE(c.motivo_revision,'') LIKE '%varios códigos TK existentes%'),
                       (COALESCE(m.motivo_resultado,'') LIKE '%varios códigos TK existentes%' OR COALESCE(c.motivo_revision,'') LIKE '%varios códigos TK existentes%' OR c.motivo_revision ILIKE '%asociación%')
                FROM public.ticket_mensaje m JOIN public.ticket_conversacion_correo c USING(id_conversacion)
                WHERE m.id_mensaje=? FOR UPDATE OF m,c
                """,(rs,n)->{long ticket=rs.getLong(8);Long ticketId=rs.wasNull()?null:ticket;return new ReviewLock(rs.getLong(1),rs.getString(2),rs.getLong(3),rs.getString(4),rs.getString(5),rs.getInt(6),rs.getString(7),ticketId,rs.getString(9),rs.getString(10),rs.getString(11),rs.getString(12),rs.getString(13),rs.getString(14),rs.getString(15),instant(rs,16),rs.getBoolean(17),rs.getBoolean(18));},id).stream().findFirst();
    }
    public void retryReview(long messageId,Long ticketId){
        jdbc.update("UPDATE public.ticket_mensaje SET estado='PENDIENTE',crear_ticket_confirmado=FALSE,lease_owner=NULL,lease_until=NULL,siguiente_intento_en=NOW(),fecha_actualizacion=NOW() WHERE id_mensaje=?",messageId);
        jdbc.update("UPDATE public.ticket_conversacion_correo SET id_ticket=?,estado=?,motivo_revision=NULL,fecha_actualizacion=NOW() WHERE id_conversacion=(SELECT id_conversacion FROM public.ticket_mensaje WHERE id_mensaje=?)",
                ticketId,ticketId==null?"PENDIENTE":"ASOCIADA",messageId);
    }
    public void associateReview(long messageId,long ticketId){
        jdbc.update("UPDATE public.ticket_mensaje SET estado='PENDIENTE',crear_ticket_confirmado=FALSE,lease_owner=NULL,lease_until=NULL,siguiente_intento_en=NOW(),fecha_actualizacion=NOW() WHERE id_mensaje=?",messageId);
        jdbc.update("UPDATE public.ticket_conversacion_correo SET id_ticket=?,estado='ASOCIADA',motivo_revision=NULL,fecha_actualizacion=NOW() WHERE id_conversacion=(SELECT id_conversacion FROM public.ticket_mensaje WHERE id_mensaje=?)",ticketId,messageId);
    }
    public void forceNewTicket(long messageId){
        jdbc.update("UPDATE public.ticket_mensaje SET estado='PENDIENTE',crear_ticket_confirmado=TRUE,lease_owner=NULL,lease_until=NULL,siguiente_intento_en=NOW(),fecha_actualizacion=NOW() WHERE id_mensaje=?",messageId);
        jdbc.update("UPDATE public.ticket_conversacion_correo SET id_ticket=NULL,estado='PENDIENTE',motivo_revision=NULL,fecha_actualizacion=NOW() WHERE id_conversacion=(SELECT id_conversacion FROM public.ticket_mensaje WHERE id_mensaje=?)",messageId);
    }
    public void omitLegacy(long messageId){
        jdbc.update("UPDATE public.ticket_mensaje SET estado='IGNORADO',crear_ticket_confirmado=FALSE,lease_owner=NULL,lease_until=NULL,siguiente_intento_en=NULL,fecha_actualizacion=NOW() WHERE id_mensaje=?",messageId);
        enqueueMessage(messageId,"SIN_ETIQUETA_SOPORTE");
    }
    public void discardReview(long messageId){
        jdbc.update("UPDATE public.ticket_mensaje SET estado='DESCARTADO',crear_ticket_confirmado=FALSE,lease_owner=NULL,lease_until=NULL,siguiente_intento_en=NULL,fecha_actualizacion=NOW() WHERE id_mensaje=?",messageId);
        enqueueMessage(messageId,"DESCARTADO");
    }
    public void appendReviewEvent(long messageId,String decision,String reason,String comment,Integer actor,Long ticketId,String oldStatus,String newStatus){
        jdbc.update("""
                INSERT INTO public.ticket_mensaje_revision_evento(id_mensaje,tipo_decision,motivo,comentario,id_funcionario,id_ticket_asociado,estado_anterior,estado_nuevo)
                VALUES (?,?,?,?,?,?,?,?)
                """,messageId,decision,safe(reason),comment,actor,ticketId,oldStatus,newStatus);
    }
    public void appendManualDiscardDecision(long messageId,String decision,String reason,String comment,Integer actor,
            Long ticketId,String oldStatus,String newStatus,boolean explicitlyDiscarded){
        jdbc.update("""
                INSERT INTO public.ticket_mensaje_revision_evento(id_mensaje,tipo_decision,motivo,comentario,
                    id_funcionario,id_ticket_asociado,estado_anterior,estado_nuevo,descarte_explicito)
                VALUES (?,?,?,?,?,?,?,?,?)
                """,messageId,decision,safe(reason),comment,actor,ticketId,oldStatus,newStatus,explicitlyDiscarded);
    }
    public void appendProcessingResult(long messageId,long ticketId){
        jdbc.update("""
                INSERT INTO public.ticket_mensaje_revision_evento(id_mensaje,tipo_decision,motivo,id_funcionario,id_ticket_asociado,estado_anterior,estado_nuevo)
                SELECT m.id_mensaje,'RESULTADO_PROCESAMIENTO','La decisión de revisión se procesó correctamente.',
                       (SELECT e.id_funcionario FROM public.ticket_mensaje_revision_evento e
                        WHERE e.id_mensaje=m.id_mensaje AND e.tipo_decision IN ('REINTENTAR','ASOCIAR_TICKET','CREAR_TICKET')
                        ORDER BY e.fecha_registro DESC,e.id_evento DESC LIMIT 1),
                       ?, 'PROCESANDO','PROCESADO'
                FROM public.ticket_mensaje m
                WHERE m.id_mensaje=?
                  AND EXISTS(SELECT 1 FROM public.ticket_mensaje_revision_evento e WHERE e.id_mensaje=m.id_mensaje
                             AND e.tipo_decision IN ('REINTENTAR','ASOCIAR_TICKET','CREAR_TICKET'))
                  AND NOT EXISTS(SELECT 1 FROM public.ticket_mensaje_revision_evento e WHERE e.id_mensaje=m.id_mensaje
                                 AND e.tipo_decision='RESULTADO_PROCESAMIENTO')
                """,ticketId,messageId);
    }
    public void resetReconciliation(){
        jdbc.update("UPDATE public.ticket_gmail_label_reconciliation SET fase='NO_INICIADA',cursor_ticket_id=0,tickets_revisados=0,mensajes_elegibles=0,mensajes_omitidos=0,errores=0,lease_owner=NULL,lease_until=NULL,ultimo_error=NULL,fecha_inicio=NULL,fecha_termino=NULL,fecha_actualizacion=NOW() WHERE id=1");
    }

    public void setMessagePendingForReview(long messageId) {
        jdbc.update("UPDATE public.ticket_mensaje SET estado='PENDIENTE',crear_ticket_confirmado=FALSE,lease_owner=NULL,lease_until=NULL,siguiente_intento_en=NOW(),fecha_actualizacion=NOW() WHERE id_mensaje=?",messageId);
    }
    public void setConversationTicket(long conversationId,long ticketId) {
        jdbc.update("UPDATE public.ticket_conversacion_correo SET id_ticket=?,estado='ASOCIADA',motivo_revision=NULL,fecha_actualizacion=NOW() WHERE id_conversacion=?",ticketId,conversationId);
    }
    public void setMessageCreateNew(long messageId) {
        jdbc.update("UPDATE public.ticket_mensaje SET estado='PENDIENTE',crear_ticket_confirmado=TRUE,lease_owner=NULL,lease_until=NULL,siguiente_intento_en=NOW(),fecha_actualizacion=NOW() WHERE id_mensaje=?",messageId);
    }
    public void clearConversationAssociation(long conversationId) {
        jdbc.update("UPDATE public.ticket_conversacion_correo SET id_ticket=NULL,estado='PENDIENTE',motivo_revision=NULL,fecha_actualizacion=NOW() WHERE id_conversacion=?",conversationId);
    }
    public int associateManualTicket(long messageId,long conversationId,long ticketId) {
        int conversation=jdbc.update("UPDATE public.ticket_conversacion_correo SET id_ticket=?,estado='ASOCIADA',motivo_revision=NULL,fecha_actualizacion=NOW() WHERE id_conversacion=? AND id_ticket IS NULL AND estado IN ('PENDIENTE','REVISION_MANUAL')",ticketId,conversationId);
        int message=jdbc.update("UPDATE public.ticket_mensaje SET estado='PROCESADO',crear_ticket_confirmado=FALSE,lease_owner=NULL,lease_until=NULL,siguiente_intento_en=NULL,motivo_resultado=NULL,fecha_actualizacion=NOW() WHERE id_mensaje=? AND id_conversacion=? AND direccion='ENTRANTE' AND estado IN ('FALLIDO','REVISION_MANUAL')",messageId,conversationId);
        return conversation==1&&message==1?1:0;
    }
    public Long ticketIdForCode(String code) {
        return jdbc.query("SELECT id_ticket FROM public.ticket_soporte WHERE upper(codigo_ticket)=upper(?) FOR UPDATE",rs->rs.next()?rs.getLong(1):null,code);
    }
    /** Retains the legacy state only when an operator confirms prior Apps Script handling. */
    public void markIgnored(long messageId) {
        jdbc.update("UPDATE public.ticket_mensaje SET estado='IGNORADO',crear_ticket_confirmado=FALSE,lease_owner=NULL,lease_until=NULL,siguiente_intento_en=NULL,fecha_actualizacion=NOW() WHERE id_mensaje=?",messageId);
        enqueueMessage(messageId,"SIN_ETIQUETA_SOPORTE");
    }
    public void markLegacyOmitted(long messageId,long conversationId) {
        markIgnored(messageId);
        jdbc.update("UPDATE public.ticket_conversacion_correo SET estado='LEGACY_SUPPRESSED',fecha_actualizacion=NOW() WHERE id_conversacion=?",conversationId);
    }
    public boolean legacyOmissionExists(long messageId){return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM public.ticket_mensaje_revision_evento WHERE id_mensaje=? AND tipo_decision='OMITIR_LEGACY')",Boolean.class,messageId));}

    private static String safe(String value){if(value==null||value.isBlank())return "Error no especificado";String s=value.replaceAll("[\\r\\n\\t]"," ");return s.substring(0,Math.min(480,s.length()));}
    private static Long nullableLong(ResultSet rs,int column)throws SQLException{long value=rs.getLong(column);return rs.wasNull()?null:value;}
    private static java.time.Instant instant(ResultSet rs,int column)throws SQLException{OffsetDateTime d=rs.getObject(column,OffsetDateTime.class);return d==null?null:d.toInstant();}
    public record LabelWork(long messageId,String gmailMessageId,String gmailThreadId,Long ticketId,String messageStatus,
            String direction,String desired,long generation,int attempts,boolean threadScoped,java.time.Instant claimedAt){}
    public record ReconciliationCursor(long ticketId){}
    public record ReconciliationStatus(String phase,long cursorTicketId,long ticketsReviewed,long eligibleMessages,long omittedMessages,long errors,String lastError,java.time.Instant startedAt,java.time.Instant finishedAt,long totalTickets){}
    public record SyncStatus(ReconciliationStatus reconciliation,java.util.Map<String,Long> queueCounts,List<SyncError> recentErrors){}
    public record SyncError(long messageId,String status,int attempts,String error,java.time.Instant updatedAt){}
    public record ReviewMessage(long id,String gmailMessageId,String status,java.time.Instant capturedAt,java.time.Instant receivedAt,String sender,String subject,String body,String reason,int attempts,Long ticketId,String ticketCode,String conversationStatus,boolean ambiguousTicketCodes,boolean requiresAssociation){}
    public record ReviewLock(long id,String gmailMessageId,long conversationId,String status,String reason,int attempts,String conversationStatus,Long ticketId,String conversationReason,String direction,String subject,String body,String originalSender,String outerSender,String gmailThreadId,java.time.Instant receivedAt,boolean ambiguousTicketCodes,boolean requiresAssociation){}
}
