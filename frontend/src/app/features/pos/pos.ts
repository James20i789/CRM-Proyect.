import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, inject, OnInit, viewChild } from '@angular/core';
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
import { SaldoPuntos } from '../../shared/saldo-puntos';
import { AuthService } from '../../core/auth';
import { Articulo, Disponibilidad, Linea } from './disponibilidad';
import { IntentoPendiente, rechazoConfirmado } from '../../core/intento-pendiente';

interface BorradorVenta {
  solicitud: D.VentaRequestDTO;
  total: number;
  moneda: string;
}

@Component({
  imports: [FormsModule, RouterLink, Icono, Pago, Dialogo, EstadoVista, Decimales, SaldoPuntos],
  templateUrl: './pos.html',
  styleUrl: './pos.css',
})
export class Pos extends Vista implements OnInit {
  auth = inject(AuthService);
  caja: number | null = null;
  get modalidadInicial(): D.VentaCabeceraRequestDTO['modalidad'] {
    return this.auth.permite('caja') ? 'INMEDIATO' : 'AL_ENTREGAR';
  }
  private inventario?: Disponibilidad;
  avisosStock: string[] = [];
  get catalogo() {
    return this.inventario?.articulos ?? [];
  }
  clientes: D.ClientePos[] = [];
  mesas: D.MesaResponseDTO[] = [];
  mods: D.ReferenciaModificadorRequestDTO[] = [];
  private nombresVigentes = new Map<number, string>();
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
  private readonly puntosCliente = viewChild(SaldoPuntos);
  pagando = false;
  resultado?: D.VentaResponseDTO;
  listo = false;
  private readonly intento = new IntentoPendiente<BorradorVenta>(this.auth, 'venta');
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
    this.listo = false;
    return this.cargar(
      async () => {
        const cfg = await this.negocio.cargar();
        return Promise.all([
          this.api.catalogo(),
          this.api.disponibilidad(),
          this.api.clientesPos(),
          this.api.cajaPos(),
          cfg.usaMesas ? this.api.mesas() : Promise.resolve({ items: [] }),
        ]);
      },
      ([catalogo, saldos, cl, caja, mesas]) => {
        this.aplicarCatalogo(catalogo, saldos);
        this.clientes = cl.items;
        this.caja = caja.id;
        this.mesas = mesas.items;
        this.listo = true;
      },
    );
  }
  private aplicarCatalogo(catalogo: D.CatalogoActivoResponseDTO, saldos: D.DisponibilidadResponseDTO) {
    // Actualizar el catálogo no debe cambiar el texto que el operador ya seleccionó.
    this.mods = catalogo.modificadores.map(({ id, nombre }) => ({ id, nombre }));
    this.nombresVigentes = new Map(this.mods.map((m) => [m.id, m.nombre]));
    this.inventario = new Disponibilidad(catalogo, saldos);
    this.revisarStock();
  }

  private async consultarStock() {
    const [catalogo, saldos] = await Promise.all([this.api.catalogo(true), this.api.disponibilidad()]);
    this.aplicarCatalogo(catalogo, saldos);
  }

  actualizarStock() {
    return this.escribir(async () => {
      await this.consultarStock();
      this.aviso.set('Disponibilidad actualizada.');
    });
  }

  revisarStock() {
    this.avisosStock = this.inventario?.revisar(this.lineas) ?? [];
  }

  mismaIndicacion(a: D.ReferenciaModificadorRequestDTO, b: D.ReferenciaModificadorRequestDTO) {
    return a.id === b.id && a.nombre === b.nombre;
  }

  cambioIndicacion(m: D.ReferenciaModificadorRequestDTO) {
    return this.nombresVigentes.get(m.id) !== m.nombre;
  }

  hayCambios(linea: Linea) {
    return linea.modificadores.some((m) => this.cambioIndicacion(m));
  }

  quitarIndicacion(linea: Linea, id: number) {
    linea.modificadores = linea.modificadores.filter((m) => m.id !== id);
  }

  quitar(indice: number) {
    this.lineas.splice(indice, 1);
    this.revisarStock();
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
  puedeAgregar(articulo: Articulo) {
    return this.listo && this.caja !== null && articulo.disponible !== 0 && !this.guardando();
  }

  agregar(articulo: Articulo) {
    if (!this.puedeAgregar(articulo)) return;
    this.lineas.push({ articulo, cantidad: 1, modificadores: [], nota: '' });
    this.revisarStock();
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
  get canjeSinSaldo() {
    const canje = this.puntos ?? 0;
    if (canje <= 0) return false;
    const panel = this.puntosCliente();
    const saldo = panel?.saldo();
    return !saldo || panel?.clienteId() !== this.clienteId || canje > saldo.saldoDisponible;
  }
  get puedeRegistrar() {
    return (
      this.revision === 'normal' &&
      this.listo &&
      this.caja !== null &&
      this.lineas.length > 0 &&
      !this.requiereRevision &&
      !this.excedeBruto &&
      this.total >= 0 &&
      !this.guardando()
    );
  }
  private get requiereRevision() {
    return this.canjeSinSaldo || this.avisosStock.length > 0 || this.lineas.some((l) => this.hayCambios(l));
  }
  siguiente() {
    if (!this.puedeRegistrar) return;
    return this.escribir(async () => {
      await Promise.all([this.consultarStock(), this.puntos ? this.puntosCliente()?.actualizar() : undefined]);
      if (this.vida.destroyed || this.requiereRevision) return;
      if (this.modalidad === 'INMEDIATO') this.pagando = true;
      else await this.crearVenta([]);
    });
  }

  registrar(pagos: D.VentaPagoRequestDTO[]) {
    if (!this.pagando || !this.puedeRegistrar) return;
    return this.escribir(() => this.crearVenta(pagos));
  }

  private async crearVenta(pagos: D.VentaPagoRequestDTO[]) {
    if (!this.caja) throw Error('Abre una caja para vender.');
    const perfil = this.negocio.perfil();
    if (!perfil) throw Error('Actualiza la configuración del negocio antes de vender.');
    const total = this.total;
    const solicitud: D.VentaRequestDTO = {
      condiciones: {
        moneda: perfil.moneda,
        tasaImpuesto: perfil.tasaImpuesto,
        total,
        usaPuntos: perfil.usaPuntos,
        gastoPorPunto: perfil.gastoPorPunto,
        valorPunto: perfil.valorPunto,
      },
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
        modificadores: l.modificadores.map((m) => m.id),
        referencia: {
          nombre: l.articulo.nombre,
          precioUnitario: l.articulo.precio,
          modificadores: [...l.modificadores],
          receta: l.articulo.tipo === 'combo'
            ? l.articulo.componentes.map(({ productoId, cantidad }) => ({ productoId, cantidad }))
            : [],
        },
      })),
      pagos,
    };
    const clave = await this.intento.guardar({
      solicitud,
      total,
      moneda: perfil.moneda,
    });
    if (!this.vida.destroyed) await this.enviar(clave, solicitud);
  }

  private async enviar(clave: string, solicitud: D.VentaRequestDTO) {
    let venta: D.VentaResponseDTO;
    try {
      venta = await this.api.vender(solicitud, clave);
    } catch (error) {
      if (this.vida.destroyed) return;
      if (rechazoConfirmado(error)) {
        // Rechazo confirmado por la API. El operador puede corregir los datos.
        this.intento.finalizar(clave);
        this.borrador = null;
        this.revision = 'normal';
        if (!this.listo) {
          await this.actualizar();
        } else if (error instanceof HttpErrorResponse) {
          await this.revisarRechazo(error);
        }
      } else {
        this.pagando = false;
        this.revision = 'consultar';
      }
      throw error;
    }
    if (!this.vida.destroyed) await this.mostrarVenta(clave, venta, false);
  }

  private async revisarRechazo(error: HttpErrorResponse) {
    const codigo = error.error?.codigo;
    if (codigo === 'PUNTOS_INSUFICIENTES') {
      this.pagando = false;
      await this.puntosCliente()?.actualizar();
    } else if (codigo === 'CONDICIONES_MODIFICADAS' || codigo === 'TOTAL_MODIFICADO') {
      this.pagando = false;
      const perfil = await this.negocio.cargar();
      if (!perfil.usaPuntos) this.puntos = 0;
    } else if (codigo === 'ARTICULO_MODIFICADO' || codigo === 'MODIFICADOR_MODIFICADO' ||
               codigo === 'STOCK_INSUFICIENTE' || error.status === 404) {
      this.pagando = false;
      await this.consultarStock();
    }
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
    this.avisosStock = [];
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
