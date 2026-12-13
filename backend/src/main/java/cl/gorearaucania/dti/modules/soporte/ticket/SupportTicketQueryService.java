package cl.gorearaucania.dti.modules.soporte.ticket;

import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketDtos.*;
import java.util.List;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SupportTicketQueryService {
    private final SupportTicketRepository repository;
    public SupportTicketQueryService(SupportTicketRepository repository){this.repository=repository;}
    public Page<Summary> list(String q,String state,int page,int size) {
        return list(q,state,null,null,null,null,null,page,size);
    }
    public Page<Summary> list(String q,String state,Integer categoryId,Integer technicianId,String priority,LocalDate from,LocalDate to,int page,int size) {
        return list(q,state,categoryId,technicianId,priority,from,to,page,size,null);
    }
    public Page<Summary> list(String q,String state,Integer categoryId,Integer technicianId,String priority,LocalDate from,LocalDate to,int page,int size,List<Long> alertTicketIds) {
        if(page<0||size<1||size>100)throw bad("Paginación inválida.");
        if(state!=null&&!state.isBlank()&&!Set.of("Nuevo","En Progreso","Resuelto","Descartado","Pendientes","Resueltos").contains(state))throw bad("El estado no pertenece al catálogo de tickets.");
        if(categoryId!=null&&(categoryId<1||!repository.categoryExists(categoryId)))throw bad("La categoría no existe.");
        if(technicianId!=null&&(technicianId<1||!repository.funcionarioExists(technicianId)))throw bad("El técnico indicado no existe.");
        if(priority!=null&&!priority.isBlank()&&!repository.priorityExists(priority))throw bad("La prioridad no pertenece al catálogo.");
        if(from!=null&&to!=null&&from.isAfter(to))throw bad("El rango de fechas es inválido: 'desde' no puede ser posterior a 'hasta'.");
        ZoneId zone=ZoneId.of("America/Santiago");
        var fromInstant=from==null?null:from.atStartOfDay(zone).toInstant();
        var untilInstant=to==null?null:to.plusDays(1).atStartOfDay(zone).toInstant();
        var filters=new TicketListFilters(q,state,categoryId,technicianId,blank(priority)?null:priority,fromInstant,untilInstant,alertTicketIds);
        int count=repository.listCount(filters);int pages=(int)Math.ceil(count/(double)size);
        return new Page<>(repository.list(filters,page,size),page,size,count,pages);
    }
    public Page<RequesterTicketSummary> requesterTickets(int requesterId,int page,int size) {
        if(page<0||size<1||size>100)throw bad("Paginación inválida.");
        if(!repository.funcionarioExists(requesterId))throw new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND,"No existe el funcionario solicitado.");
        int count=repository.requesterTicketCount(requesterId);int pages=(int)Math.ceil(count/(double)size);
        return new Page<>(repository.requesterTickets(requesterId,page,size),page,size,count,pages);
    }
    public RequesterAssociationCounts requesterAssociationCounts(){return repository.requesterAssociationCounts();}
    public Detail detail(long id){return repository.detail(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"No existe el ticket solicitado."));}
    private static boolean blank(String value){return value==null||value.isBlank();}
    private static ResponseStatusException bad(String message){return new ResponseStatusException(HttpStatus.BAD_REQUEST,message);}
}
