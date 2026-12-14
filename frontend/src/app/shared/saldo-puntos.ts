import { Component, inject, input, OnChanges, signal } from '@angular/core';
import { Api } from '../core/api';
import { PuntosCliente } from '../core/dto';
import { mensajeError } from './vista';

@Component({
  selector: 'app-saldo-puntos',
  template: `
    <section aria-label="Puntos del cliente" aria-live="polite">
      <div class="fila">
        <b>Puntos del cliente</b>
        <button type="button" class="btn" [disabled]="cargando()" (click)="actualizar()">Actualizar puntos</button>
      </div>
      @if (cargando()) {
        <p class="muted">Consultando puntos…</p>
      } @else if (error()) {
        <p role="alert" class="alerta error">{{ error() }}</p>
      } @else if (saldo(); as s) {
        <dl>
          <div><dt>Saldo acumulado</dt><dd>{{ s.saldoAcumulado }}</dd></div>
          <div><dt>Saldo reservado</dt><dd>{{ s.saldoReservado }}</dd></div>
          <div><dt>Saldo disponible</dt><dd>{{ s.saldoDisponible }}</dd></div>
        </dl>
        @if (s.saldoDisponible < 0) {
          <p class="alerta espera">El saldo no permite nuevos canjes.</p>
        }
      }
    </section>
  `,
  styles: [`
    section { margin-top: 12px; }
    .fila { flex-wrap: wrap; justify-content: space-between; }
    dl { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 104px), 1fr)); gap: 6px; margin: 10px 0; }
    dl div { background: var(--fondo); border-radius: 8px; padding: 10px; overflow-wrap: anywhere; }
    dl div:last-child { background: var(--menta); }
    dt { font-size: 12px; }
    dd { margin: 4px 0 0; font: 700 17px var(--display); font-variant-numeric: tabular-nums; }
  `],
})
export class SaldoPuntos implements OnChanges {
  private readonly api = inject(Api);
  private turno = 0;
  readonly clienteId = input.required<number>();
  readonly saldo = signal<PuntosCliente | null>(null);
  readonly error = signal('');
  readonly cargando = signal(false);

  ngOnChanges() {
    void this.actualizar();
  }

  async actualizar() {
    const turno = ++this.turno;
    const id = this.clienteId();
    this.saldo.set(null);
    this.error.set('');
    this.cargando.set(true);
    try {
      const datos = await this.api.clientesPos(id);
      if (turno !== this.turno) return;
      if (datos.items[0]?.id !== id || !datos.puntos) throw new Error('No se pudo verificar el saldo del cliente.');
      this.saldo.set(datos.puntos);
    } catch (error) {
      if (turno === this.turno) this.error.set(mensajeError(error));
    } finally {
      if (turno === this.turno) this.cargando.set(false);
    }
  }
}
