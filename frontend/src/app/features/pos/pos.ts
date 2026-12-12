import { Component, inject, OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import Decimal from 'decimal.js';
import * as D from '../../core/dto';
import { Canal } from '../../core/api';
import { Vista } from '../../shared/vista';
import { Icono } from '../../shared/icono';
import { Pago } from '../../shared/pago';
import { Dialogo } from '../../shared/dialogo';
import { Decimales } from '../../shared/decimales';
import { EstadoVista } from '../../shared/estado';
import { AuthService } from '../../core/auth';
interface Articulo {
  id: number;
  tipo: 'producto' | 'combo';
  nombre: string;
  precio: number;
  grupo: string;
  disponible: number | null;
}
interface Linea {
  articulo: Articulo;
  cantidad: number | null;
  modificadores: number[];
  nota: string;
}
@Component({
  imports: [FormsModule, RouterLink, Icono, Pago, Dialogo, EstadoVista, Decimales],
  templateUrl: './pos.html',
  styleUrl: './pos.css',
})
export class Pos extends Vista implements OnInit {
  auth = inject(AuthService);
  caja: number | null = null;
  get modalidadInicial(): D.VentaCabeceraRequestDTO['modalidad'] {
    return this.auth.permite('caja') ? 'INMEDIATO' : 'AL_ENTREGAR';
  }
  catalogo: Articulo[] = [];
  clientes: D.ClientePos[] = [];
  mesas: D.MesaResponseDTO[] = [];
  mods: D.ModificadorResponseDTO[] = [];
  lineas: Linea[] = [];
  clienteId: number | null = null;
  mesaId: number | null = null;
  direccion = '';
  canal: Canal = 'MOSTRADOR';
  modalidad: D.VentaCabeceraRequestDTO['modalidad'] = this.modalidadInicial;
  texto = '';
  grupo = '';
  descuento: number | null = 0;
  puntos: number | null = 0;
  pagando = false;
  resultado?: D.VentaResponseDTO;
  listo = false;
  ngOnInit() {
    void this.actualizar();
  }
  actualizar() {
    return this.cargar(
      async () => {
        const cfg = await this.negocio.cargar();
        return Promise.all([
          this.api.catalogo(),
          this.api.clientesPos(),
          this.api.cajaPos(),
          cfg.usaMesas ? this.api.mesas() : Promise.resolve({ items: [] }),
        ]);
      },
      ([catalogo, cl, caja, mesas]) => {
        this.catalogo = [
          ...catalogo.productos.map(
            (a): Articulo => ({
              id: a.id,
              tipo: 'producto',
              nombre: a.nombre,
              precio: a.precioFinal,
              grupo: a.categoriaNombre,
              disponible: a.controlaStock ? a.stockActual : null,
            }),
          ),
          ...catalogo.combos.map(
            (a): Articulo => ({
              id: a.id,
              tipo: 'combo',
              nombre: a.nombre,
              precio: a.precioFinal,
              grupo: 'Combos',
              disponible: null,
            }),
          ),
        ];
        this.clientes = cl.items;
        this.caja = caja.id;
        this.mods = catalogo.modificadores;
        this.mesas = mesas.items;
        this.listo = true;
      },
    );
  }
  get grupos() {
    return [...new Set(this.catalogo.map((p) => p.grupo))];
  }
  get visibles() {
    return this.catalogo.filter(
      (a) =>
        (!this.grupo || a.grupo === this.grupo) &&
        a.nombre.toLowerCase().includes(this.texto.trim().toLowerCase()),
    );
  }
  agregar(articulo: Articulo) {
    this.lineas.push({ articulo, cantidad: 1, modificadores: [], nota: '' });
    this.aviso.set('');
  }
  importe(l: Linea) {
    return new Decimal(l.articulo.precio)
      .times(l.cantidad || 0)
      .toDecimalPlaces(2, Decimal.ROUND_HALF_UP);
  }
  get bruto() {
    return this.lineas.reduce((s, l) => s.plus(this.importe(l)), new Decimal(0));
  }
  get excedeBruto() {
    return this.bruto.gt('99999999.99');
  }
  get canje() {
    return new Decimal(this.puntos || 0).times(this.negocio.perfil()?.valorPunto || 0);
  }
  get total() {
    return this.bruto
      .minus(this.descuento || 0)
      .minus(this.canje)
      .toNumber();
  }
  get base() {
    return new Decimal(this.total)
      .div(new Decimal(this.negocio.perfil()?.tasaImpuesto || 0).div(100).plus(1))
      .toDecimalPlaces(2, Decimal.ROUND_HALF_UP)
      .toNumber();
  }
  get impuesto() {
    return new Decimal(this.total).minus(this.base).toNumber();
  }
  cambiarCliente() {
    this.puntos = 0;
    this.direccion = this.clientes.find((c) => c.id === this.clienteId)?.direccion ?? '';
  }
  get puedeRegistrar() {
    return (
      this.caja !== null &&
      this.lineas.length > 0 &&
      !this.excedeBruto &&
      this.total >= 0 &&
      !this.guardando()
    );
  }
  siguiente() {
    if (!this.puedeRegistrar) return;
    this.error.set('');
    if (this.modalidad === 'INMEDIATO') this.pagando = true;
    else void this.registrar([]);
  }
  registrar(pagos: D.VentaPagoRequestDTO[]) {
    return this.escribir(async () => {
      if (!this.caja) throw Error('Abre una caja para vender.');
      const r = await this.api.vender({
        cabecera: {
          cajaId: this.caja,
          clienteId: this.clienteId,
          canal: this.canal,
          modalidad: this.modalidad,
          mesaId: this.canal === 'MESA' ? this.mesaId : null,
          direccionEntrega: this.canal === 'DELIVERY' ? this.direccion : null,
          descuento: this.descuento ?? 0,
          puntosCanje: this.puntos ?? 0,
        },
        detalles: this.lineas.map((l) => ({
          productoId: l.articulo.tipo === 'producto' ? l.articulo.id : null,
          comboId: l.articulo.tipo === 'combo' ? l.articulo.id : null,
          cantidad: l.cantidad!,
          nota: l.nota,
          modificadores: l.modificadores,
        })),
        pagos,
      });
      this.pagando = false;
      this.resultado = r;
      this.lineas = [];
      this.descuento = 0;
      this.puntos = 0;
      this.clienteId = null;
      this.mesaId = null;
      this.direccion = '';
      this.canal = 'MOSTRADOR';
      this.modalidad = this.modalidadInicial;
      await this.actualizar();
    });
  }
}
