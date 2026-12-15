export interface AlertaClienteResponseDTO {
  clienteId: number;
  nombre: string;
  telefono: string | null;
  cumpleanos: string | null;
  segmento: 'NUEVO' | 'FRECUENTE' | 'VIP' | 'EN_RIESGO' | 'INACTIVO';
  tipo: 'EN_RIESGO' | 'CUMPLEANOS';
}

export interface AlertasCrmResponseDTO {
  corte: string;
  mesCumpleanos: number;
  items: AlertaClienteResponseDTO[];
}

export interface ApiErrorResponseDTO {
  codigo: string;
  mensaje: string;
  campos: ErrorCampo[];
  ruta: string;
  fecha: string;
  traceId: string;
}

export interface ArqueoResponseDTO {
  cajaId: number;
  esperado: number;
  contado: number;
  diferencia: number;
  cierre: string;
}

export interface CajaAperturaRequestDTO {
  montoInicial: number;
}

export interface CajaCierreRequestDTO {
  contado: number;
  revisionLibro: number;
}

export interface CajaResponseDTO {
  id: number;
  estado: string;
  moneda: string;
  apertura: string;
  cierre: string | null;
  montoInicial: number;
  esperado: number;
  contado: number | null;
  diferencia: number | null;
  revisionLibro: number | null;
}

export interface CategoriaRequestDTO {
  nombre: string;
}

export interface CategoriaResponseDTO {
  id: number;
  nombre: string;
  activo: boolean;
}

export interface ClienteRequestDTO {
  nombre: string;
  telefono?: string | null;
  documento?: string | null;
  cumpleanos?: string | null;
  direccion?: string | null;
  preferencias?: string | null;
}

export interface ClienteResponseDTO {
  id: number;
  nombre: string;
  telefono: string | null;
  documento: string | null;
  cumpleanos: string | null;
  direccion: string | null;
  preferencias: string | null;
  activo: boolean;
}

export interface ComandaResponseDTO {
  pedidoId: number;
  mesaId: number | null;
  canal: 'MOSTRADOR' | 'MESA' | 'DELIVERY';
  estadoServicio: 'PENDIENTE' | 'EN_PREPARACION' | 'LISTO' | 'ENTREGADO' | 'ANULADO';
  apertura: string;
  detalles: VentaDetalleResponseDTO[];
}

export interface ComboItemRequestDTO {
  productoId: number;
  cantidad: number;
}

export interface ComboItemResponseDTO {
  productoId: number;
  productoNombre: string;
  cantidad: number;
}

export interface ComboRequestDTO {
  nombre: string;
  precioFinal: number;
  items: ComboItemRequestDTO[];
}

export interface ComboResponseDTO {
  id: number;
  nombre: string;
  precioFinal: number;
  items: ComboItemResponseDTO[];
  activo: boolean;
}

export interface CompraCrmResponseDTO {
  pedidoId: number;
  ticket: string;
  fechaCobro: string;
  canal: string;
  total: number;
}

export interface ConsumoResponseDTO {
  productoId: number;
  nombre: string;
  unidades: number;
  tickets: number;
}

export interface ErrorCampo {
  campo: string;
  mensaje: string;
}

export interface HealthResponseDTO {
  estado: string;
  baseDatos: string;
}

export interface KpiCrmResponseDTO {
  corte: string;
  moneda: string;
  clientes: number;
  conCompras: number;
  sinCompras: number;
  compras: number;
  gasto: number;
  ticketPromedio: number;
  clientesPorSegmento: Record<string, number>;
}

export interface ListaCajaResponseDTO {
  items: CajaResponseDTO[];
}

export interface ListaCategoriaResponseDTO {
  items: CategoriaResponseDTO[];
}

export interface ListaClienteResponseDTO {
  items: ClienteResponseDTO[];
}

export interface ListaComandaResponseDTO {
  items: ComandaResponseDTO[];
}

export interface ListaComboResponseDTO {
  items: ComboResponseDTO[];
}

export interface ListaMesaResponseDTO {
  items: MesaResponseDTO[];
}

export interface ListaModificadorResponseDTO {
  items: ModificadorResponseDTO[];
}

export interface ListaMovimientoCajaResponseDTO {
  items: MovimientoCajaResponseDTO[];
}

export interface ListaProductoResponseDTO {
  items: ProductoResponseDTO[];
}

export interface ListaVentaResponseDTO {
  items: VentaResponseDTO[];
}

export interface MedioPagoResponseDTO {
  metodo: 'EFECTIVO' | 'TARJETA' | 'TRANSFERENCIA' | 'BILLETERA_QR';
  ventas: number;
  importeAplicado: number;
}

export interface MesaResponseDTO {
  id: number;
  nombre: string;
}

export interface MetodosPagoResponseDTO {
  moneda: string;
  items: MedioPagoResponseDTO[];
}

export interface ModificadorRequestDTO {
  nombre: string;
}

export interface ModificadorResponseDTO {
  id: number;
  nombre: string;
  activo: boolean;
}

export interface ModificadorVentaResponseDTO {
  id: number;
  nombre: string;
}

export type ConfirmacionMovimientoResponseDTO =
  | { registrado: false; movimiento: null }
  | { registrado: true; movimiento: MovimientoCajaResponseDTO };

export interface MovimientoCajaRequestDTO {
  tipo: 'INGRESO' | 'EGRESO';
  importe: number;
  motivo: string;
}

export interface MovimientoCajaResponseDTO {
  id: number;
  cajaId: number;
  pagoId: number | null;
  origenId: number | null;
  tipo: string;
  metodo: 'EFECTIVO' | 'TARJETA' | 'TRANSFERENCIA' | 'BILLETERA_QR';
  importe: number;
  motivo: string | null;
  fecha: string;
}

export interface NegocioConfigRequestDTO {
  nombreComercial: string;
  rubro: 'CAFETERIA' | 'POLLERIA' | 'RESTAURANTE' | 'COMERCIO';
  moneda: string;
  tasaImpuesto: number;
  prefijoTicket: string;
  zonaHoraria: string;
  usaMesas: boolean;
  usaComanda: boolean;
  usaDelivery: boolean;
  usaPuntos: boolean;
  gastoPorPunto?: number | null;
  valorPunto?: number | null;
}

export interface NegocioConfigResponseDTO {
  id: number;
  nombreComercial: string;
  rubro: 'CAFETERIA' | 'POLLERIA' | 'RESTAURANTE' | 'COMERCIO';
  moneda: string;
  tasaImpuesto: number;
  prefijoTicket: string;
  zonaHoraria: string;
  usaMesas: boolean;
  usaComanda: boolean;
  usaDelivery: boolean;
  usaPuntos: boolean;
  gastoPorPunto: number | null;
  valorPunto: number | null;
}

export interface Perfil360ResponseDTO {
  clienteId: number;
  nombre: string;
  telefono: string | null;
  documento: string | null;
  cumpleanos: string | null;
  direccion: string | null;
  preferencias: string | null;
  corte: string;
  moneda: string;
  segmento: 'NUEVO' | 'FRECUENTE' | 'VIP' | 'EN_RIESGO' | 'INACTIVO';
  compras: number;
  totalGastado: number;
  ticketPromedio: number;
  ultimaCompra: string | null;
  intervaloMedioDias: number | null;
  recenciaDias: number | null;
  comprasVentana: number;
  gastoVentana: number;
  saldoPuntos: number;
  historial: CompraCrmResponseDTO[];
  productosMasConsumidos: ConsumoResponseDTO[];
}

export interface PeriodoVentasResponseDTO {
  periodo: string;
  ventas: number;
  ingreso: number;
  subtotal: number;
  impuesto: number;
  descuento: number;
  ticketPromedio: number;
  ventasAnuladas: number;
  importeAnulado: number;
}

export interface ProductoEdicionRequestDTO {
  nombre: string;
  categoriaId: number;
  precioFinal: number;
  controlaStock: boolean;
  stockMinimo: number;
}

export interface ProductoRequestDTO extends ProductoEdicionRequestDTO {
  stockActual: number;
}

export interface AjusteStockRequestDTO {
  tipo: 'ENTRADA' | 'SALIDA';
  cantidad: number;
  motivo: string;
}

export interface AjusteStockResponseDTO extends AjusteStockRequestDTO {
  id: number;
  productoId: number;
  stockAnterior: number;
  stockPosterior: number;
  creadoPor: string;
  fechaCreacion: string;
}

export interface InventarioResponseDTO {
  productoId: number;
  nombre: string;
  activo: boolean;
  controlaStock: boolean;
  stockActual: number;
  reservado: number;
  disponible: number;
  ajustes: Pagina<AjusteStockResponseDTO>;
}

export type ConfirmacionAjusteResponseDTO =
  | { registrado: false; ajuste: null }
  | { registrado: true; ajuste: AjusteStockResponseDTO };

export interface ProductoResponseDTO {
  id: number;
  nombre: string;
  categoriaId: number;
  categoriaNombre: string;
  precioFinal: number;
  controlaStock: boolean;
  stockActual: number;
  stockMinimo: number;
  stockBajo: boolean;
  activo: boolean;
}

export interface ResumenVentasResponseDTO {
  moneda: string;
  agrupacion: 'DIA' | 'SEMANA' | 'MES';
  ventas: number;
  ingreso: number;
  subtotal: number;
  impuesto: number;
  descuento: number;
  ticketPromedio: number;
  ventasAnuladas: number;
  importeAnulado: number;
  periodos: PeriodoVentasResponseDTO[];
}

export interface SegmentacionResponseDTO {
  corte: string;
  moneda: string;
  items: SegmentoClienteResponseDTO[];
}

export interface SegmentoClienteResponseDTO {
  clienteId: number;
  nombre: string;
  telefono: string | null;
  segmento: 'NUEVO' | 'FRECUENTE' | 'VIP' | 'EN_RIESGO' | 'INACTIVO';
  recenciaDias: number | null;
  comprasVentana: number;
  gastoVentana: number;
}

export interface StockBajoItemResponseDTO {
  productoId: number;
  nombre: string;
  categoriaId: number;
  categoriaNombre: string;
  stockActual: number;
  stockMinimo: number;
  faltante: number;
}

export interface StockBajoResponseDTO {
  items: StockBajoItemResponseDTO[];
}

export interface TopProductosResponseDTO {
  items: ConsumoResponseDTO[];
}

export interface VentaAnulacionRequestDTO {
  motivo: string;
  estadoCobroEsperado?: VentaResponseDTO['estadoCobro'];
  estadoServicioEsperado?: VentaResponseDTO['estadoServicio'];
}

export interface VentaCabeceraRequestDTO {
  cajaId?: number | null;
  clienteId?: number | null;
  canal: 'MOSTRADOR' | 'MESA' | 'DELIVERY';
  modalidad: 'INMEDIATO' | 'AL_ENTREGAR';
  mesaId?: number | null;
  direccionEntrega?: string | null;
  descuento?: number | null;
  puntosCanje?: number | null;
}

export interface VentaCobroRequestDTO {
  pagos: VentaPagoRequestDTO[];
}

export interface VentaDetalleRequestDTO {
  productoId?: number | null;
  comboId?: number | null;
  cantidad: number;
  modificadores?: number[] | null;
  nota?: string | null;
  referencia?: ReferenciaArticuloRequestDTO | null;
}

export interface ReferenciaArticuloRequestDTO {
  nombre: string;
  precioUnitario: number;
  receta: ComboItemRequestDTO[];
  modificadores?: ReferenciaModificadorRequestDTO[] | null;
}

export interface ReferenciaModificadorRequestDTO {
  id: number;
  nombre: string;
}

export interface CondicionesVentaRequestDTO {
  moneda: string;
  tasaImpuesto: number;
  total: number;
  usaPuntos: boolean;
  gastoPorPunto: number | null;
  valorPunto: number | null;
}

export interface VentaDetalleResponseDTO {
  id: number;
  productoId: number | null;
  comboId: number | null;
  nombre: string;
  cantidad: number;
  precioUnitario: number;
  importe: number;
  nota: string | null;
  modificadores: ModificadorVentaResponseDTO[];
}

export interface VentaEstadoRequestDTO {
  estado: 'PENDIENTE' | 'EN_PREPARACION' | 'LISTO' | 'ENTREGADO' | 'ANULADO';
}

export interface VentaPagoRequestDTO {
  metodo: 'EFECTIVO' | 'TARJETA' | 'TRANSFERENCIA' | 'BILLETERA_QR';
  recibido: number;
}

export interface VentaPagoResponseDTO {
  id: number;
  metodo: 'EFECTIVO' | 'TARJETA' | 'TRANSFERENCIA' | 'BILLETERA_QR';
  recibido: number;
  aplicado: number;
  vuelto: number;
}

export interface VentaRequestDTO {
  cabecera: VentaCabeceraRequestDTO;
  detalles: VentaDetalleRequestDTO[];
  pagos: VentaPagoRequestDTO[];
  condiciones?: CondicionesVentaRequestDTO | null;
}

export type ConfirmacionVentaResponseDTO =
  | { registrada: false; venta: null }
  | { registrada: true; venta: VentaResponseDTO };

export interface VentaResponseDTO {
  id: number;
  cajaId: number;
  clienteId: number | null;
  canal: 'MOSTRADOR' | 'MESA' | 'DELIVERY';
  modalidad: 'INMEDIATO' | 'AL_ENTREGAR';
  mesaId: number | null;
  direccionEntrega: string | null;
  estado: string;
  estadoServicio: 'PENDIENTE' | 'EN_PREPARACION' | 'LISTO' | 'ENTREGADO' | 'ANULADO';
  estadoCobro: 'PENDIENTE' | 'PAGADO' | 'ANULADO';
  apertura: string;
  fechaCobro: string | null;
  ticket: string | null;
  moneda: string;
  tasaImpuesto: number;
  bruto: number;
  descuento: number;
  subtotal: number;
  impuesto: number;
  total: number;
  vuelto: number;
  motivoAnulacion: string | null;
  detalles: VentaDetalleResponseDTO[];
  pagos: VentaPagoResponseDTO[];
}

export type ClientePos = Pick<ClienteResponseDTO, 'id' | 'nombre' | 'direccion'>;
export interface PuntosCliente {
  saldoAcumulado: number;
  saldoReservado: number;
  saldoDisponible: number;
}
export interface ClientesPos {
  items: ClientePos[];
  puntos?: PuntosCliente;
}
export type ComandaCocina = Pick<ComandaResponseDTO, 'pedidoId' | 'mesaId' | 'canal' | 'estadoServicio'> & {
  detalles: Pick<VentaDetalleResponseDTO, 'id' | 'nombre' | 'cantidad' | 'nota' | 'modificadores'>[];
};
export interface Entrega { pedidoId: number; canal: VentaResponseDTO['canal']; mesaId: number | null; direccionEntrega: string | null }
export interface EstadoPedido { pedidoId: number; estadoServicio: VentaResponseDTO['estadoServicio'] }

export interface Pagina<T> { items: T[]; pagina: number; tamano: number; total: number; paginas: number }
export type ClienteDirectorioDTO = ClienteResponseDTO & { segmento: SegmentoClienteResponseDTO['segmento'] };
export interface CatalogoActivoResponseDTO {
  categorias: CategoriaResponseDTO[];
  productos: ProductoResponseDTO[];
  combos: ComboResponseDTO[];
  modificadores: ModificadorResponseDTO[];
}
export interface DisponibilidadResponseDTO {
  productos: { productoId: number; disponible: number | null }[];
}
