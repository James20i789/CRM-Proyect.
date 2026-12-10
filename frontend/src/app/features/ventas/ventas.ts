import { Component, inject, Input, OnChanges } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Vista } from '../../shared/vista';
import { EstadoVista } from '../../shared/estado';
import { Dialogo } from '../../shared/dialogo';
import { Pago } from '../../shared/pago';
import { Icono } from '../../shared/icono';
import * as D from '../../core/dto';
import { Canal, Estado, Metodo, metodos } from '../../core/api';
import { AuthService } from '../../core/auth';
@Component({
  imports: [FormsModule, RouterLink, EstadoVista, Dialogo, Pago, Icono],
  templateUrl: './ventas.html',
})
export class Ventas extends Vista implements OnChanges {
  @Input() vista: 'ventas' | 'mesas' | 'comandas' = 'ventas';
  auth = inject(AuthService);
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
  modal: '' | 'detalle' | 'cobro' | 'anular' = '';
  motivo = '';
  habilitado = true;
  ngOnChanges() {
    this.modal = '';
    this.aviso.set('');
    void this.actualizar();
  }
  actualizar() {
    return this.cargar(
      async () => {
        const cfg = await this.negocio.cargar();
        this.habilitado =
          (this.vista !== 'mesas' || cfg.usaMesas) && (this.vista !== 'comandas' || cfg.usaComanda);
        if (!this.habilitado) return { ventas: [], mesas: [], comandas: [], caja: null };
        const [v, m, c, abierta] = await Promise.all([
          this.vista === 'mesas' || !this.auth.permite('ventas')
            ? Promise.resolve({ items: [] })
            : this.api.ventas(
                this.vista === 'ventas'
                  ? {
                      texto: this.texto,
                      canal: this.canal || undefined,
                      estado: this.estado || undefined,
                      metodoPago: this.metodo || undefined,
                    }
                  : {},
              ),
          this.vista === 'mesas' ? this.api.mesas() : Promise.resolve({ items: [] }),
          this.vista !== 'mesas' ? this.api.cocina() : Promise.resolve({ items: [] }),
          this.auth.permite('caja') ? this.api.cajaAbierta() : Promise.resolve(null),
        ]);
        return { ventas: v.items, mesas: m.items, comandas: c.items, caja: abierta?.id ?? null };
      },
      (r) => {
        this.lista = r.ventas;
        this.mesas = r.mesas;
        this.comandas = r.comandas;
        this.caja = r.caja;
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
    const v = this.lista.find((p) => p.id === id);
    if (v) this.ver(v);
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
    return this.accion(() => this.api.cobrar(v.id, { pagos }));
  }
  anular(v: D.VentaResponseDTO) {
    return this.accion(() => this.api.anular(v.id, this.motivo));
  }
}
