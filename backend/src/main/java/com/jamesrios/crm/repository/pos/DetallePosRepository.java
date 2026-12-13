package com.jamesrios.crm.repository.pos;

import com.jamesrios.crm.dto.response.DisponibilidadResponseDTO.ExistenciaDTO;
import com.jamesrios.crm.dto.response.pos.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.*;

@Repository
public class DetallePosRepository {
    private final JdbcTemplate jdbc;
    private final InsertOracle identidad;

    public DetallePosRepository(JdbcTemplate jdbc, InsertOracle identidad) {
        this.jdbc = jdbc;
        this.identidad = identidad;
    }

    public long linea(
            long pedido,
            Long producto,
            Long combo,
            String nombre,
            BigDecimal cantidad,
            BigDecimal precio,
            BigDecimal importe,
            String nota) {
        return identidad.insertar(
                """
                insert into PEDIDO_DETALLE (PEDIDO_ID, PRODUCTO_ID, COMBO_ID, NOMBRE_ITEM, CANTIDAD,
                    PRECIO_UNITARIO, IMPORTE, NOTA) values (?, ?, ?, ?, ?, ?, ?, ?)
                """,
                pedido,
                producto,
                combo,
                nombre,
                cantidad,
                precio,
                importe,
                nota);
    }

    public void modificador(long detalle, long id, String nombre) {
        jdbc.update(
                "insert into PEDIDO_DET_MOD (DETALLE_ID, MODIFICADOR_ID, NOMBRE) values (?, ?, ?)",
                detalle,
                id,
                nombre);
    }

    public void componente(long detalle, long producto, BigDecimal cantidad, BigDecimal reserva) {
        jdbc.update(
                """
                insert into PEDIDO_COMPONENTE (DETALLE_ID, PRODUCTO_ID, CANTIDAD, CANT_RESERVADA)
                values (?, ?, ?, ?)
                """,
                detalle,
                producto,
                cantidad,
                reserva);
    }

    public List<ExistenciaDTO> disponibilidad() {
        return jdbc.query(
                """
                select p.ID, case when p.CONTROLA_STOCK = 1
                            then p.STOCK_ACTUAL - nvl(r.RESERVADO, 0) end as DISPONIBLE
                from PRODUCTO p
                left join (
                    select PRODUCTO_ID, sum(CANT_RESERVADA) as RESERVADO
                    from PEDIDO_COMPONENTE
                    where CANT_RESERVADA > 0
                    group by PRODUCTO_ID
                ) r on r.PRODUCTO_ID = p.ID
                where p.ACTIVO = 1
                order by p.ID
                """,
                (rs, i) -> new ExistenciaDTO(rs.getLong("ID"), rs.getBigDecimal("DISPONIBLE")));
    }

    public BigDecimal reservado(long producto) {
        return jdbc.queryForObject(
                "select nvl(sum(CANT_RESERVADA),0) from PEDIDO_COMPONENTE where PRODUCTO_ID=?",
                BigDecimal.class,
                producto);
    }

    public record Unidades(long productoId, BigDecimal cantidad) {}

    public List<Unidades> reservas(long pedido) {
        return jdbc.query(
                """
                select c.PRODUCTO_ID, sum(c.CANT_RESERVADA) from PEDIDO_COMPONENTE c
                join PEDIDO_DETALLE d on d.ID=c.DETALLE_ID where d.PEDIDO_ID=? and c.CANT_RESERVADA>0
                group by c.PRODUCTO_ID order by c.PRODUCTO_ID
                """,
                (rs, i) -> new Unidades(rs.getLong(1), rs.getBigDecimal(2)),
                pedido);
    }

    public List<Unidades> descontadas(long venta) {
        return jdbc.query(
                """
                select c.PRODUCTO_ID, sum(c.CANT_DESCONTADA) from VENTA_COMPONENTE c
                join VENTA_DETALLE d on d.ID=c.DETALLE_ID where d.VENTA_ID=? and c.CANT_DESCONTADA>0
                group by c.PRODUCTO_ID order by c.PRODUCTO_ID
                """,
                (rs, i) -> new Unidades(rs.getLong(1), rs.getBigDecimal(2)),
                venta);
    }

    public void liberar(long pedido) {
        jdbc.update(
                """
                update PEDIDO_COMPONENTE set CANT_RESERVADA=0 where CANT_RESERVADA>0 and DETALLE_ID
                in (select ID from PEDIDO_DETALLE where PEDIDO_ID=?)
                """,
                pedido);
    }

    public BigDecimal bruto(long pedido) {
        return jdbc.queryForObject(
                "select nvl(sum(IMPORTE),0) from PEDIDO_DETALLE where PEDIDO_ID=?",
                BigDecimal.class,
                pedido);
    }

    public void congelarVenta(long pedido, long venta) {
        jdbc.update(
                """
                insert into VENTA_DETALLE (VENTA_ID, PEDIDO_DETALLE_ID, PRODUCTO_ID, COMBO_ID, NOMBRE_ITEM,
                    CANTIDAD, PRECIO_UNITARIO, IMPORTE, NOTA)
                select ?, ID, PRODUCTO_ID, COMBO_ID, NOMBRE_ITEM, CANTIDAD, PRECIO_UNITARIO, IMPORTE, NOTA
                from PEDIDO_DETALLE where PEDIDO_ID=?
                """,
                venta,
                pedido);
        jdbc.update(
                """
                insert into VENTA_DET_MOD (DETALLE_ID, MODIFICADOR_ID, NOMBRE)
                select v.ID, m.MODIFICADOR_ID, m.NOMBRE from VENTA_DETALLE v
                join PEDIDO_DET_MOD m on m.DETALLE_ID=v.PEDIDO_DETALLE_ID where v.VENTA_ID=?
                """,
                venta);
        jdbc.update(
                """
                insert into VENTA_COMPONENTE (DETALLE_ID, PRODUCTO_ID, CANTIDAD, CANT_DESCONTADA)
                select v.ID, c.PRODUCTO_ID, c.CANTIDAD, c.CANT_RESERVADA from VENTA_DETALLE v
                join PEDIDO_COMPONENTE c on c.DETALLE_ID=v.PEDIDO_DETALLE_ID where v.VENTA_ID=?
                """,
                venta);
    }

    public List<VentaDetalleResponseDTO> detalles(long pedido) {
        return leerDetalles(pedido, false);
    }

    public List<VentaDetalleResponseDTO> detallesFacturados(long venta) {
        return leerDetalles(venta, true);
    }

    private List<VentaDetalleResponseDTO> leerDetalles(long cabecera, boolean facturado) {
        String origen = facturado ? "VENTA" : "PEDIDO";
        String idPublico = facturado ? "d.PEDIDO_DETALLE_ID" : "d.ID";
        Map<Long, List<ModificadorVentaResponseDTO>> mods = new HashMap<>();
        jdbc.query(
                """
                select m.DETALLE_ID, m.MODIFICADOR_ID, m.NOMBRE from %1$s_DET_MOD m
                join %1$s_DETALLE d on d.ID=m.DETALLE_ID where d.%1$s_ID=? order by m.ID
                """
                        .formatted(origen),
                rs -> {
                    mods.computeIfAbsent(rs.getLong(1), k -> new ArrayList<>())
                            .add(new ModificadorVentaResponseDTO(rs.getLong(2), rs.getString(3)));
                },
                cabecera);
        return jdbc.query(
                """
                select %2$s AS ID_PUBLICO, d.PRODUCTO_ID, d.COMBO_ID, d.NOMBRE_ITEM, d.CANTIDAD,
                       d.PRECIO_UNITARIO, d.IMPORTE, d.NOTA, d.ID
                from %1$s_DETALLE d where d.%1$s_ID=? order by ID_PUBLICO
                """
                        .formatted(origen, idPublico),
                (r, i) ->
                        new VentaDetalleResponseDTO(
                                r.getLong(1),
                                r.getObject(2, Long.class),
                                r.getObject(3, Long.class),
                                r.getString(4),
                                r.getBigDecimal(5),
                                r.getBigDecimal(6),
                                r.getBigDecimal(7),
                                r.getString(8),
                                mods.getOrDefault(r.getLong(9), List.of())),
                cabecera);
    }
}
