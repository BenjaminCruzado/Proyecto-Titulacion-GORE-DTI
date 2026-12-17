import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { SolicitudDetalle } from '../models/solicitud.model';
import { SolicitudesApiService, DeshabilitacionPreview, DeshabilitacionChecklist } from '../services/solicitudes-api.service';
import { SolicitudDeshabilitacionComponent } from './solicitud-deshabilitacion.component';

describe('SolicitudDeshabilitacionComponent', () => {
  let fixture: ComponentFixture<SolicitudDeshabilitacionComponent>;
  let api: { vistaPreviaDeshabilitacion: ReturnType<typeof vi.fn>; checklistDeshabilitacion: ReturnType<typeof vi.fn>;
    marcarTareaDeshabilitacion: ReturnType<typeof vi.fn>; ejecutarDeshabilitacion: ReturnType<typeof vi.fn> };
  const detalle: SolicitudDetalle = {
    idSolicitud: 5, codigoSolicitud: 'ACC-TEST', tipoSolicitud: 'Deshabilitacion', estadoSolicitud: 'Pendiente',
    fechaRecepcion: '2026-12-01T10:00:00Z', datosJsonRecibidos: {},
  };
  const checklist: DeshabilitacionChecklist = { idSolicitud: 5, revision: 3, snapshotHash: 'check-hash', tareasVigentes: 1,
    tareasCompletadas: 1, permiteAprobar: true, tareas: [{ idTarea: 1, clave: 'ACCESO:1', tipoRelacion: 'ACCESO',
      idRelacion: 1, categoria: 'Sistemas institucionales', titulo: 'Sistema', detalle: 'SYS-1', vigente: true,
      completada: true, version: 2, idFuncionarioUltimaMarca: 7, ultimaMarcaNombre: 'Operador DTI',
      fechaUltimaMarca: '2026-12-01T11:00:00Z', tipoActivo: null, modeloActivo: null, numeroSerie: null }] };
  const preview: DeshabilitacionPreview = {
    idSolicitud: 5, codigoSolicitud: 'ACC-TEST', estadoSolicitud: 'Pendiente', fechaRecepcion: '2026-12-01T10:00:00Z',
    datosJsonRecibidos: { solicitante: { nombre: 'Solicitante' }, usuario: { rut: '12345678-5' },
      fechaRequerida: null, observaciones: '', extra: false },
    identidad: { rutRecibido: '12345678-5', nombreRecibido: 'Persona', correoInstitucionalRecibido: '',
      idFuncionario: 7, rutRegistrado: '12.345.678-5', nombreRegistrado: 'Persona',
      correoInstitucionalRegistrado: 'persona@gore.cl', unidad: 'DTI', cargo: 'Profesional',
      estadoOperativo: 'Activo', resultado: 'Identidad verificada' },
    activos: [], accesos: [], gruposCorreo: [], subordinados: [], correccionesPendientes: [], solicitudesRelacionadas: [], bloqueos: [],
    identidadVerificada: true, puedeEjecutar: true, snapshotToken: 'hash',
  };

  beforeEach(async () => {
    api = { vistaPreviaDeshabilitacion: vi.fn().mockReturnValue(of(preview)), checklistDeshabilitacion: vi.fn().mockReturnValue(of(checklist)),
      marcarTareaDeshabilitacion: vi.fn().mockReturnValue(of(checklist)), ejecutarDeshabilitacion: vi.fn().mockReturnValue(of({
      idSolicitud: 5, codigoSolicitud: 'ACC-TEST', estadoSolicitud: 'Procesada', idFuncionario: 7,
      idAuditoria: 9, fechaProcesamiento: '2026-12-01T10:00:00Z', activosDevueltos: 0, accesosDeshabilitados: 0,
      gruposDeshabilitados: 0, estadoAnterior: 'Activo', estadoNuevo: 'Desactivado', auditoria: {},
    })) };
    await TestBed.configureTestingModule({ imports: [SolicitudDeshabilitacionComponent], providers: [
      { provide: SolicitudesApiService, useValue: api },
    ] }).compileComponents();
    fixture = TestBed.createComponent(SolicitudDeshabilitacionComponent);
    fixture.componentRef.setInput('detalle', detalle);
    fixture.detectChanges();
  });

  it('muestra el resumen limpio del funcionario y del solicitante junto al checklist', () => {
    expect(api.vistaPreviaDeshabilitacion).toHaveBeenCalledWith(5);
    expect(api.checklistDeshabilitacion).toHaveBeenCalledWith(5);
    expect(fixture.nativeElement.textContent).toContain('Persona');
    expect(fixture.nativeElement.textContent).toContain('Checklist operativo');
    expect(fixture.nativeElement.textContent).toContain('Sin observaciones');
    expect(fixture.nativeElement.textContent).toContain('Funcionario a deshabilitar');
    expect(fixture.nativeElement.textContent).toContain('12.345.678-5');
    expect(fixture.nativeElement.textContent).toContain('persona@gore.cl');
    expect(fixture.nativeElement.textContent).toContain('Solicitante');
    expect(fixture.nativeElement.textContent).not.toContain('Fecha requerida');
    expect(fixture.nativeElement.textContent).not.toContain('Otras situaciones detectadas');
    expect(fixture.nativeElement.textContent).toContain('1 de 1 tareas completadas');
    expect(fixture.nativeElement.textContent).not.toContain('Identificación del funcionario');
    expect(fixture.nativeElement.textContent).not.toContain('Activos asignados que volverán al stock general');
    expect(fixture.nativeElement.textContent).not.toContain('Accesos institucionales que se deshabilitarán');
    expect(fixture.nativeElement.textContent).not.toContain('Grupos de correo que se deshabilitarán');
  });

  it('usa el tipo y el número de serie del activo en la tarjeta del checklist', () => {
    const tasks = [
      { ...checklist.tareas[0], tipoRelacion: 'ACTIVO' as const, idRelacion: 17, categoria: 'Activos asignados',
        titulo: '1321321', detalle: 'All in One · Serie 1321313', tipoActivo: 'All in One',
        modeloActivo: 'Dell Latitude 5440', numeroSerie: '1321313' },
      { ...checklist.tareas[0], idTarea: 2, tipoRelacion: 'ACTIVO' as const, idRelacion: 18,
        categoria: 'Activos asignados', titulo: 'Activo antiguo', detalle: 'Serie', tipoActivo: null,
        modeloActivo: 'Mause inalámbrico', numeroSerie: null },
    ];
    fixture.componentInstance.checklist.set({ ...checklist, tareasVigentes: 2, tareasCompletadas: 2, tareas: tasks });
    fixture.detectChanges();

    const cards = [...fixture.nativeElement.querySelectorAll('.task-copy')] as HTMLElement[];
    expect(cards[0].querySelector('strong')?.textContent).toBe('All in One');
    expect(cards[0].querySelector('small')?.textContent).toBe('S/N: 1321313');
    expect(cards[1].querySelector('strong')?.textContent).toBe('Mause inalámbrico');
    expect(cards[1].querySelector('small')?.textContent).toBe('S/N: Sin serie');
  });

  it('oculta checklist y aprobación cuando no hay coincidencia en PostgreSQL y limpia valores de Janis', () => {
    const noMatch = { ...preview, datosJsonRecibidos: { usuario: { rut: '11.111.111-1', nombre: '  Nombre Janis  ', unidad: '' } },
      identidad: { ...preview.identidad, idFuncionario: null, rutRegistrado: null, nombreRegistrado: null,
        correoInstitucionalRegistrado: null, unidad: null, cargo: null, resultado: 'No identificado' },
      identidadVerificada: false, puedeEjecutar: false };
    fixture.componentInstance.preview.set(noMatch);
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('No se encontró concordancia');
    expect(text).toContain('Nombre Janis');
    expect(text).not.toContain('  Nombre Janis  ');
    expect(text).not.toContain('Checklist operativo');
    expect(text).not.toContain('Aprobar deshabilitación');
  });

  it('permite abrir el JSON completo incluyendo campos desconocidos y valores booleanos', () => {
    fixture.componentInstance.jsonOpen.set(true);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('extra');
    expect(fixture.nativeElement.textContent).toContain('false');
    expect(fixture.nativeElement.textContent).toContain('null');
  });

  it('envía la huella revisada al confirmar la operación', () => {
    fixture.componentInstance.ejecutar();
    fixture.detectChanges();
    expect(api.ejecutarDeshabilitacion).toHaveBeenCalledWith(5, 'hash', 3, 'check-hash');
    expect(fixture.nativeElement.textContent).toContain('Deshabilitación ejecutada');
  });

  it('resume las operaciones que ejecuta y no atribuye acciones automáticas ajenas al flujo', () => {
    fixture.componentInstance.preview.set({ ...preview,
      correccionesPendientes: [{ idCorreccion: 4, idAsignacion: 8, idActivo: 10, idSolicitante: 3, motivo: 'Dato de inventario' }],
      subordinados: [{ idFuncionario: 9, rut: '99000007-7', nombre: 'Subordinado', cargo: 'Analista' }],
    });
    fixture.componentInstance.confirmOpen.set(true);
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('Se revocarán 0 accesos y permisos.');
    expect(text).toContain('Se devolverán 0 activos al stock general.');
    expect(text).toContain('El estado del funcionario pasará a Desactivado.');
    expect(text).not.toContain('correcciones pendientes');
    expect(text).not.toContain('relaciones de jefatura');
    expect(api.ejecutarDeshabilitacion).not.toHaveBeenCalled();
  });
});
