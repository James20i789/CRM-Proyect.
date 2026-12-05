import { Component, input, output } from '@angular/core';
@Component({
  selector: 'app-estado',
  template: `
    @if (error()) {
      <div class="alerta error" role="alert">
        {{ error() }}
        @if (reintento()) {
          <button type="button" (click)="reintentar.emit()">Reintentar</button>
        }
      </div>
    }
    @if (aviso()) {
      <div class="alerta ok" role="status">{{ aviso() }}</div>
    }
    @if (cargando()) {
      <div class="alerta espera" role="status"><span class="spinner"></span> Cargando…</div>
    }
  `,
})
export class EstadoVista {
  error = input('');
  aviso = input('');
  cargando = input(false);
  reintento = input(false);
  reintentar = output<void>();
}
