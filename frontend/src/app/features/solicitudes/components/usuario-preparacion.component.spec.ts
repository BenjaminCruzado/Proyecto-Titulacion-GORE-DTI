import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { FuncionarioApiService } from '../../funcionarios/services/funcionario-api.service';
import { UsuarioPreparacionComponent } from './usuario-preparacion.component';

describe('UsuarioPreparacionComponent en Habilitación', () => {
  beforeEach(() => TestBed.configureTestingModule({
    imports: [UsuarioPreparacionComponent],
    providers: [{ provide: FuncionarioApiService, useValue: {
      listarUnidades: () => of([]),
      validarIdentificadores: () => of({ rutNormalizado: '', rutValido: true, rutExistente: false, correoInstitucionalExistente: false }),
      buscarFuncionarios: () => of({ contenido: [], pagina: 0, tamano: 100, totalElementos: 0, totalPaginas: 0 }),
      obtenerFuncionario: () => of({}),
    } }],
  }));

  it('deja los campos editables directamente y conserva las referencias originales', () => {
    const fixture = TestBed.createComponent(UsuarioPreparacionComponent);
    fixture.componentRef.setInput('modoHabilitacion', true);
    fixture.componentRef.setInput('usuario', {
      rut: '99000001-8', primerNombre: 'Ana', segundoNombre: 'María', primerApellido: 'Pérez',
      segundoApellido: 'López', telefonoPersonal: '111', correoPersonal: 'ana@example.cl', cargo: 'Analista',
      calidadJuridica: 'CONTRATA', unidad: 'Unidad A', jefeDirecto: 'Jefa Uno',
    });
    fixture.detectChanges();
    const componente = fixture.componentInstance;

    expect(fixture.nativeElement.textContent).not.toContain('Editar información del funcionario');
    expect(fixture.nativeElement.textContent).not.toContain('Guardar cambios');
    const campos = [...fixture.nativeElement.querySelectorAll('input')]
      .filter((campo: HTMLInputElement) => campo.type !== 'search');
    expect(campos.length).toBeGreaterThan(1);
    expect(campos.every((campo: HTMLInputElement) => !campo.disabled)).toBe(true);
    expect(componente.valorReferencia('rut')).toBe('99000001-8');
    const referenciaNombre = 'Ana María Pérez López';
    expect(componente.valorReferencia('primerNombre')).toBe(referenciaNombre);
    expect(componente.valorReferencia('segundoNombre')).toBe(referenciaNombre);
    expect(componente.valorReferencia('primerApellido')).toBe(referenciaNombre);
    expect(componente.valorReferencia('segundoApellido')).toBe(referenciaNombre);
    expect(componente.etiquetaReferencia('rut')).toBe('Dato original');

    componente.cargo = 'Profesional';
    componente.primerNombre = 'Andrea';
    fixture.detectChanges();
    expect(componente.cargo).toBe('Profesional');
    expect(componente.valorReferencia('cargo')).toBe('Analista');
    expect(componente.valorReferencia('primerNombre')).toBe(referenciaNombre);
    fixture.destroy();
  });

  it('conserva el RUT original en la trazabilidad aunque se cambie el RUT preparado', () => {
    const fixture = TestBed.createComponent(UsuarioPreparacionComponent);
    fixture.componentRef.setInput('modoHabilitacion', true);
    fixture.componentRef.setInput('usuario', { rut: '99000001-8' });
    fixture.detectChanges();
    fixture.componentInstance.rutRecibido = '12345678-5';

    const preparado = fixture.componentInstance.exportarPreparacion();

    expect(preparado.rut).toBe('12345678-5');
    expect(preparado.trazabilidad?.['rut'].originalJanis).toBe('99000001-8');
    expect(preparado.trazabilidad?.['rut'].valorFinal).toBe('12345678-5');
    expect(fixture.componentInstance.valorReferencia('rut')).toBe('99000001-8');
    fixture.destroy();
  });

  it('mantiene la referencia de una coincidencia automática tras cambiar la selección', () => {
    const fixture = TestBed.createComponent(UsuarioPreparacionComponent);
    fixture.componentRef.setInput('modoHabilitacion', true);
    fixture.componentRef.setInput('usuario', { rut: '99000001-8', calidadJuridica: 'CONTRATA' });
    fixture.detectChanges();
    fixture.componentInstance.calidadJuridicaPreparada = 'PLANTA';

    expect(fixture.componentInstance.etiquetaReferencia('calidadJuridica')).toBe('Dato original');
    expect(fixture.componentInstance.valorReferencia('calidadJuridica')).toBe('CONTRATA');
    expect(fixture.componentInstance.exportarPreparacion().trazabilidad?.['calidadJuridica'].valorFinal).toBe('PLANTA');
    fixture.destroy();
  });

  it('restaura y exporta piso y código Methasys sin agregarlos a los datos originales', () => {
    const original = { rut: '99000001-8', cargo: 'Analista' };
    const progreso = { usuario: {
      rut: '99000001-8', primerNombre: 'Ana', segundoNombre: '', primerApellido: 'Pérez', segundoApellido: '',
      telefonoPersonal: '', correoPersonal: '', correoInstitucional: 'ana@gore.cl', fechaIngreso: '2026-11-13',
      calidadJuridica: 'CONTRATA', cargo: 'Analista', pisoUbicacion: 'Piso 10', codigoMethasys: 7654321,
      busquedaUnidad: '', busquedaJefe: '', idUnidadOrg: null, idJefeDirecto: null,
    } } as any;
    const fixture = TestBed.createComponent(UsuarioPreparacionComponent);
    fixture.componentRef.setInput('modoHabilitacion', true);
    fixture.componentRef.setInput('usuario', original);
    fixture.componentRef.setInput('progreso', progreso);
    fixture.detectChanges();

    const componente = fixture.componentInstance;
    expect(componente.pisoUbicacion).toBe(10);
    expect(componente.ubicacionPreparacion()).toBe('Piso 10');
    expect(componente.codigoMethasys).toBe(7654321);
    const exportado = componente.exportarPreparacion();
    expect(exportado.pisoUbicacion).toBe('10');
    expect(exportado.codigoMethasys).toBe(7654321);
    expect(JSON.stringify(original)).not.toContain('codigoMethasys');
    expect(JSON.stringify(original)).not.toContain('pisoUbicacion');

    componente.actualizarPiso(null);
    componente.codigoMethasys = null;
    const vacios = componente.exportarPreparacion();
    expect(vacios.pisoUbicacion).toBeNull();
    expect(vacios.codigoMethasys).toBeNull();
    fixture.destroy();
  });

  it('carga progreso antiguo sin campos nuevos usando valores vacíos y muestra controles editables', () => {
    const fixture = TestBed.createComponent(UsuarioPreparacionComponent);
    fixture.componentRef.setInput('modoHabilitacion', true);
    fixture.componentRef.setInput('usuario', { rut: '99000001-8' });
    fixture.componentRef.setInput('progreso', { usuario: {} } as any);
    fixture.detectChanges();
    const componente = fixture.componentInstance;
    expect(componente.pisoUbicacion).toBeNull();
    expect(componente.codigoMethasys).toBeNull();
    expect(fixture.nativeElement.textContent).toContain('Piso/ubicación');
    expect(fixture.nativeElement.textContent).toContain('Código Methasys');
    const codigo = [...fixture.nativeElement.querySelectorAll('input')]
      .find((input: HTMLInputElement) => input.type === 'number') as HTMLInputElement;
    expect(codigo).toBeDefined();
    expect(codigo.value).toBe('');
    const piso = [...fixture.nativeElement.querySelectorAll('input')]
      .find((input: HTMLInputElement) => input.getAttribute('min') === '0') as HTMLInputElement;
    expect(piso.type).toBe('number');
    expect(piso.step).toBe('1');
    expect(fixture.nativeElement.textContent).toContain('Ingresa 0 para identificar la Oficina de Partes.');
    fixture.destroy();
  });

  it('presenta el cero como Oficina de Partes y conserva valores legados no numéricos sin sobrescribirlos', () => {
    const fixture = TestBed.createComponent(UsuarioPreparacionComponent);
    fixture.componentRef.setInput('modoHabilitacion', true);
    fixture.componentRef.setInput('usuario', { rut: '99000001-8' });
    fixture.componentRef.setInput('progreso', { usuario: { pisoUbicacion: '0' } } as any);
    fixture.detectChanges();
    expect(fixture.componentInstance.ubicacionPreparacion()).toBe('Oficina de Partes');
    expect(fixture.componentInstance.exportarPreparacion().pisoUbicacion).toBe('0');
    fixture.destroy();

    const legadoInvalido = TestBed.createComponent(UsuarioPreparacionComponent);
    legadoInvalido.componentRef.setInput('modoHabilitacion', true);
    legadoInvalido.componentRef.setInput('usuario', { rut: '99000001-8' });
    legadoInvalido.componentRef.setInput('progreso', { usuario: { pisoUbicacion: 'Sótano' } } as any);
    legadoInvalido.detectChanges();
    expect(legadoInvalido.componentInstance.exportarPreparacion().pisoUbicacion).toBe('Sótano');
    expect(legadoInvalido.componentInstance.motivosValidacionAprobacion())
      .toContain('El valor guardado de Piso/ubicación no es un entero. Ingresa un entero desde 0 o deja el campo vacío.');
    legadoInvalido.destroy();
  });
});
