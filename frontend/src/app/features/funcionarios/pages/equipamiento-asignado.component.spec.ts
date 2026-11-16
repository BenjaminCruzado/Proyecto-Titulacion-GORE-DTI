import { TestBed } from '@angular/core/testing';
import { FuncionarioApiService } from '../services/funcionario-api.service';
import { AuthService } from '../../../core/auth/auth.service';
import { EquipamientoAsignadoComponent } from './equipamiento-asignado.component';

describe('EquipamientoAsignadoComponent', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [EquipamientoAsignadoComponent],
      providers: [{ provide: FuncionarioApiService, useValue: {} }],
    });
  });

  it('muestra guion cuando la observación es nula, vacía o solo espacios', () => {
    const fixture = TestBed.createComponent(EquipamientoAsignadoComponent);
    const component = fixture.componentInstance;

    expect(component.observacionVisible(null)).toBe('—');
    expect(component.observacionVisible('')).toBe('—');
    expect(component.observacionVisible('   \t  ')).toBe('—');

    fixture.destroy();
  });

  it('mantiene el contenido de la observación cuando existe', () => {
    const fixture = TestBed.createComponent(EquipamientoAsignadoComponent);

    expect(fixture.componentInstance.observacionVisible('Equipo entregado')).toBe('Equipo entregado');

    fixture.destroy();
  });

  it('reserva la consulta del historial de activos a PersonalDTI', () => {
    const fixture = TestBed.createComponent(EquipamientoAsignadoComponent);
    const component = fixture.componentInstance;
    const auth = TestBed.inject(AuthService);

    expect(component.puedeConsultarHistorial()).toBe(false);
    auth.usuario.set({ idFuncionario: 1, correoInstitucional: 'dti@gore.cl', nombre: 'Persona', rol: 'PersonalDTI' });
    expect(component.puedeConsultarHistorial()).toBe(true);

    fixture.destroy();
  });
});
