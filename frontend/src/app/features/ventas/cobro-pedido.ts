import { HttpErrorResponse } from '@angular/common/http';
import { DestroyRef, Injectable, inject } from '@angular/core';
import { Api } from '../../core/api';
import { AuthService } from '../../core/auth';
import { ConfirmacionVentaResponseDTO, VentaCobroRequestDTO, VentaPagoRequestDTO, VentaResponseDTO } from '../../core/dto';
import { IntentoPendiente, rechazoConfirmado } from '../../core/intento-pendiente';

interface BorradorCobro {
  pedidoId: number;
  cajaId: number;
  moneda: string;
  total: number;
  solicitud: VentaCobroRequestDTO;
}

@Injectable()
export class CobroPedido {
  private readonly api = inject(Api);
  private readonly vida = inject(DestroyRef);
  private readonly intento = new IntentoPendiente<BorradorCobro>(inject(AuthService), 'cobro');
  revision: 'normal' | 'consultar' | 'reintentar' | 'revisar' = 'normal';
  pendiente: (BorradorCobro & { clave: string }) | null = null;

  async registrar(venta: VentaResponseDTO, pagos: VentaPagoRequestDTO[]) {
    if (this.revision !== 'normal') return null;
    const datos: BorradorCobro = {
      pedidoId: venta.id, cajaId: venta.cajaId, moneda: venta.moneda, total: venta.total,
      solicitud: { pagos },
    };
    const clave = await this.intento.guardar(datos);
    return this.enviar(clave, datos);
  }

  async verificar(): Promise<VentaResponseDTO | null> {
    this.pendiente = null;
    this.revision = 'revisar';
    const clave = this.intento.clave();
    if (!clave) {
      this.revision = 'normal';
      return null;
    }
    this.revision = 'consultar';
    let respuesta: ConfirmacionVentaResponseDTO;
    try {
      respuesta = await this.api.confirmacionCobro(clave);
    } catch (error) {
      if (error instanceof HttpErrorResponse && error.status === 409) this.revision = 'revisar';
      throw error;
    }
    if (this.vida.destroyed) return null;
    if (respuesta.registrada && respuesta.venta) return this.finalizar(clave, respuesta.venta);
    if (respuesta.registrada !== false || respuesta.venta !== null) {
      throw new Error('No se pudo confirmar el resultado del cobro.');
    }

    const datos = await this.intento.borrador(clave);
    if (datos && await this.siguePendiente(datos)) {
      this.pendiente = { ...datos, clave };
      this.revision = 'reintentar';
    } else {
      this.revision = 'revisar';
    }
    return null;
  }

  private async siguePendiente(datos: BorradorCobro) {
    const [pedido, caja] = await Promise.all([this.api.venta(datos.pedidoId), this.api.cajaAbierta()]);
    return caja?.id === datos.cajaId && pedido.cajaId === datos.cajaId && pedido.id === datos.pedidoId &&
      pedido.modalidad === 'AL_ENTREGAR' && pedido.estadoServicio === 'ENTREGADO' &&
      pedido.estadoCobro === 'PENDIENTE' && pedido.total === datos.total && pedido.moneda === datos.moneda;
  }

  async reintentar() {
    if (this.revision !== 'reintentar' || !this.pendiente) return null;
    const { clave } = this.pendiente;
    // Otro operador pudo cobrar o anular mientras se revisaban los pagos.
    const confirmado = await this.verificar();
    if (confirmado || !this.pendiente || this.pendiente.clave !== clave) return confirmado;
    return this.enviar(clave, this.pendiente);
  }

  private async enviar(clave: string, datos: BorradorCobro) {
    if (this.vida.destroyed) return null;
    this.revision = 'consultar';
    this.pendiente = null;
    try {
      if (this.intento.clave() !== clave) throw new Error('El intento cambió. Vuelve a verificar el cobro.');
      const venta = await this.api.cobrar(datos.pedidoId, datos.solicitud, clave);
      return this.vida.destroyed ? null : this.finalizar(clave, venta);
    } catch (error) {
      if (!this.vida.destroyed && rechazoConfirmado(error)) {
        this.intento.finalizar(clave);
        this.revision = 'normal';
      }
      throw error;
    }
  }

  private finalizar(clave: string, venta: VentaResponseDTO) {
    if (venta.modalidad !== 'AL_ENTREGAR' || venta.estadoCobro !== 'PAGADO' || !venta.ticket) {
      throw new Error('El comprobante del cobro está incompleto. Vuelve a verificarlo.');
    }
    this.intento.finalizar(clave);
    this.revision = 'normal';
    return venta;
  }

  descartarRevisado() {
    if (this.revision !== 'revisar') return;
    this.intento.descartarRevisado();
    this.revision = 'normal';
  }
}
