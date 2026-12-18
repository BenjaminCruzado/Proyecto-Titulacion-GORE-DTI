import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { catchError, map, of } from 'rxjs';
import { AuthService } from './auth.service';

export const authenticatedGuard: CanActivateFn = (_route, state) => {
  const auth = inject(AuthService); const router = inject(Router);
  return auth.cargarUsuario().pipe(map(() => true), catchError(() => of(router.createUrlTree(['/login'], { queryParams: { returnUrl: state.url } }))));
};

export const personalDtiGuard: CanActivateFn = (_route, state) => {
  const auth = inject(AuthService); const router = inject(Router);
  return auth.cargarUsuario().pipe(
    map(user => user.rol === 'PersonalDTI' || user.rol === 'JefeDTI' ? true : router.createUrlTree(['/funcionarios'])),
    catchError(() => of(router.createUrlTree(['/login'], { queryParams: { returnUrl: state.url } }))),
  );
};

export const jefeDtiGuard: CanActivateFn = (_route, state) => {
  const auth = inject(AuthService); const router = inject(Router);
  return auth.cargarUsuario().pipe(
    map(user => user.rol === 'JefeDTI' ? true : router.createUrlTree(['/funcionarios'])),
    catchError(() => of(router.createUrlTree(['/login'], { queryParams: { returnUrl: state.url } }))),
  );
};

export const supportDtiGuard: CanActivateFn = (_route, state) => {
  const auth = inject(AuthService); const router = inject(Router);
  return auth.cargarUsuario().pipe(
    map(user => user.rol === 'PersonalDTI' || user.rol === 'JefeDTI' ? true : router.createUrlTree(['/funcionarios'])),
    catchError(() => of(router.createUrlTree(['/login'], { queryParams: { returnUrl: state.url } }))),
  );
};

export const supportReadGuard: CanActivateFn = (_route, state) => {
  const auth = inject(AuthService); const router = inject(Router);
  return auth.cargarUsuario().pipe(
    map(user => user.rol === 'PersonalDTI' || user.rol === 'JefeDTI' || user.rol === 'Practicante'
      ? true : router.createUrlTree(['/funcionarios'])),
    catchError(() => of(router.createUrlTree(['/login'], { queryParams: { returnUrl: state.url } }))),
  );
};

export const induccionGuard: CanActivateFn = (_route, state) => {
  const auth = inject(AuthService); const router = inject(Router);
  return auth.cargarUsuario().pipe(
    map(user => user.rol === 'PersonalDTI' || user.rol === 'JefeDTI' || user.rol === 'Practicante'
      ? true : router.createUrlTree(['/funcionarios'])),
    catchError(() => of(router.createUrlTree(['/login'], { queryParams: { returnUrl: state.url } }))),
  );
};

export const activoConsultaGuard: CanActivateFn = (_route, state) => {
  const auth = inject(AuthService); const router = inject(Router);
  return auth.cargarUsuario().pipe(
    map(user => user.rol === 'PersonalDTI' || user.rol === 'JefeDTI' || user.rol === 'Practicante'
      ? true : router.createUrlTree(['/funcionarios'])),
    catchError(() => of(router.createUrlTree(['/login'], { queryParams: { returnUrl: state.url } }))),
  );
};
