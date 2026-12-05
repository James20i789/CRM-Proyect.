import { Component, HostListener, inject } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet, NavigationEnd } from '@angular/router';
import { filter } from 'rxjs';
import { Icono, IconoNombre } from '../shared/icono';
import { Negocio, etiqueta } from '../core/negocio';
import { mensajeError } from '../shared/vista';
interface Enlace {
  ruta: string;
  nombre: string;
  icono: IconoNombre;
  flag?: 'usaMesas' | 'usaComanda';
}
const grupos: { titulo: string; enlaces: Enlace[] }[] = [
  {
    titulo: 'Operación',
    enlaces: [
      { ruta: 'dashboard', nombre: 'Dashboard', icono: 'dashboard' },
      { ruta: 'pos', nombre: 'Punto de venta', icono: 'pos' },
      { ruta: 'ventas', nombre: 'Ventas', icono: 'ventas' },
      { ruta: 'caja', nombre: 'Caja', icono: 'caja' },
    ],
  },
  {
    titulo: 'Gestión',
    enlaces: [
      { ruta: 'clientes', nombre: 'Clientes', icono: 'clientes' },
      { ruta: 'productos', nombre: 'Productos', icono: 'productos' },
      { ruta: 'categorias', nombre: 'Categorías', icono: 'categorias' },
      { ruta: 'combos', nombre: 'Combos', icono: 'combos' },
      { ruta: 'modificadores', nombre: 'Modificadores', icono: 'modificadores' },
      { ruta: 'mesas', nombre: 'Mesas', icono: 'mesas', flag: 'usaMesas' },
      { ruta: 'comandas', nombre: 'Comandas', icono: 'comandas', flag: 'usaComanda' },
    ],
  },
  { titulo: 'Análisis', enlaces: [{ ruta: 'reportes', nombre: 'Reportes', icono: 'reportes' }] },
];
@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, Icono],
  templateUrl: './layout.html',
  styleUrl: './layout.css',
})
export class Layout {
  negocio = inject(Negocio);
  router = inject(Router);
  grupos = grupos;
  etiqueta = etiqueta;
  movil = false;
  compacto = false;
  error = '';
  get pagina() {
    const ruta = this.router.url.split(/[/?]/)[1];
    return (
      grupos.flatMap((g) => g.enlaces).find((e) => e.ruta === ruta)?.nombre ??
      (ruta === 'configuracion' ? 'Configuración' : 'Dashboard')
    );
  }
  constructor() {
    void this.iniciar();
    this.router.events
      .pipe(filter((e) => e instanceof NavigationEnd))
      .subscribe(() => (this.movil = false));
  }
  async iniciar() {
    try {
      await this.negocio.cargar();
      this.error = '';
    } catch (e) {
      this.error = mensajeError(e);
    }
  }
  alternar() {
    if (matchMedia('(max-width: 820px)').matches) this.movil = !this.movil;
    else this.compacto = !this.compacto;
  }
  @HostListener('document:keydown.escape') escape() {
    this.movil = false;
  }
}
