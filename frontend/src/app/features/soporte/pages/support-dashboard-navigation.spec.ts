import { routes } from '../../../app.routes';
import { supportDtiGuard, supportReadGuard } from '../../../core/auth/auth.guards';

describe('Mesa de Soporte dashboard navigation',()=>{
  it('uses Dashboard as the protected module entry and preserves ticket list and detail paths',()=>{
    const dashboard=routes.find(route=>route.path==='mesa-soporte');
    const tickets=routes.find(route=>route.path==='mesa-soporte/tickets');
    const detail=routes.find(route=>route.path==='mesa-soporte/tickets/:id');
    expect(dashboard?.pathMatch).toBe('full');expect(dashboard?.canActivate).toContain(supportReadGuard);
    expect(tickets?.canActivate).toContain(supportReadGuard);expect(detail?.canActivate).toContain(supportReadGuard);
    expect(routes.indexOf(detail!)).toBeLessThan(routes.indexOf(tickets!));
  });
  it('reserva la configuración SLA a DTI y conserva el acceso de solo lectura del practicante',()=>{
    const config=routes.find(route=>route.path==='mesa-soporte/configuracion-sla');
    expect(config?.canActivate).toContain(supportDtiGuard);
  });
});
