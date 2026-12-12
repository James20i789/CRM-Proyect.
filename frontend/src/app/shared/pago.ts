import { Component, Input, OnInit, Output, EventEmitter, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import Decimal from 'decimal.js';
import { Dialogo } from './dialogo';
import { Decimales } from './decimales';
import { EstadoVista } from './estado';
import { Negocio, etiqueta } from '../core/negocio';
import { metodos, Metodo } from '../core/api';
import { VentaPagoRequestDTO } from '../core/dto';
@Component({
  selector: 'app-pago',
  imports: [Dialogo, FormsModule, EstadoVista, Decimales],
  templateUrl: './pago.html',
  styles: [
    '.pago{display:grid;grid-template-columns:1fr 1fr auto;align-items:end;gap:8px;margin:12px 0}.saldo{background:var(--menta);padding:14px;border-radius:10px}',
  ],
})
export class Pago implements OnInit {
  @Input({ required: true }) total = 0;
  @Input() moneda = 'PEN';
  @Input() ocupado = false;
  @Input() error = '';
  @Output() confirmar = new EventEmitter<VentaPagoRequestDTO[]>();
  @Output() cerrar = new EventEmitter<void>();
  filas: { metodo: Metodo; recibido: number | null }[] = [];
  metodos = metodos;
  etiqueta = etiqueta;
  negocio = inject(Negocio);
  ngOnInit() {
    if (this.total > 0) this.filas = [{ metodo: 'EFECTIVO', recibido: this.total }];
  }
  get recibido() {
    return this.filas.reduce((s, p) => s.plus(p.recibido || 0), new Decimal(0));
  }
  get pendiente() {
    return Decimal.max(0, new Decimal(this.total).minus(this.recibido)).toNumber();
  }
  get vuelto() {
    if (this.excesoDigital) return 0;
    return Decimal.max(0, this.recibido.minus(this.total)).toNumber();
  }
  get excesoDigital() {
    return this.filas
      .filter((p) => p.metodo !== 'EFECTIVO')
      .reduce((s, p) => s.plus(p.recibido || 0), new Decimal(0))
      .gt(this.total);
  }
  agregar() {
    const metodo = metodos.find((m) => !this.filas.some((p) => p.metodo === m)) ?? 'EFECTIVO';
    this.filas.push({ metodo, recibido: this.pendiente || null });
  }
  get puedeCobrar() {
    return !this.ocupado && this.pendiente === 0 && !this.excesoDigital;
  }
  enviar() {
    if (!this.puedeCobrar) return;
    const pagos: VentaPagoRequestDTO[] = [];
    for (const { metodo, recibido } of this.filas) {
      if (recibido === null || recibido <= 0) return;
      pagos.push({ metodo, recibido });
    }
    this.confirmar.emit(pagos);
  }
}
