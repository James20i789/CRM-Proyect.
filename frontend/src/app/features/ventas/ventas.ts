import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, Input, OnChanges } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { EstadoVista } from '../../shared/estado';
import { Dialogo } from '../../shared/dialogo';
import { Pago } from '../../shared/pago';
import { Icono } from '../../shared/icono';
import * as D from '../../core/dto';
import { Canal, Estado, Metodo, metodos } from '../../core/api';
import { AuthService } from '../../core/auth';
import { Paginador, VistaPaginada } from '../../shared/paginador';
import { mensajeError } from '../../shared/vista';
import { CobroPedido } from './cobro-pedido';
@Component({
  imports: [Paginador, FormsModule, RouterLink, EstadoVista, Dialogo, Pago, Icono],
  providers: [CobroPedido],
  templateUrl: './ventas.html',
  styles: ['.revision { max-width: 620px; margin: 24px auto; padding: 24px; overflow-wrap: anywhere; }'],
})
export class Ventas extends VistaPaginada implements OnChanges {
  @Input() vista: 'ventas' | 'mesas' | 'comandas' = 'ventas';
  auth = inject(AuthService);
  readonly cobro = inject(CobroPedido);
  lista: D.VentaResponseDTO[] = [];
  mesas: D.MesaResponseDTO[] = [];
  comandas: D.ComandaCocina[] = [];
  caja: number | null = null;
  texto = '';
  canal: Canal | '' = '';
  estado: Estado | '' = '';
  metodo: Metodo | '' = '';
  metodos = metodos;
  estados: Estado[] = ['PENDIENTE', 'EN_PREPARACION', 'LISTO', 'ENTREGADO', 'PAGADO', 'ANULADO'];
  venta?: D.VentaResponseDTO;
  modal: '' | 'detalle' | 'cobro' | 'anular' | 'recuperado' = '';
  motivo = '';
  revisionAnulacion?: { id: number; mensaje: string };
  habilitado = true;
  ngOnChanges() {
    this.modal = '';
    this.revisionAnulacion = undefined;
    this.pagina = 0;
    this.aviso.set('');
    if (this.vista !== 'mesas' && this.auth.permite('caja')) void this.verificarCobro();
    else void this.actualizar();
  }
  actualizar() {
    return this.cargar(
      async () => {
        const cfg = await this.negocio.cargar();
        this.habilitado =
          (this.vista !== 'mesas' || cfg.usaMesas) && (this.vista !== 'comandas' || cfg.usaComanda);
        if (!this.habilitado) return { ventas: [], mesas: [], comandas: [], caja: null, total: 0 };
        const [v, m, c, abierta] = await Promise.all([
          this.vista === 'ventas' ? this.api.ventas({ pagina: this.pagina, tamano: this.tamano,
            texto: this.texto, canal: this.canal || undefined, estado: this.estado || undefined, metodoPago: this.metodo || undefined })
            : Promise.resolve({ items: [], total: 0 }),
          this.vista === 'mesas' ? this.api.mesas() : Promise.resolve({ items: [] }),
          this.vista !== 'mesas' ? this.api.cocina() : Promise.resolve({ items: [] }),
          this.auth.permite('caja') ? this.api.cajaAbierta() : Promise.resolve(null),
        ]);
        return { ventas: v.items, total: v.total, mesas: m.items, comandas: c.items, caja: abierta?.id ?? null };
      },
      (r) => {
        this.lista = r.ventas;
        this.mesas = r.mesas;
        this.comandas = r.comandas;
        this.caja = r.caja;
        if (this.vista === 'ventas') this.recibirTotal(r.total);
      },
    );
  }
  ver(v: D.VentaResponseDTO) {
    this.venta = v;
    this.modal = 'detalle';
    this.error.set('');
  }
  preparar(c: D.ComandaCocina) {
    return this.escribir(async () => {
      await this.api.preparar(c.pedidoId, c.estadoServicio === 'PENDIENTE' ? 'EN_PREPARACION' : 'LISTO');
      this.aviso.set('Comanda actualizada.');
      await this.actualizar();
    });
  }
  verPedido(id: number) {
    return this.cargar(() => this.api.venta(id), v => this.ver(v));
  }
  siguientes(v: D.VentaResponseDTO): D.VentaEstadoRequestDTO['estado'][] {
    switch (v.estadoServicio) {
      case 'PENDIENTE':
        return [this.comandas.some((c) => c.pedidoId === v.id) ? 'EN_PREPARACION' : 'ENTREGADO'];
      case 'EN_PREPARACION':
        return ['LISTO'];
      case 'LISTO':
        return ['ENTREGADO'];
      default:
        return [];
    }
  }
  accion(operar: () => Promise<D.VentaResponseDTO>) {
    return this.escribir(async () => {
      this.venta = await operar();
      this.modal = 'detalle';
      this.aviso.set('Pedido actualizado.');
      await this.actualizar();
    });
  }
  avanzar(v: D.VentaResponseDTO, e: D.VentaEstadoRequestDTO['estado']) {
    return this.accion(() => this.api.avanzar(v.id, e));
  }
  cobrar(v: D.VentaResponseDTO, pagos: D.VentaPagoRequestDTO[]) {
    if (this.modal !== 'cobro' || this.cobro.revision !== 'normal') return;
    return this.procesarCobro(() => this.cobro.registrar(v, pagos), 'detalle');
  }
  verificarCobro() {
    return this.procesarCobro(() => this.cobro.verificar(), 'recuperado');
  }
  reintentarCobro() {
    return this.procesarCobro(() => this.cobro.reintentar(), 'recuperado');
  }
  terminarRevision() {
    this.cobro.descartarRevisado();
    return this.actualizar();
  }
  private procesarCobro(operar: () => Promise<D.VentaResponseDTO | null>, modal: 'detalle' | 'recuperado') {
    return this.escribir(async () => {
      try {
        const ticket = await operar();
        if (ticket) {
          this.venta = ticket;
          this.modal = modal;
        }
        if (this.cobro.revision === 'normal') await this.actualizar();
      } catch (error) {
        this.modal = '';
        if (this.cobro.revision === 'normal') await this.actualizar();
        throw error;
      }
    });
  }
  iniciarAnulacion(v: D.VentaResponseDTO) {
    if (this.guardando() || this.modal !== 'detalle' || this.caja !== v.cajaId || v.estadoCobro === 'ANULADO') return;
    this.venta = { ...v };
    this.motivo = '';
    this.error.set('');
    this.modal = 'anular';
  }

  anular(v: D.VentaResponseDTO) {
    if (this.modal !== 'anular' || this.venta !== v || !this.motivo.trim()) return;
    return this.escribir(async () => {
      try {
        this.venta = await this.api.anular(v.id, {
          motivo: this.motivo,
          estadoCobroEsperado: v.estadoCobro,
          estadoServicioEsperado: v.estadoServicio,
        });
      } catch (error) {
        if (!(error instanceof HttpErrorResponse) || error.status !== 409) throw error;
        const detalle: Partial<D.ApiErrorResponseDTO> | null = error.error;
        if (!['ESTADO_PEDIDO_MODIFICADO', 'CAJA_CERRADA', 'YA_ANULADO'].includes(detalle?.codigo ?? '')) {
          throw error;
        }
        this.modal = '';
        this.venta = undefined;
        this.motivo = '';
        this.caja = null;
        this.revisionAnulacion = { id: v.id, mensaje: mensajeError(error) };
        await this.recargarComprobante();
        return;
      }
      this.modal = 'detalle';
      this.motivo = '';
      this.aviso.set('Anulación confirmada.');
      await this.actualizar();
    });
  }

  volverAConsultar() {
    return this.escribir(() => this.recargarComprobante());
  }

  private async recargarComprobante() {
    const revision = this.revisionAnulacion;
    if (!revision) return;
    await this.actualizar();
    if (this.error() || this.revisionAnulacion !== revision) return;
    // El pedido puede haber salido del filtro o de la página que estaba abierta.
    const actual = await this.api.venta(revision.id);
    if (this.revisionAnulacion !== revision) return;
    this.revisionAnulacion = undefined;
    this.ver(actual);
    this.error.set(revision.mensaje);
  }
}
