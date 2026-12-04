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
  aprobacion?: {
    idFuncionarioResponsable: number | null;
    nombreResponsable: string | null;
    fechaProcesamiento: string | null;
  } | null;
}

export type DecisionPreparacion = 'PENDIENTE' | 'HABILITAR' | 'NO_HABILITAR';

export interface SolicitudPreparacion {
  schemaVersion: 1 | 2;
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
    fechaIngreso: string | null;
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
  /** Decisiones sobre recursos del catálogo que DTI incorporó fuera de la solicitud original. */
  accesosDirectos?: PreparacionAccesoDirecto[];
  gruposCorreoDirectos?: PreparacionGrupoCorreoDirecto[];
  /** Solo se usa en progresos históricos con schemaVersion 1. */
  methasys?: PreparacionMethasys[];
  methasysDirectos?: PreparacionMethasys[];
  /** Única fuente de verdad Methasys para schemaVersion 2. */
  methasysSeleccion?: PreparacionMethasysSeleccion;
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

export type FuenteAccesoDirecto = 'accesos' | 'intranets' | 'plataformas' | 'carpetas';

export interface PreparacionAccesoDirecto {
  fuente: FuenteAccesoDirecto;
  codigo: string;
  idSistema: number;
  perfil?: string;
  decision: DecisionPreparacion;
  permisoPreparado?: string;
}

export interface PreparacionGrupoCorreoDirecto {
  nombre: string;
  correo: string;
  idGrupoCorreo: number;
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

export type EstadoConsultaMethasys = 'SIN_SELECCION' | 'CARGANDO' | 'COMPLETA' | 'SIN_PERFILES' | 'ERROR';

export interface ReferenciaMethasys {
  idFuncionario: number;
  nombreCompleto: string;
  rut: string;
  cargo: string;
  unidad: string;
}

export interface PerfilMethasysSeleccionado extends PreparacionMethasys {
  nombre: string;
  subgrupo: string;
}

export interface PreparacionMethasysSeleccion {
  /** Marca que DTI activó manualmente Methasys aunque no venía solicitado por AppScript. */
  habilitacionDirecta?: boolean;
  /** Marca que DTI deshabilitó Methasys aunque venía solicitado por AppScript. */
  deshabilitadoPorDti?: boolean;
  idFuncionarioReferencia: number | null;
  referencia: ReferenciaMethasys | null;
  estadoConsulta: EstadoConsultaMethasys;
  perfiles: PerfilMethasysSeleccionado[];
  /** Decisión de sección para casos sin perfiles o sin funcionario de referencia. */
  decisionGlobal?: Exclude<DecisionPreparacion, 'PENDIENTE'> | null;
  referenciaEditada?: boolean;
}
