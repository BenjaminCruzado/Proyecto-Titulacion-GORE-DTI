export type JsonValue = string | number | boolean | null | JsonValue[] | { [key: string]: JsonValue };

export type TipoSolicitud = 'Habilitacion' | 'Modificacion' | 'Deshabilitacion';
export type FiltroTipoSolicitud = '' | TipoSolicitud;

export interface SolicitudResumen {
  idSolicitud: number;
  codigoSolicitud: string;
  tipoSolicitud: TipoSolicitud;
  rutFuncionario: string | null;
  nombreFuncionario: string | null;
  estadoSolicitud: string;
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
  estadoSolicitud: string;
  fechaRecepcion: string;
  datosJsonRecibidos: JsonValue;
}

export type DecisionPreparacion = 'PENDIENTE' | 'HABILITAR' | 'NO_HABILITAR';

export interface SolicitudPreparacion {
  schemaVersion: 1;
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
    busquedaUnidad: string;
    busquedaJefe: string;
    idUnidadOrg: number | null;
    idJefeDirecto: number | null;
  };
  accesos: PreparacionRecurso[];
  intranets: PreparacionRecurso[];
  plataformas: PreparacionPerfilPlataforma[];
  gruposCorreo: PreparacionGrupoCorreo[];
  carpetas: PreparacionCarpeta[];
  methasys: PreparacionMethasys[];
}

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
}

export interface PreparacionMethasys {
  idSistema: number;
  codigo: string;
  decision: DecisionPreparacion;
}
