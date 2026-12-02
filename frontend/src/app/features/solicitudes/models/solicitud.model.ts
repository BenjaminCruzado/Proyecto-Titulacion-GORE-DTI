export type JsonValue = string | number | boolean | null | JsonValue[] | { [key: string]: JsonValue };

export type TipoSolicitud = 'Habilitacion' | 'Modificacion' | 'Deshabilitacion';
export type FiltroTipoSolicitud = '' | TipoSolicitud;
export type EstadoSolicitud = 'Recibida' | 'Pendiente' | 'Procesada' | 'En Proceso' | 'Rechazado';

export interface SolicitudResumen {
  idSolicitud: number;
  codigoSolicitud: string;
  tipoSolicitud: TipoSolicitud;
  rutFuncionario: string | null;
  nombreFuncionario: string | null;
  estadoSolicitud: EstadoSolicitud;
  fechaRecepcion: string;
}

export interface SolicitudPagina {
  contenido: SolicitudResumen[];
  pagina: number;
  tamano: number;
  totalElementos: number;
  totalPaginas: number;
}

export interface SolicitudDetalle {
  idSolicitud: number;
  codigoSolicitud: string;
  tipoSolicitud: TipoSolicitud;
  estadoSolicitud: EstadoSolicitud;
  fechaRecepcion: string;
  datosJsonRecibidos: JsonValue;
  resultadoProcesado?: JsonValue | null;
}

export type DecisionPreparacion = 'PENDIENTE' | 'HABILITAR' | 'NO_HABILITAR';

export interface SolicitudPreparacion {
  schemaVersion: 1;
  revision?: number;
  usuario: {
    rut: string;
    primerNombre: string;
    segundoNombre: string;
    primerApellido: string;
    segundoApellido: string;
    telefonoPersonal: string;
    correoPersonal: string;
    correoInstitucional: string;
    fechaIngreso: string;
    calidadJuridica: string;
    cargo: string;
    pisoUbicacion?: string | null;
    codigoMethasys?: number | null;
    busquedaUnidad: string;
    busquedaJefe: string;
    idUnidadOrg: number | null;
    idJefeDirecto: number | null;
    trazabilidad?: Record<string, {
      originalJanis: string | null;
      valorInicial: string | null;
      coincidenciaAutomatica: string | null;
      valorFinal: string | null;
      corregidoManualmente: boolean;
    }>;
  };
  accesos: PreparacionRecurso[];
  intranets: PreparacionRecurso[];
  plataformas: PreparacionPerfilPlataforma[];
  gruposCorreo: PreparacionGrupoCorreo[];
  carpetas: PreparacionCarpeta[];
  methasys: PreparacionMethasys[];
}

export type UsuarioPreparacion = SolicitudPreparacion['usuario'];

export interface PreparacionRecurso {
  claveOrigen: string;
  codigo: string;
  idSistema: number | null;
  decision: DecisionPreparacion;
}

export interface PreparacionPerfilPlataforma extends PreparacionRecurso {
  perfil: string;
}

export interface PreparacionGrupoCorreo {
  clavesOrigen: string[];
  nombre: string;
  correo: string;
  idGrupoCorreo: number | null;
  decision: DecisionPreparacion;
}

export interface PreparacionCarpeta extends PreparacionRecurso {
  permisoSolicitado: string;
  /** Permiso final elegido por DTI. Opcional para leer progresos antiguos. */
  permisoPreparado?: string;
}

export interface PreparacionMethasys {
  idSistema: number;
  codigo: string;
  decision: DecisionPreparacion;
}
