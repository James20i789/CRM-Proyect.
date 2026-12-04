package com.jamesrios.crm.repository.consulta;

import com.jamesrios.crm.dto.request.consulta.*;
import com.jamesrios.crm.dto.request.consulta.OpcionesConsulta.*;
import com.jamesrios.crm.dto.response.consulta.*;
import com.jamesrios.crm.entity.pos.MetodoPago;

import org.springframework.jdbc.core.namedparam.*;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Repository
public class ReportesRepository {
    private final NamedParameterJdbcTemplate jdbc;

    public ReportesRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public ResumenVentasResponseDTO resumen(
            ContextoConsulta ctx, CriteriosVentas f, Agrupacion agrupacion) {
        String unidad =
                switch (agrupacion) {
                    case DIA -> "DD";
                    case SEMANA -> "IW";
                    case MES -> "MM";
                };
        var args = ctx.parametros();
        String sql =
                SqlConsulta.operaciones(f, ctx, args)
                        + """
, cobros as (
    select o.*,trunc(cast(from_tz(FECHA_COBRO,'UTC') at time zone (:zona) as timestamp),'%s') PERIODO
    from operaciones o where VENTA_ID is not null
)
select PERIODO, count(case when ESTADO='PAGADO' then 1 end) VENTAS,
       nvl(sum(case when ESTADO='PAGADO' then TOTAL end),0) INGRESO,
       nvl(sum(case when ESTADO='PAGADO' then SUBTOTAL end),0) SUBTOTAL,
       nvl(sum(case when ESTADO='PAGADO' then IMPUESTO end),0) IMPUESTO,
       nvl(sum(case when ESTADO='PAGADO' then DESCUENTO end),0) DESCUENTO,
       nvl(round(avg(case when ESTADO='PAGADO' then TOTAL end),2),0) PROMEDIO,
       count(case when ESTADO='ANULADO' then 1 end) ANULADAS,
       nvl(sum(case when ESTADO='ANULADO' then TOTAL end),0) IMPORTE_ANULADO
from cobros group by rollup(PERIODO) order by PERIODO nulls last
"""
                                .formatted(unidad);
        var filas =
                jdbc.query(
                        sql,
                        args,
                        (r, i) ->
                                new PeriodoVentasResponseDTO(
                                        r.getObject("PERIODO", LocalDate.class),
                                        r.getLong("VENTAS"),
                                        r.getBigDecimal("INGRESO"),
                                        r.getBigDecimal("SUBTOTAL"),
                                        r.getBigDecimal("IMPUESTO"),
                                        r.getBigDecimal("DESCUENTO"),
                                        r.getBigDecimal("PROMEDIO"),
                                        r.getLong("ANULADAS"),
                                        r.getBigDecimal("IMPORTE_ANULADO")));
        if (filas.isEmpty()) {
            var cero = BigDecimal.ZERO;
            return new ResumenVentasResponseDTO(
                    ctx.moneda(), agrupacion, 0, cero, cero, cero, cero, cero, 0, cero, List.of());
        }
        var total = filas.getLast();
        return new ResumenVentasResponseDTO(
                ctx.moneda(),
                agrupacion,
                total.ventas(),
                total.ingreso(),
                total.subtotal(),
                total.impuesto(),
                total.descuento(),
                total.ticketPromedio(),
                total.ventasAnuladas(),
                total.importeAnulado(),
                filas.subList(0, filas.size() - 1));
    }

    public TopProductosResponseDTO productos(ContextoConsulta ctx, CriteriosVentas f) {
        var args = ctx.parametros();
        String sql =
                SqlConsulta.operaciones(f, ctx, args)
                        + ", ventas_consulta as (select VENTA_ID ID from operaciones where"
                        + " ESTADO='PAGADO') ";
        return new TopProductosResponseDTO(ConsumoProductos.obtener(jdbc, sql, args));
    }

    public MetodosPagoResponseDTO pagos(ContextoConsulta ctx, CriteriosVentas f) {
        var args = ctx.parametros();
        String sql =
                SqlConsulta.operaciones(f, ctx, args)
                        + """
select vp.METODO,count(distinct vp.VENTA_ID) VENTAS,sum(vp.APLICADO) IMPORTE from VENTA_PAGO vp
join operaciones o on o.VENTA_ID=vp.VENTA_ID where o.ESTADO='PAGADO' and vp.APLICADO>0
"""
                        + (f.metodoPago() == null ? "" : " and vp.METODO=:metodo ")
                        + " group by vp.METODO order by IMPORTE desc,vp.METODO";
        return new MetodosPagoResponseDTO(
                ctx.moneda(),
                jdbc.query(
                        sql,
                        args,
                        (r, i) ->
                                new MedioPagoResponseDTO(
                                        MetodoPago.valueOf(r.getString("METODO")),
                                        r.getLong("VENTAS"),
                                        r.getBigDecimal("IMPORTE"))));
    }

    public StockBajoResponseDTO stock(StockFiltroRequestDTO f) {
        var args = new MapSqlParameterSource();
        StringBuilder sql =
                new StringBuilder(
                        """
select p.ID,p.NOMBRE,p.CATEGORIA_ID,c.NOMBRE CATEGORIA,p.STOCK_ACTUAL,p.STOCK_MINIMO,
       p.STOCK_MINIMO-p.STOCK_ACTUAL FALTANTE
from PRODUCTO p join CATEGORIA c on c.ID=p.CATEGORIA_ID
where p.ACTIVO=1 and c.ACTIVO=1 and p.CONTROLA_STOCK=1 and p.STOCK_ACTUAL<=p.STOCK_MINIMO
""");
        if (f.categoriaId() != null) {
            sql.append(" and p.CATEGORIA_ID=:categoria");
            args.addValue("categoria", f.categoriaId());
        }
        if (f.texto() != null && !f.texto().isBlank()) {
            sql.append(
                    " and (instr(upper(p.NOMBRE),upper(:texto))>0 or"
                        + " instr(upper(c.NOMBRE),upper(:texto))>0)");
            args.addValue("texto", f.texto().strip());
        }
        var orden = f.orden() == null ? OrdenStock.FALTANTE : f.orden();
        sql.append(" order by ")
                .append(
                        switch (orden) {
                            case FALTANTE -> "FALTANTE";
                            case NOMBRE -> "upper(p.NOMBRE)";
                            case STOCK -> "p.STOCK_ACTUAL";
                        });
        sql.append(" ")
                .append(
                        SqlConsulta.direccion(
                                f.direccion(),
                                orden == OrdenStock.FALTANTE ? Direccion.DESC : Direccion.ASC))
                .append(", p.ID");
        return new StockBajoResponseDTO(
                jdbc.query(
                        sql.toString(),
                        args,
                        (r, i) ->
                                new StockBajoItemResponseDTO(
                                        r.getLong("ID"),
                                        r.getString("NOMBRE"),
                                        r.getLong("CATEGORIA_ID"),
                                        r.getString("CATEGORIA"),
                                        r.getBigDecimal("STOCK_ACTUAL"),
                                        r.getBigDecimal("STOCK_MINIMO"),
                                        r.getBigDecimal("FALTANTE"))));
    }
}
