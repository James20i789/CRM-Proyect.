import { Component, OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Icono, IconoNombre } from '../../shared/icono';
import { EstadoVista } from '../../shared/estado';
import { Vista } from '../../shared/vista';
import { desplazar } from '../../core/negocio';
import * as D from '../../core/dto';

@Component({
  imports: [FormsModule, RouterLink, Icono, EstadoVista],
  templateUrl: './dashboard.html',
  styleUrl: './dashboard.css',
})
export class Dashboard extends Vista implements OnInit {
  dias = 7;
  resumen?: D.ResumenVentasResponseDTO;
  crm?: D.KpiCrmResponseDTO;
  medios: D.MedioPagoResponseDTO[] = [];
  productos: D.ConsumoResponseDTO[] = [];
  stock: D.StockBajoItemResponseDTO[] = [];
  barras: { fecha: string; dia: string; importe: number }[] = [];
  max = 1;
  desde = '';
  hasta = '';
  colores = ['#2d6247', '#bedb82', '#dfa95d', '#8ca9ad'];
  ngOnInit() {
    void this.actualizar();
  }
  actualizar() {
    return this.cargar(
      async () => {
        await this.negocio.cargar();
        const hasta = this.negocio.hoy(),
          desde = desplazar(hasta, 1 - this.dias);
        const f = { desde, hasta: desplazar(hasta, 1) };
        const [r, c, m, p, s] = await Promise.all([
          this.api.resumen(f),
          this.api.kpis(),
          this.api.medios(f),
          this.api.top(f),
          this.api.stock(),
        ]);
        return { r, c, m, p, s, desde, hasta };
      },
      ({ r, c, m, p, s, desde, hasta }) => {
        this.resumen = r;
        this.crm = c;
        this.medios = m.items;
        this.productos = p.items;
        this.stock = s.items;
        this.desde = desde;
        this.hasta = hasta;
        const porDia = new Map(r.periodos.map((d) => [d.periodo, d.ingreso]));
        this.barras = Array.from({ length: this.dias }, (_, i) => {
          const fecha = desplazar(desde, i);
          return {
            fecha,
            dia: new Intl.DateTimeFormat('es-PE', { weekday: 'short', timeZone: 'UTC' })
              .format(new Date(fecha + 'T12:00Z'))
              .replace('.', ''),
            importe: porDia.get(fecha) ?? 0,
          };
        });
        this.max = Math.max(1, ...this.barras.map((d) => d.importe));
      },
    );
  }
  get tarjetas(): { titulo: string; valor: string; pie: string; icono: IconoNombre; clase: string }[] {
    if (!this.resumen || !this.crm) return [];
    const r = this.resumen;
    return [
      {
        titulo: 'Ingresos netos',
        valor: this.negocio.moneda(r.ingreso),
        pie: 'Importe cobrado en el periodo',
        icono: 'ingreso',
        clase: '',
      },
      {
        titulo: 'Ventas cobradas',
        valor: String(r.ventas),
        pie: r.ventasAnuladas + (r.ventasAnuladas === 1 ? ' anulada' : ' anuladas') + ' en el periodo',
        icono: 'bolsa',
        clase: 'oro',
      },
      {
        titulo: 'Ticket promedio',
        valor: this.negocio.moneda(r.ticketPromedio),
        pie: 'Por comprobante vigente',
        icono: 'ticket',
        clase: 'azul',
      },
      {
        titulo: 'Clientes activos',
        valor: String(this.crm.clientes),
        pie: this.crm.conCompras + ' con compras registradas',
        icono: 'clientes',
        clase: 'lila',
      },
    ];
  }
  get totalMedios() {
    return this.medios.reduce((a, b) => a + b.importeAplicado, 0);
  }
  get anillo() {
    let inicio = 0;
    const partes = this.medios.map((m, i) => {
      const fin = inicio + (100 * m.importeAplicado) / this.totalMedios;
      const s = this.colores[i] + ' ' + inicio + '% ' + fin + '%';
      inicio = fin;
      return s;
    });
    return partes.length ? 'conic-gradient(' + partes.join(',') + ')' : '#e9eee6';
  }
}
