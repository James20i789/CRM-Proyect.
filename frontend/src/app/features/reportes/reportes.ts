import { Component, OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Vista } from '../../shared/vista';
import { EstadoVista } from '../../shared/estado';
import { desplazar } from '../../core/negocio';
import { Canal, Estado, Metodo, metodos, Segmento, segmentos, rubros } from '../../core/api';
import * as D from '../../core/dto';
@Component({ imports: [FormsModule, EstadoVista], templateUrl: './reportes.html' })
export class Reportes extends Vista implements OnInit {
  desde = '';
  hasta = '';
  canal: Canal | '' = '';
  segmento: Segmento | '' = '';
  metodo: Metodo | '' = '';
  rubro: D.NegocioConfigResponseDTO['rubro'] | '' = '';
  estado: Estado | '' = '';
  texto = '';
  agrupacion: D.ResumenVentasResponseDTO['agrupacion'] = 'DIA';
  segmentos = segmentos;
  metodos = metodos;
  rubros = rubros;
  tabs = ['Ventas por periodo', 'Productos', 'Medios de pago', 'Stock bajo'];
  tab = this.tabs[0];
  resumen?: D.ResumenVentasResponseDTO;
  productos: D.ConsumoResponseDTO[] = [];
  pagos: D.MedioPagoResponseDTO[] = [];
  stock: D.StockBajoItemResponseDTO[] = [];
  categorias: D.CategoriaResponseDTO[] = [];
  categoriaId: number | null = null;
  textoStock = '';
  private inicial = false;
  ngOnInit() {
    void this.actualizar();
  }
  actualizar() {
    return this.cargar(
      async () => {
        await this.negocio.cargar();
        if (!this.inicial) {
          this.hasta = this.negocio.hoy();
          this.desde = desplazar(this.hasta, -29);
          this.inicial = true;
        }
        if (this.desde && this.hasta && this.desde > this.hasta)
          throw Error('La fecha final debe ser igual o posterior a la inicial.');
        const f = {
          desde: this.desde,
          hasta: this.hasta ? desplazar(this.hasta, 1) : undefined,
          canal: this.canal || undefined,
          rubro: this.rubro || undefined,
          segmento: this.segmento || undefined,
          metodoPago: this.metodo || undefined,
          estado: this.estado || undefined,
          texto: this.texto,
        };
        return Promise.all([
          this.api.resumen({ ...f, agrupacion: this.agrupacion }),
          this.api.top(f),
          this.api.medios(f),
          this.api.stock({ categoriaId: this.categoriaId ?? undefined, texto: this.textoStock }),
          this.api.categorias.listar(),
        ]);
      },
      ([r, p, m, s, c]) => {
        this.resumen = r;
        this.productos = p.items;
        this.pagos = m.items;
        this.stock = s.items;
        this.categorias = c.items;
      },
    );
  }
}
