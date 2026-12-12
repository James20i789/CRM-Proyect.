import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, inject, OnInit, output } from '@angular/core';
import { FormsModule } from '@angular/forms';
import Decimal from 'decimal.js';
import { AuthService } from '../../core/auth';
import { AjusteStockRequestDTO, AjusteStockResponseDTO, InventarioResponseDTO } from '../../core/dto';
import { IntentoPendiente, rechazoConfirmado } from '../../core/intento-pendiente';
import { Decimales } from '../../shared/decimales';
import { Dialogo } from '../../shared/dialogo';
import { EstadoVista } from '../../shared/estado';
import { Paginador, VistaPaginada } from '../../shared/paginador';

interface BorradorAjuste {
  productoId: number;
  nombre: string;
  datos: AjusteStockRequestDTO;
}

@Component({
  selector: 'app-inventario',
  imports: [FormsModule, Dialogo, EstadoVista, Paginador, Decimales],
  templateUrl: './inventario.html',
  styleUrl: './inventario.css',
})
export class Inventario extends VistaPaginada implements OnInit {
  readonly cambio = output<void>();
  private readonly intento = new IntentoPendiente<BorradorAjuste>(inject(AuthService), 'ajuste');
  private readonly vida = inject(DestroyRef);
  private id: number | null = null;
  abierto = false;
  inventario: InventarioResponseDTO | null = null;
  tipo: AjusteStockRequestDTO['tipo'] = 'ENTRADA';
  cantidad: number | null = null;
  motivo = '';
  revision: 'normal' | 'consultar' | 'reintentar' | 'revisar' = 'normal';
  pendiente: (BorradorAjuste & { clave: string }) | null = null;

  ngOnInit() {
    void this.verificar();
  }

  abrir(id: number) {
    this.id = id;
    this.inventario = null;
    this.limpiarFormulario();
    void this.verificar();
  }

  private limpiarFormulario() {
    this.pagina = 0;
    this.tipo = 'ENTRADA';
    this.cantidad = null;
    this.motivo = '';
  }

  actualizar() {
    const id = this.id;
    if (id === null) return Promise.resolve();
    return this.cargar(
      () => this.api.inventario(id, this.pagina, this.tamano),
      (inventario) => {
        this.inventario = inventario;
        this.recibirTotal(inventario.ajustes.total);
      },
    );
  }

  get resultado(): number | null {
    if (!this.inventario || !this.cantidad || this.cantidad < 0) return null;
    const fisico = new Decimal(this.inventario.stockActual);
    return (this.tipo === 'SALIDA' ? fisico.minus(this.cantidad) : fisico.plus(this.cantidad)).toNumber();
  }

  get limite(): string {
    if (!this.inventario || this.resultado === null) return '';
    if (this.resultado < this.inventario.reservado) return 'La salida supera el stock disponible.';
    if (this.resultado > 999999999.999) return 'La entrada supera la capacidad del inventario.';
    return '';
  }

  guardar() {
    return this.escribir(async () => {
      const p = this.inventario;
      if (!p?.activo || !p.controlaStock || this.revision !== 'normal' || this.limite ||
          !this.cantidad || !this.motivo.trim()) return;
      const datos = { tipo: this.tipo, cantidad: this.cantidad, motivo: this.motivo.trim() };
      const clave = await this.intento.guardar({ productoId: p.productoId, nombre: p.nombre, datos });
      if (!this.vida.destroyed) await this.enviar(clave, p.productoId, datos);
    });
  }

  verificar() {
    return this.escribir(async () => {
      this.pendiente = null;
      let clave: string | null;
      try {
        clave = this.intento.clave();
      } catch (error) {
        this.abierto = true;
        this.revision = 'revisar';
        throw error;
      }
      if (!clave) {
        this.revision = 'normal';
        this.abierto = this.id !== null;
        await this.actualizar();
        return;
      }
      this.abierto = true;
      this.revision = 'consultar';
      try {
        const respuesta = await this.api.confirmacionAjuste(clave);
        if (this.vida.destroyed) return;
        if (respuesta.registrado && respuesta.ajuste) {
          await this.confirmar(clave, respuesta.ajuste, true);
          return;
        }
        if (respuesta.registrado !== false || respuesta.ajuste !== null) {
          throw new Error('No se pudo verificar el ajuste.');
        }
        const borrador = await this.intento.borrador(clave);
        this.pendiente = borrador ? { ...borrador, clave } : null;
        this.revision = borrador ? 'reintentar' : 'revisar';
      } catch (error) {
        if (error instanceof HttpErrorResponse && error.status === 409) this.revision = 'revisar';
        throw error;
      }
    });
  }

  reintentar() {
    return this.escribir(async () => {
      if (!this.pendiente || this.revision !== 'reintentar') return;
      const { clave, productoId, datos } = this.pendiente;
      this.revision = 'consultar';
      if (this.intento.clave() !== clave) throw new Error('El intento cambió. Vuelve a verificarlo.');
      await this.enviar(clave, productoId, datos);
    });
  }

  descartar() {
    if (this.revision !== 'revisar') return;
    this.intento.descartarRevisado();
    this.abierto = false;
    this.revision = 'normal';
  }

  private async enviar(clave: string, id: number, datos: AjusteStockRequestDTO) {
    let ajuste: AjusteStockResponseDTO;
    try {
      ajuste = await this.api.ajustarStock(id, datos, clave);
      if (!ajuste?.id || ajuste.productoId !== id) throw new Error('No se pudo confirmar el ajuste.');
    } catch (error) {
      if (this.vida.destroyed) return;
      if (rechazoConfirmado(error)) {
        this.intento.finalizar(clave);
        this.id = id;
        this.pendiente = null;
        this.revision = 'normal';
        await this.actualizar();
      } else {
        this.revision = 'consultar';
      }
      throw error;
    }
    if (!this.vida.destroyed) await this.confirmar(clave, ajuste, false);
  }

  private async confirmar(clave: string, ajuste: AjusteStockResponseDTO, recuperado: boolean) {
    this.intento.finalizar(clave);
    this.id = ajuste.productoId;
    this.pendiente = null;
    this.revision = 'normal';
    this.limpiarFormulario();
    this.aviso.set((recuperado ? 'Ajuste recuperado' : 'Ajuste registrado') + ' · #' + ajuste.id);
    this.cambio.emit();
    await this.actualizar();
  }
}
