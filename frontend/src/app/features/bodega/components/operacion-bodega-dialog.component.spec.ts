import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { CandidatoIngreso } from '../models/bodega.model';
import { BodegaApiService } from '../services/bodega-api.service';
import { OperacionBodegaDialogComponent } from './operacion-bodega-dialog.component';

describe('OperacionBodegaDialogComponent', () => {
  const api = { operar: vi.fn(() => of({})), candidatosIngreso: vi.fn(() => of([])), catalogos: vi.fn(() => of({ ubicaciones: [{ id: 1, nombre: 'Bodega DTI' }], categorias: [], tiposEquipo: [] })) };

  beforeEach(() => {
    api.operar.mockClear();
    api.candidatosIngreso.mockReset().mockReturnValue(of([]));
    api.catalogos.mockReset().mockReturnValue(of({ ubicaciones: [{ id: 1, nombre: 'Bodega DTI' }], categorias: [], tiposEquipo: [] }));
    TestBed.configureTestingModule({ imports: [OperacionBodegaDialogComponent], providers: [{ provide: BodegaApiService, useValue: api }] });
  });

  it('envía la salida a stock al confirmar el formulario', () => {
    const fixture = TestBed.createComponent(OperacionBodegaDialogComponent);
    fixture.componentRef.setInput('tipo', 'salida-stock');
    fixture.componentRef.setInput('activoId', 6);
    fixture.componentRef.setInput('nombreActivo', 'Notebook · Dell');
    fixture.detectChanges();
    fixture.componentInstance.observacion = 'Prueba funcional realizada';

    fixture.componentInstance.continuar(true);
    expect(fixture.componentInstance.confirmando).toBe(false);
    expect(api.operar).toHaveBeenCalledWith('salida-stock', 6, { observacion: 'Prueba funcional realizada', esReparacionMantenimiento: false });
    fixture.destroy();
  });

  it('exige observación para un traslado y envía la bodega de destino', () => {
    const fixture = TestBed.createComponent(OperacionBodegaDialogComponent);
    fixture.componentRef.setInput('tipo', 'traslado');
    fixture.componentRef.setInput('activoId', 5);
    fixture.componentRef.setInput('ubicacionActualId', 1);
    fixture.componentRef.setInput('ubicaciones', [
      { id: 1, nombre: 'Bodega DTI', descripcion: null },
      { id: 2, nombre: 'Bodega Maquehue', descripcion: null },
    ]);
    fixture.detectChanges();
    const component = fixture.componentInstance;

    component.continuar(true);
    expect(component.error).toContain('observación');
    expect(api.operar).not.toHaveBeenCalled();

    component.observacion = 'Liberar espacio en DTI';
    component.continuar(true);
    expect(api.operar).toHaveBeenCalledWith('traslado', 5, {
      idBodegaDestino: 2, motivo: 'Traslado entre bodegas', observacion: 'Liberar espacio en DTI',
    });
    fixture.destroy();
  });

  it('muestra la fecha de registro de la baja antes de confirmar', () => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date(2026, 11, 18, 12));
    try {
      const fixture = TestBed.createComponent(OperacionBodegaDialogComponent);
      fixture.componentRef.setInput('tipo', 'baja');
      fixture.componentRef.setInput('activoId', 7);
      fixture.detectChanges();

      const component = fixture.componentInstance;
      expect(component.confirmando).toBe(false);
      expect(fixture.nativeElement.textContent.replace(/\s+/g, ' ')).toContain('Registro en el sistema · 18-12-2026');
      fixture.destroy();
    } finally {
      vi.useRealTimers();
    }
  });

  it('envía los antecedentes administrativos completos de baja sin archivos', () => {
    const fixture = TestBed.createComponent(OperacionBodegaDialogComponent);
    fixture.componentRef.setInput('tipo', 'baja');
    fixture.componentRef.setInput('activoId', 7);
    fixture.detectChanges();
    const component = fixture.componentInstance;
    component.motivoFormal = 'Obsolescencia';
    component.numeroResolucion = 'RES-2026-10';
    component.fechaResolucion = '2026-11-02';
    component.observacion = 'No hay repuestos';

    component.continuar(true);
    component.confirmar();

    expect(api.operar).toHaveBeenCalledWith('baja', 7, {
      motivoFormal: 'Obsolescencia', numeroResolucion: 'RES-2026-10', fechaResolucion: '2026-11-02',
      observacion: 'No hay repuestos',
    });
    fixture.destroy();
  });

  it('registra el ingreso y cierra la asignación vigente del activo seleccionado', () => {
    const fixture = TestBed.createComponent(OperacionBodegaDialogComponent);
    fixture.componentRef.setInput('tipo', 'ingreso');
    fixture.componentRef.setInput('ubicaciones', [{ id: 1, nombre: 'Bodega DTI' }]);
    fixture.detectChanges();
    const component = fixture.componentInstance;
    const candidato = {
      idActivo: 9, identificadorVisual: 'INV-009', tipoEquipo: 'Notebook', marca: 'Dell', modelo: 'Latitude',
      numeroSerie: 'SER-9', estadoOperativo: 'Asignado', asignado: true,
      funcionarioActual: 'Ana Pérez', asignacionConsistente: true,
    } as const;
    component.candidatoElegido = candidato;
    component.candidatoId = candidato.idActivo;
    component.idBodega = '1';
    component.motivo = 'Falla reportada';
    component.observacion = 'Retiro desde oficina';
    component.continuar(true);
    expect(component.candidatoElegido?.funcionarioActual).toBe('Ana Pérez');
    expect(component.nombreBodegaDestino()).toBe('Bodega DTI');
    expect(component.confirmando).toBe(false);
    expect(api.operar).toHaveBeenCalledWith('ingreso', 9, {
      idActivo: 9, idBodega: 1, motivo: '', observacion: 'Retiro desde oficina',
    });
    fixture.destroy();
  });

  it('impide seleccionar un candidato cuyo estado no coincide con su asignación', () => {
    const fixture = TestBed.createComponent(OperacionBodegaDialogComponent);
    fixture.componentRef.setInput('tipo', 'ingreso');
    fixture.detectChanges();
    const component = fixture.componentInstance;
    component.seleccionarCandidato({
      idActivo: 6, identificadorVisual: 'INV-006', tipoEquipo: 'Notebook', marca: 'Dell', modelo: 'Latitude',
      numeroSerie: 'SER-6', estadoOperativo: 'Disponible', asignado: true,
      funcionarioActual: 'Ana Pérez', asignacionConsistente: false,
    });

    expect(component.candidatoId).toBeNull();
    expect(component.error).toContain('no coincide');
    fixture.destroy();
  });

  it('termina la carga y muestra un mensaje entendible si falla el ingreso', () => {
    api.operar.mockReturnValue(throwError(() => ({
      status: 409, error: { detail: 'El activo cambió de estado. Recarga la lista e intenta nuevamente.' },
    })) as never);
    const fixture = TestBed.createComponent(OperacionBodegaDialogComponent);
    fixture.componentRef.setInput('tipo', 'ingreso');
    fixture.detectChanges();
    const component = fixture.componentInstance;
    component.candidatoId = 5;
    component.idBodega = '1';
    component.motivo = 'Revisión';
    component.observacion = 'Falla';
    component.confirmando = true;

    component.confirmar();
    fixture.detectChanges();

    expect(component.guardando).toBe(false);
    expect(component.confirmando).toBe(false);
    expect(component.error).toContain('Recarga la lista');
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Recarga la lista');
    fixture.destroy();
  });

  it('precarga y bloquea el activo originado desde Stock y confirma exactamente ese ID', async () => {
    const seleccionado = {
      idActivo: 42, identificadorVisual: 'INV-042', tipoEquipo: 'Notebook', marca: 'Lenovo', modelo: 'T14',
      numeroSerie: 'SN-42', estadoOperativo: 'Disponible', asignado: false, funcionarioActual: null,
      asignacionConsistente: true,
    };
    api.candidatosIngreso.mockReturnValue(of([seleccionado as CandidatoIngreso]) as never);
    const fixture = TestBed.createComponent(OperacionBodegaDialogComponent);
    fixture.componentRef.setInput('tipo', 'ingreso'); fixture.componentRef.setInput('activoPreferidoId', 42);
    fixture.componentRef.setInput('ubicaciones', [{ id: 1, nombre: 'Bodega DTI' }]); fixture.detectChanges();
    await new Promise(resolve => setTimeout(resolve, 300)); fixture.detectChanges();
    const component = fixture.componentInstance;
    const input = fixture.nativeElement.querySelector('#asset-search-input') as HTMLInputElement | null;
    expect(input).toBeNull();
    expect(component.busquedaActivos).toBe('42');
    expect(component.candidatoElegido?.idActivo).toBe(42);
    component.buscarCandidatos({ target: { value: 'otro activo' } } as unknown as Event);
    component.seleccionarCandidato({ ...seleccionado, idActivo: 99 } as CandidatoIngreso);
    expect(component.busquedaActivos).toBe('42'); expect(component.candidatoId).toBe(42);
    component.idBodega='1'; component.motivo='Falla'; component.observacion='No enciende';
    component.continuar(true); expect(component.confirmando).toBe(false);
    expect(api.operar).toHaveBeenCalledWith('ingreso', 42, { idActivo: 42, idBodega: 1, motivo: '', observacion: 'No enciende' });
    fixture.destroy();
  });

  it('mantiene habilitada la búsqueda al registrar un ingreso directamente desde Bodega', () => {
    const fixture = TestBed.createComponent(OperacionBodegaDialogComponent);
    fixture.componentRef.setInput('tipo', 'ingreso'); fixture.detectChanges();
    const component = fixture.componentInstance;
    const input = fixture.nativeElement.querySelector('#asset-search-input') as HTMLInputElement;
    expect(input.readOnly).toBe(false); expect(component.activoBloqueado).toBe(false);
    component.buscarCandidatos({ target: { value: 'activo 99' } } as unknown as Event);
    expect(component.busquedaActivos).toBe('activo 99'); fixture.destroy();
  });
});
