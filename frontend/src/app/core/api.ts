import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { DestroyRef, inject, Injectable } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import * as D from './dto';

import { LecturaTemporal } from './lectura-temporal';

export type Segmento = D.SegmentoClienteResponseDTO['segmento'];
export type Metodo = D.VentaPagoRequestDTO['metodo'];
export type Canal = D.VentaResponseDTO['canal'];
export type Estado = D.VentaResponseDTO['estadoServicio'] | 'PAGADO';
export interface FiltroVenta {
  desde?: string;
  hasta?: string;
  rubro?: D.NegocioConfigResponseDTO['rubro'];
  canal?: Canal;
  estado?: Estado;
  metodoPago?: Metodo;
  segmento?: Segmento;
  corteSegmento?: string;
  texto?: string;
}
type Orden = 'ASC' | 'DESC';
export interface FiltroCrm {
  segmento?: Segmento;
  texto?: string;
  corte?: string;
  orden?: 'NOMBRE' | 'RECENCIA' | 'FRECUENCIA' | 'GASTO';
  direccion?: Orden;
}
export const metodos: Metodo[] = ['EFECTIVO', 'TARJETA', 'TRANSFERENCIA', 'BILLETERA_QR'];
export const segmentos: Segmento[] = ['NUEVO', 'FRECUENTE', 'VIP', 'EN_RIESGO', 'INACTIVO'];
export const rubros: D.NegocioConfigRequestDTO['rubro'][] = [
  'CAFETERIA',
  'POLLERIA',
  'RESTAURANTE',
  'COMERCIO',
];

function params(filtro: object): HttpParams {
  let p = new HttpParams();
  for (const [clave, valor] of Object.entries(filtro)) {
    if ((typeof valor === 'string' && valor !== '') || typeof valor === 'number')
      p = p.set(clave, valor);
  }
  return p;
}
@Injectable({ providedIn: 'root' })
export class Api {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/v1/';
  private readonly pendientes = new Map<string, string>();

  private readonly configuracion = new LecturaTemporal<D.NegocioConfigResponseDTO>();
  private readonly articulos = new LecturaTemporal<D.CatalogoActivoResponseDTO>();
  private cambios = typeof BroadcastChannel === 'function' ? new BroadcastChannel('crm-catalogo') : null;
  constructor() {
    this.cambios?.addEventListener('message', () => this.invalidar(false));
    inject(DestroyRef).onDestroy(() => {
      this.cambios?.close();
      this.cambios = null;
    });
  }
  private invalidar(notificar = true) {
    this.configuracion.invalidar();
    this.articulos.invalidar();
    if (notificar) this.cambios?.postMessage('actualizar');
  }
  catalogo(actualizar = false) {
    if (actualizar) this.articulos.invalidar();
    return this.articulos.obtener(() => this.leer<D.CatalogoActivoResponseDTO>('catalogo/activo'));
  }
  disponibilidad() {
    return this.leer<D.DisponibilidadResponseDTO>('catalogo/disponibilidad');
  }
  productosPagina(pagina: number, tamano: number, texto: string, soloBajo: boolean) {
    return this.leer<D.Pagina<D.ProductoResponseDTO>>('productos', { pagina, tamano, texto, soloBajo: String(soloBajo) });
  }
  directorio(pagina: number, tamano: number, filtro: FiltroCrm & { alerta?: 'EN_RIESGO' | 'CUMPLEANOS' }) {
    return this.leer<D.Pagina<D.ClienteDirectorioDTO>>('clientes', { pagina, tamano, ...filtro });
  }
  venta(id: number) { return this.leer<D.VentaResponseDTO>('ventas/' + id); }
  private leer<T>(ruta: string, filtro: object = {}): Promise<T> {
    return firstValueFrom(this.http.get<T>(this.base + ruta, { params: params(filtro) }));
  }
  private recurso<E, S>(ruta: string) {
    return {
      listar: () => this.leer<{ items: S[] }>(ruta),
      guardar: (id: number | null, cuerpo: E): Promise<S> =>
        (id === null
          ? firstValueFrom(this.http.post<S>(this.base + ruta, cuerpo))
          : firstValueFrom(this.http.put<S>(this.base + ruta + '/' + id, cuerpo))).finally(() => this.invalidar()),
      baja: (id: number) => firstValueFrom(this.http.delete<void>(this.base + ruta + '/' + id)).finally(() => this.invalidar()),
    };
  }
  readonly categorias = this.recurso<D.CategoriaRequestDTO, D.CategoriaResponseDTO>('categorias');
  readonly modificadores = this.recurso<D.ModificadorRequestDTO, D.ModificadorResponseDTO>(
    'modificadores',
  );
  readonly productos = {
    crear: (dto: D.ProductoRequestDTO) =>
      firstValueFrom(this.http.post<D.ProductoResponseDTO>(this.base + 'productos', dto))
        .finally(() => this.invalidar()),
    editar: (id: number, dto: D.ProductoEdicionRequestDTO) =>
      firstValueFrom(this.http.put<D.ProductoResponseDTO>(this.base + 'productos/' + id, dto))
        .finally(() => this.invalidar()),
    baja: (id: number) =>
      firstValueFrom(this.http.delete<void>(this.base + 'productos/' + id)).finally(() => this.invalidar()),
  };
  inventario(id: number, pagina: number, tamano: number) {
    return this.leer<D.InventarioResponseDTO>('productos/' + id + '/ajustes', { pagina, tamano });
  }
  ajustarStock(id: number, cuerpo: D.AjusteStockRequestDTO, clave: string) {
    return firstValueFrom(
      this.http.post<D.AjusteStockResponseDTO>(this.base + 'productos/' + id + '/ajustes', cuerpo, {
        headers: { 'Idempotency-Key': clave },
      }),
    ).finally(() => this.invalidar());
  }
  async confirmacionAjuste(clave: string) {
    const respuesta = await firstValueFrom(
      this.http.get<D.ConfirmacionAjusteResponseDTO>(this.base + 'productos/ajustes/confirmacion', {
        headers: { 'Idempotency-Key': clave },
      }),
    );
    if (respuesta.registrado) this.invalidar();
    return respuesta;
  }
  readonly combos = this.recurso<D.ComboRequestDTO, D.ComboResponseDTO>('combos');
  readonly clientes = this.recurso<D.ClienteRequestDTO, D.ClienteResponseDTO>('clientes');

  config() {
    return this.configuracion.obtener(() => this.leer<D.NegocioConfigResponseDTO>('configuracion-negocio'));
  }
  guardarConfig(cuerpo: D.NegocioConfigRequestDTO) {
    return firstValueFrom(
      this.http.put<D.NegocioConfigResponseDTO>(this.base + 'configuracion-negocio', cuerpo),
    ).finally(() => this.invalidar());
  }
  perfil(id: number) {
    return this.leer<D.Perfil360ResponseDTO>('crm/clientes/' + id + '/perfil-360');
  }
  segmentacion(f: FiltroCrm = {}) {
    return this.leer<D.SegmentacionResponseDTO>('crm/segmentacion', f);
  }
  kpis() {
    return this.leer<D.KpiCrmResponseDTO>('crm/kpis');
  }
  alertas(f: FiltroCrm & { tipo?: 'EN_RIESGO' | 'CUMPLEANOS'; mes?: number }) {
    return this.leer<D.AlertasCrmResponseDTO>('crm/alertas', f);
  }
  resumen(f: FiltroVenta & { agrupacion?: D.ResumenVentasResponseDTO['agrupacion'] }) {
    return this.leer<D.ResumenVentasResponseDTO>('reportes/resumen-ventas', f);
  }
  top(f: FiltroVenta) {
    return this.leer<D.TopProductosResponseDTO>('reportes/top-productos', f);
  }
  medios(f: FiltroVenta) {
    return this.leer<D.MetodosPagoResponseDTO>('reportes/metodos-pago', f);
  }
  stock(f: { categoriaId?: number; texto?: string } = {}) {
    return this.leer<D.StockBajoResponseDTO>('reportes/stock-bajo', f);
  }
  ventas(f: FiltroVenta & { pagina?: number; tamano?: number; orden?: 'ID' | 'FECHA' | 'TOTAL'; direccion?: Orden } = {}) {
    return this.leer<D.Pagina<D.VentaResponseDTO>>('ventas', f);
  }
  cajaPos() { return this.leer<{ id: number | null }>('salon/caja'); }
  clientesPos(clienteId?: number) {
    return this.leer<D.ClientesPos>('salon/clientes', { clienteId });
  }
  entregas() { return this.leer<{ items: D.Entrega[] }>('salon/entregas'); }
  entregar(id: number) { return this.comando<D.EstadoPedido>('salon/pedidos/' + id + '/entrega', {}, 'PATCH'); }
  cocina() { return this.leer<{ items: D.ComandaCocina[] }>('cocina/comandas'); }
  preparar(id: number, estado: 'LISTO' | 'EN_PREPARACION') {
    return this.comando<D.EstadoPedido>('cocina/comandas/' + id + '/estado', { estado }, 'PATCH');
  }
  cajas() {
    return this.leer<D.ListaCajaResponseDTO>('cajas');
  }
  async cajaAbierta() {
    try {
      return await this.leer<D.CajaResponseDTO>('cajas/abierta');
    } catch (e) {
      if (e instanceof HttpErrorResponse && e.status === 409 && e.error?.codigo === 'CAJA_NO_ABIERTA')
        return null;
      throw e;
    }
  }
  movimientos(id: number) {
    return this.leer<D.ListaMovimientoCajaResponseDTO>('cajas/' + id + '/movimientos');
  }
  mesas() {
    return this.leer<D.ListaMesaResponseDTO>('mesas');
  }
  comandas() {
    return this.leer<D.ListaComandaResponseDTO>('comandas');
  }
  // Si el servidor confirmó pero la respuesta se perdió, el reintento recupera el mismo comprobante.
  private async comando<T>(ruta: string, cuerpo: object, metodo = 'POST'): Promise<T> {
    const firma = JSON.stringify([metodo, ruta, cuerpo]);
    const clave = this.pendientes.get(firma) ?? crypto.randomUUID();
    this.pendientes.set(firma, clave);
    try {
      const r = await firstValueFrom(
        this.http.request<T>(metodo, this.base + ruta, {
          body: cuerpo,
          headers: { 'Idempotency-Key': clave },
        }),
      );
      this.pendientes.delete(firma);
      return r;
    } catch (e) {
      if (e instanceof HttpErrorResponse && e.status >= 400 && e.status < 500)
        this.pendientes.delete(firma);
      throw e;
    } finally {
      this.invalidar();
    }
  }
  abrir(c: D.CajaAperturaRequestDTO) {
    return this.comando<D.CajaResponseDTO>('cajas', c);
  }
  cerrar(id: number, c: D.CajaCierreRequestDTO) {
    return this.comando<D.ArqueoResponseDTO>('cajas/' + id + '/cierre', c);
  }
  movimiento(id: number, cuerpo: D.MovimientoCajaRequestDTO, clave: string) {
    return firstValueFrom(
      this.http.post<D.MovimientoCajaResponseDTO>(this.base + 'cajas/' + id + '/movimientos', cuerpo, {
        headers: { 'Idempotency-Key': clave },
      }),
    );
  }
  confirmacionMovimiento(clave: string) {
    return firstValueFrom(
      this.http.get<D.ConfirmacionMovimientoResponseDTO>(this.base + 'cajas/movimientos/confirmacion', {
        headers: { 'Idempotency-Key': clave },
      }),
    );
  }
  // El POS guarda la clave antes de transmitir, para conservarla al recargar la pestaña.
  vender(cuerpo: D.VentaRequestDTO, clave: string) {
    return this.enviarVenta('ventas', cuerpo, clave);
  }
  cobrar(id: number, cuerpo: D.VentaCobroRequestDTO, clave: string) {
    return this.enviarVenta('ventas/' + id + '/cobro', cuerpo, clave);
  }
  private enviarVenta(ruta: string, cuerpo: D.VentaRequestDTO | D.VentaCobroRequestDTO, clave: string) {
    return firstValueFrom(
      this.http.post<D.VentaResponseDTO>(this.base + ruta, cuerpo, {
        headers: { 'Idempotency-Key': clave },
      }),
    ).finally(() => this.invalidar());
  }
  confirmacionVenta(clave: string) {
    return this.confirmacion('ventas/confirmacion', clave);
  }
  confirmacionCobro(clave: string) {
    return this.confirmacion('ventas/cobros/confirmacion', clave);
  }
  private async confirmacion(ruta: string, clave: string) {
    const respuesta = await firstValueFrom(
      this.http.get<D.ConfirmacionVentaResponseDTO>(this.base + ruta, {
        headers: { 'Idempotency-Key': clave },
      }),
    );
    if (respuesta.registrada) this.invalidar();
    return respuesta;
  }
  avanzar(id: number, estado: D.VentaEstadoRequestDTO['estado']) {
    return this.comando<D.VentaResponseDTO>('ventas/' + id + '/estado', { estado }, 'PATCH');
  }
  anular(id: number, solicitud: Required<D.VentaAnulacionRequestDTO>) {
    return this.comando<D.VentaResponseDTO>('ventas/' + id + '/anulacion', solicitud);
  }
}
