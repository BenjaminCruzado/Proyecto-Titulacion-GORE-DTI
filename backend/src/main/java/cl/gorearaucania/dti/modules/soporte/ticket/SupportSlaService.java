package cl.gorearaucania.dti.modules.soporte.ticket;

import static cl.gorearaucania.dti.modules.soporte.ticket.SupportSlaDtos.*;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SupportSlaService {
    private static final Set<String> FILTERS=Set.of("NUEVO_INGRESO","ASIGNACION_PREVENTIVA","ASIGNACION_VENCIDA","SLA_PREVENTIVO","SLA_INCUMPLIDO");
    private final SupportSlaRepository repository;
    public SupportSlaService(SupportSlaRepository repository){this.repository=repository;}
    public Configuration configuration(){return repository.configuration();}
    public List<Audit> audit(){return repository.audit();}

    @Transactional
    public Configuration update(ConfigurationUpdate request,int actor){
        Configuration before=repository.lockConfiguration();
        if(before.horasMaximasAsignacion()==request.horasMaximasAsignacion()
                &&before.porcentajeAlertaPreventiva()==request.porcentajeAlertaPreventiva()
                &&before.horasMaximasResolucion().get("Baja")==request.horasResolucionBaja()
                &&before.horasMaximasResolucion().get("Media")==request.horasResolucionMedia()
                &&before.horasMaximasResolucion().get("Alta")==request.horasResolucionAlta()
                &&before.horasMaximasResolucion().get("Critica")==request.horasResolucionCritica())return before;
        repository.update(request,actor);
        Configuration after=repository.configuration();
        repository.audit(actor,before,after);
        return after;
    }

    public AlertSummary alerts(){
        Instant now=Instant.now();Configuration config=repository.configuration();
        List<Alert> alerts=repository.activeCandidates().stream().map(candidate->alert(candidate,config,now))
                .filter(java.util.Objects::nonNull)
                .sorted(Comparator.comparingInt((Alert a)->severity(a.tipo())).reversed()
                        .thenComparing(Alert::inicioReloj,Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Alert::codigoTicket)).toList();
        return new AlertSummary(alerts.stream().map(Alert::ticketId).distinct().count(),alerts);
    }
    public List<Long> ticketIdsForFilter(String filter){
        if(filter==null||filter.isBlank())return null;
        if(!FILTERS.contains(filter))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"El filtro de alerta no es válido.");
        return alerts().alertas().stream().filter(alert->filter.equals(alert.tipo())).map(Alert::ticketId).toList();
    }
    private Alert alert(SupportSlaRepository.AlertCandidate c,Configuration config,Instant now){
        if("Nuevo".equals(c.state())){
            if(!c.unassigned()||c.assignmentStartedAt()==null)return null;
            double elapsed=elapsed(c.assignmentStartedAt(),now);double percent=elapsed*100.0/config.horasMaximasAsignacion();
            if(percent>=100)return new Alert(c.id(),c.code(),c.subject(),c.state(),c.priority(),"ASIGNACION_VENCIDA","Plazo de asignación incumplido",c.assignmentStartedAt(),elapsed,config.horasMaximasAsignacion(),100);
            if(percent>=config.porcentajeAlertaPreventiva())return new Alert(c.id(),c.code(),c.subject(),c.state(),c.priority(),"ASIGNACION_PREVENTIVA","Próximo al plazo de asignación",c.assignmentStartedAt(),elapsed,config.horasMaximasAsignacion(),config.porcentajeAlertaPreventiva());
            return new Alert(c.id(),c.code(),c.subject(),c.state(),c.priority(),"NUEVO_INGRESO","Ticket nuevo pendiente de asignación",c.assignmentStartedAt(),elapsed,config.horasMaximasAsignacion(),null);
        }
        if(!"En Progreso".equals(c.state())||c.priority()==null)return null;
        Instant start=c.lastReopenedAt()!=null?c.lastReopenedAt():c.firstAssignmentAt();
        Integer limit=config.horasMaximasResolucion().get(c.priority());
        if(start==null||limit==null||limit<1)return null;
        double elapsed=elapsed(start,now);double percent=elapsed*100.0/limit;
        if(percent>=100)return new Alert(c.id(),c.code(),c.subject(),c.state(),c.priority(),"SLA_INCUMPLIDO","SLA de resolución incumplido",start,elapsed,limit,100);
        if(percent>=config.porcentajeAlertaPreventiva())return new Alert(c.id(),c.code(),c.subject(),c.state(),c.priority(),"SLA_PREVENTIVO","Próximo al límite de resolución",start,elapsed,limit,config.porcentajeAlertaPreventiva());
        return null;
    }
    private static double elapsed(Instant start,Instant now){return start==null?0:Math.max(0,Duration.between(start,now).toMillis()/3_600_000.0);}
    private static int severity(String type){return switch(type){case "ASIGNACION_VENCIDA","SLA_INCUMPLIDO"->3;case "ASIGNACION_PREVENTIVA","SLA_PREVENTIVO"->2;default->1;};}
}
