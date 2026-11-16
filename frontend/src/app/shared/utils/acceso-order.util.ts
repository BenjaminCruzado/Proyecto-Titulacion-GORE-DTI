export interface GrupoConNombre {
  nombre: string;
}

const ORDEN_GRUPOS = [
  'Accesos generales',
  'Intranet institucional',
  'Methasys',
  'Plataformas institucionales',
  'Otras plataformas institucionales',
];

const PRIORIDAD_GRUPOS: ReadonlyMap<string, number> = new Map(
  ORDEN_GRUPOS.map((nombre, indice) => [normalizar(nombre), indice] as const),
);

export function ordenarGruposAcceso<T extends GrupoConNombre>(grupos: readonly T[]): T[] {
  return grupos
    .map((grupo, indice) => ({ grupo, indice }))
    .sort((a, b) => {
      const prioridadA = PRIORIDAD_GRUPOS.get(normalizar(a.grupo.nombre)) ?? Number.MAX_SAFE_INTEGER;
      const prioridadB = PRIORIDAD_GRUPOS.get(normalizar(b.grupo.nombre)) ?? Number.MAX_SAFE_INTEGER;
      return prioridadA - prioridadB || a.indice - b.indice;
    })
    .map(({ grupo }) => grupo);
}

export function ordenarPorCatalogo<T>(
  elementos: readonly T[],
  codigo: (elemento: T) => string,
  ordenCatalogo: ReadonlyMap<string, number>,
): T[] {
  return elementos
    .map((elemento, indice) => ({ elemento, indice }))
    .sort((a, b) => {
      const posicionA = ordenCatalogo.get(codigo(a.elemento)) ?? Number.MAX_SAFE_INTEGER;
      const posicionB = ordenCatalogo.get(codigo(b.elemento)) ?? Number.MAX_SAFE_INTEGER;
      return posicionA - posicionB || a.indice - b.indice;
    })
    .map(({ elemento }) => elemento);
}

function normalizar(valor: string): string {
  return valor.normalize('NFD').replace(/[\u0300-\u036f]/g, '').trim().toLocaleLowerCase('es');
}
