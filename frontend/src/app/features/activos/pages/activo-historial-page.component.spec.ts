import { TestBed } from '@angular/core/testing';
import { ActivatedRoute } from '@angular/router';
import { of } from 'rxjs';
import { ActivoApiService } from '../services/activo-api.service';
import { ActivoHistorialPageComponent } from './activo-historial-page.component';

describe('ActivoHistorialPageComponent', () => {
  const api = { historial: vi.fn() };
  const evento = (idHistorialActivo: number, tipoMovimiento: string) => ({
    idHistorialActivo, fechaMovimiento: '2026-11-17T12:00:00Z', tipoMovimiento,
    observacion: 'Movimiento de prueba', idBodega: 1, ubicacionBodega: 'Bodega DTI',
    idFuncionario: null, funcionario: null, idFuncionarioTiRegistro: 2, responsable: 'Operador DTI',
    idActivo: 6, identificadorVisual: 'INV-6', tipoEquipo: 'Notebook', categoriaEquipo: 'Principal',
    marca: 'Dell', modelo: 'Modelo', numeroSerie: 'SER-6',
  });

  beforeEach(() => {
    api.historial.mockReset().mockReturnValue(of({ contenido: [evento(1, 'Reparación'), evento(2, 'Asignación'), evento(3, 'Salida a stock')], pagina: 0, tamano: 20, totalElementos: 3, totalPaginas: 1 }));
    TestBed.configureTestingModule({ imports: [ActivoHistorialPageComponent], providers: [
      { provide: ActivoApiService, useValue: api },
      { provide: ActivatedRoute, useValue: { snapshot: { paramMap: { get: () => '6' } } } },
    ] });
  });

  it('muestra el historial de movimientos del activo y solicita esa vista separada', () => {
    const fixture = TestBed.createComponent(ActivoHistorialPageComponent);
    fixture.detectChanges();
    const content = fixture.nativeElement.textContent as string;
    expect(api.historial).toHaveBeenCalledWith(6, 0, 20, 'movimientos');
    expect(content).toContain('Reparación');
    expect(content).toContain('Asignación');
    expect(content).toContain('Salida a stock');
    fixture.destroy();
  });

  it('renderiza los cambios y el comentario desde observacion en la pestaña técnica', () => {
    api.historial.mockReturnValue(of({ contenido: [{ ...evento(9, 'Modificación técnica'), observacion: JSON.stringify({ cambios: [{ campo: 'memoriaRamGb', etiqueta: 'Memoria RAM', valorAnterior: 8, valorNuevo: 16 }], comentario: 'Ampliación de memoria' }) }], pagina: 0, tamano: 20, totalElementos: 1, totalPaginas: 1 }));
    const fixture = TestBed.createComponent(ActivoHistorialPageComponent); fixture.detectChanges();
    const button = [...fixture.nativeElement.querySelectorAll('button')].find((item: HTMLButtonElement) => item.textContent.includes('Historial de modificaciones técnicas')) as HTMLButtonElement;
    button.click(); fixture.detectChanges();
    const content = fixture.nativeElement.textContent as string;
    expect(api.historial).toHaveBeenLastCalledWith(6, 0, 20, 'tecnicas');
    expect(content).toContain('Memoria RAM'); expect(content).toContain('8'); expect(content).toContain('16'); expect(content).toContain('Ampliación de memoria');
    fixture.destroy();
  });
});
