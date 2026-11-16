import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { AuthService } from './auth.service';

describe('AuthService', () => {
  let service: AuthService;
  let http: HttpTestingController;
  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(AuthService); http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('consulta /me y conserva el rol entregado por backend', () => {
    let result: unknown;
    service.cargarUsuario().subscribe(user => result = user);
    http.expectOne('/api/auth/me').flush({ idFuncionario: 7, correoInstitucional: 'p@gore.cl', nombre: 'Persona', rol: 'Practicante' });
    expect(result).toEqual({ idFuncionario: 7, correoInstitucional: 'p@gore.cl', nombre: 'Persona', rol: 'Practicante' });
    expect(service.usuario()?.rol).toBe('Practicante');
  });

  it('obtiene CSRF antes de iniciar sesión y envía correo, no RUT', () => {
    let rol = '';
    service.login('persona@gore.cl', 'clave').subscribe(user => rol = user.rol);
    http.expectOne('/api/auth/csrf').flush({ headerName: 'X-XSRF-TOKEN', parameterName: '_csrf' });
    const request = http.expectOne('/api/auth/login');
    expect(request.request.body).toEqual({ correo: 'persona@gore.cl', password: 'clave' });
    request.flush({ idFuncionario: 8, correoInstitucional: 'persona@gore.cl', nombre: 'Persona', rol: 'PersonalDTI' });
    expect(rol).toBe('PersonalDTI');
  });

  it('solicita código sin exponer si la cuenta existe en el contrato de interfaz', () => {
    let result: unknown;
    service.solicitarCodigo('persona@gore.cl').subscribe(value => result = value);
    http.expectOne('/api/auth/csrf').flush({ headerName: 'X-XSRF-TOKEN', parameterName: '_csrf' });
    const request = http.expectOne('/api/auth/verification/request');
    expect(request.request.body).toEqual({ correo: 'persona@gore.cl' });
    request.flush({ mensaje: 'Si la cuenta cumple las condiciones, recibirás un código en tu correo institucional.' });
    expect(result).toEqual({ mensaje: 'Si la cuenta cumple las condiciones, recibirás un código en tu correo institucional.' });
  });

  it('verifica el código antes de permitir que la pantalla establezca la clave', () => {
    let verified = false;
    service.verificarCodigo('persona@gore.cl', '123456').subscribe(() => verified = true);
    http.expectOne('/api/auth/csrf').flush({ headerName: 'X-XSRF-TOKEN', parameterName: '_csrf' });
    const request = http.expectOne('/api/auth/verification/verify');
    expect(request.request.body).toEqual({ correo: 'persona@gore.cl', codigo: '123456' });
    request.flush(null);
    expect(verified).toBe(true);
  });

  it('envía correo, contraseña y confirmación al flujo local de creación inicial', () => {
    service.establecerPassword('persona@gore.cl', 'ClaveLocalSegura123', 'ClaveLocalSegura123').subscribe();
    http.expectOne('/api/auth/csrf').flush({ headerName: 'X-XSRF-TOKEN', parameterName: '_csrf' });
    const request = http.expectOne('/api/auth/password/initial');
    expect(request.request.body).toEqual({
      correo: 'persona@gore.cl',
      password: 'ClaveLocalSegura123',
      confirmacion: 'ClaveLocalSegura123',
    });
    request.flush(null);
  });
});
