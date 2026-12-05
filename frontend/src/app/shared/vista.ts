import { HttpErrorResponse } from '@angular/common/http';
import { inject, signal } from '@angular/core';
import { Api } from '../core/api';
import { etiqueta, Negocio } from '../core/negocio';
import { ApiErrorResponseDTO } from '../core/dto';

export function mensajeError(e: unknown): string {
  if (e instanceof HttpErrorResponse) {
    const detalle: Partial<ApiErrorResponseDTO> | null = typeof e.error === 'object' ? e.error : null;
    const campos = detalle?.campos?.map((c) => c.campo + ' · ' + c.mensaje).join('. ');
    return [
      detalle?.mensaje ??
        (e.status === 0
          ? 'No se pudo conectar con la API.'
          : 'La API devolvió el estado ' + e.status + '.'),
      campos,
      detalle?.traceId ? 'Referencia ' + detalle.traceId : '',
    ]
      .filter(Boolean)
      .join(' ');
  }
  return e instanceof Error ? e.message : 'No se pudo completar la operación.';
}
export abstract class Vista {
  protected readonly api = inject(Api);
  readonly negocio = inject(Negocio);
  readonly etiqueta = etiqueta;
  readonly cargando = signal(false);
  readonly guardando = signal(false);
  readonly error = signal('');
  readonly aviso = signal('');
  private turno = 0;
  protected async cargar<T>(consulta: () => Promise<T>, asignar: (r: T) => void) {
    const turno = ++this.turno;
    this.cargando.set(true);
    this.error.set('');
    try {
      const r = await consulta();
      if (turno === this.turno) asignar(r);
    } catch (e) {
      if (turno === this.turno) this.error.set(mensajeError(e));
    } finally {
      if (turno === this.turno) this.cargando.set(false);
    }
  }
  protected async escribir(accion: () => Promise<void>) {
    if (this.guardando()) return;
    this.guardando.set(true);
    this.error.set('');
    this.aviso.set('');
    try {
      await accion();
    } catch (e) {
      this.error.set(mensajeError(e));
    } finally {
      this.guardando.set(false);
    }
  }
}
