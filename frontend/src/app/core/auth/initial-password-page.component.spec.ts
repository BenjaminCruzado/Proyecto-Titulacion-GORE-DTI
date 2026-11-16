import { of } from 'rxjs';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { AuthService } from './auth.service';
import { InitialPasswordPageComponent } from './initial-password-page.component';

describe('InitialPasswordPageComponent: creación local', () => {
  let auth: { establecerPassword: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    auth = { establecerPassword: vi.fn(() => of(void 0)) };
    TestBed.configureTestingModule({
      imports: [InitialPasswordPageComponent],
      providers: [provideRouter([]), { provide: AuthService, useValue: auth }],
    });
  });

  it('muestra correo, contraseña y confirmación sin pedir ni verificar códigos', () => {
    const fixture = TestBed.createComponent(InitialPasswordPageComponent);
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('[formControlName="correo"]')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('[formControlName="password"]')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('[formControlName="confirmacion"]')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('[formControlName="codigo"]')).toBeNull();
    expect(fixture.nativeElement.textContent).not.toContain('Enviar código');
    fixture.destroy();
  });

  it('impide enviar contraseñas que no coinciden y envía los valores confirmados', () => {
    const fixture = TestBed.createComponent(InitialPasswordPageComponent);
    const component = fixture.componentInstance;
    const router = TestBed.inject(Router);
    vi.spyOn(router, 'navigate').mockResolvedValue(true);
    component.form.setValue({ correo: 'persona@gore.cl', password: 'ClaveLocalSegura123', confirmacion: 'OtraClaveLocalSegura123' });
    component.enviar();
    expect(auth.establecerPassword).not.toHaveBeenCalled();

    component.form.controls.confirmacion.setValue('ClaveLocalSegura123');
    component.enviar();
    expect(auth.establecerPassword).toHaveBeenCalledWith('persona@gore.cl', 'ClaveLocalSegura123', 'ClaveLocalSegura123');
    expect(router.navigate).toHaveBeenCalledWith(['/login']);
    fixture.destroy();
  });
});
