import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from './auth';

export const authGuard: CanActivateFn = async () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return (await auth.restaurar()) || router.parseUrl('/login');
};
export const roleGuard: CanActivateFn = async (ruta) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  if (!(await auth.restaurar())) return router.parseUrl('/login');
  return auth.permite(ruta.routeConfig?.path ?? '') || router.parseUrl('/acceso-denegado');
};
export const inicioGuard: CanActivateFn = async () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  await auth.restaurar();
  return router.parseUrl(auth.inicio);
};
export const invitadoGuard: CanActivateFn = async () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return (await auth.restaurar()) ? router.parseUrl(auth.inicio) : true;
};
