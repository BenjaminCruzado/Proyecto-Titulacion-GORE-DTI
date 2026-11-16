import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { AuthService } from './auth.service';

export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const auth = inject(AuthService); const router = inject(Router);
  return next(request.clone({ withCredentials: true })).pipe(catchError((error: HttpErrorResponse) => {
    const openAuthCall = request.url.includes('/api/auth/login') || request.url.includes('/api/auth/verification/')
      || request.url.includes('/api/auth/password/initial') || request.url.includes('/api/auth/csrf');
    if (error.status === 401 && !openAuthCall && !request.url.includes('/api/auth/me')) {
      auth.usuario.set(null); void router.navigate(['/login']);
    }
    if (error.status === 403) void router.navigate(['/funcionarios']);
    return throwError(() => error);
  }));
};
