export type CategoriaEquipo = 'Principal' | 'Accesorio';
export interface TipoEquipo { id: number; nombre: string; requiereDetallePc: boolean; categoriaPredeterminada: CategoriaEquipo; }
export interface Procesador { id: number; marca: string; modeloFamilia: string; modeloEspecifico: string | null; }
export interface OpcionesActivo { marcas: string[]; modelos: string[]; memoriasRam: string[]; almacenamientos: string[]; sistemasOperativos: string[]; versionesSo: string[]; antivirus: string[]; }
export interface CatalogosActivo { tiposEquipo: TipoEquipo[]; categorias: string[]; procesadores: Procesador[]; estadosInterfaz: string[]; opciones: OpcionesActivo; }
export interface DetalleComputador { idProcesador: number; marcaProcesador?: string; modeloFamiliaProcesador?: string; modeloEspecificoProcesador?: string | null; memoriaRamGb: number; almacenamientoDisco: number; sistemaOperativo: string | null; versionSo: string | null; antivirus: string | null; }
export interface InterfazRed { idInterfaz?: number; tipoInterfaz: string; direccionMac: string; direccionIp: string | null; }
export interface Activo { idActivo: number; identificadorVisual: string | null; idTipoEquipo: number; tipoEquipo: string; requiereDetallePc: boolean; categoriaEquipo: string; marca: string; modelo: string; numeroSerie: string | null; estadoOperativo: string; fechaIngreso: string; idBodega: number | null; ubicacionBodega: string | null; detalleComputador: DetalleComputador | null; interfacesRed: InterfazRed[]; }
export interface ActivoRequest { idTipoEquipo: number; categoriaEquipo: string; marca: string; modelo: string; numeroSerie: string | null; identificadorVisual: string | null; fechaIngreso: string; detalleComputador: DetalleComputador | null; interfacesRed: InterfazRed[]; comentarioModificacion?: string | null; conservarDetalleComputador?: boolean | null; }
export interface ConteoTipo { tipoEquipo: string; cantidad: number; }
export interface ConteoCategoriaStock { categoria: CategoriaEquipo; cantidad: number; }
export interface ConteoMarcaStock { marca: string; cantidad: number; }
export interface Dashboard { totalStock: number; porCategoria: ConteoCategoriaStock[]; porTipo: ConteoTipo[]; porMarca: ConteoMarcaStock[]; }
export interface PaginaActivos { contenido: Activo[]; pagina: number; tamano: number; totalElementos: number; totalPaginas: number; }
