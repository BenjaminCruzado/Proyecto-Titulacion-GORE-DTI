import { Routes } from '@angular/router';
import { authenticatedGuard, personalDtiGuard } from './core/auth/auth.guards';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'funcionarios' },
  { path: 'login', loadComponent: () => import('./core/auth/login-page.component').then(m => m.LoginPageComponent) },
  { path: 'crear-password', loadComponent: () => import('./core/auth/initial-password-page.component').then(m => m.InitialPasswordPageComponent) },
  {
    path: 'funcionarios',
    canActivate: [authenticatedGuard],
    loadComponent: () => import('./features/funcionarios/pages/funcionarios-page.component')
      .then((module) => module.FuncionariosPageComponent),
  },
  {
    path: 'solicitudes',
    canActivate: [personalDtiGuard],
    loadComponent: () => import('./features/solicitudes/pages/solicitudes-page.component')
      .then((module) => module.SolicitudesPageComponent),
  },
  {
    path: 'solicitudes/:id',
    canActivate: [personalDtiGuard],
    loadComponent: () => import('./features/solicitudes/pages/solicitud-detalle-page.component')
      .then((module) => module.SolicitudDetallePageComponent),
  },
  {
    path: 'funcionarios/:id/accesos/historial',
    canActivate: [personalDtiGuard],
    loadComponent: () => import('./features/funcionarios/pages/accesos-historial-page.component')
      .then((module) => module.AccesosHistorialPageComponent),
  },
  {
    path: 'funcionarios/:id',
    canActivate: [authenticatedGuard],
    loadComponent: () => import('./features/funcionarios/pages/funcionario-detail-page.component')
      .then((module) => module.FuncionarioDetailPageComponent),
  },
  { path: '**', redirectTo: 'funcionarios' },
];
