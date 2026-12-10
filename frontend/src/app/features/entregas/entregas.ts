import { Component, OnInit } from '@angular/core';
import { Entrega } from '../../core/dto';
import { EstadoVista } from '../../shared/estado';
import { Vista } from '../../shared/vista';

@Component({
  imports: [EstadoVista],
  template: `<div class="cab">
      <div>
        <h1>Entregas</h1>
        <p>Pedidos disponibles para entregar.</p>
      </div>
      <button class="btn" (click)="actualizar()">Actualizar</button>
    </div>
    <app-estado [error]="error()" [aviso]="aviso()" [cargando]="cargando()" />
    <section class="panel">
      @for (p of pedidos; track p.pedidoId) {
        <div class="par">
          <div>
            <b>Pedido #{{ p.pedidoId }}</b>
            <small
              >{{ etiqueta(p.canal) }}
              @if (p.mesaId) {
                · Mesa #{{ p.mesaId }}
              }
              {{ p.direccionEntrega }}</small
            >
          </div>
          <button class="btn" [disabled]="guardando()" (click)="entregar(p)">Registrar entrega</button>
        </div>
      } @empty {
        <p class="vacio">Sin pedidos para entregar.</p>
      }
    </section>`,
})
export class Entregas extends Vista implements OnInit {
  pedidos: Entrega[] = [];
  ngOnInit() {
    void this.actualizar();
  }
  actualizar() {
    return this.cargar(
      () => this.api.entregas(),
      (r) => (this.pedidos = r.items),
    );
  }
  entregar(p: Entrega) {
    return this.escribir(async () => {
      await this.api.entregar(p.pedidoId);
      this.aviso.set('Entrega registrada.');
      await this.actualizar();
    });
  }
}
