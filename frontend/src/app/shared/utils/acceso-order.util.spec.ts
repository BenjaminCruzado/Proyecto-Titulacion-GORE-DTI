import { ordenarGruposAcceso, ordenarPorCatalogo } from './acceso-order.util';

describe('acceso-order.util', () => {
  it('aplica el orden fijo de grupos y conserva el orden de los desconocidos', () => {
    const ordenados = ordenarGruposAcceso([
      { nombre: 'Otras plataformas institucionales' },
      { nombre: 'Grupo adicional B' },
      { nombre: 'Methasys' },
      { nombre: 'Accesos generales' },
      { nombre: 'Grupo adicional A' },
    ]);

    expect(ordenados.map((grupo) => grupo.nombre)).toEqual([
      'Accesos generales', 'Methasys', 'Otras plataformas institucionales', 'Grupo adicional B', 'Grupo adicional A',
    ]);
  });

  it('ordena por posición de catálogo y deja coincidencias ausentes en su orden original', () => {
    const ordenados = ordenarPorCatalogo(
      [{ codigo: 'SIN-2' }, { codigo: 'CAT-2' }, { codigo: 'SIN-1' }, { codigo: 'CAT-1' }],
      (item) => item.codigo,
      new Map([['CAT-1', 0], ['CAT-2', 1]]),
    );

    expect(ordenados.map((item) => item.codigo)).toEqual(['CAT-1', 'CAT-2', 'SIN-2', 'SIN-1']);
  });
});
