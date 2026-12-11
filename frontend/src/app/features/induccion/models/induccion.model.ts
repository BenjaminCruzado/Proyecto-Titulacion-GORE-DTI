export interface CategoriaInduccion {
  idCategoriaInduccion: number;
  nombreCategoria: string;
  descripcion: string | null;
}

export interface FichaInduccion {
  idFicha: number;
  titulo: string;
  bajadaResumen: string;
  categorias: CategoriaInduccion[];
  urlManualExterno: string | null;
  estadoFicha: 'Borrador' | 'Publicado';
  fechaCreacion: string;
  fechaUltimaModificacion: string | null;
}

export interface PaginaFichasInduccion {
  contenido: FichaInduccion[];
  pagina: number;
  tamano: number;
  totalElementos: number;
  totalPaginas: number;
}

export interface CategoriaCreada {
  categoria: CategoriaInduccion;
  creada: boolean;
}

export interface FichaAsociadaCategoria {
  idFicha: number;
  titulo: string;
  categorias: CategoriaInduccion[];
  fechaUltimaModificacion: string | null;
}

export interface VistaPreviaEliminacionCategoria {
  categoria: CategoriaInduccion;
  revision: string;
  fichas: FichaAsociadaCategoria[];
}

export interface CategoriaEliminada {
  idCategoriaInduccion: number;
  nombreCategoria: string;
  asociacionesEliminadas: number;
}
