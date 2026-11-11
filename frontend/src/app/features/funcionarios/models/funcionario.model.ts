export type UnidadCategoria = 'DIVISIONES' | 'DEPARTAMENTOS' | 'UNIDAD_CONTROL' | 'OTRAS';

export interface UnidadOrganizacional {
  idUnidad: number;
  nombre: string;
  tipoNivel: string;
  sigla: string | null;
  idUnidadPadre: number | null;
}

export interface FuncionarioResumen {
  id: number;
  rut: string;
  nombreCompleto: string;
  cargo: string;
  correoInstitucional: string;
  unidad: UnidadOrganizacional;
  estadoOperativo: string;
}

export interface FuncionarioDetalle {
  id: number;
  rut: string;
  primerNombre: string;
  segundoNombre: string | null;
  primerApellido: string;
  segundoApellido: string | null;
  codigoMethasys: number | null;
  correoInstitucional: string;
  cargo: string;
  rolSistema: string | null;
  vinculoInstitucional: string;
  estadoOperativo: string;
  pisoUbicacion: string | null;
  fechaIngreso: string;
  unidad: UnidadOrganizacional;
  jefeDirecto: { id: number; nombreCompleto: string } | null;
}

export interface Pagina<T> {
  contenido: T[];
  pagina: number;
  tamano: number;
  totalElementos: number;
  totalPaginas: number;
}

export interface AccesosFuncionario {
  funcionarioId: number;
  grupos: GrupoSistema[];
}

export interface GrupoSistema {
  nombre: string;
  sistemas: SistemaAcceso[];
  subgrupos: SubgrupoSistema[];
}

export interface SubgrupoSistema {
  nombre: string;
  sistemas: SistemaAcceso[];
}

export interface SistemaAcceso {
  idSistema: number;
  codigoCatalogo: string;
  nombre: string;
  descripcion: string | null;
  estadoSistema: 'Activo' | 'Inactivo';
  estadoAcceso: 'Habilitado' | 'Deshabilitado';
}

export interface SistemaCatalogo {
  idSistema: number;
  codigoCatalogo: string;
  grupo: string;
  subgrupo: string | null;
  nombre: string;
  descripcion: string | null;
  estadoSistema: 'Activo' | 'Inactivo';
}

export interface GrupoCorreoCatalogo {
  idGrupoCorreo: number;
  nombre: string;
  correo: string;
}

export interface CambioAcceso {
  idSistema: number;
  nombreSistema: string;
  estadoAnterior: 'Habilitado' | 'Deshabilitado';
  estadoNuevo: 'Habilitado' | 'Deshabilitado';
}

export interface ActualizacionAccesos {
  funcionarioId: number;
  idAuditoria: number | null;
  fecha: string | null;
  cambios: CambioAcceso[];
}

export interface EventoHistorialAcceso {
  idAuditoria: number;
  fecha: string;
  idFuncionarioTecnico: number;
  funcionarioTecnico: string | null;
  tipoEvento: 'EDICION_DIRECTA' | 'APROBACION_SOLICITUD';
  accion: string;
  codigoSolicitud: string | null;
  tipoSolicitud: string | null;
  cambios: CambioAcceso[];
  sistemasAprobados: SistemaAprobadoHistorial[];
  gruposCorreo: GrupoCorreoAprobadoHistorial[];
}

export interface SistemaAprobadoHistorial {
  idSistema: number | null;
  codigoCatalogo: string;
  nombreSistema: string | null;
  perfilesHabilitados: string[];
  permisoCarpeta: string | null;
  observaciones: string | null;
}

export interface GrupoCorreoAprobadoHistorial {
  idGrupoCorreo: number | null;
  nombre: string | null;
  correo: string | null;
}

export interface EventoHistorialActivo {
  idHistorialActivo: number;
  fechaMovimiento: string;
  tipoEvento: 'Asignación' | 'Devolución';
  activo: {
    idActivo: number;
    categoriaEquipo: string;
    tipoEquipo: string;
    marca: string;
    modelo: string;
    numeroSerie: string | null;
    codigoInventario: string | null;
  };
  responsable: {
    idFuncionario: number | null;
    nombreCompleto: string;
    rut: string | null;
  };
  observacion: string | null;
}

export interface EquipamientoFuncionario {
  funcionarioId: number;
  equiposPrincipales: ActivoAsignado[];
  accesorios: ActivoAsignado[];
  registrosPendientesRevision: number;
}

export interface ActivoAsignado {
  idActivo: number;
  idAsignacion: number;
  identificadorVisual: string | null;
  tipoEquipo: string;
  requiereDetalleComputador: boolean;
  categoria: 'Principal' | 'Accesorio';
  marca: string;
  modelo: string;
  numeroSerie: string | null;
  estadoOperativo: string;
  fechaIngreso: string;
  fechaEntrega: string;
  ubicacionBodega: string | null;
  detalleComputador: DetalleComputador | null;
  interfacesRed: InterfazRed[];
}

export interface DetalleComputador {
  marcaProcesador: string | null;
  modeloFamiliaProcesador: string | null;
  memoriaRamGb: number | null;
  almacenamientoDisco: number | null;
  sistemaOperativo: string | null;
  versionSo: string | null;
  antivirus: string | null;
}

export interface InterfazRed {
  tipoInterfaz: string;
  direccionMac: string | null;
  direccionIp: string | null;
}
