import { Component, input, output } from '@angular/core';
import { Vista } from './vista';

@Component({
  selector: 'app-paginador',
  template: `<nav aria-label="Paginación" class="pie">
    <span aria-live="polite">{{ total() }} {{ total() === 1 ? 'registro' : 'registros' }} · Página {{ pagina() + 1 }} de {{ ultima + 1 }}</span>
    <button class="btn" type="button" [disabled]="ocupado() || pagina() === 0" (click)="cambiar.emit(pagina() - 1)">Anterior</button>
    <button class="btn" type="button" [disabled]="ocupado() || pagina() >= ultima" (click)="cambiar.emit(pagina() + 1)">Siguiente</button>
  </nav>`,
})
export class Paginador {
  pagina = input.required<number>();
  total = input.required<number>();
  tamano = input.required<number>();
  ocupado = input(false);
  cambiar = output<number>();
  get ultima() { return Math.max(0, Math.ceil(this.total() / this.tamano()) - 1); }
}

export abstract class VistaPaginada extends Vista {
  pagina = 0;
  readonly tamano = 20;
  total = 0;
  abstract actualizar(): Promise<void>;
  ir(pagina: number) {
    this.pagina = pagina;
    return this.actualizar();
  }
  protected recibirTotal(total: number) {
    this.total = total;
    const ultima = Math.max(0, Math.ceil(total / this.tamano) - 1);
    if (this.pagina > ultima) void this.ir(ultima);
  }
}
