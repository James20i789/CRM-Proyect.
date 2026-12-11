import { Routes } from '@angular/router';

import { Layout } from './layout/layout';
import { authGuard, roleGuard, inicioGuard, invitadoGuard } from './core/auth.guards';

const protegidas: Routes = [
  { path: 'entregas', loadComponent: () => import('./features/entregas/entregas').then(m => m.Entregas), title: 'Entregas · Ágora' },
  { path: 'dashboard', loadComponent: () => import('./features/dashboard/dashboard').then(m => m.Dashboard), title: 'Dashboard · Ágora' },
  { path: 'pos', loadComponent: () => import('./features/pos/pos').then(m => m.Pos), title: 'Punto de venta · Ágora' },
  { path: 'caja', loadComponent: () => import('./features/caja/caja').then(m => m.Caja), title: 'Caja y arqueo · Ágora' },
  { path: 'clientes', loadComponent: () => import('./features/clientes/clientes').then(m => m.Clientes), title: 'Clientes · Ágora' },
  { path: 'configuracion', loadComponent: () => import('./features/configuracion/configuracion').then(m => m.Configuracion), title: 'Configuración · Ágora' },
  { path: 'reportes', loadComponent: () => import('./features/reportes/reportes').then(m => m.Reportes), title: 'Reportes · Ágora' },
  ...['ventas', 'mesas', 'comandas'].map((vista) => ({
    path: vista,
    loadComponent: () => import('./features/ventas/ventas').then(m => m.Ventas),
    data: { vista },
    title: vista.charAt(0).toUpperCase() + vista.slice(1) + ' · Ágora',
  })),
  ...Object.entries({
    categorias: 'Categorías',
    productos: 'Productos',
    combos: 'Combos',
    modificadores: 'Modificadores',
  }).map(([tipo, nombre]) => ({
    path: tipo,
    loadComponent: () => import('./features/catalogo/catalogo').then(m => m.Catalogo),
    data: { tipo },
    title: nombre + ' · Ágora',
  })),
];
export const routes: Routes = [
  { path: 'login', loadComponent: () => import('./features/acceso/acceso').then(m => m.Login), canActivate: [invitadoGuard], title: 'Iniciar sesión · Ágora' },
  {
    path: '',
    component: Layout,
    canActivate: [authGuard],
    children: [
      { path: '', pathMatch: 'full', loadComponent: () => import('./features/acceso/acceso').then(m => m.Login), canActivate: [inicioGuard] },
      { path: 'acceso-denegado', loadComponent: () => import('./features/acceso/acceso').then(m => m.AccesoDenegado), title: 'Acceso denegado · Ágora' },
      ...protegidas.map((ruta) => ({ ...ruta, canActivate: [roleGuard] })),
      { path: '**', redirectTo: '' },
    ],
  },
];
