package cl.gorearaucania.dti.modules.soporte.ticket;

import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketDtos.*;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.security.MessageDigest;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import cl.gorearaucania.dti.common.persistence.JpaQueryExecutor;

@Service
public class SupportTicketManagementService {
    private final SupportTicketManagementRepository repo;
    private final SupportTicketLabelSyncRepository labelSync;
    private final SupportTicketMaintenanceCoordinator coordinator;
    private final JpaQueryExecutor jpa;
    @Value("${google.support-gmail.group-address:soporte@gorearaucania.cl}") private String supportAddress;
    public SupportTicketManagementService(SupportTicketManagementRepository repo,SupportTicketLabelSyncRepository labelSync,
            SupportTicketMaintenanceCoordinator coordinator,JpaQueryExecutor jpa) { this.repo=repo;this.labelSync=labelSync;this.coordinator=coordinator;this.jpa=jpa; }
    public List<Category> categories(){return repo.categories();}
    public List<Priority> priorities(){return repo.priorities();}
    public List<Technician> technicians(){return repo.technicians();}
    public List<Audit> audit(long id){ticket(id);return repo.audit(id);}
    public List<Notification> notifications(long id){ticket(id);return repo.notifications(id);}
    public List<HistoricalEvent> historicalEvents(long id){ticket(id);return repo.historicalEvents(id);}
    public List<CommunicationChannel> channels(long id){ticket(id);return repo.communicationChannels(id);}
    public GmailChannelMessage originalMessage(long id){ticket(id);return repo.originalIncomingMessage(id);}
    public Page<TimelineItem> timeline(long id,int page,int size) {
        ticket(id);
        if(page<0||size!=20)throw bad("La cronología utiliza páginas de 20 elementos.");
        long total=repo.timelineCount(id);
        return new Page<>(repo.timeline(id,page,size),page,size,total,(int)((total+size-1)/size));
    }
    public Page<GmailChannelMessage> channelMessages(long id,String channel,int page,int size) {
        ticket(id);
        if(!List.of("NORMAL","INTERNO").contains(channel))throw bad("El canal solicitado no es válido.");
        if(page<0||size!=20)throw bad("Los mensajes utilizan páginas de 20 elementos.");
        var rows=repo.channelMessages(id,channel,page,size);long total=repo.channelMessageCount(id,channel);
        return new Page<>(rows,page,size,total,(int)((total+size-1)/size));
    }

    @Transactional
    public ManagementResult communicationMode(long id,int actor,CommunicationModeChange request) {
        var t=locked(id);String next=request.mode().trim();
        if(!List.of("NORMAL","INTERNO").contains(next))throw bad("El modo de comunicación debe ser NORMAL o INTERNO.");
        if(next.equals(t.mode()))return result(t,"El ticket ya tenía ese modo de comunicación.");
        repo.updateCommunicationMode(id,next);
        repo.audit(id,actor,"Cambio_Modo_Comunicacion",t.mode(),next,null,next,null);
        String message="Modo de comunicación actualizado.";
        if("INTERNO".equals(next)) {
            var tech=assignedTechnician(t);
            var channel=ensureInternalChannel(t,tech,t.state(),null,null);
            message=channel.status().equals("ACTIVO")?message:"Modo actualizado; el canal interno está en creación y las notificaciones esperarán a que quede activo.";
        }
        return result(t,message);
    }

    @Transactional
    public HistoricalNotificationResult informHistoricalEvents(long id,int actor,HistoricalNotificationRequest request) {
        var t=locked(id);
        repo.supersedeChronologicallyIneligibleEvents(id,actor);
        if(blank(t.sender()))throw conflict("El ticket no tiene un correo de solicitante válido para informar los acontecimientos.");
        List<Long> submitted=request.eventIds();
        List<Long> ids=submitted.stream().distinct().sorted().toList();
        if(ids.size()!=submitted.size())throw bad("La selección contiene acontecimientos repetidos.");
        List<SupportTicketManagementRepository.HistoricalFact> facts=repo.lockEligibleHistoricalEvents(id,ids);
        if(facts.size()!=ids.size())throw bad("Uno o más acontecimientos no pertenecen a este ticket, no son informables o no ocurrieron en modo INTERNO.");
        facts=facts.stream().sorted(java.util.Comparator.comparing(SupportTicketManagementRepository.HistoricalFact::occurredAt).thenComparingLong(SupportTicketManagementRepository.HistoricalFact::id)).toList();
        var links=repo.historicalNotificationIds(ids);
        if(!links.isEmpty()) {
            if(links.size()==ids.size()&&links.values().stream().distinct().count()==1) {
                long existing=links.values().iterator().next();
                if(repo.linkedHistoricalEventCount(existing)>=ids.size())return receipt(repo.historicalNotification(id,existing),true);
            }
            throw conflict("Uno o más acontecimientos ya están asociados a un correo; revisa su estado antes de volver a intentar.");
        }
        for(var fact:facts)if(repo.hasReportedHistoricalEventAfter(id,fact))throw conflict("No se puede informar un acontecimiento anterior a otro ya comunicado.");
        var earlier=repo.pendingHistoricalEventsBefore(id,facts.getLast(),ids);
        if(!earlier.isEmpty()&&request.includeEarlierEvents()==null)
            return new HistoricalNotificationResult(0,"CONFIRMACION_REQUERIDA",0,"Hay acontecimientos anteriores pendientes. Elige si deseas incluirlos o superarlos.",true,earlier.stream().map(this::pendingDto).toList());
        if(Boolean.TRUE.equals(request.includeEarlierEvents())&&earlier.stream().anyMatch(f->repo.hasReportedHistoricalEventAfter(id,f)))
            throw conflict("No es posible incluir acontecimientos anteriores a otro ya comunicado. Continúa sin incluirlos para conservar el orden cronológico.");
        List<SupportTicketManagementRepository.HistoricalFact> toSend=new ArrayList<>();
        if(Boolean.TRUE.equals(request.includeEarlierEvents()))toSend.addAll(earlier);
        toSend.addAll(facts);
        toSend=toSend.stream().distinct().sorted(java.util.Comparator.comparing(SupportTicketManagementRepository.HistoricalFact::occurredAt).thenComparingLong(SupportTicketManagementRepository.HistoricalFact::id)).toList();
        if(toSend.stream().anyMatch(f->"Resolucion".equals(f.event())&&blank(f.publicDetail())))
            throw conflict("Una resolución histórica no tiene una solución pública conservada de forma segura y no puede incluirse.");
        String body=historicalMessage(t,toSend);
        String key="ticket:"+id+":historical:"+historicalDigest(toSend.stream().map(SupportTicketManagementRepository.HistoricalFact::id).toList());
        var channel=repo.ensureNormalChannel(id,t.threadId());
        if(!"ACTIVO".equals(channel.status()))throw conflict("El canal NORMAL no está activo; no se puede informar el historial hasta recuperar el hilo externo.");
        long notification=repo.enqueue(id,"INFORMACION_HISTORICA",key,t.sender(),null,
                "["+t.code()+"] Actualización de su solicitud",body,channel.gmailThreadId(),channel.id());
        repo.linkHistoricalEvents(id,toSend.stream().map(SupportTicketManagementRepository.HistoricalFact::id).toList(),notification,actor);
        if(Boolean.FALSE.equals(request.includeEarlierEvents())&&!earlier.isEmpty())repo.supersedeHistoricalEvents(id,earlier.stream().map(SupportTicketManagementRepository.HistoricalFact::id).toList(),notification,actor);
        return new HistoricalNotificationResult(notification,"PENDIENTE",toSend.size(),"Información encolada para envío al solicitante.");
    }

    @Transactional
    public HistoricalNotificationResult resolveAutomaticHistoricalDecision(long id,long notificationId,int actor,HistoricalNotificationDecisionRequest request) {
        var t=locked(id);var decision=repo.lockHistoricalDecision(id,notificationId);
        if(decision==null)throw conflict("La decisión ya fue resuelta o el envío no está esperando confirmación.");
        var earlier=repo.reservedHistoricalEvents(id,notificationId);
        if(earlier.isEmpty())throw conflict("No hay acontecimientos históricos reservados para esta decisión.");
        if(request.includeEarlierEvents()==null&&request.includedEventIds()==null)throw bad("Debes seleccionar los acontecimientos que deseas informar.");
        List<Long> submitted=request.includedEventIds();
        List<Long> selectedIds;
        if(submitted!=null){
            selectedIds=submitted.stream().distinct().sorted().toList();
            if(selectedIds.size()!=submitted.size())throw bad("La selección contiene acontecimientos repetidos.");
            Set<Long> reservedIds=earlier.stream().map(SupportTicketManagementRepository.HistoricalFact::id).collect(java.util.stream.Collectors.toSet());
            if(!reservedIds.containsAll(selectedIds))throw bad("Uno o más acontecimientos seleccionados no pertenecen a esta decisión.");
        } else {
            selectedIds=Boolean.TRUE.equals(request.includeEarlierEvents())?earlier.stream().map(SupportTicketManagementRepository.HistoricalFact::id).toList():List.of();
        }
        List<SupportTicketManagementRepository.HistoricalFact> selected=earlier.stream().filter(f->selectedIds.contains(f.id())).toList();
        if(selected.stream().anyMatch(f->repo.hasReportedHistoricalEventAfter(id,f)))
            throw conflict("No es posible incluir acontecimientos anteriores a otro ya comunicado. Desmarca esos acontecimientos para conservar el orden cronológico.");
        if(selected.stream().anyMatch(f->"Resolucion".equals(f.event())&&blank(f.publicDetail())))
            throw conflict("Una resolución histórica no tiene una solución pública conservada de forma segura y no puede incluirse.");
        boolean includeEarlier=!selected.isEmpty();
        String body=includeEarlier?historicalMessage(t,selected)+"\n\nActualización reciente:\n\n"+decision.body():decision.body();
        if(!repo.resolveHistoricalDecision(id,notificationId,actor,includeEarlier,body))throw conflict("La decisión fue procesada por otra solicitud.");
        if(request.includedEventIds()==null)repo.resolveReservedHistoricalEvents(id,notificationId,actor,Boolean.TRUE.equals(request.includeEarlierEvents()));
        else repo.resolveReservedHistoricalEvents(id,notificationId,actor,selectedIds);
        return new HistoricalNotificationResult(notificationId,"PENDIENTE",repo.linkedHistoricalEventCount(notificationId),includeEarlier?"Acontecimientos seleccionados incluidos; el correo quedó en cola.":"El correo quedó en cola sin acontecimientos anteriores.");
    }

    private HistoricalEvent pendingDto(SupportTicketManagementRepository.HistoricalFact f) {
        return new HistoricalEvent(f.id(),f.event(),f.actor(),f.oldValue(),f.newValue(),f.occurredAt(),f.publicDetail(),f.technicalOwner(),null,null,0,null,null,null,"PENDIENTE");
    }

    @Transactional
    public HistoricalNotificationResult retryHistoricalNotification(long id,long notificationId,int actor) {
        locked(id);
        SupportTicketManagementRepository.OutboxStatus current;
        try { current=repo.historicalNotification(id,notificationId); }
        catch(org.springframework.dao.EmptyResultDataAccessException ex){throw new ResponseStatusException(HttpStatus.NOT_FOUND,"No existe ese envío histórico para el ticket.");}
        if("ENVIADA".equals(current.status()))throw conflict("Este correo ya fue enviado correctamente y no se puede reintentar.");
        if("PROCESANDO".equals(current.status())||"PENDIENTE".equals(current.status()))throw conflict("El correo ya está en la cola de envío; no se debe crear otro.");
        if(!"FALLIDA".equals(current.status()))throw conflict("El estado actual del correo no permite reintentar.");
        if(repo.retryFailedHistoricalNotification(id,notificationId,actor))
            return new HistoricalNotificationResult(notificationId,"PENDIENTE",current.eventCount(),"Reintento encolado de forma segura.");
        var latest=repo.historicalNotification(id,notificationId);
        return receipt(latest,true);
    }

    @Transactional
    public ManagementResult category(long id,int actor,CategoryChange request) {
        var t=locked(id);Integer target=request.categoryId();
        if(target!=null&&!repo.categoryActive(target))throw bad("La categoría no existe o está inactiva.");
        if(java.util.Objects.equals(t.categoryId(),target))return result(t,"La categoría ya tenía ese valor.");
        String next=target==null?null:repo.categories().stream().filter(c->c.id()==target).map(Category::name).findFirst().orElseThrow();
        repo.updateCategory(id,target);repo.audit(id,actor,"Cambio_Categoria",t.category(),next,blank(request.comment())?null:request.comment().trim(),t.mode(),null);
        return result(t,"Categoría actualizada.");
    }
    @Transactional
    public ManagementResult priority(long id,int actor,PriorityChange request) {
        var t=locked(id);String next=request.priority();
        if(!repo.priorityExists(next))throw bad("La prioridad seleccionada no pertenece al catálogo de prioridad.");
        if(next.equals(t.priority()))return result(t,"La prioridad ya tenía ese valor.");
        if(!List.of("Nuevo","En Progreso").contains(t.state()))throw conflict("Solo se puede modificar la prioridad antes de resolver o descartar el ticket.");
        repo.updatePriority(id,next);repo.audit(id,actor,"Actualizacion_Prioridad",t.priority(),next,blank(request.comment())?null:request.comment().trim(),t.mode(),null);
        return result(t,"Prioridad actualizada.");
    }
    @Transactional
    public ManagementResult assign(long id,int actor,Assignment request) {
        requireWriterTransactionLock();
        var t=locked(id);Technician tech=repo.technician(request.technicianId()).orElseThrow(()->bad("El técnico debe estar activo y tener rol PersonalDTI o JefeDTI."));
        if(blank(request.comment()))throw bad("El comentario de asignación es obligatorio.");
        if(!List.of("Nuevo","En Progreso").contains(t.state()))throw conflict("No se puede asignar o reasignar un ticket resuelto o descartado.");
        if(t.priority()==null)throw conflict("Configure una prioridad válida antes de asignar un técnico.");
        Integer categoryId=request.categoryId();
        if(categoryId==null||!repo.categoryActive(categoryId))throw bad("Seleccione una categoría activa antes de asignar un técnico.");
        if(t.technicianId()!=null&&t.technicianId()==tech.id())throw conflict("El técnico seleccionado ya está asignado.");
        boolean initial=t.technicianId()==null;
        String mode=initial?(request.communicationMode()==null?(blank(t.mode())?"NORMAL":t.mode()):request.communicationMode()):t.mode();
        HistorySelection history="NORMAL".equals(mode)?prepareHistorySelection(id,actor,request.historicalEventIds(),request.includedHistoricalEventIds()):HistorySelection.empty();
        if(!java.util.Objects.equals(t.categoryId(),categoryId)){
            String categoryName=repo.categories().stream().filter(c->c.id()==categoryId).map(Category::name).findFirst().orElseThrow();
            repo.updateCategory(id,categoryId);repo.audit(id,actor,"Cambio_Categoria",t.category(),categoryName,request.comment().trim(),t.mode(),null);
        }
        repo.updateAssignment(id,tech.id(),mode,initial&&"Nuevo".equals(t.state()));
        if(initial&&"Nuevo".equals(t.state()))labelSync.enqueueTicket(id,"PROCESADO");
        repo.auditAssignment(id,actor,initial?"Asignacion_Tecnico":"Reasignacion_Tecnico",t.technician(),tech.name(),request.comment().trim(),mode,tech.id());
        if(initial&&"Nuevo".equals(t.state()))repo.audit(id,actor,"Cambio_Estado","Nuevo","En Progreso",request.comment().trim(),mode,null);
        if(initial)enqueueInitialAssignment(t,tech,mode,request.comment().trim(),actor,history);else enqueueReassignment(t,tech,request.comment().trim(),actor,history);
        return new ManagementResult(id,initial&&"Nuevo".equals(t.state())?"En Progreso":t.state(),initial?"Técnico asignado y atención iniciada; notificación en cola.":"Técnico reasignado; notificación en cola.");
    }
    @Transactional
    public ManagementResult transition(long id,int actor,StateChange request) {
        requireWriterTransactionLock();
        var t=locked(id);String target=request.state()==null?"":request.state().trim();String comment=clean(request.comment());String solution=clean(request.solution());
        boolean valid=switch(t.state()+"->"+target){case "Nuevo->En Progreso","En Progreso->Resuelto","Resuelto->En Progreso","Nuevo->Descartado","Descartado->Nuevo"->true;default->false;};
        if(!valid)throw conflict("Transición de estado no permitida: "+t.state()+" → "+target+".");
        if("En Progreso".equals(target)&&t.priority()==null)throw conflict("Defina una prioridad válida antes de iniciar la atención.");
        if("En Progreso".equals(target)&&t.technicianId()==null)throw conflict("Asigne un técnico antes de iniciar la atención.");
        if("Resuelto".equals(target)&&solution.isBlank())throw bad("Registre la solución antes de resolver el ticket.");
        if(List.of("En Progreso","Descartado","Nuevo").contains(target)&&comment.isBlank())throw bad("El comentario de esta transición es obligatorio.");
        boolean initialAssignment="En Progreso".equals(target)&&"Nuevo".equals(t.state())&&t.technicianId()!=null;
        boolean notifiesRequester="NORMAL".equals(t.mode())&&("Resuelto".equals(target)||"En Progreso".equals(target)&&("Resuelto".equals(t.state())||initialAssignment));
        HistorySelection history=notifiesRequester?prepareHistorySelection(id,actor,request.historicalEventIds(),request.includedHistoricalEventIds()):HistorySelection.empty();
        String auditComment="Resuelto".equals(target)?("Solución: "+solution+(comment.isBlank()?"":"\nComentario: "+comment)):comment;
        repo.updateState(id,target,"Resuelto".equals(target)?solution:null);
        labelSync.enqueueTicket(id,SupportTicketLabelSyncService.labelForState(target));
        String event="Resuelto".equals(target)?"Resolucion":"Resuelto".equals(t.state())?"Reapertura":"Nuevo".equals(target)&&"Descartado".equals(t.state())?"Cambio_Estado":"Descartado".equals(target)?"Descarte":"Cambio_Estado";
        if("Resuelto".equals(target)) {
            repo.auditResolution(id,actor,t.state(),target,auditComment,t.mode(),solution,t.technicianId(),t.technician());
            repo.audit(id,actor,"Nota_Interna",null,null,solution,t.mode(),null);
        } else {
            repo.audit(id,actor,event,t.state(),target,auditComment,t.mode(),null,null);
        }
        if("Resuelto".equals(target))enqueueResolution(t,solution,actor,history);
        if(initialAssignment) {
            Technician tech=repo.technician(t.technicianId()).orElseThrow(()->conflict("El técnico asignado ya no está activo o no tiene un rol elegible."));
            enqueueInitialAssignment(t,tech,t.mode(),comment,actor,history);
        }
        if("En Progreso".equals(target)&&"Resuelto".equals(t.state()))enqueueReopen(t,auditComment,actor,history);
        return new ManagementResult(id,target,notifiesRequester?"Estado actualizado y notificación al solicitante en cola.":"Estado actualizado.");
    }
    @Transactional
    public ManagementResult comment(long id,int actor,InternalComment request) {
        var t=locked(id);String comment=request.comment().trim();repo.audit(id,actor,"Nota_Interna",null,null,comment,t.mode(),null);
        return result(t,"Comentario interno registrado.");
    }
    private void enqueueInitialAssignment(SupportTicketManagementRepository.Ticket t,Technician tech,String mode,String comment,int actor,HistorySelection history) {
        if("INTERNO".equals(mode)) {ensureInternalChannel(t,tech,"En Progreso","ASIGNACION","Asignación inicial a "+tech.name()+".");return;}
        var channel=repo.ensureNormalChannel(t.id(),t.threadId());
        String subject="["+t.code()+"] Solicitud en atención";
        String body="Su solicitud fue registrada y será gestionada por el equipo de soporte.\n\nTicket: "+t.code()+"\nAsunto: "+t.subject()+"\nEstado: En Progreso\nTécnico responsable: "+tech.name()+"\nPrioridad: "+t.priority()+"\n\nResponda este mismo correo para agregar antecedentes.\nMesa de Soporte";
        enqueueNormalToParties(t,channel.id(),"ASIGNACION","ticket:"+t.id()+":assign:"+UUID.randomUUID(),actor,
                t.sender(),addresses(tech.email(),supportAddress),subject,body,channel.gmailThreadId(),history);
    }
    private void enqueueReassignment(SupportTicketManagementRepository.Ticket t,Technician tech,String comment,int actor,HistorySelection history) {
        boolean normal="NORMAL".equals(t.mode());
        if(!normal) {ensureInternalChannel(t,tech,"En Progreso","REASIGNACION","El ticket fue reasignado al técnico responsable vigente.");return;}
        var channel=repo.ensureNormalChannel(t.id(),t.threadId());
        String body="El responsable de atención de su solicitud cambió.\n\nTicket: "+t.code()+"\nAsunto: "+t.subject()+"\nNuevo técnico responsable: "+tech.name()+"\n\nMesa de Soporte";
        enqueueNormalToParties(t,channel.id(),"REASIGNACION","ticket:"+t.id()+":reassign:"+UUID.randomUUID(),actor,
                t.sender(),addresses(tech.email(),supportAddress),"["+t.code()+"] Ticket reasignado",body,channel.gmailThreadId(),history);
    }
    private void enqueueReopen(SupportTicketManagementRepository.Ticket t,String comment,int actor,HistorySelection history) {
        Technician technician=assignedTechnician(t);
        boolean normal="NORMAL".equals(t.mode());
        if(!normal) {ensureInternalChannel(t,technician,"En Progreso","REAPERTURA","El ticket fue reabierto para continuar su atención.");return;}
        var channel=repo.ensureNormalChannel(t.id(),t.threadId());
        String body="El ticket "+t.code()+" fue reabierto y volvió a En Progreso.\nAsunto: "+t.subject()+"\nTécnico responsable: "+(technician==null?"No disponible":technician.name())+"\n\nMesa de Soporte";
        enqueueNormalToParties(t,channel.id(),"REAPERTURA","ticket:"+t.id()+":reopen:"+UUID.randomUUID(),actor,
                t.sender(),addresses(technician==null?null:technician.email(),supportAddress),"["+t.code()+"] Solicitud reabierta",body,channel.gmailThreadId(),history);
    }
    private void enqueueResolution(SupportTicketManagementRepository.Ticket t,String solution,int actor,HistorySelection history) {
        Technician technician=assignedTechnician(t);boolean normal="NORMAL".equals(t.mode());
        if(!normal) {ensureInternalChannel(t,technician,"Resuelto","RESOLUCION","El ticket fue resuelto. Solución: "+solution);return;}
        var channel=repo.ensureNormalChannel(t.id(),t.threadId());
        String body="Su solicitud fue marcada como resuelta.\n\nTicket: "+t.code()+"\nAsunto: "+t.subject()+"\nTécnico responsable: "+(technician==null?"No disponible":technician.name())+"\nSolución:\n"+solution+"\n\nSi el inconveniente persiste, responda este mismo correo.\nMesa de Soporte";
        enqueueNormalToParties(t,channel.id(),"RESOLUCION","ticket:"+t.id()+":RESOLUCION:"+UUID.randomUUID(),actor,t.sender(),
                addresses(technician==null?null:technician.email(),supportAddress),"["+t.code()+"] Solicitud resuelta",body,channel.gmailThreadId(),history);
    }
    private void enqueueNormalToParties(SupportTicketManagementRepository.Ticket t,long channelId,String event,String key,int actor,String preferredTo,
            List<String> copies,String subject,String body,String threadId,HistorySelection history) {
        List<SupportTicketManagementRepository.HistoricalFact> selected=history.selected();
        String finalBody=selected.isEmpty()?body:historicalMessage(t,selected)+"\n\nActualización reciente:\n\n"+body;
        enqueueToParties(t,channelId,event,key,preferredTo,copies,subject,finalBody,threadId,"PENDIENTE");
        if(!history.candidates().isEmpty()) {
            long notificationId=repo.notificationIdByKey(key);
            List<Long> includedIds=selected.stream().map(SupportTicketManagementRepository.HistoricalFact::id).toList();
            List<Long> omittedIds=history.candidates().stream().map(SupportTicketManagementRepository.HistoricalFact::id).filter(id->!includedIds.contains(id)).toList();
            if(!includedIds.isEmpty())repo.linkHistoricalEvents(t.id(),includedIds,notificationId,actor);
            if(!omittedIds.isEmpty())repo.supersedeHistoricalEvents(t.id(),omittedIds,notificationId,actor);
        }
    }
    private HistorySelection prepareHistorySelection(long ticketId,int actor,List<Long> consideredIds,List<Long> includedIds) {
        repo.supersedeChronologicallyIneligibleEvents(ticketId,actor);
        List<SupportTicketManagementRepository.HistoricalFact> candidates=repo.pendingHistoricalEvents(ticketId);
        List<Long> actualIds=candidates.stream().map(SupportTicketManagementRepository.HistoricalFact::id).sorted().toList();
        List<Long> snapshot=consideredIds==null?List.of():consideredIds.stream().distinct().sorted().toList();
        List<Long> selected=includedIds==null?List.of():includedIds.stream().distinct().sorted().toList();
        if(consideredIds!=null&&snapshot.size()!=consideredIds.size())throw bad("La lista de acontecimientos revisados contiene elementos repetidos.");
        if(includedIds!=null&&selected.size()!=includedIds.size())throw bad("La selección contiene acontecimientos repetidos.");
        if(!actualIds.equals(snapshot))throw conflict("Los acontecimientos pendientes cambiaron desde que abriste la confirmación. Actualiza la lista y vuelve a revisar la selección.");
        if(!snapshot.containsAll(selected))throw bad("Uno o más acontecimientos seleccionados ya no están pendientes para este ticket.");
        List<SupportTicketManagementRepository.HistoricalFact> selectedFacts=candidates.stream().filter(fact->selected.contains(fact.id())).toList();
        if(selectedFacts.stream().anyMatch(fact->repo.hasReportedHistoricalEventAfter(ticketId,fact)))
            throw conflict("No se puede incluir un acontecimiento anterior a otro ya informado. Actualiza la lista y vuelve a revisar la selección.");
        if(selectedFacts.stream().anyMatch(fact->"Resolucion".equals(fact.event())&&blank(fact.publicDetail())))
            throw conflict("Una resolución anterior no conserva una solución pública segura y no puede incluirse.");
        return new HistorySelection(candidates,selectedFacts);
    }
    private SupportTicketManagementRepository.ChannelEnsure ensureInternalChannel(SupportTicketManagementRepository.Ticket t,Technician tech,String state,String event,String eventSummary) {
        var channel=repo.ensureInternalChannel(t.id());
        if(channel.created()) {
            String subject="["+t.code()+"] Coordinación interna de Mesa de Soporte";
            String excerpt=repo.originalRequestExcerpt(t.id(),1500);
            String body="Resumen para coordinación interna DTI\n\nTicket: "+t.code()+"\nAsunto: "+(t.subject()==null?"(Sin asunto)":t.subject())+
                    "\nEstado: "+state+"\nPrioridad: "+(t.priority()==null?"Sin prioridad":t.priority())+
                    (t.category()==null?"":"\nCategoría: "+t.category())+
                    "\nTécnico responsable: "+(tech==null?"Pendiente de asignación":tech.name())+
                    (blank(excerpt)?"":"\n\nAntecedentes (extracto del correo original):\n"+excerpt)+
                    (eventSummary==null?"":"\n\nAcontecimiento: "+eventSummary)+"\n\nCanal privado DTI. No reenviar al solicitante.";
            enqueueToParties(t,channel.id(),"INICIALIZACION_INTERNA","ticket:"+t.id()+":internal-channel:init",tech==null?supportAddress:tech.email(),
                    tech==null?List.of():addresses(supportAddress),subject,body,null);
        } else if(event!=null) {
            String body="Ticket: "+t.code()+"\nAsunto: "+t.subject()+"\nTécnico responsable: "+(tech==null?"No disponible":tech.name())+"\n"+eventSummary+"\n\nCanal privado DTI.";
            enqueueToParties(t,channel.id(),event,"ticket:"+t.id()+":internal-event:"+UUID.randomUUID(),tech==null?supportAddress:tech.email(),
                    tech==null?List.of():addresses(supportAddress),"["+t.code()+"] Actualización interna",body,channel.gmailThreadId());
        }
        return channel;
    }
    private Technician assignedTechnician(SupportTicketManagementRepository.Ticket t) {
        return t.technicianId()==null?null:repo.assignedTechnician(t.technicianId()).orElse(null);
    }
    private static String historicalMessage(SupportTicketManagementRepository.Ticket ticket,List<SupportTicketManagementRepository.HistoricalFact> facts) {
        DateTimeFormatter date=DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.of("America/Santiago"));
        StringBuilder body=new StringBuilder("Hola,\n\nCompartimos una actualización de su solicitud de soporte.\n\nTicket: ")
                .append(ticket.code()).append("\nAsunto: ").append(ticket.subject()==null?"(Sin asunto)":ticket.subject()).append("\n\nHistorial informado:\n");
        int number=1;
        for(var fact:facts) {
            body.append("\n").append(number++).append(". ").append(date.format(fact.occurredAt())).append("\n");
            switch(fact.event()) {
                case "Asignacion_Tecnico" -> body.append("Se asignó la atención a ").append(valueOrUnknown(fact.newValue())).append(".");
                case "Reasignacion_Tecnico" -> body.append("El responsable cambió de ").append(valueOrUnknown(fact.oldValue()))
                        .append(" a ").append(valueOrUnknown(fact.newValue())).append(".");
                case "Resolucion" -> {if(!blank(fact.technicalOwner()))body.append("Técnico responsable: ").append(fact.technicalOwner()).append(".\n");body.append("La solicitud fue resuelta. Solución registrada:\n").append(fact.publicDetail().trim());}
                default -> throw new IllegalArgumentException("Evento histórico no permitido.");
            }
            body.append('\n');
        }
        return body.append("\nSaludos,\nMesa de Soporte").toString();
    }
    private static String valueOrUnknown(String value){return blank(value)?"responsable no disponible":value.trim();}
    private static String historicalDigest(List<Long> ids) {
        try {
            byte[] digest=MessageDigest.getInstance("SHA-256").digest(ids.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(",")).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch(java.security.NoSuchAlgorithmException ex){throw new IllegalStateException("SHA-256 no está disponible.",ex);}
    }
    private static HistoricalNotificationResult receipt(SupportTicketManagementRepository.OutboxStatus status,boolean existing) {
        return new HistoricalNotificationResult(status.id(),status.status(),status.eventCount(),existing?"Este conjunto ya tiene un correo asociado; se conserva su estado actual.":"Estado actual del correo histórico.");
    }
    private void enqueueToParties(SupportTicketManagementRepository.Ticket t,long channelId,String event,String key,String preferredTo,
            List<String> copyCandidates,String subject,String body,String threadId) {
        enqueueToParties(t,channelId,event,key,preferredTo,copyCandidates,subject,body,threadId,"PENDIENTE");
    }
    private void enqueueToParties(SupportTicketManagementRepository.Ticket t,long channelId,String event,String key,String preferredTo,
            List<String> copyCandidates,String subject,String body,String threadId,String initialStatus) {
        LinkedHashSet<String> recipients=new LinkedHashSet<>();
        if(!blank(preferredTo))recipients.add(preferredTo.trim());
        if(copyCandidates!=null)for(String address:copyCandidates)if(!blank(address))recipients.add(address.trim());
        if(recipients.isEmpty())return;
        String to=recipients.iterator().next();List<String> copies=new ArrayList<>(recipients);copies.removeFirst();
        if("PENDIENTE".equals(initialStatus))repo.enqueue(t.id(),event,key,to,copies.isEmpty()?null:String.join(",",copies),subject,body,threadId,channelId);
        else repo.enqueue(t.id(),event,key,to,copies.isEmpty()?null:String.join(",",copies),subject,body,threadId,channelId,initialStatus);
    }
    private SupportTicketManagementRepository.Ticket locked(long id){return ticketForUpdate(id);}
    private SupportTicketManagementRepository.Ticket ticketForUpdate(long id){return repo.lockTicket(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"No existe el ticket solicitado."));}
    private void ticket(long id){if(repo.lockTicket(id).isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"No existe el ticket solicitado.");}
    private static ManagementResult result(SupportTicketManagementRepository.Ticket t,String message){return new ManagementResult(t.id(),t.state(),message);}
    private record HistorySelection(List<SupportTicketManagementRepository.HistoricalFact> candidates,List<SupportTicketManagementRepository.HistoricalFact> selected) {
        private static HistorySelection empty(){return new HistorySelection(List.of(),List.of());}
    }
    private void requireWriterTransactionLock(){if(!coordinator.tryWithWriterTransactionLock(jpa))throw conflict("Mesa de Soporte está en reinicio. La operación no se guardó; vuelve a intentarlo al finalizar.");}
    private static List<String> addresses(String... values){return java.util.Arrays.asList(values);}
    private static boolean blank(String value){return value==null||value.isBlank();}
    private static String clean(String value){return value==null?"":value.trim();}
    private static ResponseStatusException bad(String m){return new ResponseStatusException(HttpStatus.BAD_REQUEST,m);}
    private static ResponseStatusException conflict(String m){return new ResponseStatusException(HttpStatus.CONFLICT,m);}
}
