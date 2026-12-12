import { Component, Input, OnChanges, ViewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import * as D from '../../core/dto';
import { Dialogo } from '../../shared/dialogo';
import { Icono } from '../../shared/icono';
import { EstadoVista } from '../../shared/estado';
import { Decimales } from '../../shared/decimales';
import { Paginador, VistaPaginada } from '../../shared/paginador';
import { Inventario } from './inventario';

type Tipo = 'categorias' | 'productos' | 'combos' | 'modificadores';
type Fila = D.CategoriaResponseDTO | D.ProductoResponseDTO | D.ComboResponseDTO;
const textos = {
  categorias: ['Categorías', 'Categoría', 'Agrupación de productos del catálogo.'],
  productos: ['Productos', 'Producto', 'Precios, categorías y existencias del catálogo.'],
  combos: ['Combos', 'Combo', 'Recetas de productos con un precio de venta propio.'],
  modificadores: ['Modificadores', 'Modificador', 'Indicaciones disponibles para cada línea de venta.'],
};
@Component({
  imports: [Paginador, FormsModule, Dialogo, Icono, EstadoVista, Decimales, Inventario],
  templateUrl: './catalogo.html',
  styleUrl: './catalogo.css',
})
export class Catalogo extends VistaPaginada implements OnChanges {
  @ViewChild(Inventario) inventario?: Inventario;
  @Input({ required: true }) tipo: Tipo = 'categorias';
  filas: Fila[] = [];
  categorias: D.CategoriaResponseDTO[] = [];
  productos: D.ProductoResponseDTO[] = [];
  texto = '';
  soloBajo = false;
  modal: '' | 'editar' | 'baja' = '';
  id: number | null = null;
  nombre = '';
  precio: number | null = 0;
  categoriaId: number | null = null;
  controla = false;
  stock: number | null = 0;
  minimo: number | null = 0;
  items: { productoId: number | null; cantidad: number | null }[] = [];
  get titulos() {
    return textos[this.tipo];
  }
  get visibles() {
    if (this.tipo === 'productos') return this.filas;
    const t = this.texto.trim().toLocaleLowerCase();
    return this.filas.filter(
      (f) =>
        (f.nombre + ' ' + ('categoriaNombre' in f ? f.categoriaNombre : ''))
          .toLocaleLowerCase()
          .includes(t) &&
        (!this.soloBajo || ('stockBajo' in f && f.stockBajo)),
    );
  }
  get recetaValida() {
    return (
      this.items.length > 0 &&
      this.items.every((i) => i.productoId && i.cantidad && i.cantidad > 0) &&
      new Set(this.items.map((i) => i.productoId)).size === this.items.length
    );
  }
  ngOnChanges() {
    this.modal = '';
    this.texto = '';
    this.soloBajo = false;
    this.filas = [];
    this.pagina = 0;
    this.total = 0;
    this.aviso.set('');
    void this.actualizar();
  }
  actualizar() {
    const tipo = this.tipo;
    return this.cargar(
      () =>
        Promise.all([
          tipo === 'productos' ? this.api.productosPagina(this.pagina, this.tamano, this.texto, this.soloBajo)
            : this.api[tipo].listar(),
          tipo === 'productos' ? this.api.categorias.listar() : Promise.resolve({ items: [] }),
          tipo === 'combos' ? this.api.catalogo().then(c => c.productos) : Promise.resolve([]),
        ]),
      ([r, c, p]) => {
        this.filas = r.items;
        this.categorias = c.items;
        this.productos = p;
        if ('total' in r && typeof r.total === 'number') this.recibirTotal(r.total);
      },
    );
  }
  editar(f?: Fila) {
    this.id = f?.id ?? null;
    this.nombre = f?.nombre ?? '';
    this.precio = f && 'precioFinal' in f ? f.precioFinal : 0;
    const p = f && 'categoriaId' in f ? f : null;
    this.categoriaId = p?.categoriaId ?? null;
    this.controla = p?.controlaStock ?? false;
    this.stock = p?.stockActual ?? 0;
    this.minimo = p?.stockMinimo ?? 0;
    this.items =
      f && 'items' in f
        ? f.items.map((i) => ({ productoId: i.productoId, cantidad: i.cantidad }))
        : [{ productoId: null, cantidad: 1 }];
    this.error.set('');
    this.modal = 'editar';
  }
  baja(f: Fila) {
    this.id = f.id;
    this.nombre = f.nombre;
    this.error.set('');
    this.modal = 'baja';
  }
  guardar() {
    return this.escribir(async () => {
      const nombre = this.nombre.trim();
      if (!nombre) throw Error('Introduce el nombre.');
      if (this.tipo === 'productos') {
        if (!this.categoriaId || this.precio == null || this.stock == null || this.minimo == null)
          throw Error('Completa la categoría, el precio y las existencias.');
        const ficha: D.ProductoEdicionRequestDTO = {
          nombre,
          categoriaId: this.categoriaId,
          precioFinal: this.precio,
          controlaStock: this.controla,
          stockMinimo: this.minimo,
        };
        if (this.id === null) await this.api.productos.crear({ ...ficha, stockActual: this.stock });
        else await this.api.productos.editar(this.id, ficha);
      } else if (this.tipo === 'combos') {
        if (!this.recetaValida || this.precio == null)
          throw Error('Selecciona productos distintos y cantidades positivas.');
        await this.api.combos.guardar(this.id, {
          nombre,
          precioFinal: this.precio,
          items: this.items.map((i) => ({ productoId: i.productoId!, cantidad: i.cantidad! })),
        });
      } else await this.api[this.tipo].guardar(this.id, { nombre });
      this.modal = '';
      this.aviso.set('Cambios guardados.');
      await this.actualizar();
    });
  }
  desactivar() {
    return this.escribir(async () => {
      if (this.id === null) return;
      await this.api[this.tipo].baja(this.id);
      this.modal = '';
      this.aviso.set('Registro desactivado.');
      await this.actualizar();
    });
  }
}
