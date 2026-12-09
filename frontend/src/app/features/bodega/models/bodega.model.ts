export type EstadoActivoDb = 'Disponible' | 'Asignado' | 'En Bodega' | 'En Mantención' | 'Dado de Baja';
export type OperacionBodega = 'ingreso' | 'traslado' | 'reparacion' | 'cierre-reparacion' | 'salida-stock' | 'baja';

export interface ActivoBodega {
  idActivo: number;
  identificadorVisual: string | null;
  tipoEquipo: string;
  categoriaEquipo: string;
  marca: string;
  modelo: string;
  numeroSerie: string | null;
  estadoOperativo: EstadoActivoDb;
  etiquetaEstado: string;
  fechaIngreso: string;
  idBodega: number | null;
  ubicacionBodega: string | null;
  ultimaObservacion: string | null;
}

export interface ActivoBodegaDetalle {
  activo: ActivoBodega;
  bajaResolucion: { numeroResolucion: string | null; fechaResolucion: string | null } | null;
  detalleComputador: {
    marcaProcesador: string | null;
    modeloFamiliaProcesador: string | null;
    modeloEspecificoProcesador: string | null;
    memoriaRamGb: number | null;
    almacenamientoDisco: number | null;
    sistemaOperativo: string | null;
    versionSo: string | null;
    antivirus: string | null;
  } | null;
  interfacesRed: { tipoInterfaz: string; direccionMac: string | null; direccionIp: string | null }[];
}

export interface Pagina<T> {
  contenido: T[];
  pagina: number;
  tamano: number;
  totalElementos: number;
  totalPaginas: number;
}

export interface UbicacionBodega { id: number; nombre: string; descripcion: string | null; }
export interface CatalogosBodega { ubicaciones: UbicacionBodega[]; categorias: string[]; tiposEquipo: string[]; }
export interface Conteo { nombre: string; cantidad: number; }
export interface MarcaPorBodega { nombre: string; dti: number; maquehue: number; }
export interface ConteoCategoriaBodega { ubicacion: string; categoria: string; cantidad: number; }
export interface ConteoTipoBodega { ubicacion: string; nombre: string; cantidad: number; }
export interface ConteoMarcaCategoriaBodega { ubicacion: string; categoria: string; nombre: string; cantidad: number; }
export interface MetricasBodega {
  porUbicacion: Conteo[];
  porCategoria: Conteo[];
  porMarca: Conteo[];
  porTipoEquipo: Conteo[];
  marcasPorBodega: MarcaPorBodega[];
  porUbicacionCategoria: ConteoCategoriaBodega[];
  porTipoUbicacion: ConteoTipoBodega[];
  porMarcaUbicacionCategoria: ConteoMarcaCategoriaBodega[];
  enReparacion: number;
  stockOperativo: number;
}
export interface CandidatoIngreso {
  idActivo: number;
  identificadorVisual: string | null;
  tipoEquipo: string;
  marca: string;
  modelo: string;
  numeroSerie: string | null;
  estadoOperativo: EstadoActivoDb;
  asignado: boolean;
  funcionarioActual: string | null;
  asignacionConsistente: boolean;
}
export interface ResultadoOperacion {
  idActivo: number;
  estadoOperativo: EstadoActivoDb;
  etiquetaEstado: string;
  idBodega: number | null;
  ubicacionBodega: string | null;
}
export interface EventoHistorialActivo {
  idHistorialActivo: number;
  fechaMovimiento: string;
  tipoMovimiento: string;
  observacion: string | null;
  idBodega: number | null;
  ubicacionBodega: string | null;
  idFuncionario: number | null;
  funcionario: string | null;
  idFuncionarioTiRegistro: number;
  responsable: string | null;
  idActivo: number;
  identificadorVisual: string | null;
  tipoEquipo: string;
  categoriaEquipo: string;
  marca: string;
  modelo: string;
  numeroSerie: string | null;
}
