package com.jamesrios.crm.repository.consulta;

import com.jamesrios.crm.dto.request.consulta.*;
import com.jamesrios.crm.dto.request.consulta.OpcionesConsulta.Direccion;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;

import java.sql.Types;

final class SqlConsulta {
    private SqlConsulta() {}

    // La vigencia histórica se determina con ambos instantes del comprobante.
    static final String VIGENTES =
            """
vigentes as (
    select v.* from VENTA v where v.CLIENTE_ID is not null and v.FECHA_COBRO < :finCorte
    and (v.FECHA_ANULACION is null or v.FECHA_ANULACION >= :finCorte)
)
""";
    static final String RFM =
            VIGENTES
                    + """
, compras_crm as (
    select CLIENTE_ID, count(*) COMPRAS, sum(TOTAL) GASTO,
           min(FECHA_COBRO) PRIMERA, max(FECHA_COBRO) ULTIMA,
           count(case when FECHA_COBRO >= :inicioVentana then 1 end) COMPRAS_VENTANA,
           sum(case when FECHA_COBRO >= :inicioVentana then TOTAL else 0 end) GASTO_VENTANA
    from vigentes group by CLIENTE_ID
), clientes_base as (
    select c.ID,c.NOMBRE,c.TELEFONO,c.DOCUMENTO,c.CUMPLEANOS,c.ACTIVO,
           nvl(h.COMPRAS,0) COMPRAS,nvl(h.GASTO,0) GASTO,h.PRIMERA,h.ULTIMA,
           nvl(h.COMPRAS_VENTANA,0) COMPRAS_VENTANA,nvl(h.GASTO_VENTANA,0) GASTO_VENTANA,
           cast(:corte as date) - trunc(cast(from_tz(h.ULTIMA,'UTC') at time zone (:zona) as timestamp)) RECENCIA
    from CLIENTE c left join compras_crm h on h.CLIENTE_ID=c.ID
), rfm as (
    select b.*, case when COMPRAS=0 then 'NUEVO'
          when RECENCIA >= :diasInactivo then 'INACTIVO'
          when RECENCIA >= :diasRiesgo then 'EN_RIESGO'
          when COMPRAS_VENTANA >= :comprasVip and GASTO_VENTANA >= :gastoVip then 'VIP'
          when COMPRAS_VENTANA >= :minFrecuente then 'FRECUENTE'
          else 'NUEVO' end SEGMENTO
    from clientes_base b
)
""";

    static String direccion(Direccion direccion, Direccion defecto) {
        return (direccion == null ? defecto : direccion).name();
    }

    static String filtroCrm(CrmFiltroRequestDTO f, MapSqlParameterSource args) {
        StringBuilder sql = new StringBuilder(" where r.ACTIVO=1");
        if (f.segmento() != null) {
            sql.append(" and r.SEGMENTO=:segmento");
            args.addValue("segmento", f.segmento().name());
        }
        if (f.texto() != null && !f.texto().isBlank()) {
            sql.append(
                    " and (instr(upper(r.NOMBRE),upper(:texto))>0 or instr(r.TELEFONO,:texto)>0 or"
                        + " instr(upper(r.DOCUMENTO),upper(:texto))>0)");
            args.addValue("texto", f.texto().strip());
        }
        return sql.toString();
    }

    static String ordenCrm(CrmFiltroRequestDTO f) {
        String columna =
                f.orden() == null
                        ? "upper(r.NOMBRE)"
                        : switch (f.orden()) {
                            case NOMBRE -> "upper(r.NOMBRE)";
                            case RECENCIA -> "r.RECENCIA";
                            case FRECUENCIA -> "r.COMPRAS_VENTANA";
                            case GASTO -> "r.GASTO_VENTANA";
                        };
        return " order by "
                + columna
                + " "
                + direccion(f.direccion(), Direccion.ASC)
                + " nulls last, r.ID";
    }

    // Una sola fila por pedido, incluso cuando tiene varios pagos del mismo medio.
    static String operaciones(CriteriosVentas f, ContextoConsulta ctx, MapSqlParameterSource args) {
        StringBuilder sql = new StringBuilder("with ");
        if (f.segmento() != null) {
            sql.append(RFM).append(", ");
        }
        sql.append(
                """
operaciones as (
  select p.ID,p.CAJA_ID,p.CLIENTE_ID,p.CANAL,p.MODALIDAD,p.MESA_ID,p.DIRECCION_ENTREGA,
         p.ESTADO_SERVICIO,p.FECHA_APERTURA,p.MONEDA,p.TASA_IMPUESTO,p.DESCUENTO_MANUAL,
         p.PUNTOS_CANJE,p.VALOR_PUNTO,p.MOTIVO_ANULACION,v.ID VENTA_ID,v.FECHA_COBRO,v.TICKET,
         coalesce(v.ESTADO,p.ESTADO_SERVICIO) ESTADO, coalesce(v.FECHA_COBRO,p.FECHA_APERTURA) FECHA,
         v.BRUTO,v.DESCUENTO,v.SUBTOTAL,v.IMPUESTO,v.TOTAL
  from PEDIDO p left join VENTA v on v.PEDIDO_ID=p.ID
""");
        if (f.segmento() != null) {
            sql.append(" join rfm r on r.ID=p.CLIENTE_ID ");
        }
        if (f.texto() != null && !f.texto().isBlank()) {
            sql.append(" left join CLIENTE c on c.ID=p.CLIENTE_ID ");
        }
        sql.append(" where 1=1 ");
        if (f.desde() != null) {
            sql.append(" and coalesce(v.FECHA_COBRO,p.FECHA_APERTURA)>=:desde");
            args.addValue("desde", ctx.inicioUtc(f.desde()), Types.TIMESTAMP);
        }
        if (f.hasta() != null) {
            sql.append(" and coalesce(v.FECHA_COBRO,p.FECHA_APERTURA)<:hasta");
            args.addValue("hasta", ctx.inicioUtc(f.hasta()), Types.TIMESTAMP);
        }
        if (f.rubro() != null) {
            sql.append(" and p.RUBRO=:rubro");
            args.addValue("rubro", f.rubro().name());
        }
        if (f.canal() != null) {
            sql.append(" and p.CANAL=:canal");
            args.addValue("canal", f.canal().name());
        }
        if (f.estado() != null) {
            sql.append(" and coalesce(v.ESTADO,p.ESTADO_SERVICIO)=:estado");
            args.addValue("estado", f.estado().name());
        }
        if (f.segmento() != null) {
            sql.append(" and r.SEGMENTO=:segmento");
            args.addValue("segmento", f.segmento().name());
        }
        if (f.metodoPago() != null) {
            sql.append(
                    " and exists (select 1 from VENTA_PAGO vp where vp.VENTA_ID=v.ID and"
                        + " vp.METODO=:metodo and vp.APLICADO>0)");
            args.addValue("metodo", f.metodoPago().name());
        }
        if (f.texto() != null && !f.texto().isBlank()) {
            sql.append(
                    """
 and (instr(upper(v.TICKET),upper(:texto))>0 or instr(upper(c.NOMBRE),upper(:texto))>0
   or instr(upper(c.DOCUMENTO),upper(:texto))>0 or instr(c.TELEFONO,:texto)>0 or to_char(p.ID)=:texto)
""");
            args.addValue("texto", f.texto().strip());
        }
        return sql.append(")\n").toString();
    }
}
