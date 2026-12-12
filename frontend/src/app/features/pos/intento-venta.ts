import { inject, Injectable } from '@angular/core';
import { AuthService } from '../../core/auth';
import { VentaRequestDTO } from '../../core/dto';

export interface BorradorVenta {
  solicitud: VentaRequestDTO;
  total: number;
  moneda: string;
}

interface IntentoGuardado {
  clave: string;
  iv: number[];
  cifrado: number[];
}

// Un solo intento sin resolver por cuenta y pestaña. La consulta solo necesita la clave.
@Injectable()
export class IntentoVenta {
  private readonly auth = inject(AuthService);
  private readonly espacio = 'agora.venta.' + this.auth.cuenta()?.id;
  private readonly texto = new TextEncoder();

  private leer(): IntentoGuardado | null {
    const guardado = sessionStorage.getItem(this.espacio);
    if (guardado === null) return null;
    const error = new Error('No se pudo identificar el intento. Revisa las ventas de la caja.');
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
    if (!token) throw new Error('Inicia sesión para revisar la venta.');
    const material = this.texto.encode('agora/pos/borrador/v1/' + token);
    const hash = await crypto.subtle.digest('SHA-256', material);
    return crypto.subtle.importKey('raw', hash, 'AES-GCM', false, ['encrypt', 'decrypt']);
  }

  async guardar(borrador: BorradorVenta): Promise<string> {
    if (!crypto.subtle) throw new Error('El POS necesita HTTPS o localhost para proteger la venta.');
    const clave = crypto.randomUUID();
    const iv = crypto.getRandomValues(new Uint8Array(12));
    const cifrado = await crypto.subtle.encrypt(
      { name: 'AES-GCM', iv, additionalData: this.texto.encode(clave) },
      await this.llave(),
      this.texto.encode(JSON.stringify(borrador)),
    );
    const intento: IntentoGuardado = { clave, iv: [...iv], cifrado: [...new Uint8Array(cifrado)] };
    if (this.clave()) throw new Error('Hay una venta por verificar en esta pestaña.');
    try {
      sessionStorage.setItem(this.espacio, JSON.stringify(intento));
    } catch {
      throw new Error('No se pudo guardar el intento en esta pestaña. La venta no se envió.');
    }
    return clave;
  }

  async borrador(clave: string): Promise<BorradorVenta | null> {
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
