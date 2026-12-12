package com.jamesrios.crm.repository.pos;

import com.jamesrios.crm.dto.response.pos.*;
import com.jamesrios.crm.entity.pos.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

@Repository
public class CajaLibroRepository {
    private final JdbcTemplate jdbc;
    private final InsertOracle identidad;

    public CajaLibroRepository(JdbcTemplate jdbc, InsertOracle identidad) {
        this.jdbc = jdbc;
        this.identidad = identidad;
    }

    public record ResumenLibro(long revision, BigDecimal netoEfectivo) {}

    // Cada asiento se añade al libro. Una reversión agrega otra fila, incluso si el neto vuelve a cero.
    public ResumenLibro resumen(long caja) {
        return jdbc.queryForObject(
                """
                select count(*) as REVISION,
                       nvl(sum(case when METODO <> 'EFECTIVO' then 0
                                    when TIPO in ('EGRESO','REVERSO') then -IMPORTE
                                    else IMPORTE end), 0) as NETO
                from MOV_CAJA where CAJA_ID=?
                """,
                (fila, indice) -> new ResumenLibro(fila.getLong("REVISION"), fila.getBigDecimal("NETO")),
                caja);
    }

    public boolean tienePendientes(long caja) {
        return jdbc.queryForObject(
                        """
                        select count(*) from PEDIDO p where p.CAJA_ID=? and p.ESTADO_SERVICIO<>'ANULADO'
                        and not exists (select 1 from VENTA v where v.PEDIDO_ID=p.ID)
                        """,
                        Long.class,
                        caja)
                > 0;
    }

    public MovimientoCajaResponseDTO manual(
            long caja, TipoManual tipo, BigDecimal importe, String motivo) {
        long id =
                identidad.insertar(
                        """
                        insert into MOV_CAJA (CAJA_ID, TIPO, METODO, IMPORTE, MOTIVO, FECHA)
                        values (?, ?, 'EFECTIVO', ?, ?, sys_extract_utc(systimestamp))
                        """,
                        caja,
                        tipo.name(),
                        importe,
                        motivo);
        return jdbc.queryForObject("select * from MOV_CAJA where ID=?", this::movimiento, id);
    }

    private MovimientoCajaResponseDTO movimiento(ResultSet r, int fila) throws SQLException {
        return new MovimientoCajaResponseDTO(
                r.getLong("ID"),
                r.getLong("CAJA_ID"),
                r.getObject("PAGO_ID", Long.class),
                r.getObject("ORIGEN_ID", Long.class),
                r.getString("TIPO"),
                MetodoPago.valueOf(r.getString("METODO")),
                r.getBigDecimal("IMPORTE"),
                r.getString("MOTIVO"),
                r.getObject("FECHA", LocalDateTime.class).toInstant(ZoneOffset.UTC));
    }

    public List<MovimientoCajaResponseDTO> movimientos(long caja) {
        return jdbc.query(
                "select * from MOV_CAJA where CAJA_ID=? order by ID", this::movimiento, caja);
    }

    public void pago(Venta venta, MetodoPago metodo, BigDecimal recibido, BigDecimal aplicado) {
        long pago =
                identidad.insertar(
                        """
                        insert into VENTA_PAGO (VENTA_ID, METODO, RECIBIDO, APLICADO, VUELTO) values (?, ?, ?, ?, ?)
                        """,
                        venta.getId(),
                        metodo.name(),
                        recibido,
                        aplicado,
                        recibido.subtract(aplicado));
        if (aplicado.signum() > 0) {
            jdbc.update(
                    """
                    insert into MOV_CAJA (CAJA_ID, PAGO_ID, TIPO, METODO, IMPORTE, FECHA)
                    values (?, ?, 'COBRO', ?, ?, sys_extract_utc(systimestamp))
                    """,
                    venta.getCajaId(),
                    pago,
                    metodo.name(),
                    aplicado);
        }
    }

    public List<VentaPagoResponseDTO> pagos(long venta) {
        return jdbc.query(
                """
                select ID, METODO, RECIBIDO, APLICADO, VUELTO from VENTA_PAGO where VENTA_ID=? order by ID
                """,
                (r, i) ->
                        new VentaPagoResponseDTO(
                                r.getLong(1),
                                MetodoPago.valueOf(r.getString(2)),
                                r.getBigDecimal(3),
                                r.getBigDecimal(4),
                                r.getBigDecimal(5)),
                venta);
    }

    public void revertir(long venta, String motivo) {
        jdbc.update(
                """
                insert into MOV_CAJA (CAJA_ID, ORIGEN_ID, TIPO, METODO, IMPORTE, MOTIVO, FECHA)
                select m.CAJA_ID, m.ID, 'REVERSO', m.METODO, m.IMPORTE, ?, sys_extract_utc(systimestamp)
                from MOV_CAJA m join VENTA_PAGO p on p.ID=m.PAGO_ID where p.VENTA_ID=?
                """,
                motivo,
                venta);
    }

    public List<MesaResponseDTO> mesas() {
        return jdbc.query(
                "select ID,NOMBRE from MESA where ACTIVO=1 order by ID",
                (r, i) -> new MesaResponseDTO(r.getLong(1), r.getString(2)));
    }

    public boolean bloquearMesa(long id) {
        return !jdbc.queryForList(
                        "select ID from MESA where ID=? and ACTIVO=1 for update", Long.class, id)
                .isEmpty();
    }
}
