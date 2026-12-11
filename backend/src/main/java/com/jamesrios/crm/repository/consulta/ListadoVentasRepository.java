package com.jamesrios.crm.repository.consulta;

import com.jamesrios.crm.dto.request.consulta.*;
import com.jamesrios.crm.dto.request.consulta.OpcionesConsulta.*;
import com.jamesrios.crm.dto.response.pos.*;
import com.jamesrios.crm.entity.pos.*;

import org.springframework.jdbc.core.namedparam.*;
import org.springframework.stereotype.Repository;

import com.jamesrios.crm.dto.response.consulta.PaginaResponseDTO;
import java.math.BigDecimal;
import java.sql.*;
import java.time.*;
import java.util.*;

@Repository
public class ListadoVentasRepository {
    private final NamedParameterJdbcTemplate jdbc;

    public ListadoVentasRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public PaginaResponseDTO<VentaResponseDTO> listar(ContextoConsulta ctx, VentaFiltroRequestDTO filtro, PaginaRequestDTO pagina) {
        var args = ctx.parametros();
        String ctes = SqlConsulta.operaciones(filtro, ctx, args);
        long total = jdbc.queryForObject(ctes + "select count(*) from operaciones", args, Long.class);
        args.addValue("inicio", pagina.inicio()).addValue("tamano", pagina.tamano());
        var orden = filtro.orden() == null ? OrdenVenta.ID : filtro.orden();
        String columna =
                switch (orden) {
                    case ID -> "ID";
                    case FECHA -> "FECHA";
                    case TOTAL -> "IMPORTE_TOTAL";
                };
        String ordenSql = " order by " + columna + " " + SqlConsulta.direccion(filtro.direccion(), Direccion.DESC)
                + (orden == OrdenVenta.ID ? "" : ", ID desc");
        String seleccion =
                ctes
                        + """
, cabeceras as (
    select o.*, coalesce(o.BRUTO,(select nvl(sum(d.IMPORTE),0) from PEDIDO_DETALLE d where d.PEDIDO_ID=o.ID)) IMPORTE_BRUTO,
           coalesce(o.DESCUENTO,o.DESCUENTO_MANUAL+o.PUNTOS_CANJE*nvl(o.VALOR_PUNTO,0)) IMPORTE_DESCUENTO
    from operaciones o
), pagina_ventas as (select c.*, IMPORTE_BRUTO-IMPORTE_DESCUENTO IMPORTE_TOTAL from cabeceras c
"""
                        + ordenSql + " offset :inicio rows fetch next :tamano rows only) ";
        var lineas = detalles(seleccion, args);
        var medios = pagos(seleccion, args);
        var filas = jdbc.query(seleccion + "select * from pagina_ventas" + ordenSql,
                        args,
                        (r, i) -> {
                            long id = r.getLong("ID");
                            String estado = r.getString("ESTADO");
                            var pagado = r.getObject("VENTA_ID") != null;
                            var bruto = r.getBigDecimal("IMPORTE_BRUTO");
                            var descuento = r.getBigDecimal("IMPORTE_DESCUENTO");
                            var tasa = r.getBigDecimal("TASA_IMPUESTO");
                            var importes =
                                    pagado
                                            ? new ImportesVenta(
                                                    bruto,
                                                    descuento,
                                                    r.getBigDecimal("SUBTOTAL"),
                                                    r.getBigDecimal("IMPUESTO"),
                                                    r.getBigDecimal("TOTAL"))
                                            : ImportesVenta.calcular(tasa, descuento, bruto);
                            var pagos = medios.getOrDefault(id, List.of());
                            return new VentaResponseDTO(
                                    id,
                                    r.getLong("CAJA_ID"),
                                    r.getObject("CLIENTE_ID", Long.class),
                                    Canal.valueOf(r.getString("CANAL")),
                                    Modalidad.valueOf(r.getString("MODALIDAD")),
                                    r.getObject("MESA_ID", Long.class),
                                    r.getString("DIRECCION_ENTREGA"),
                                    estado,
                                    EstadoServicio.valueOf(r.getString("ESTADO_SERVICIO")),
                                    pagado || "ANULADO".equals(estado) ? estado : "PENDIENTE",
                                    instante(r, "FECHA_APERTURA"),
                                    instante(r, "FECHA_COBRO"),
                                    r.getString("TICKET"),
                                    r.getString("MONEDA"),
                                    tasa,
                                    bruto,
                                    descuento,
                                    importes.subtotal(),
                                    importes.impuesto(),
                                    importes.total(),
                                    pagos.stream()
                                            .map(VentaPagoResponseDTO::vuelto)
                                            .reduce(BigDecimal.ZERO, BigDecimal::add),
                                    r.getString("MOTIVO_ANULACION"),
                                    lineas.getOrDefault(id, List.of()),
                                    pagos);
                        });
        return PaginaResponseDTO.de(filas, pagina, total);
    }

    private Map<Long, List<VentaPagoResponseDTO>> pagos(String ctes, MapSqlParameterSource args) {
        var pagos = new HashMap<Long, List<VentaPagoResponseDTO>>();
        jdbc.query(
                ctes
                        + """
select o.ID PEDIDO_ID,p.ID,p.METODO,p.RECIBIDO,p.APLICADO,p.VUELTO from pagina_ventas o
join VENTA_PAGO p on p.VENTA_ID=o.VENTA_ID order by o.ID,p.ID
""",
                args,
                r -> {
                    pagos.computeIfAbsent(r.getLong("PEDIDO_ID"), k -> new ArrayList<>())
                            .add(
                                    new VentaPagoResponseDTO(
                                            r.getLong("ID"),
                                            MetodoPago.valueOf(r.getString("METODO")),
                                            r.getBigDecimal("RECIBIDO"),
                                            r.getBigDecimal("APLICADO"),
                                            r.getBigDecimal("VUELTO")));
                });
        return pagos;
    }

    private Map<Long, List<VentaDetalleResponseDTO>> detalles(
            String ctes, MapSqlParameterSource args) {
        String sql =
                ctes
                        + """
select o.ID PEDIDO_ID,d.ID,d.PRODUCTO_ID,d.COMBO_ID,d.NOMBRE_ITEM,d.CANTIDAD,d.PRECIO_UNITARIO,d.IMPORTE,d.NOTA,
       m.ID ORDEN_MOD,m.MODIFICADOR_ID,m.NOMBRE MODIFICADOR
from pagina_ventas o join PEDIDO_DETALLE d on d.PEDIDO_ID=o.ID left join PEDIDO_DET_MOD m on m.DETALLE_ID=d.ID
where o.VENTA_ID is null
union all
select o.ID,d.PEDIDO_DETALLE_ID,d.PRODUCTO_ID,d.COMBO_ID,d.NOMBRE_ITEM,d.CANTIDAD,d.PRECIO_UNITARIO,d.IMPORTE,d.NOTA,
       m.ID,m.MODIFICADOR_ID,m.NOMBRE
from pagina_ventas o join VENTA_DETALLE d on d.VENTA_ID=o.VENTA_ID left join VENTA_DET_MOD m on m.DETALLE_ID=d.ID
order by 1,2,10
""";
        var porPedido = new HashMap<Long, List<VentaDetalleResponseDTO>>();
        jdbc.query(
                sql,
                args,
                r -> {
                    var filas =
                            porPedido.computeIfAbsent(
                                    r.getLong("PEDIDO_ID"), k -> new ArrayList<>());
                    long id = r.getLong("ID");
                    if (filas.isEmpty() || filas.getLast().id() != id) {
                        filas.add(
                                new VentaDetalleResponseDTO(
                                        id,
                                        r.getObject("PRODUCTO_ID", Long.class),
                                        r.getObject("COMBO_ID", Long.class),
                                        r.getString("NOMBRE_ITEM"),
                                        r.getBigDecimal("CANTIDAD"),
                                        r.getBigDecimal("PRECIO_UNITARIO"),
                                        r.getBigDecimal("IMPORTE"),
                                        r.getString("NOTA"),
                                        new ArrayList<>()));
                    }
                    Long mod = r.getObject("MODIFICADOR_ID", Long.class);
                    if (mod != null)
                        filas.getLast()
                                .modificadores()
                                .add(
                                        new ModificadorVentaResponseDTO(
                                                mod, r.getString("MODIFICADOR")));
                });
        return porPedido;
    }

    private static Instant instante(ResultSet fila, String columna) throws SQLException {
        var fecha = fila.getObject(columna, LocalDateTime.class);
        return fecha == null ? null : fecha.toInstant(ZoneOffset.UTC);
    }
}
