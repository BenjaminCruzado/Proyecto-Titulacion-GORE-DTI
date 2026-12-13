package cl.gorearaucania.dti.modules.soporte.ticket;

import java.time.LocalDate;
import java.util.List;

public final class SupportTicketDashboardDtos {
    private SupportTicketDashboardDtos() {}

    public record Dashboard(LocalDate fechaDesde, LocalDate fechaHasta, Kpis kpis, Comparison comparacion,
            List<Distribution> porCategoria, List<Distribution> porPrioridad,
            List<TrendPoint> evolucion, List<TechnicianLoad> cargaActualPorTecnico,
            List<ResolutionAverage> tiempoPorCategoria, List<ResolutionAverage> tiempoPorPrioridad,
            List<ResolutionAverage> tiempoPorResponsable) {}

    public record Kpis(long totalTicketsCreados, long correosDescartados, long ticketsDescartados,
            long nuevosCreadosAbiertos, long creadosEnProceso,
            long resueltosEnElPeriodo, Double tiempoPromedioResolucionHoras,
            long ticketsIncluidosEnPromedio) {}

    public record Comparison(LocalDate fechaDesde,LocalDate fechaHasta,boolean hayDatos,Kpis kpis) {}

    public record Distribution(String nombre, long cantidad, double porcentaje) {}
    public record TechnicianLoad(Integer idFuncionario, String nombre, long ticketsActivos, String tipo) {}
    public record TrendPoint(LocalDate periodo, long solicitudesCreadas, long solicitudesResueltas,
            long correosDescartados) {}
    public record ResolutionAverage(String nombre, long tickets, Double horasPromedio,
            long ticketsSinFechaAsignacion) {}
}
