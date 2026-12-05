import { Component, input } from '@angular/core';

export type IconoNombre =
  | 'dashboard'
  | 'pos'
  | 'ventas'
  | 'caja'
  | 'clientes'
  | 'productos'
  | 'combos'
  | 'categorias'
  | 'modificadores'
  | 'reportes'
  | 'configuracion'
  | 'comandas'
  | 'mesas'
  | 'tienda'
  | 'menu'
  | 'derecha'
  | 'ir'
  | 'mas'
  | 'fecha'
  | 'ingreso'
  | 'ticket'
  | 'buscar'
  | 'editar'
  | 'borrar'
  | 'bolsa'
  | 'menos'
  | 'cerrar'
  | 'recargar'
  | 'paquete';

@Component({
  selector: 'app-icono',
  template: `<svg
    aria-hidden="true"
    [attr.width]="tam()"
    [attr.height]="tam()"
    fill="none"
    stroke="currentColor"
    stroke-width="1.75"
    stroke-linecap="round"
    stroke-linejoin="round"
  >
    <use [attr.href]="'iconos.svg#' + nombre()" />
  </svg>`,
  styles: [':host,svg{display:inline-flex;align-items:center;flex-shrink:0}'],
})
export class Icono {
  nombre = input.required<IconoNombre>();
  tam = input(18);
}
