import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { firstValueFrom, Observable, of } from 'rxjs';
import { activoConsultaGuard, induccionGuard, jefeDtiGuard, personalDtiGuard, supportDtiGuard, supportReadGuard } from './auth.guards';
import { AuthService } from './auth.service';

describe('asset access guards', () => {
  let rol: 'PersonalDTI' | 'JefeDTI' | 'Practicante';
  const router = { createUrlTree: vi.fn(() => ({ redirect: true })) };
  const auth = { cargarUsuario: vi.fn(() => of({ rol: 'PersonalDTI' as 'PersonalDTI' | 'JefeDTI' | 'Practicante' })) };

  beforeEach(() => {
    rol = 'PersonalDTI';
    auth.cargarUsuario.mockImplementation(() => of({ rol }));
    router.createUrlTree.mockClear();
    TestBed.configureTestingModule({ providers: [
      { provide: AuthService, useValue: auth },
      { provide: Router, useValue: router },
    ] });
  });

  it('permite que PersonalDTI, JefeDTI y Practicante consulten activos e historial', async () => {
    for (const profile of ['PersonalDTI', 'JefeDTI', 'Practicante'] as const) {
      rol = profile;
      const result = TestBed.runInInjectionContext(() => activoConsultaGuard({} as never, { url: '/activos' } as never));
      expect(await firstValueFrom(result as Observable<unknown>)).toBe(true);
    }
  });

  it('permite que JefeDTI acceda a rutas administrativas y reserva el acceso a otros roles DTI', async () => {
    rol = 'JefeDTI';
    auth.cargarUsuario.mockReturnValue(of({ rol }));
    const allowed = TestBed.runInInjectionContext(() => personalDtiGuard({} as never, { url: '/solicitudes' } as never));
    expect(await firstValueFrom(allowed as Observable<unknown>)).toBe(true);
    rol = 'Practicante';
    auth.cargarUsuario.mockReturnValue(of({ rol }));
    const result = TestBed.runInInjectionContext(() => personalDtiGuard({} as never, { url: '/solicitudes' } as never));
    expect(await firstValueFrom(result as Observable<unknown>)).toEqual({ redirect: true });
    expect(router.createUrlTree).toHaveBeenCalledWith(['/funcionarios']);
  });

  it('reserva el módulo 3 exclusivamente a JefeDTI', async () => {
    rol = 'JefeDTI'; auth.cargarUsuario.mockReturnValue(of({ rol }));
    const allowed = TestBed.runInInjectionContext(() => jefeDtiGuard({} as never, { url: '/contratos-licitaciones' } as never));
    expect(await firstValueFrom(allowed as Observable<unknown>)).toBe(true);
    for (const profile of ['PersonalDTI', 'Practicante'] as const) {
      rol = profile; auth.cargarUsuario.mockReturnValue(of({ rol }));
      const denied = TestBed.runInInjectionContext(() => jefeDtiGuard({} as never, { url: '/contratos-licitaciones' } as never));
      expect(await firstValueFrom(denied as Observable<unknown>)).toEqual({ redirect: true });
    }
  });

  it('permite que PersonalDTI y JefeDTI accedan a Mesa de Soporte', async () => {
    for (const profile of ['PersonalDTI', 'JefeDTI'] as const) {
      rol = profile;
      auth.cargarUsuario.mockReturnValue(of({ rol: profile }));
      const result = TestBed.runInInjectionContext(() => supportDtiGuard({} as never, { url: '/mesa-soporte' } as never));
      expect(await firstValueFrom(result as Observable<unknown>)).toBe(true);
    }
  });

  it('permite Practicante al guard de solo lectura y mantiene fuera la configuración SLA', async()=>{
    rol='Practicante';auth.cargarUsuario.mockReturnValue(of({rol}));
    const read=TestBed.runInInjectionContext(()=>supportReadGuard({} as never,{url:'/mesa-soporte/tickets'} as never));
    expect(await firstValueFrom(read as Observable<unknown>)).toBe(true);
    const admin=TestBed.runInInjectionContext(()=>supportDtiGuard({} as never,{url:'/mesa-soporte/configuracion-sla'} as never));
    expect(await firstValueFrom(admin as Observable<unknown>)).toEqual({redirect:true});
  });

  it('permite a los tres roles DTI acceder al módulo de inducción', async () => {
    for (const profile of ['PersonalDTI', 'JefeDTI', 'Practicante'] as const) {
      rol = profile; auth.cargarUsuario.mockReturnValue(of({ rol: profile }));
      const result = TestBed.runInInjectionContext(() => induccionGuard({} as never, { url: '/induccion' } as never));
      expect(await firstValueFrom(result as Observable<unknown>)).toBe(true);
    }
  });
});
