import { Routes } from '@angular/router';
import { activoConsultaGuard, authenticatedGuard, induccionGuard, jefeDtiGuard, personalDtiGuard, supportDtiGuard, supportReadGuard } from './core/auth/auth.guards';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'funcionarios' },
  { path: 'inventario/metricas', canActivate: [activoConsultaGuard],
    loadComponent: () => import('./features/activos/pages/metricas-inventario-page.component').then(m => m.MetricasInventarioPageComponent) },
  {
    path: 'activos',
    canActivate: [activoConsultaGuard],
    loadComponent: () => import('./features/activos/pages/activos-page.component').then(m => m.ActivosPageComponent),
  },
  { path: 'licencias', canActivate: [activoConsultaGuard],
    loadComponent: () => import('./features/licencias/pages/licencias-page.component').then(m => m.LicenciasPageComponent) },
  { path: 'licencias/:id', canActivate: [activoConsultaGuard],
    loadComponent: () => import('./features/licencias/pages/licencias-page.component').then(m => m.LicenciasPageComponent) },
  { path: 'contratos-licitaciones', canActivate: [jefeDtiGuard],
    loadComponent: () => import('./features/contratos/pages/modulo3-shell.component').then(m => m.Modulo3ShellComponent),
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'expedientes' },
      { path: 'expedientes', loadComponent: () => import('./features/contratos/pages/google-drive-page.component').then(m => m.GoogleDrivePageComponent) },
      { path: 'expedientes/:id/revisar', loadComponent: () => import('./features/contratos/pages/expediente-review-page.component').then(m => m.ExpedienteReviewPageComponent) },
      { path: 'licitaciones', loadComponent: () => import('./features/contratos/pages/licitaciones-page.component').then(m => m.LicitacionesPageComponent) },
      { path: 'licitaciones/:id', loadComponent: () => import('./features/contratos/pages/licitaciones-page.component').then(m => m.LicitacionesPageComponent) },
      { path: 'contratos', loadComponent: () => import('./features/contratos/pages/contratos-page.component').then(m => m.ContratosPageComponent) },
      { path: 'contratos/:id', loadComponent: () => import('./features/contratos/pages/contratos-page.component').then(m => m.ContratosPageComponent) },
      { path: 'alertas', loadComponent: () => import('./features/contratos/pages/alertas-page.component').then(m => m.AlertasPageComponent) },
    ] },
  { path: 'contratos-licitaciones/prueba', canActivate: [jefeDtiGuard],
    loadComponent: () => import('./features/contratos/pages/modulo3-prueba-shell.component').then(m => m.Modulo3PruebaShellComponent),
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'licitaciones' },
      { path: 'licitaciones', data: { manualOnly: true }, loadComponent: () => import('./features/contratos/pages/licitaciones-page.component').then(m => m.LicitacionesPageComponent) },
      { path: 'licitaciones/:id', data: { manualOnly: true }, loadComponent: () => import('./features/contratos/pages/licitaciones-page.component').then(m => m.LicitacionesPageComponent) },
      { path: 'contratos', data: { manualOnly: true }, loadComponent: () => import('./features/contratos/pages/contratos-page.component').then(m => m.ContratosPageComponent) },
      { path: 'contratos/:id', data: { manualOnly: true }, loadComponent: () => import('./features/contratos/pages/contratos-page.component').then(m => m.ContratosPageComponent) },
      { path: 'proveedores', loadComponent: () => import('./features/contratos/pages/proveedores-prueba-page.component').then(m => m.ProveedoresPruebaPageComponent) },
      { path: 'alertas', data: { manualOnly: true }, loadComponent: () => import('./features/contratos/pages/alertas-page.component').then(m => m.AlertasPageComponent) },
    ] },
  { path: 'parque-computacional', canActivate: [activoConsultaGuard],
    loadComponent: () => import('./features/activos/pages/parque-computacional-page.component').then(m => m.ParqueComputacionalPageComponent) },
  { path: 'parque-computacional/:id/historial', canActivate: [activoConsultaGuard],
    loadComponent: () => import('./features/activos/pages/activo-historial-page.component').then(m => m.ActivoHistorialPageComponent) },
  { path: 'parque-computacional/:id', canActivate: [activoConsultaGuard],
    loadComponent: () => import('./features/activos/pages/computador-detail-page.component').then(m => m.ComputadorDetailPageComponent) },
  { path: 'correcciones-asignacion', canActivate: [activoConsultaGuard],
    loadComponent: () => import('./features/activos/pages/correcciones-asignacion-page.component').then(m => m.CorreccionesAsignacionPageComponent) },
  { path: 'login', loadComponent: () => import('./core/auth/login-page.component').then(m => m.LoginPageComponent) },
  { path: 'crear-password', loadComponent: () => import('./core/auth/initial-password-page.component').then(m => m.InitialPasswordPageComponent) },
  {
    path: 'bodega/activos/:id/historial',
    canActivate: [activoConsultaGuard],
    loadComponent: () => import('./features/activos/pages/activo-historial-page.component')
      .then((module) => module.ActivoHistorialPageComponent),
  },
  {
    path: 'bodega/activos/:id',
    canActivate: [activoConsultaGuard],
    loadComponent: () => import('./features/bodega/pages/activo-bodega-detail-page.component')
      .then((module) => module.ActivoBodegaDetailPageComponent),
  },
  {
    path: 'activos/:id',
    canActivate: [activoConsultaGuard],
    loadComponent: () => import('./features/bodega/pages/activo-bodega-detail-page.component')
      .then((module) => module.ActivoBodegaDetailPageComponent),
  },
  {
    path: 'activos/:id/historial',
    canActivate: [activoConsultaGuard],
    loadComponent: () => import('./features/activos/pages/activo-historial-page.component')
      .then((module) => module.ActivoHistorialPageComponent),
  },
  {
    path: 'bodega',
    canActivate: [activoConsultaGuard],
    loadComponent: () => import('./features/bodega/pages/bodega-page.component')
      .then((module) => module.BodegaPageComponent),
  },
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
  { path: 'mesa-soporte/tickets/:id', canActivate: [supportReadGuard],
    loadComponent: () => import('./features/soporte/pages/support-ticket-detail-page.component').then(m=>m.SupportTicketDetailPageComponent) },
  { path: 'mesa-soporte/tickets', canActivate: [supportReadGuard],
    loadComponent: () => import('./features/soporte/pages/support-tickets-page.component').then(m=>m.SupportTicketsPageComponent) },
  { path: 'mesa-soporte/configuracion-sla', canActivate: [supportDtiGuard],
    loadComponent: () => import('./features/soporte/pages/support-sla-configuration-page.component').then(m=>m.SupportSlaConfigurationPageComponent) },
  { path: 'mesa-soporte', pathMatch:'full', canActivate: [supportReadGuard],
    loadComponent: () => import('./features/soporte/pages/support-dashboard-page.component').then(m=>m.SupportDashboardPageComponent) },
  { path: 'induccion', canActivate: [induccionGuard],
    loadComponent: () => import('./features/induccion/pages/induccion-page.component').then(m=>m.InduccionPageComponent) },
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
