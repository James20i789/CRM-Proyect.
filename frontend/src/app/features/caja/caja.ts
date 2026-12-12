import { Component, OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Decimales } from '../../shared/decimales';
import { EstadoVista } from '../../shared/estado';
import { Vista } from '../../shared/vista';
import { Dialogo } from '../../shared/dialogo';
import { Icono } from '../../shared/icono';
import * as D from '../../core/dto';
@Component({
  imports: [FormsModule, EstadoVista, Dialogo, Icono, Decimales],
  templateUrl: './caja.html',
  styles: [
    '.saldos{display:grid;grid-template-columns:repeat(auto-fit,minmax(150px,1fr));gap:12px}.saldo{font:700 27px var(--display);margin-top:5px}',
  ],
})
export class Caja extends Vista implements OnInit {
  cajas: D.CajaResponseDTO[] = [];
  seleccion: D.CajaResponseDTO | null = null;
  movs: D.MovimientoCajaResponseDTO[] = [];
  id: number | null = null;
  modal: '' | 'apertura' | 'movimiento' | 'cierre' = '';
  importe: number | null = null;
  motivo = '';
  tipo: D.MovimientoCajaRequestDTO['tipo'] = 'INGRESO';
  ngOnInit() {
    void this.actualizar();
  }
  get abierta() {
    return this.cajas.find((c) => c.estado === 'ABIERTA');
  }
  actualizar() {
    const id = this.id;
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
        this.id = r.seleccion?.id ?? null;
        this.movs = r.movs;
      },
    );
  }
  iniciar(m: 'apertura' | 'movimiento' | 'cierre') {
    this.modal = m;
    this.importe = m === 'apertura' ? 0 : null;
    this.motivo = '';
    this.tipo = 'INGRESO';
    this.error.set('');
  }
  guardar() {
    return this.escribir(async () => {
      if (this.importe === null) throw Error('Introduce el importe.');
      if (this.modal === 'apertura') {
        const c = await this.api.abrir({ montoInicial: this.importe });
        this.id = c.id;
        this.aviso.set('Caja abierta.');
      } else if (this.abierta) {
        this.id = this.abierta.id;
        if (this.modal === 'movimiento') {
          await this.api.movimiento(this.id, {
            tipo: this.tipo,
            importe: this.importe,
            motivo: this.motivo,
          });
          this.aviso.set('Movimiento registrado.');
        } else {
          const r = await this.api.cerrar(this.id, { contado: this.importe });
          this.aviso.set(
            'Caja cerrada. Diferencia de arqueo ' + this.negocio.moneda(r.diferencia) + '.',
          );
        }
      }
      this.modal = '';
      await this.actualizar();
    });
  }
}
