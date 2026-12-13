import Decimal from 'decimal.js';
import type {
  CatalogoActivoResponseDTO, ComboItemResponseDTO, DisponibilidadResponseDTO, ReferenciaModificadorRequestDTO,
} from '../../core/dto';

export interface Articulo {
  id: number;
  tipo: 'producto' | 'combo';
  nombre: string;
  precio: number;
  grupo: string;
  disponible: number | null;
  componentes: ComboItemResponseDTO[];
}

export interface Linea {
  articulo: Articulo;
  cantidad: number | null;
  modificadores: ReferenciaModificadorRequestDTO[];
  nota: string;
}

const maximo = new Decimal('999999999.999');

function mcd(a: number, b: number): number {
  while (b !== 0) [a, b] = [b, a % b];
  return a;
}

// Cada componente debe poder registrarse en milésimas sin redondear la receta.
// Por ejemplo, con 0.125 por combo se puede vender en pasos de 0.008.
function capacidad(items: ComboItemResponseDTO[], stock: Map<number, number | null>): number | null {
  if (!items.length) return 0;
  let pasosPorUnidad = 1000;
  for (const item of items) {
    const milesimas = new Decimal(item.cantidad).times(1000).toNumber();
    pasosPorUnidad = mcd(pasosPorUnidad, milesimas);
  }
  let pasos = maximo.times(pasosPorUnidad).floor();
  let limitado = false;
  for (const item of items) {
    const saldo = stock.get(item.productoId);
    if (saldo === undefined || saldo === 0) return 0;
    if (saldo !== null) limitado = true;
    const posibles = new Decimal(saldo ?? maximo).times(pasosPorUnidad).divToInt(item.cantidad);
    pasos = Decimal.min(pasos, posibles);
  }
  return limitado ? pasos.div(pasosPorUnidad).toNumber() : null;
}

export class Disponibilidad {
  readonly articulos: Articulo[];
  private readonly stock = new Map<number, number | null>();
  private readonly actuales = new Map<string, Articulo>();

  constructor(catalogo: CatalogoActivoResponseDTO, saldos: DisponibilidadResponseDTO) {
    for (const p of saldos.productos) {
      this.stock.set(p.productoId, p.disponible === null ? null : Math.max(0, p.disponible));
    }
    this.articulos = [
      ...catalogo.productos.map((p): Articulo => ({
        id: p.id, tipo: 'producto', nombre: p.nombre, precio: p.precioFinal, grupo: p.categoriaNombre,
        disponible: this.saldo(p.id),
        componentes: [{ productoId: p.id, productoNombre: p.nombre, cantidad: 1 }],
      })),
      ...catalogo.combos.map((c): Articulo => ({
        id: c.id, tipo: 'combo', nombre: c.nombre, precio: c.precioFinal, grupo: 'Combos',
        disponible: capacidad(c.items, this.stock), componentes: c.items,
      })),
    ];
    for (const a of this.articulos) this.actuales.set(a.tipo + a.id, a);
  }

  private saldo(id: number) {
    const cantidad = this.stock.get(id);
    // Si el producto ya no está activo en Oracle, no se puede vender desde el catálogo anterior.
    return cantidad === undefined ? 0 : cantidad;
  }

  revisar(lineas: Linea[]): string[] {
    const avisos = new Set<string>();
    const consumo = new Map<number, Decimal>();
    for (const { articulo, cantidad } of lineas) {
      const actual = this.actuales.get(articulo.tipo + articulo.id);
      if (!actual || actual.nombre !== articulo.nombre ||
          actual.precio !== articulo.precio || !mismaReceta(articulo, actual)) {
        avisos.add('Cambió el catálogo. Quita «' + articulo.nombre + '» y revisa la selección.');
        continue;
      }
      if (!cantidad || cantidad < 0 || new Decimal(cantidad).decimalPlaces() > 3) continue;
      for (const item of actual.componentes) {
        const unidades = new Decimal(cantidad).times(item.cantidad);
        if (unidades.decimalPlaces() > 3) {
          avisos.add('Ajusta la cantidad de «' + actual.nombre + '». La receta de «' +
            item.productoNombre + '» admite hasta 3 decimales.');
          continue;
        }
        if (unidades.gt(maximo)) {
          avisos.add('Reduce la cantidad de «' + actual.nombre + '». El consumo de «' +
            item.productoNombre + '» supera ' + maximo + '.');
          continue;
        }
        if (this.stock.get(item.productoId) === null) continue;
        const previo = consumo.get(item.productoId) ?? new Decimal(0);
        consumo.set(item.productoId, previo.plus(unidades));
      }
    }
    for (const [id, requerido] of consumo) {
      const disponible = this.stock.get(id) ?? 0;
      if (requerido.lte(disponible)) continue;
      const nombre = this.actuales.get('producto' + id)?.nombre ?? 'Producto ' + id;
      avisos.add(nombre + ' · Disponible ' + disponible + ' · En ticket ' + requerido +
        ' · Faltante ' + requerido.minus(disponible));
    }
    return [...avisos];
  }
}

// La API ordena los componentes de cada combo por producto.
function mismaReceta(a: Articulo, b: Articulo): boolean {
  return a.componentes.length === b.componentes.length && a.componentes.every((item, i) =>
    item.productoId === b.componentes[i].productoId && item.cantidad === b.componentes[i].cantidad);
}
