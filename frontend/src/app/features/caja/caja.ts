import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, inject, OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';
import Decimal from 'decimal.js';
import { AuthService } from '../../core/auth';
import * as D from '../../core/dto';
import { IntentoPendiente, rechazoConfirmado } from '../../core/intento-pendiente';
import { Decimales } from '../../shared/decimales';
import { Dialogo } from '../../shared/dialogo';
import { EstadoVista } from '../../shared/estado';
import { Icono } from '../../shared/icono';
import { mensajeError, Vista } from '../../shared/vista';

interface BorradorMovimiento {
  cajaId: number;
  solicitud: D.MovimientoCajaRequestDTO;
}

@Component({
  imports: [FormsModule, EstadoVista, Dialogo, Icono, Decimales],
  templateUrl: './caja.html',
  styleUrl: './caja.css',
})
export class Caja extends Vista implements OnInit {
  private readonly vida = inject(DestroyRef);
  private readonly intento = new IntentoPendiente<BorradorMovimiento>(inject(AuthService), 'movimiento');
  cajas: D.CajaResponseDTO[] = [];
  seleccion: D.CajaResponseDTO | null = null;
  movs: D.MovimientoCajaResponseDTO[] = [];
  id: number | null = null;
  modal: '' | 'apertura' | 'movimiento' | 'cierre' = '';
  importe: number | null = null;
  motivo = '';
  tipo: D.MovimientoCajaRequestDTO['tipo'] = 'INGRESO';
  disponible = false;
  revision: 'normal' | 'consultar' | 'reintentar' | 'revisar' = 'consultar';
  pendiente: (BorradorMovimiento & { clave: string }) | null = null;

  ngOnInit() {
    void this.verificar();
  }

  get abierta() {
    return this.cajas.find((c) => c.estado === 'ABIERTA');
  }

  get efectivoNegativo() {
    const caja = this.abierta;
    return !!caja && caja.id === this.id && caja.esperado < 0;
  }

  get diferencia() {
    if (!this.abierta || this.importe === null) return null;
    return new Decimal(this.importe).minus(this.abierta.esperado).toNumber();
  }

  get egresoSinFondos() {
    return this.modal === 'movimiento' && this.tipo === 'EGRESO' &&
      this.importe !== null && this.superaDisponible(this.importe);
  }

  private superaDisponible(importe: number) {
    const caja = this.abierta;
    return !caja || new Decimal(importe).gt(caja.esperado);
  }

  actualizar() {
    const id = this.id;
    this.disponible = false;
    return this.cargar(
      async () => {
        const { items } = await this.api.cajas();
        const seleccion = items.find((c) => c.id === id) ?? items[0];
        const movs = seleccion ? (await this.api.movimientos(seleccion.id)).items : [];
        return { items, seleccion, movs };
      },
      (r) => {
        this.cajas = r.items;
        this.seleccion = r.seleccion ?? null;
        this.id = this.seleccion?.id ?? null;
        this.movs = r.movs;
        this.disponible = true;
      },
    );
  }

  async iniciar(m: 'apertura' | 'movimiento' | 'cierre') {
    if (!this.disponible || this.guardando() || this.revision !== 'normal') return;
    if (m !== 'apertura') {
      // Consulta el saldo y la revisión de la caja original antes de operar.
      const original = this.id;
      await this.actualizar();
      if (this.vida.destroyed || !this.disponible) return;
      if (this.abierta?.id !== original) {
        this.error.set('La caja seleccionada ya está cerrada. Revisa su arqueo.');
        return;
      }
      if (m === 'cierre' && this.efectivoNegativo) return;
    }
    this.modal = m;
    this.importe = m === 'apertura' ? 0 : null;
    this.motivo = '';
    this.tipo = 'INGRESO';
    this.error.set('');
    this.aviso.set('');
  }

  guardar() {
    if (this.egresoSinFondos) return;
    if (this.modal === 'cierre' && (!this.disponible || this.efectivoNegativo)) return;
    return this.escribir(async () => {
      if (this.importe === null) throw new Error('Introduce el importe.');
      if (this.modal === 'apertura') {
        const caja = await this.api.abrir({ montoInicial: this.importe });
        this.id = caja.id;
        this.aviso.set('Caja abierta.');
      } else {
        const caja = this.abierta;
        if (!caja || caja.id !== this.id) throw new Error('Selecciona la caja abierta.');
        if (this.modal === 'movimiento') {
          const solicitud = { tipo: this.tipo, importe: this.importe, motivo: this.motivo.trim() };
          const clave = await this.intento.guardar({ cajaId: caja.id, solicitud });
          if (!this.vida.destroyed) await this.enviarMovimiento(clave, caja.id, solicitud);
          return;
        }
        if (this.modal !== 'cierre' || caja.revisionLibro == null) {
          throw new Error('Actualiza el libro antes del arqueo.');
        }
        return this.cerrar(caja.id, caja.revisionLibro, this.importe, caja.moneda);
      }
      this.modal = '';
      await this.actualizar();
    });
  }

  private async cerrar(id: number, revisionLibro: number, contado: number, moneda: string) {
    try {
      const r = await this.api.cerrar(id, { contado, revisionLibro });
      this.aviso.set('Caja cerrada. Diferencia de arqueo ' + this.negocio.moneda(r.diferencia, moneda) + '.');
    } catch (error) {
      if (error instanceof HttpErrorResponse && error.status === 409) {
        // El conteo anterior ya no autoriza un cierre sobre el libro actualizado.
        this.modal = '';
        this.importe = null;
        await this.actualizar();
        if (!this.disponible) {
          this.error.set(mensajeError(error) + ' ' + this.error());
          return;
        }
      }
      throw error;
    }
    this.modal = '';
    await this.actualizar();
  }

  verificar() {
    return this.escribir(async () => {
      this.revision = 'consultar';
      this.pendiente = null;
      let clave: string | null;
      try {
        clave = this.intento.clave();
      } catch (error) {
        await this.pedirRevision(error);
        return;
      }
      if (!clave) {
        this.revision = 'normal';
        await this.actualizar();
        return;
      }
      let respuesta: D.ConfirmacionMovimientoResponseDTO;
      try {
        respuesta = await this.api.confirmacionMovimiento(clave);
      } catch (error) {
        if (!(error instanceof HttpErrorResponse) || error.status !== 409) throw error;
        await this.pedirRevision(error);
        return;
      }
      if (this.vida.destroyed) return;
      if (respuesta.registrado && respuesta.movimiento) {
        await this.confirmar(clave, respuesta.movimiento, true);
        return;
      }
      if (respuesta.registrado !== false || respuesta.movimiento !== null) {
        throw new Error('No se pudo confirmar el movimiento.');
      }
      const datos = await this.intento.borrador(clave);
      if (datos) this.id = datos.cajaId;
      await this.actualizar();
      if (!this.disponible) return;
      if (datos && datos.cajaId === this.abierta?.id) {
        if (datos.solicitud.tipo === 'EGRESO' && this.superaDisponible(datos.solicitud.importe)) {
          this.revision = 'revisar';
          this.error.set('El egreso pendiente supera el efectivo disponible. Revisa el libro de caja.');
          return;
        }
        this.pendiente = { ...datos, clave };
        this.revision = 'reintentar';
      } else {
        this.revision = 'revisar';
      }
    });
  }

  private async pedirRevision(error: unknown) {
    this.revision = 'revisar';
    await this.actualizar();
    if (this.disponible) this.error.set(mensajeError(error));
  }

  terminarRevision() {
    if (this.revision !== 'revisar' || !this.disponible) return;
    this.intento.descartarRevisado();
    this.revision = 'normal';
    this.error.set('');
  }

  reintentar() {
    return this.escribir(async () => {
      if (this.revision !== 'reintentar' || !this.pendiente) return;
      const { clave, cajaId, solicitud } = this.pendiente;
      this.revision = 'consultar';
      if (this.intento.clave() !== clave || this.abierta?.id !== cajaId) {
        throw new Error('El intento o la caja cambiaron. Vuelve a consultar.');
      }
      await this.enviarMovimiento(clave, cajaId, solicitud);
    });
  }

  private async enviarMovimiento(clave: string, cajaId: number, solicitud: D.MovimientoCajaRequestDTO) {
    let movimiento: D.MovimientoCajaResponseDTO;
    try {
      movimiento = await this.api.movimiento(cajaId, solicitud, clave);
      if (!movimiento?.id || movimiento.cajaId !== cajaId) {
        throw new Error('Falta confirmar el asiento de la caja original.');
      }
    } catch (error) {
      if (this.vida.destroyed) return;
      if (rechazoConfirmado(error)) {
        this.intento.finalizar(clave);
        this.pendiente = null;
        this.revision = 'normal';
        this.modal = '';
        await this.actualizar();
        if (!this.disponible) return;
      } else {
        this.modal = '';
        this.revision = 'consultar';
      }
      throw error;
    }
    if (!this.vida.destroyed) await this.confirmar(clave, movimiento, false);
  }

  private async confirmar(clave: string, movimiento: D.MovimientoCajaResponseDTO, recuperado: boolean) {
    this.intento.finalizar(clave);
    this.pendiente = null;
    this.id = movimiento.cajaId;
    this.revision = 'normal';
    this.modal = '';
    this.motivo = '';
    this.importe = null;
    const mensaje = recuperado ? 'Movimiento recuperado.' : 'Movimiento registrado.';
    this.aviso.set(mensaje + ' Asiento #' + movimiento.id + ' en caja #' + movimiento.cajaId + '.');
    await this.actualizar();
  }
}
