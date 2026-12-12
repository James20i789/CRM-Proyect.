import { Component, OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Vista } from '../../shared/vista';
import { EstadoVista } from '../../shared/estado';
import { Decimales } from '../../shared/decimales';
import { rubros } from '../../core/api';
import { NegocioConfigRequestDTO, NegocioConfigResponseDTO } from '../../core/dto';

@Component({
  imports: [FormsModule, EstadoVista, Decimales],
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
      (perfil) => this.mostrar(perfil),
    );
  }

  private mostrar(perfil: NegocioConfigResponseDTO) {
    const { id, ...datos } = perfil;
    this.negocio.perfil.set(perfil);
    this.modelo = datos;
  }

  guardar() {
    return this.escribir(async () => {
      if (!this.modelo) return;
      const datos = { ...this.modelo };
      if (!datos.usaPuntos) {
        // Al ocultar los campos, conserva las equivalencias de la última configuración guardada.
        const vigente = this.negocio.perfil();
        datos.gastoPorPunto = vigente?.gastoPorPunto ?? null;
        datos.valorPunto = vigente?.valorPunto ?? null;
      }
      this.mostrar(await this.api.guardarConfig(datos));
      this.aviso.set('Configuración guardada.');
    });
  }
}
