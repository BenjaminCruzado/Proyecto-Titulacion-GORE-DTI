package cl.gorearaucania.dti.modules.contrato.service;

import java.time.Duration;
import java.time.Instant;
import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** Persisted, serialized admission control for the shared Groq model quota. */
@Component
public class GroqQuotaCoordinator {
    public record Decision(UUID reservationId, boolean permitted, long waitMillis, Instant resumeAt,
                           String dimension, boolean waitKnown) {}
    private record Usage(Instant created, int inputReserved, int outputReserved, Integer inputActual, Integer outputActual) {}

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final int itpmLimit, otpmLimit, tpdLimit;
    private final int itpmMargin, otpmMargin, tpdMargin;
    private final boolean enabled;

    public GroqQuotaCoordinator(JdbcTemplate jdbc, TransactionTemplate transactions,
            @Value("${ai.groq.quota.itpm-limit:7000}") int itpmLimit,
            @Value("${ai.groq.quota.otpm-limit:1000}") int otpmLimit,
            @Value("${ai.groq.quota.tpd-limit:200000}") int tpdLimit,
            @Value("${ai.groq.quota.itpm-safety-margin:700}") int itpmMargin,
            @Value("${ai.groq.quota.otpm-safety-margin:100}") int otpmMargin,
            @Value("${ai.groq.quota.tpd-safety-margin:20000}") int tpdMargin) {
        this.jdbc=jdbc;this.transactions=transactions;this.itpmLimit=Math.max(1,itpmLimit);this.otpmLimit=Math.max(1,otpmLimit);this.tpdLimit=Math.max(1,tpdLimit);
        this.itpmMargin=Math.max(0,itpmMargin);this.otpmMargin=Math.max(0,otpmMargin);this.tpdMargin=Math.max(0,tpdMargin);this.enabled=true;
    }

    /** Test-only no-op used by provider unit tests that do not create an application context. */
    GroqQuotaCoordinator() {
        this.jdbc=null;this.transactions=null;this.itpmLimit=0;this.otpmLimit=0;this.tpdLimit=0;this.itpmMargin=0;this.otpmMargin=0;this.tpdMargin=0;this.enabled=false;
    }
    static GroqQuotaCoordinator noop(){return new GroqQuotaCoordinator();}

    public Decision reserve(UUID analysisId,String model,int inputTokens,int outputTokens) {
        if(!enabled)return new Decision(UUID.randomUUID(),true,0,null,null,true);
        return transactions.execute(status->{
            jdbc.query("SELECT pg_advisory_xact_lock(hashtext('rfcon_groq_quota'),hashtext(?))",(rs,n)->Boolean.TRUE,model);
            Instant now=jdbc.queryForObject("SELECT clock_timestamp()",(rs,n)->rs.getTimestamp(1).toInstant());
            Instant providerReset=jdbc.query("SELECT MAX(reintentar_en) FROM expediente_groq_cuota_reserva WHERE modelo=? AND estado='RECHAZADA' AND reintentar_en>clock_timestamp()",
                    rs->{rs.next();var ts=rs.getTimestamp(1);return ts==null?null:ts.toInstant();},model);
            if(providerReset!=null)return denied(providerReset,now,"PROVEEDOR",true);
            Instant dailyWindowStart=jdbc.query("SELECT MAX(reintentar_en) FROM expediente_groq_cuota_reserva WHERE modelo=? AND estado='RECHAZADA' AND tipo_limite='TPD' AND reintentar_en<=clock_timestamp()",
                    rs->{rs.next();var ts=rs.getTimestamp(1);return ts==null?null:ts.toInstant();},model);
            Boolean unknownBlock=jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM expediente_groq_cuota_reserva WHERE modelo=? AND estado='RECHAZADA' AND tipo_limite IS NOT NULL AND reintentar_en IS NULL AND creado_en>clock_timestamp()-INTERVAL '24 hours')",Boolean.class,model);
            if(Boolean.TRUE.equals(unknownBlock))return denied(null,now,"PROVEEDOR",false);
            List<Object[]> snapshots=jdbc.query("SELECT limite_tokens,uso_informado,reintentar_en FROM expediente_groq_cuota_reserva WHERE modelo=? AND estado='CONSUMIDA' AND tipo_limite='TPM' AND reintentar_en>clock_timestamp() ORDER BY finalizado_en DESC LIMIT 1",(rs,n)->new Object[]{rs.getInt(1),rs.getInt(2),rs.getTimestamp(3).toInstant()},model);
            if(!snapshots.isEmpty()){
                Object[] snapshot=snapshots.getFirst();int limit=(Integer)snapshot[0],used=(Integer)snapshot[1];Instant reset=(Instant)snapshot[2];
                if((long)used+inputTokens+outputTokens>Math.max(1,limit-Math.max(itpmMargin,otpmMargin)))return denied(reset,now,"TPM",true);
            }

            List<Usage> rows=jdbc.query("SELECT creado_en,tokens_entrada_estimados,tokens_salida_reservados,tokens_entrada_reales,tokens_salida_reales FROM expediente_groq_cuota_reserva WHERE modelo=? AND estado IN ('RESERVADA','CONSUMIDA','INCIERTA') AND creado_en>clock_timestamp()-INTERVAL '24 hours' ORDER BY creado_en",
                    (rs,n)->new Usage(rs.getTimestamp(1).toInstant(),rs.getInt(2),rs.getInt(3),(Integer)rs.getObject(4),(Integer)rs.getObject(5)),model);
            List<Usage> dailyRows=rows.stream().filter(r->dailyWindowStart==null||r.created().isAfter(dailyWindowStart)).toList();
            int safeInput=Math.max(1,itpmLimit-itpmMargin),safeOutput=Math.max(1,otpmLimit-otpmMargin),safeDaily=Math.max(1,tpdLimit-tpdMargin);
            long inputUsed=0,outputUsed=0,dailyUsed=0;Instant inputResume=null,outputResume=null,dailyResume=null;
            for(Usage row:rows){int in=row.inputActual()==null?row.inputReserved():row.inputActual();int out=row.outputActual()==null?row.outputReserved():Math.max(row.outputReserved(),row.outputActual());
                if(dailyWindowStart==null||row.created().isAfter(dailyWindowStart))dailyUsed+=(long)(row.inputActual()==null?row.inputReserved():row.inputActual())+(row.outputActual()==null?row.outputReserved():row.outputActual());
                if(row.created().isAfter(now.minusSeconds(60))){inputUsed+=in;outputUsed+=out;}}
            if(inputTokens>safeInput)return denied(null,now,"ITPM",false);
            if(outputTokens>safeOutput)return denied(null,now,"OTPM",false);
            if((long)inputTokens+outputTokens>safeDaily)return denied(null,now,"TPD",false);
            long wait=0;String dimension=null;
            if(inputUsed+inputTokens>safeInput){inputResume=expiryFor(rows,now,safeInput,inputTokens,true);wait=maxWait(wait,inputResume,now);dimension="ITPM";}
            if(outputUsed+outputTokens>safeOutput){outputResume=expiryFor(rows,now,safeOutput,outputTokens,false);if(waitMillis(outputResume,now)>=wait){wait=maxWait(wait,outputResume,now);dimension="OTPM";}}
            if(dailyUsed+inputTokens+outputTokens>safeDaily){dailyResume=expiryForDaily(dailyRows,safeDaily,(long)inputTokens+outputTokens);if(waitMillis(dailyResume,now)>=wait){wait=maxWait(wait,dailyResume,now);dimension="TPD";}}
            if(wait>0)return denied(Instant.ofEpochMilli(now.toEpochMilli()+wait),now,dimension,true);
            UUID id=UUID.randomUUID();jdbc.update("INSERT INTO expediente_groq_cuota_reserva(id_reserva,id_analisis,modelo,estado,tokens_entrada_estimados,tokens_salida_reservados) VALUES (?,?,?,'RESERVADA',?,?)",id,analysisId,model,inputTokens,outputTokens);
            return new Decision(id,true,0,null,null,true);
        });
    }

    public void confirm(UUID reservationId,Integer actualInput,Integer actualOutput){if(!enabled||reservationId==null)return;jdbc.update("UPDATE expediente_groq_cuota_reserva SET estado='CONSUMIDA',tokens_entrada_reales=COALESCE(?,tokens_entrada_estimados),tokens_salida_reales=COALESCE(?,tokens_salida_reservados),finalizado_en=NOW() WHERE id_reserva=? AND estado='RESERVADA'",actualInput,actualOutput,reservationId);}
    public void uncertain(UUID reservationId){if(!enabled||reservationId==null)return;jdbc.update("UPDATE expediente_groq_cuota_reserva SET estado='INCIERTA',finalizado_en=NOW() WHERE id_reserva=? AND estado='RESERVADA'",reservationId);}
    public void reject(UUID reservationId,String model,String dimension,Integer limit,Integer used,Integer requested,Instant retryAt){
        if(!enabled)return;
        if(reservationId!=null)jdbc.update("UPDATE expediente_groq_cuota_reserva SET estado='RECHAZADA',tipo_limite=?,limite_tokens=?,uso_informado=?,solicitud_informada=?,reintentar_en=?,finalizado_en=NOW() WHERE id_reserva=?",
                dimension,limit,used,requested,timestamp(retryAt),reservationId);
        else jdbc.update("INSERT INTO expediente_groq_cuota_reserva(id_reserva,modelo,estado,tokens_entrada_estimados,tokens_salida_reservados,tipo_limite,limite_tokens,uso_informado,solicitud_informada,reintentar_en,finalizado_en) VALUES (?,?,'RECHAZADA',0,0,?,?,?,?,?,NOW())",
                UUID.randomUUID(),model,dimension,limit,used,requested,timestamp(retryAt));
    }
    public void recordProviderSnapshot(String model,int limit,int remaining,Instant resetAt){if(!enabled||resetAt==null)return;int used=Math.max(0,limit-Math.max(0,remaining));jdbc.update("INSERT INTO expediente_groq_cuota_reserva(id_reserva,modelo,estado,tokens_entrada_estimados,tokens_salida_reservados,tipo_limite,limite_tokens,uso_informado,solicitud_informada,reintentar_en,finalizado_en) VALUES (?,?,'CONSUMIDA',0,0,'TPM',?,?,0,?,NOW())",UUID.randomUUID(),model,limit,used,timestamp(resetAt));}
    /** An operator-triggered resume may clear only provider blocks for which no reset was supplied. */
    public void clearUnknownProviderBlocks(String model){if(enabled)jdbc.update("UPDATE expediente_groq_cuota_reserva SET tipo_limite=NULL WHERE modelo=? AND estado='RECHAZADA' AND tipo_limite IS NOT NULL AND reintentar_en IS NULL",model);}
    private Timestamp timestamp(Instant value){return value==null?null:Timestamp.from(value);}

    private Decision denied(Instant until,Instant now,String dimension,boolean known){return new Decision(null,false,until==null?0:Math.max(0,Duration.between(now,until).toMillis()),until,dimension,known);}
    private long maxWait(long current,Instant at,Instant now){return Math.max(current,waitMillis(at,now));}
    private long waitMillis(Instant at,Instant now){return at==null?Long.MAX_VALUE:Math.max(0,Duration.between(now,at).toMillis());}
    private Instant expiryFor(List<Usage> rows,Instant now,int limit,int requested,boolean input){List<Usage> active=rows.stream().filter(r->r.created().isAfter(now.minusSeconds(60))).toList();long used=active.stream().mapToLong(r->input?(r.inputActual()==null?r.inputReserved():r.inputActual()):(r.outputActual()==null?r.outputReserved():Math.max(r.outputReserved(),r.outputActual()))).sum();for(Usage row:active){int amount=input?(row.inputActual()==null?row.inputReserved():row.inputActual()):(row.outputActual()==null?row.outputReserved():Math.max(row.outputReserved(),row.outputActual()));used-=amount;if(used+requested<=limit)return row.created().plusSeconds(60);}return null;}
    private Instant expiryForDaily(List<Usage> rows,int limit,long requested){long used=rows.stream().mapToLong(r->(long)(r.inputActual()==null?r.inputReserved():r.inputActual())+(r.outputActual()==null?r.outputReserved():r.outputActual())).sum();for(Usage row:rows){used-=(long)(row.inputActual()==null?row.inputReserved():row.inputActual())+(row.outputActual()==null?row.outputReserved():row.outputActual());if(used+requested<=limit)return row.created().plus(Duration.ofHours(24));}return null;}
}
