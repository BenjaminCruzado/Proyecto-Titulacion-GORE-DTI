export interface AsignacionVigente {
  idAsignacion: number;
  idActivo: number;
  identificadorVisual: string | null;
  tipoEquipo: string;
  categoriaEquipo: 'Principal' | 'Accesorio';
  marca: string;
  modelo: string;
  numeroSerie: string | null;
  idFuncionario: number;
  funcionario: string;
  rut: string;
  estadoOperativo: string;
  fechaEntrega: string;
}

export interface PaginaAsignaciones {
  contenido: AsignacionVigente[];
  pagina: number;
  tamano: number;
  totalElementos: number;
  totalPaginas: number;
}

export interface DevolucionActivoRequest {
  motivo: string;
  destino: 'STOCK' | 'BODEGA_DTI';
  observacion?: string;
}
