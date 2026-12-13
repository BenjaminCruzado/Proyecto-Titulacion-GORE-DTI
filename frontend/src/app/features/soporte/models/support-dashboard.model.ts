export interface SupportDashboard {
  fechaDesde: string;
  fechaHasta: string;
  kpis: SupportDashboardKpis;
  comparacion: { fechaDesde: string; fechaHasta: string; hayDatos: boolean; kpis: SupportDashboardKpis };
  porCategoria: SupportDashboardDistribution[];
  porPrioridad: SupportDashboardDistribution[];
  evolucion: { periodo: string; solicitudesCreadas: number; solicitudesResueltas: number; correosDescartados: number }[];
  cargaActualPorTecnico: { idFuncionario: number | null; nombre: string; ticketsActivos: number; tipo: 'TECNICO' | 'SIN_TECNICO' }[];
  tiempoPorCategoria: SupportDashboardAverage[];
  tiempoPorPrioridad: SupportDashboardAverage[];
  tiempoPorResponsable: SupportDashboardAverage[];
}

export interface SupportDashboardKpis {
  totalTicketsCreados: number;
  correosDescartados: number;
  ticketsDescartados: number;
  nuevosCreadosAbiertos: number;
  creadosEnProceso: number;
  resueltosEnElPeriodo: number;
  tiempoPromedioResolucionHoras: number | null;
  ticketsIncluidosEnPromedio: number;
}

export interface SupportDashboardDistribution { nombre: string; cantidad: number; porcentaje: number; }
export interface SupportDashboardAverage { nombre: string; tickets: number; horasPromedio: number | null; ticketsSinFechaAsignacion: number; }
