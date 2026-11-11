import { Routes } from '@angular/router';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'funcionarios' },
  {
    path: 'funcionarios',
    loadComponent: () => import('./features/funcionarios/pages/funcionarios-page.component')
      .then((module) => module.FuncionariosPageComponent),
  },
  {
    path: 'solicitudes',
    loadComponent: () => import('./features/solicitudes/pages/solicitudes-page.component')
      .then((module) => module.SolicitudesPageComponent),
  },
  {
    path: 'solicitudes/:id',
    loadComponent: () => import('./features/solicitudes/pages/solicitud-detalle-page.component')
      .then((module) => module.SolicitudDetallePageComponent),
  },
  {
    path: 'funcionarios/:id/accesos/historial',
    loadComponent: () => import('./features/funcionarios/pages/accesos-historial-page.component')
      .then((module) => module.AccesosHistorialPageComponent),
  },
  {
    path: 'funcionarios/:id',
    loadComponent: () => import('./features/funcionarios/pages/funcionario-detail-page.component')
      .then((module) => module.FuncionarioDetailPageComponent),
  },
  { path: '**', redirectTo: 'funcionarios' },
];
