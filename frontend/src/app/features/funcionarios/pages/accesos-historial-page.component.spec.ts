import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { FuncionarioDetalle, Pagina, EventoHistorialAcceso } from '../models/funcionario.model';
import { FuncionarioApiService } from '../services/funcionario-api.service';
import { AccesosHistorialPageComponent } from './accesos-historial-page.component';

describe('AccesosHistorialPageComponent', () => {
  const funcionario = {
    id: 12,
    rut: '12345678-5',
    primerNombre: 'Ana',
    segundoNombre: null,
    primerApellido: 'Prueba',
    segundoApellido: null,
  } as FuncionarioDetalle;

  function crearFixture(eventos: EventoHistorialAcceso[]) {
    TestBed.configureTestingModule({
      imports: [AccesosHistorialPageComponent],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { paramMap: of(convertToParamMap({ id: '12' })) } },
        {
          provide: FuncionarioApiService,
          useValue: {
            obtenerFuncionario: () => of(funcionario),
            historialAccesos: () => of({
              contenido: eventos,
              pagina: 0,
              tamano: 20,
              totalElementos: eventos.length,
              totalPaginas: 1,
            } as Pagina<EventoHistorialAcceso>),
          },
        },
      ],
    });
    const fixture = TestBed.createComponent(AccesosHistorialPageComponent);
    fixture.detectChanges();
    fixture.detectChanges();
    return fixture;
  }

  it('muestra cambios de estado y perfiles del mismo evento con el sistema', () => {
    const evento = {
      idAuditoria: 1,
      fecha: '2026-11-12T10:00:00-03:00',
      idFuncionarioTecnico: 2,
      funcionarioTecnico: 'Responsable DTI',
      tipoEvento: 'EDICION_DIRECTA',
      accion: 'Edicion_Directa',
      codigoSolicitud: null,
      tipoSolicitud: null,
      cambios: [{ idSistema: 98, nombreSistema: 'DocDigital', estadoAnterior: 'Habilitado', estadoNuevo: 'Deshabilitado' }],
      perfiles: [{ idSistema: 98, nombreSistema: 'DocDigital', perfilesAgregados: ['Ver reservados'], perfilesEliminados: ['Oficina de Partes'] }],
      sistemasAprobados: [],
      gruposCorreo: [],
    } as EventoHistorialAcceso;

    const fixture = crearFixture([evento]);
    const contenido = fixture.nativeElement.textContent as string;

    expect(contenido).toContain('DocDigital');
    expect(contenido).toContain('Habilitado → Deshabilitado');
    expect(contenido).toContain('Perfiles agregados: Ver reservados');
    expect(contenido).toContain('Perfiles eliminados: Oficina de Partes');
    fixture.destroy();
  });

  it('mantiene legibles eventos antiguos que no traen cambios de perfiles', () => {
    const evento = {
      idAuditoria: 2,
      fecha: '2026-11-11T10:00:00-03:00',
      idFuncionarioTecnico: 2,
      funcionarioTecnico: 'Responsable DTI',
      tipoEvento: 'EDICION_DIRECTA',
      accion: 'Edicion_Directa',
      codigoSolicitud: null,
      tipoSolicitud: null,
      cambios: [{ idSistema: 7, nombreSistema: 'Sistema antiguo', estadoAnterior: 'Deshabilitado', estadoNuevo: 'Habilitado' }],
      sistemasAprobados: [],
      gruposCorreo: [],
    } as EventoHistorialAcceso;

    const fixture = crearFixture([evento]);
    const contenido = fixture.nativeElement.textContent as string;

    expect(contenido).toContain('Sistema antiguo');
    expect(contenido).toContain('Deshabilitado → Habilitado');
    expect(contenido).not.toContain('Perfiles agregados:');
    expect(contenido).not.toContain('Perfiles eliminados:');
    fixture.destroy();
  });

  it('muestra los permisos de carpeta anterior y nuevo dentro del evento directo', () => {
    const evento = {
      idAuditoria: 3,
      fecha: '2026-11-13T10:00:00-03:00',
      idFuncionarioTecnico: 2,
      funcionarioTecnico: 'Responsable DTI',
      tipoEvento: 'EDICION_DIRECTA',
      accion: 'Edicion_Directa',
      codigoSolicitud: null,
      tipoSolicitud: null,
      cambios: [],
      permisosCarpeta: [
        { idAcceso: 700, idSistema: 10, nombreSistema: 'Comunicaciones',
          permisoAnterior: 'LECTURA', permisoNuevo: 'LECTURA Y ESCRITURA' },
        { idAcceso: 701, idSistema: 11, nombreSistema: 'Finanzas',
          permisoAnterior: 'LECTURA Y ESCRITURA', permisoNuevo: null },
      ],
      sistemasAprobados: [],
      gruposCorreo: [],
    } as EventoHistorialAcceso;

    const fixture = crearFixture([evento]);
    expect(fixture.nativeElement.textContent).toContain('Comunicaciones');
    expect(fixture.nativeElement.textContent).toContain('Permiso de carpeta: LECTURA → LECTURA Y ESCRITURA');
    expect(fixture.nativeElement.textContent).toContain('Finanzas');
    expect(fixture.nativeElement.textContent).toContain('LECTURA Y ESCRITURA → sin permiso');
    fixture.destroy();
  });
});
