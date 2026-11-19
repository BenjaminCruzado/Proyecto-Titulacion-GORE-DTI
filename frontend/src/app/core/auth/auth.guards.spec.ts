import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { firstValueFrom, Observable, of } from 'rxjs';
import { activoConsultaGuard, personalDtiGuard } from './auth.guards';
import { AuthService } from './auth.service';

describe('asset access guards', () => {
  let rol: 'PersonalDTI' | 'Practicante';
  const router = { createUrlTree: vi.fn(() => ({ redirect: true })) };
  const auth = { cargarUsuario: vi.fn(() => of({ rol: 'PersonalDTI' as 'PersonalDTI' | 'Practicante' })) };

  beforeEach(() => {
    rol = 'PersonalDTI';
    auth.cargarUsuario.mockImplementation(() => of({ rol }));
    router.createUrlTree.mockClear();
    TestBed.configureTestingModule({ providers: [
      { provide: AuthService, useValue: auth },
      { provide: Router, useValue: router },
    ] });
  });

  it('permite que PersonalDTI y Practicante consulten activos e historial', async () => {
    for (const profile of ['PersonalDTI', 'Practicante'] as const) {
      rol = profile;
      const result = TestBed.runInInjectionContext(() => activoConsultaGuard({} as never, { url: '/activos' } as never));
      expect(await firstValueFrom(result as Observable<unknown>)).toBe(true);
    }
  });

  it('mantiene las rutas administrativas reservadas a PersonalDTI', async () => {
    rol = 'Practicante';
    const result = TestBed.runInInjectionContext(() => personalDtiGuard({} as never, { url: '/solicitudes' } as never));
    expect(await firstValueFrom(result as Observable<unknown>)).toEqual({ redirect: true });
    expect(router.createUrlTree).toHaveBeenCalledWith(['/funcionarios']);
  });
});
