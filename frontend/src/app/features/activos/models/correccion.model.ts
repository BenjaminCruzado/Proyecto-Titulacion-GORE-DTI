export interface SolicitudCorreccion {
  idCorreccion: number; idAsignacion: number; idActivo: number; tipoEquipo: string; categoriaEquipo: string;
  marca: string; modelo: string; numeroSerie: string | null; identificadorVisual: string | null;
  idFuncionario: number; funcionario: string; rut: string; idSolicitante: number; solicitante: string;
  fechaSolicitud: string; motivo: string; estado: 'Pendiente' | 'Aprobada' | 'Rechazada' | 'Cancelada';
  idResolutor: number | null; resolutor: string | null; fechaRespuesta: string | null; motivoRechazo: string | null;
}
export interface PaginaCorrecciones { contenido: SolicitudCorreccion[]; pagina: number; tamano: number; totalElementos: number; totalPaginas: number; }
export interface PeriodoCustodia { idAsignacion: number; idActivo: number; funcionario: string; rut: string; fechaAsignacion: string; fechaTermino: string | null; vigente: boolean; }
export interface HojaVida { idActivo: number; tipoEquipo: string; periodos: PeriodoCustodia[]; }
