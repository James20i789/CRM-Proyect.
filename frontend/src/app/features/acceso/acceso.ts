import { Component, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth';
import { mensajeError } from '../../shared/vista';

@Component({
  imports: [FormsModule],
  templateUrl: './login.html',
  styleUrl: './login.css',
})
export class Login {
  private auth = inject(AuthService);
  usuario = '';
  clave = '';
  error = '';
  enviando = false;
  async ingresar() {
    if (this.enviando) return;
    this.enviando = true;
    this.error = '';
    try {
      await this.auth.ingresar(this.usuario.trim(), this.clave);
    } catch (e) {
      this.error = mensajeError(e);
    } finally {
      this.clave = '';
      this.enviando = false;
    }
  }
}

@Component({
  imports: [RouterLink],
  template: `<section class="panel">
    <h1>Acceso denegado</h1>
    <p>Tu rol no tiene permiso para esta operación.</p>
    <a class="btn" [routerLink]="auth.inicio">Volver a mi panel</a>
  </section>`,
  styles: ['section { display: grid; gap: 1rem; justify-items: start; }'],
})
export class AccesoDenegado {
  readonly auth = inject(AuthService);
}
