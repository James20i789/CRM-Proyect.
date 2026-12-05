import {
  AfterViewInit,
  Component,
  ElementRef,
  EventEmitter,
  Input,
  Output,
  ViewChild,
} from '@angular/core';
@Component({
  selector: 'app-dialogo',
  styleUrl: './dialogo.css',
  template: ` <dialog
    #dialog
    [class.lateral]="lateral"
    [attr.aria-label]="titulo"
    (cancel)="cancelar($event)"
  >
    <header>
      <h2>{{ titulo }}</h2>
      <button
        type="button"
        class="iconbtn"
        aria-label="Cerrar"
        (click)="cerrar.emit()"
        [disabled]="ocupado"
      >
        ×
      </button>
    </header>
    <ng-content />
  </dialog>`,
})
export class Dialogo implements AfterViewInit {
  @Input({ required: true }) titulo = '';
  @Input() lateral = false;
  @Input() ocupado = false;
  @Output() cerrar = new EventEmitter<void>();
  @ViewChild('dialog', { static: true }) dialog!: ElementRef<HTMLDialogElement>;
  ngAfterViewInit() {
    this.dialog.nativeElement.showModal();
  }
  cancelar(e: Event) {
    e.preventDefault();
    if (!this.ocupado) this.cerrar.emit();
  }
}
