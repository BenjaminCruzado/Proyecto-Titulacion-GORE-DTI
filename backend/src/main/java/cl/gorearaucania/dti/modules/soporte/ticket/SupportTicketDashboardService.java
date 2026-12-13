package cl.gorearaucania.dti.modules.soporte.ticket;

import static cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketDashboardDtos.*;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SupportTicketDashboardService {
    private static final ZoneId ZONE=ZoneId.of("America/Santiago");
    private final SupportTicketDashboardRepository repository;
    public SupportTicketDashboardService(SupportTicketDashboardRepository repository){this.repository=repository;}

    public Dashboard dashboard(LocalDate from,LocalDate to) {
        if(from==null||to==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Indica las fechas inicial y final del período.");
        if(from.isAfter(to))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"La fecha inicial no puede ser posterior a la fecha final.");
        var start=from.atStartOfDay(ZONE).toOffsetDateTime();
        var until=to.plusDays(1).atStartOfDay(ZONE).toOffsetDateTime();
        var base=repository.kpis(start,until);
        var average=repository.overallResolutionAverage(start,until);
        long resolved=repository.resolvedCount(start,until);
        long length=ChronoUnit.DAYS.between(from,to)+1;
        LocalDate previousFrom=from.minusDays(length);
        LocalDate previousTo=from.minusDays(1);
        var previousStart=previousFrom.atStartOfDay(ZONE).toOffsetDateTime();
        var previousUntil=from.atStartOfDay(ZONE).toOffsetDateTime();
        var previousBase=repository.kpis(previousStart,previousUntil);
        var previousAverage=repository.overallResolutionAverage(previousStart,previousUntil);
        long previousResolved=repository.resolvedCount(previousStart,previousUntil);
        var previousKpis=new Kpis(previousBase.totalTicketsCreados(),previousBase.correosDescartados(),previousBase.ticketsDescartados(),
                previousBase.nuevosCreadosAbiertos(),previousBase.creadosEnProceso(),
                previousResolved,previousAverage.hours(),previousAverage.count());
        boolean comparisonExists=previousKpis.totalTicketsCreados()+previousKpis.correosDescartados()+previousKpis.ticketsDescartados()+
                previousKpis.nuevosCreadosAbiertos()+previousKpis.creadosEnProceso()+previousKpis.resueltosEnElPeriodo()>0;
        var comparison=new Comparison(previousFrom,previousTo,comparisonExists,previousKpis);
        long days=ChronoUnit.DAYS.between(from,to)+1;
        var bucket=days<=62?SupportTicketDashboardRepository.Bucket.DAY:
                days<=183?SupportTicketDashboardRepository.Bucket.WEEK:SupportTicketDashboardRepository.Bucket.MONTH;
        var kpis=new Kpis(base.totalTicketsCreados(),base.correosDescartados(),base.ticketsDescartados(),base.nuevosCreadosAbiertos(),
                base.creadosEnProceso(),resolved,average.hours(),average.count());
        return new Dashboard(from,to,kpis,comparison,repository.categories(start,until),repository.priorities(start,until),
                repository.trend(from,to,bucket),repository.currentWorkload(),
                repository.resolutionByCategory(start,until),repository.resolutionByPriority(start,until),
                repository.resolutionByOwner(start,until));
    }
}
