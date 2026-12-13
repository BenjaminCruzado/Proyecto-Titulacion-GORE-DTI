package cl.gorearaucania.dti.modules.soporte.ticket;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class SupportTicketDashboardServiceTest {
    private SupportTicketDashboardRepository repository;
    private SupportTicketDashboardService service;
    @BeforeEach void setup(){repository=mock(SupportTicketDashboardRepository.class);service=new SupportTicketDashboardService(repository);}

    @Test void rejectsNullOrReversedRangesBeforeQuerying(){
        assertEquals(400,assertThrows(ResponseStatusException.class,()->service.dashboard(null,LocalDate.now())).getStatusCode().value());
        assertEquals(400,assertThrows(ResponseStatusException.class,()->service.dashboard(LocalDate.parse("2026-12-02"),LocalDate.parse("2026-12-01"))).getStatusCode().value());
        verifyNoInteractions(repository);
    }

    @Test void appliesSantiagoCalendarDaysAndUsesMonthlyBucketsForLongHistoricalRanges(){
        LocalDate from=LocalDate.parse("2026-03-01"),to=LocalDate.parse("2026-03-31");
        OffsetDateTime start=from.atStartOfDay(ZoneId.of("America/Santiago")).toOffsetDateTime();
        OffsetDateTime until=to.plusDays(1).atStartOfDay(ZoneId.of("America/Santiago")).toOffsetDateTime();
        when(repository.kpis(any(),any())).thenReturn(new SupportTicketDashboardDtos.Kpis(3,1,0,2,1,0,null,0));
        when(repository.overallResolutionAverage(any(),any())).thenReturn(new SupportTicketDashboardRepository.Average(1,4.5));
        when(repository.resolvedCount(any(),any())).thenReturn(1L);
        when(repository.categories(any(),any())).thenReturn(List.of());when(repository.priorities(any(),any())).thenReturn(List.of());
        when(repository.trend(from,to,SupportTicketDashboardRepository.Bucket.DAY)).thenReturn(List.of());
        when(repository.currentWorkload()).thenReturn(List.of());when(repository.resolutionByCategory(any(),any())).thenReturn(List.of());
        when(repository.resolutionByPriority(any(),any())).thenReturn(List.of());when(repository.resolutionByOwner(any(),any())).thenReturn(List.of());

        var result=service.dashboard(from,to);

        assertEquals(from,result.fechaDesde());assertEquals(to,result.fechaHasta());
        assertEquals(3,result.kpis().totalTicketsCreados());assertEquals(1,result.kpis().correosDescartados());
        assertEquals(2,result.kpis().nuevosCreadosAbiertos());assertEquals(4.5,result.kpis().tiempoPromedioResolucionHoras());
        verify(repository).kpis(start,until);verify(repository).categories(start,until);verify(repository).trend(from,to,SupportTicketDashboardRepository.Bucket.DAY);
    }

    @Test void comparisonCoversSameLengthImmediatelyPrecedingWindow(){
        LocalDate from=LocalDate.parse("2026-10-01"),to=LocalDate.parse("2026-10-31");
        when(repository.kpis(any(),any())).thenReturn(new SupportTicketDashboardDtos.Kpis(0,0,0,0,0,0,null,0));
        when(repository.overallResolutionAverage(any(),any())).thenReturn(new SupportTicketDashboardRepository.Average(0,null));
        when(repository.resolvedCount(any(),any())).thenReturn(0L);when(repository.categories(any(),any())).thenReturn(List.of());
        when(repository.priorities(any(),any())).thenReturn(List.of());when(repository.trend(any(),any(),any())).thenReturn(List.of());
        when(repository.currentWorkload()).thenReturn(List.of());when(repository.resolutionByCategory(any(),any())).thenReturn(List.of());
        when(repository.resolutionByPriority(any(),any())).thenReturn(List.of());when(repository.resolutionByOwner(any(),any())).thenReturn(List.of());
        var result=service.dashboard(from,to);
        assertEquals(LocalDate.parse("2026-08-31"),result.comparacion().fechaDesde());assertEquals(LocalDate.parse("2026-09-30"),result.comparacion().fechaHasta());
        assertFalse(result.comparacion().hayDatos());
    }
}
