import { Component, OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Vista } from '../../shared/vista';
import { EstadoVista } from '../../shared/estado';
import { rubros } from '../../core/api';
import { NegocioConfigRequestDTO } from '../../core/dto';
@Component({
  imports: [FormsModule, EstadoVista],
  templateUrl: './configuracion.html',
  styles: [
    '.funciones{display:grid;gap:5px}.funciones label{padding:9px;border-bottom:1px solid var(--linea)}',
  ],
})
export class Configuracion extends Vista implements OnInit {
  rubros = rubros;
  modelo?: NegocioConfigRequestDTO;
  ngOnInit() {
    void this.actualizar();
  }
  actualizar() {
    return this.cargar(
      () => this.api.config(),
      ({ id, ...c }) => {
        this.modelo = c;
        this.negocio.perfil.set({ id, ...c });
      },
    );
  }
  guardar() {
    return this.escribir(async () => {
      if (!this.modelo) return;
      const f = await this.api.guardarConfig(this.modelo);
      this.negocio.perfil.set(f);
      this.aviso.set('Configuración guardada.');
    });
  }
}
