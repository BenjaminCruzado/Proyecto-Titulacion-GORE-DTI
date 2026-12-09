export interface Proveedor {
  idProveedor: number;
  rut: string;
  razonSocial: string;
  correoContacto: string | null;
}

export interface Licencia {
  idLicencia: number;
  nombreSoftware: string;
  tipoLicencia: string;
  cantidadTotal: number;
  fechaInicio: string;
  fechaVencimiento: string;
  diasAlertaPrevia: number;
  diasRestantes: number;
  estadoVigencia: 'Vigente' | 'Por Vencer' | 'Alerta <14' | 'Vencida';
  activa: boolean;
  proveedor: Proveedor;
}

export interface EventoLicencia {
  idHistorialLicencia: number;
  fechaEvento: string;
  tipoEvento: string;
  detalleObservacion: string | null;
  idFuncionario: number | null;
  funcionario: string | null;
}

export interface Pagina<T> {
  contenido: T[];
  pagina: number;
  tamano: number;
  totalElementos: number;
  totalPaginas: number;
}

export interface LicenciaPayload {
  nombreSoftware: string;
  tipoLicencia: string;
  idProveedor?: number;
  proveedorNuevo?: { rut: string; razonSocial: string; correoContacto?: string };
  cantidadTotal: number;
  fechaInicio: string;
  fechaVencimiento: string;
  diasAlertaPrevia: number;
  observacion?: string;
}

export interface RenovacionPayload {
  fechaInicio: string;
  fechaVencimiento: string;
  cantidadTotal?: number;
  diasAlertaPrevia?: number;
  observacion?: string;
}
