import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, inject, OnInit } from '@angular/core';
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
import { BorradorVenta, IntentoVenta } from './intento-venta';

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
  providers: [IntentoVenta],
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
  private readonly intento = inject(IntentoVenta);
  private readonly vida = inject(DestroyRef);
  revision: 'normal' | 'consultar' | 'reintentar' | 'sinBorrador' | 'conflicto' = 'consultar';
  borrador: (BorradorVenta & { clave: string }) | null = null;
  recuperada = false;

  ngOnInit() {
    void this.verificar();
  }

  verificar() {
    return this.escribir(async () => {
      this.revision = 'consultar';
      this.borrador = null;
      let clave: string | null;
      try {
        clave = this.intento.clave();
      } catch (error) {
        this.revision = 'conflicto';
        throw error;
      }
      if (!clave) {
        this.revision = 'normal';
        await this.actualizar();
        return;
      }
      let respuesta: D.ConfirmacionVentaResponseDTO;
      try {
        respuesta = await this.api.confirmacionVenta(clave);
      } catch (error) {
        if (error instanceof HttpErrorResponse && error.status === 409) this.revision = 'conflicto';
        throw error;
      }
      if (this.vida.destroyed) return;
      if (respuesta.registrada && respuesta.venta) {
        await this.mostrarVenta(clave, respuesta.venta, true);
        return;
      }
      if (respuesta.registrada !== false || respuesta.venta !== null) {
        throw new Error('No se pudo confirmar el estado de la venta.');
      }
      const datos = await this.intento.borrador(clave);
      this.borrador = datos ? { ...datos, clave } : null;
      this.revision = this.borrador ? 'reintentar' : 'sinBorrador';
    });
  }

  reintentar() {
    return this.escribir(async () => {
      if (this.revision !== 'reintentar' || !this.borrador) return;
      const { clave, solicitud } = this.borrador;
      this.revision = 'consultar';
      if (this.intento.clave() !== clave) {
        throw new Error('El intento cambió. Vuelve a consultar la venta.');
      }
      await this.enviar(clave, solicitud);
    });
  }

  terminarRevision() {
    if (this.revision !== 'sinBorrador' && this.revision !== 'conflicto') return;
    this.intento.descartarRevisado();
    void this.nuevaVenta();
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
      this.revision === 'normal' &&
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
      const solicitud: D.VentaRequestDTO = {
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
          modificadores: [...l.modificadores],
        })),
        pagos,
      };
      const clave = await this.intento.guardar({
        solicitud,
        total: this.total,
        moneda: this.negocio.perfil()?.moneda ?? 'PEN',
      });
      if (!this.vida.destroyed) await this.enviar(clave, solicitud);
    });
  }

  private async enviar(clave: string, solicitud: D.VentaRequestDTO) {
    let venta: D.VentaResponseDTO;
    try {
      venta = await this.api.vender(solicitud, clave);
    } catch (error) {
      if (this.vida.destroyed) return;
      if (
        error instanceof HttpErrorResponse &&
        error.error?.traceId &&
        [400, 404, 409].includes(error.status) &&
        error.error.codigo !== 'CLAVE_REUTILIZADA'
      ) {
        // Rechazo confirmado por la API. El operador puede corregir los datos.
        this.intento.finalizar(clave);
        this.borrador = null;
        this.revision = 'normal';
        if (!this.listo) await this.actualizar();
      } else {
        this.pagando = false;
        this.revision = 'consultar';
      }
      throw error;
    }
    if (!this.vida.destroyed) await this.mostrarVenta(clave, venta, false);
  }

  private mostrarVenta(clave: string, venta: D.VentaResponseDTO, recuperada: boolean) {
    this.intento.finalizar(clave);
    this.recuperada = recuperada;
    this.resultado = venta;
    return this.nuevaVenta();
  }

  private nuevaVenta() {
    this.revision = 'normal';
    this.borrador = null;
    this.pagando = false;
    this.lineas = [];
    this.descuento = 0;
    this.puntos = 0;
    this.clienteId = null;
    this.mesaId = null;
    this.direccion = '';
    this.canal = 'MOSTRADOR';
    this.modalidad = this.modalidadInicial;
    return this.actualizar();
  }
}
