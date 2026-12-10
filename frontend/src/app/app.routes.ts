import { Routes } from '@angular/router';
import { Dashboard } from './features/dashboard/dashboard';
import { Configuracion } from './features/configuracion/configuracion';
import { Catalogo } from './features/catalogo/catalogo';
import { Clientes } from './features/clientes/clientes';
import { Caja } from './features/caja/caja';
import { Pos } from './features/pos/pos';
import { Ventas } from './features/ventas/ventas';
import { Reportes } from './features/reportes/reportes';

import { Layout } from './layout/layout';
import { Login, AccesoDenegado } from './features/acceso/acceso';
import { Entregas } from './features/entregas/entregas';
import { authGuard, roleGuard, inicioGuard, invitadoGuard } from './core/auth.guards';

const protegidas: Routes = [
  { path: 'entregas', component: Entregas, title: 'Entregas · Ágora' },
  { path: 'dashboard', component: Dashboard, title: 'Dashboard · Ágora' },
  { path: 'pos', component: Pos, title: 'Punto de venta · Ágora' },
  { path: 'caja', component: Caja, title: 'Caja y arqueo · Ágora' },
  { path: 'clientes', component: Clientes, title: 'Clientes · Ágora' },
  { path: 'configuracion', component: Configuracion, title: 'Configuración · Ágora' },
  { path: 'reportes', component: Reportes, title: 'Reportes · Ágora' },
  ...['ventas', 'mesas', 'comandas'].map((vista) => ({
    path: vista,
    component: Ventas,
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
    component: Catalogo,
    data: { tipo },
    title: nombre + ' · Ágora',
  })),
];
export const routes: Routes = [
  { path: 'login', component: Login, canActivate: [invitadoGuard], title: 'Iniciar sesión · Ágora' },
  {
    path: '',
    component: Layout,
    canActivate: [authGuard],
    children: [
      { path: '', pathMatch: 'full', component: Login, canActivate: [inicioGuard] },
      { path: 'acceso-denegado', component: AccesoDenegado, title: 'Acceso denegado · Ágora' },
      ...protegidas.map((ruta) => ({ ...ruta, canActivate: [roleGuard] })),
      { path: '**', redirectTo: '' },
    ],
  },
];
