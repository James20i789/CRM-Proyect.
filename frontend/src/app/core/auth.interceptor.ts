import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { AuthService } from './auth';

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const url = new URL(req.url, document.baseURI);
  if (
    url.origin !== location.origin ||
    !url.pathname.startsWith('/api/v1/') ||
    url.pathname === '/api/v1/auth/login'
  ) {
    return next(req);
  }
  const auth = inject(AuthService);
  const router = inject(Router);
  const token = auth.vigente();
  const solicitud = token ? req.clone({ setHeaders: { Authorization: 'Bearer ' + token } }) : req;
  return next(solicitud).pipe(
    catchError((error: unknown) => {
      if (error instanceof HttpErrorResponse && token === auth.vigente()) {
        if (error.status === 401) auth.salir();
        if (error.status === 403) void router.navigateByUrl('/acceso-denegado');
      }
      return throwError(() => error);
    }),
  );
};
