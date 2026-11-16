import { TestBed } from '@angular/core/testing';
import { signal } from '@angular/core';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { FuncionarioApiService } from '../services/funcionario-api.service';
import { FuncionariosPageComponent } from './funcionarios-page.component';
import { AuthService } from '../../../core/auth/auth.service';

describe('FuncionariosPageComponent: presentación de piso', () => {
  beforeEach(() => TestBed.configureTestingModule({
    imports: [FuncionariosPageComponent],
    providers: [provideRouter([]), { provide: AuthService, useValue: { usuario: signal({ rol: 'PersonalDTI' }) } }, { provide: FuncionarioApiService, useValue: {
      buscarFuncionarios: () => of({ contenido: [], pagina: 0, tamano: 20, totalElementos: 0, totalPaginas: 0 }),
      listarUnidades: () => of([]),
      listarHijas: () => of([]),
    } }],
  }));

  it('muestra Oficina de Partes, pisos canónicos y compatibilidad con Piso N histórico', () => {
    const fixture = TestBed.createComponent(FuncionariosPageComponent);
    fixture.detectChanges();
    const componente = fixture.componentInstance;
    expect(componente.ubicacionVisible('0')).toBe('Oficina de Partes');
    expect(componente.ubicacionVisible('3')).toBe('Piso 3');
    expect(componente.ubicacionVisible('Piso 10')).toBe('Piso 10');
    expect(componente.ubicacionVisible(null)).toBe('—');
    fixture.destroy();
  });

  it('oculta por completo el acceso a solicitudes para Practicante', () => {
    const fixture = TestBed.createComponent(FuncionariosPageComponent);
    const auth = TestBed.inject(AuthService) as unknown as { usuario: ReturnType<typeof signal> };
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.requests-link')).not.toBeNull();
    auth.usuario.set({ rol: 'Practicante' });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.requests-link')).toBeNull();
    fixture.destroy();
  });
});
