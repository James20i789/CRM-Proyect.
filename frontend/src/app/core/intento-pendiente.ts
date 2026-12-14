import { HttpErrorResponse } from '@angular/common/http';
import { AuthService } from './auth';

interface IntentoGuardado {
  clave: string;
  iv: number[];
  cifrado: number[];
}

export function rechazoConfirmado(error: unknown): boolean {
  return error instanceof HttpErrorResponse && !!error.error?.traceId &&
    [400, 404, 409].includes(error.status) && error.error.codigo !== 'CLAVE_REUTILIZADA';
}

// Un intento por operación, cuenta y pestaña. Se conserva el formato de ventas de F11.
export class IntentoPendiente<T> {
  private readonly espacio: string;
  private readonly dominio: string;
  private readonly texto = new TextEncoder();

  constructor(private readonly auth: AuthService, operacion: 'venta' | 'movimiento' | 'ajuste' | 'cobro') {
    const cuenta = auth.cuenta();
    if (!cuenta) throw new Error('Inicia sesión para revisar el intento.');
    this.espacio = 'agora.' + operacion + '.' + cuenta.id;
    const modulo = { venta: 'pos', movimiento: 'caja', ajuste: 'inventario', cobro: 'cobro' }[operacion];
    this.dominio = 'agora/' + modulo + '/borrador/v1/';
  }

  private leer(): IntentoGuardado | null {
    const guardado = sessionStorage.getItem(this.espacio);
    if (guardado === null) return null;
    const error = new Error('No se pudo identificar el intento. Revisa el historial de operaciones.');
    let intento: IntentoGuardado;
    try {
      intento = JSON.parse(guardado);
    } catch {
      throw error;
    }
    if (typeof intento?.clave !== 'string' ||
        !/^[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}$/.test(intento.clave)) {
      throw error;
    }
    return intento;
  }

  clave(): string | null {
    return this.leer()?.clave ?? null;
  }

  // La sesión permite descifrar el borrador tras una recarga. No se guarda otra copia del JWT.
  private async llave() {
    const token = this.auth.vigente();
    if (!token) throw new Error('Inicia sesión para revisar la operación.');
    const material = this.texto.encode(this.dominio + token);
    const hash = await crypto.subtle.digest('SHA-256', material);
    return crypto.subtle.importKey('raw', hash, 'AES-GCM', false, ['encrypt', 'decrypt']);
  }

  async guardar(borrador: T): Promise<string> {
    if (!crypto.subtle) throw new Error('Se necesita HTTPS o localhost para proteger la operación.');
    const clave = crypto.randomUUID();
    const iv = crypto.getRandomValues(new Uint8Array(12));
    const cifrado = await crypto.subtle.encrypt(
      { name: 'AES-GCM', iv, additionalData: this.texto.encode(clave) },
      await this.llave(),
      this.texto.encode(JSON.stringify(borrador)),
    );
    const intento: IntentoGuardado = { clave, iv: [...iv], cifrado: [...new Uint8Array(cifrado)] };
    if (this.clave()) throw new Error('Hay una operación por verificar en esta pestaña.');
    try {
      sessionStorage.setItem(this.espacio, JSON.stringify(intento));
    } catch {
      throw new Error('No se pudo guardar el intento en esta pestaña. La operación no se envió.');
    }
    return clave;
  }

  async borrador(clave: string): Promise<T | null> {
    const intento = this.leer();
    if (intento?.clave !== clave) return null;
    try {
      const datos = await crypto.subtle.decrypt(
        { name: 'AES-GCM', iv: new Uint8Array(intento.iv), additionalData: this.texto.encode(clave) },
        await this.llave(),
        new Uint8Array(intento.cifrado),
      );
      return JSON.parse(new TextDecoder().decode(datos));
    } catch {
      // Una nueva sesión o un borrador alterado nunca autorizan el reenvío automático.
      return null;
    }
  }

  finalizar(clave: string) {
    if (this.clave() === clave) this.descartarRevisado();
  }

  descartarRevisado() {
    sessionStorage.removeItem(this.espacio);
  }
}
