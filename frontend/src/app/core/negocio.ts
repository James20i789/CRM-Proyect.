import { Injectable, inject, signal } from '@angular/core';
import { Api } from './api';
import { NegocioConfigResponseDTO } from './dto';

@Injectable({ providedIn: 'root' })
export class Negocio {
  private api = inject(Api);
  perfil = signal<NegocioConfigResponseDTO | null>(null);
  private carga?: Promise<NegocioConfigResponseDTO>;
  async cargar() {
    const actual = this.perfil();
    if (actual) return actual;
    this.carga ??= this.api
      .config()
      .then((p) => {
        this.perfil.set(p);
        return p;
      })
      .finally(() => (this.carga = undefined));
    return this.carga;
  }
  moneda(valor: number | null | undefined, moneda?: string) {
    if (valor == null) return '—';
    return new Intl.NumberFormat('es-PE', {
      style: 'currency',
      currency: moneda ?? this.perfil()?.moneda ?? 'PEN',
    }).format(valor);
  }
  fecha(iso: string | null | undefined, hora = false) {
    if (!iso) return '—';
    const dia = iso.length === 10;
    return new Intl.DateTimeFormat('es-PE', {
      day: '2-digit',
      month: 'short',
      year: 'numeric',
      ...(hora ? ({ hour: '2-digit', minute: '2-digit' } as const) : {}),
      timeZone: dia ? 'UTC' : this.perfil()?.zonaHoraria,
    }).format(new Date(dia ? iso + 'T12:00:00Z' : iso));
  }
  hoy() {
    return new Intl.DateTimeFormat('en-CA', {
      year: 'numeric',
      month: '2-digit',
      day: '2-digit',
      timeZone: this.perfil()?.zonaHoraria,
    }).format(new Date());
  }
}
export function desplazar(iso: string, dias: number) {
  const f = new Date(iso + 'T12:00:00Z');
  f.setUTCDate(f.getUTCDate() + dias);
  return f.toISOString().slice(0, 10);
}
export function etiqueta(s: string): string {
  const nombres: Record<string, string> = {
    CAFETERIA: 'Cafetería',
    POLLERIA: 'Pollería',
    BILLETERA_QR: 'Billetera QR',
    EN_RIESGO: 'En riesgo',
    EN_PREPARACION: 'En preparación',
    AL_ENTREGAR: 'Al entregar',
    VIP: 'VIP',
    CUMPLEANOS: 'Cumpleaños',
  };
  return nombres[s] ?? s.charAt(0) + s.slice(1).toLowerCase().replaceAll('_', ' ');
}
