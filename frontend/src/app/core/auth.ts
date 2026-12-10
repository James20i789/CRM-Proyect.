import { HttpClient } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { inicio, permite, Rol } from './permisos';

interface UsuarioResponseDTO {
  id: number;
  usuario: string;
  rol: Rol;
}
interface SesionResponseDTO {
  accessToken: string;
  expiraEn: string;
  cuenta: UsuarioResponseDTO;
}

const CLAVE = 'agora.sesion';
@Injectable({ providedIn: 'root' })
export class AuthService {
  private http = inject(HttpClient);
  private router = inject(Router);
  private token = sessionStorage.getItem(CLAVE);
  private alarma?: ReturnType<typeof setTimeout>;
  private restauracion?: Promise<boolean>;
  private usuario = signal<UsuarioResponseDTO | null>(null);
  readonly cuenta = this.usuario.asReadonly();

  get inicio() {
    const rol = this.usuario()?.rol;
    return rol ? inicio(rol) : '/login';
  }
  permite(ruta: string) {
    return permite(this.usuario()?.rol, ruta);
  }

  private vencimiento(token: string) {
    try {
      const datos: { exp?: unknown } = JSON.parse(
        atob(token.split('.')[1].replaceAll('-', '+').replaceAll('_', '/')),
      );
      return typeof datos.exp === 'number' ? datos.exp * 1000 : 0;
    } catch {
      return 0;
    }
  }

  vigente(): string | null {
    if (this.token && this.vencimiento(this.token) <= Date.now()) this.salir();
    return this.token;
  }

  private activar(token: string, cuenta: UsuarioResponseDTO) {
    clearTimeout(this.alarma);
    this.token = token;
    sessionStorage.setItem(CLAVE, token);
    this.usuario.set(cuenta);
    this.alarma = setTimeout(() => this.salir(), Math.max(0, this.vencimiento(token) - Date.now()));
  }

  async ingresar(usuario: string, clave: string) {
    const sesion = await firstValueFrom(
      this.http.post<SesionResponseDTO>('/api/v1/auth/login', { usuario, clave }),
    );
    this.activar(sesion.accessToken, sesion.cuenta);
    await this.router.navigateByUrl(this.inicio, { replaceUrl: true });
  }

  async restaurar(): Promise<boolean> {
    const token = this.vigente();
    if (!token) return false;
    if (this.usuario()) return true;
    this.restauracion ??= firstValueFrom(this.http.get<UsuarioResponseDTO>('/api/v1/auth/me'))
      .then((cuenta) => {
        if (this.vigente() !== token) return false;
        this.activar(token, cuenta);
        return true;
      })
      .catch(() => false)
      .finally(() => (this.restauracion = undefined));
    return this.restauracion;
  }

  salir() {
    clearTimeout(this.alarma);
    this.token = null;
    sessionStorage.removeItem(CLAVE);
    this.usuario.set(null);
    void this.router.navigateByUrl('/login', { replaceUrl: true });
  }
}
