import { Component, OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Dialogo } from '../../shared/dialogo';
import { Vista, mensajeError } from '../../shared/vista';
import { Icono } from '../../shared/icono';
import { EstadoVista } from '../../shared/estado';
import * as D from '../../core/dto';
import { segmentos, Segmento } from '../../core/api';
@Component({
  imports: [FormsModule, Dialogo, Icono, EstadoVista],
  templateUrl: './clientes.html',
  styleUrl: './clientes.css',
})
export class Clientes extends Vista implements OnInit {
  segmentos = segmentos;
  segmento: Segmento | '' = '';
  texto = '';
  modo: '' | 'EN_RIESGO' | 'CUMPLEANOS' = '';
  filas: (D.ClienteResponseDTO & { segmento: Segmento })[] = [];
  dialogo: '' | 'editar' | 'baja' | 'perfil' = '';
  id: number | null = null;
  modelo: D.ClienteRequestDTO = { nombre: '' };
  ficha?: D.Perfil360ResponseDTO;
  esperaPerfil = false;
  private turnoPerfil = 0;
  ngOnInit() {
    void this.actualizar();
  }
  actualizar() {
    const f = { texto: this.texto, segmento: this.segmento || undefined };
    return this.cargar(
      () =>
        Promise.all([
          this.api.clientes.listar(),
          this.modo ? this.api.alertas({ ...f, tipo: this.modo }) : this.api.segmentacion(f),
        ]),
      ([lista, segmentos]) => {
        const porId = new Map(lista.items.map((c) => [c.id, c]));
        this.filas = segmentos.items.flatMap((s) => {
          const c = porId.get(s.clienteId);
          return c ? [{ ...c, segmento: s.segmento }] : [];
        });
      },
    );
  }
  editar(c?: D.ClienteResponseDTO) {
    this.error.set('');
    this.id = c?.id ?? null;
    this.modelo = {
      nombre: c?.nombre ?? '',
      telefono: c?.telefono,
      documento: c?.documento,
      cumpleanos: c?.cumpleanos,
      direccion: c?.direccion,
      preferencias: c?.preferencias,
    };
    this.dialogo = 'editar';
  }
  baja(c: D.ClienteResponseDTO) {
    this.editar(c);
    this.dialogo = 'baja';
  }
  async perfil(id: number) {
    const turno = ++this.turnoPerfil;
    this.id = id;
    this.dialogo = 'perfil';
    this.ficha = undefined;
    this.esperaPerfil = true;
    this.error.set('');
    try {
      const f = await this.api.perfil(id);
      if (turno === this.turnoPerfil) this.ficha = f;
    } catch (e) {
      if (turno === this.turnoPerfil) this.error.set(mensajeError(e));
    } finally {
      if (turno === this.turnoPerfil) this.esperaPerfil = false;
    }
  }
  cerrar() {
    this.turnoPerfil++;
    this.dialogo = '';
    this.error.set('');
  }
  guardar() {
    return this.escribir(async () => {
      await this.api.clientes.guardar(this.id, {
        ...this.modelo,
        cumpleanos: this.modelo.cumpleanos || null,
      });
      this.cerrar();
      this.aviso.set('Ficha de cliente guardada.');
      await this.actualizar();
    });
  }
  desactivar() {
    return this.escribir(async () => {
      if (this.id === null) return;
      await this.api.clientes.baja(this.id);
      this.cerrar();
      this.aviso.set('Cliente desactivado.');
      await this.actualizar();
    });
  }
}
