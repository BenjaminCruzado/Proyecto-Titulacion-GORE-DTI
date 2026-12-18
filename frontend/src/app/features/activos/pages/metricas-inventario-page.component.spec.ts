import { ComponentFixture, TestBed } from '@angular/core/testing';
import { NEVER } from 'rxjs';
import { ActivoApiService } from '../services/activo-api.service';
import { BodegaApiService } from '../../bodega/services/bodega-api.service';
import { MetricasBodega } from '../../bodega/models/bodega.model';
import { Dashboard } from '../models/activo.model';
import { MetricasInventarioPageComponent } from './metricas-inventario-page.component';

describe('MetricasInventarioPageComponent', () => {
  let fixture: ComponentFixture<MetricasInventarioPageComponent>;
  let component: MetricasInventarioPageComponent;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [MetricasInventarioPageComponent],
      providers: [
        { provide: ActivoApiService, useValue: { dashboard: () => NEVER } },
        { provide: BodegaApiService, useValue: { metricas: () => NEVER } },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(MetricasInventarioPageComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('uses donuts for small comparisons and bars for one or many categories', () => {
    expect(component.usarDona([{ nombre: 'A', cantidad: 5 }])).toBe(false);
    expect(component.usarDona([{ nombre: 'A', cantidad: 5 }, { nombre: 'B', cantidad: 1 }])).toBe(true);
    expect(component.usarDona(Array.from({ length: 4 }, (_, index) => ({ nombre: `C${index}`, cantidad: 1 })))).toBe(true);
    expect(component.usarDona(Array.from({ length: 5 }, (_, index) => ({ nombre: `C${index}`, cantidad: 1 })))).toBe(false);
  });

  it('sorts stock categories and types by received quantity', () => {
    const dashboard: Dashboard = {
      totalStock: 18,
      porCategoria: [
        { categoria: 'Accesorio', cantidad: 3 },
        { categoria: 'Principal', cantidad: 15 },
      ],
      porTipo: [
        { tipoEquipo: 'Monitor', cantidad: 4 },
        { tipoEquipo: 'Notebook', cantidad: 14 },
      ],
      porMarca: [],
    };

    expect(component.categoriasStock(dashboard).map(row => row.nombre)).toEqual(['Principal', 'Accesorio']);
    expect(component.tiposStock(dashboard).map(row => row.nombre)).toEqual(['Notebook', 'Monitor']);
  });

  it('discovers every warehouse, category, type and brand from metric dimensions', () => {
    const metrics: MetricasBodega = {
      porUbicacion: [{ nombre: 'Bodega DTI', cantidad: 4 }, { nombre: 'Bodega Maquehue', cantidad: 2 }],
      porCategoria: [{ nombre: 'Principal', cantidad: 5 }, { nombre: 'Accesorio', cantidad: 1 }],
      porMarca: [], porTipoEquipo: [], marcasPorBodega: [],
      porUbicacionCategoria: [
        { ubicacion: 'Bodega DTI', categoria: 'Principal', cantidad: 3 },
        { ubicacion: 'Bodega DTI', categoria: 'Accesorio', cantidad: 1 },
        { ubicacion: 'Bodega Satélite', categoria: 'Especial', cantidad: 2 },
      ],
      porTipoUbicacion: [
        { ubicacion: 'Bodega Satélite', nombre: 'Proyector', cantidad: 2 },
        { ubicacion: 'Bodega DTI', nombre: 'Notebook', cantidad: 3 },
      ],
      porMarcaUbicacionCategoria: [
        { ubicacion: 'Bodega Satélite', categoria: 'Especial', nombre: 'Marca nueva', cantidad: 2 },
      ],
      enReparacion: 0, stockOperativo: 6,
    };

    expect(component.ubicacionesBodega(metrics).map(row => row.nombre)).toEqual(['Bodega DTI', 'Bodega Maquehue', 'Bodega Satélite']);
    expect(component.categoriasBodega(metrics)).toEqual(['Principal', 'Accesorio', 'Especial']);
    expect(component.tiposUbicacion(metrics, 'Bodega Satélite')).toEqual([{ nombre: 'Proyector', cantidad: 2 }]);
    expect(component.marcasUbicacionCategoria(metrics, 'Bodega Satélite', 'Especial')).toEqual([{ nombre: 'Marca nueva', cantidad: 2 }]);
  });

  it('presents warehouse totals grouped by location, category and brand', () => {
    const metrics: MetricasBodega = {
      porUbicacion: [{ nombre: 'Bodega DTI', cantidad: 3 }, { nombre: 'Bodega Maquehue', cantidad: 2 }],
      porCategoria: [{ nombre: 'Principal', cantidad: 4 }, { nombre: 'Accesorio', cantidad: 1 }],
      porMarca: [], porTipoEquipo: [], marcasPorBodega: [],
      porUbicacionCategoria: [
        { ubicacion: 'Bodega DTI', categoria: 'Principal', cantidad: 2 },
        { ubicacion: 'Bodega DTI', categoria: 'Accesorio', cantidad: 1 },
        { ubicacion: 'Bodega Maquehue', categoria: 'Principal', cantidad: 2 },
      ],
      porTipoUbicacion: [
        { ubicacion: 'Bodega DTI', nombre: 'All in One', cantidad: 2 },
        { ubicacion: 'Bodega DTI', nombre: 'Notebook', cantidad: 1 },
        { ubicacion: 'Bodega Maquehue', nombre: 'Notebook', cantidad: 2 },
      ],
      porMarcaUbicacionCategoria: [
        { ubicacion: 'Bodega DTI', categoria: 'Principal', nombre: 'Dell', cantidad: 2 },
        { ubicacion: 'Bodega DTI', categoria: 'Accesorio', nombre: 'Logitech', cantidad: 1 },
        { ubicacion: 'Bodega Maquehue', categoria: 'Principal', nombre: 'Lenovo', cantidad: 2 },
      ],
      enReparacion: 0, stockOperativo: 0,
    };

    expect(component.ubicacionesBodega(metrics).map(row => [row.nombre, row.cantidad])).toEqual([
      ['Bodega DTI', 3], ['Bodega Maquehue', 2],
    ]);
    expect(component.categoriasUbicacion(metrics, 'Bodega DTI')).toEqual([
      { nombre: 'Principal', cantidad: 2 }, { nombre: 'Accesorio', cantidad: 1 },
    ]);
    expect(component.tiposUbicacion(metrics, 'Bodega Maquehue')).toEqual([{ nombre: 'Notebook', cantidad: 2 }]);
    expect(component.marcasUbicacionCategoria(metrics, 'Bodega DTI', 'Principal')).toEqual([
      { nombre: 'Dell', cantidad: 2 },
    ]);
  });
});
