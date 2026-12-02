import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { FuncionarioApiService } from '../../funcionarios/services/funcionario-api.service';
import { SolicitudPreparacion } from '../models/solicitud.model';
import { SolicitudCatalogoApiService } from '../services/solicitud-catalogo-api.service';
import { GruposCorreoSolicitudComponent } from './grupos-correo-solicitud.component';

describe('GruposCorreoSolicitudComponent: catálogo completo', () => {
  const solicitado = { idGrupoCorreo: 1, nombre: 'Operaciones', correo: 'ops@gore.cl' };
  const adicional = { idGrupoCorreo: 2, nombre: 'Comunicaciones', correo: 'com@gore.cl' };
  let listarCompleto: ReturnType<typeof vi.fn>;

  beforeEach(() => {
    listarCompleto = vi.fn(() => of([solicitado, adicional]));
    TestBed.configureTestingModule({
      imports: [GruposCorreoSolicitudComponent],
      providers: [
        { provide: FuncionarioApiService, useValue: { buscarGruposCorreo: vi.fn(() => of([solicitado])) } },
        { provide: SolicitudCatalogoApiService, useValue: { listarGruposCorreo: listarCompleto, listarSistemas: vi.fn(() => of([])) } },
      ],
    });
  });

  function crear(progreso: SolicitudPreparacion | null = null) {
    const fixture = TestBed.createComponent(GruposCorreoSolicitudComponent);
    fixture.componentRef.setInput('modo', 'preparacion');
    fixture.componentRef.setInput('payload', { gruposCorreo: [{ nombre: 'Ops', correo: solicitado.correo }] });
    fixture.componentRef.setInput('progreso', progreso);
    fixture.detectChanges();
    return fixture;
  }

  it('muestra primero el grupo solicitado, agrega el catálogo completo sin duplicarlo y restaura decisiones DTI', async () => {
    const fixture = crear();
    await fixture.whenStable();
    fixture.componentInstance.alternarCatalogoCompleto();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.componentInstance.gruposSolicitados()).toHaveLength(1);
    expect(fixture.componentInstance.gruposAdicionales().map((grupo) => grupo.catalogo?.idGrupoCorreo)).toEqual([2]);
    expect(fixture.componentInstance.preparacion()).toHaveLength(2);
    fixture.componentInstance.cambiarDecision('direct-grupo:2', 'HABILITAR');
    const directo = fixture.componentInstance.exportarGruposDirectos();
    expect(directo).toEqual([{ nombre: 'Comunicaciones', correo: 'com@gore.cl', idGrupoCorreo: 2, decision: 'HABILITAR' }]);
    fixture.destroy();

    const progreso = {
      schemaVersion: 2, revision: 3, usuario: {} as SolicitudPreparacion['usuario'], accesos: [], intranets: [],
      plataformas: [], gruposCorreo: [], carpetas: [], methasysSeleccion: { idFuncionarioReferencia: null,
        referencia: null, estadoConsulta: 'SIN_SELECCION', perfiles: [], decisionGlobal: null },
      gruposCorreoDirectos: directo,
    } satisfies SolicitudPreparacion;
    const recargado = crear(progreso);
    await recargado.whenStable();
    recargado.componentInstance.alternarCatalogoCompleto();
    await recargado.whenStable();
    expect(recargado.componentInstance.gruposAdicionales()[0].decision).toBe('HABILITAR');
    recargado.destroy();
    expect(listarCompleto).toHaveBeenCalledTimes(2);
  });
});
