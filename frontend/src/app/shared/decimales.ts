import { Directive, forwardRef, Input } from '@angular/core';
import { AbstractControl, NG_VALIDATORS, ValidationErrors, Validator } from '@angular/forms';
import Decimal from 'decimal.js';

// El atributo step controla las flechas del navegador. Angular necesita su propio validador.
@Directive({
  selector: 'input[type=number][appDecimales]',
  providers: [
    { provide: NG_VALIDATORS, useExisting: forwardRef(() => Decimales), multi: true },
  ],
  host: { '[attr.step]': 'paso' },
})
export class Decimales implements Validator {
  @Input({ required: true }) appDecimales!: 0 | 2 | 3;

  get paso(): number {
    return 10 ** -this.appDecimales;
  }

  validate(control: AbstractControl): ValidationErrors | null {
    const valor: unknown = control.value;
    if (valor == null) return null; // required decide si el campo puede quedar vacío.
    if (typeof valor !== 'number' || !Number.isFinite(valor)) return { decimales: true };
    return new Decimal(valor).decimalPlaces() > this.appDecimales ? { decimales: true } : null;
  }
}
