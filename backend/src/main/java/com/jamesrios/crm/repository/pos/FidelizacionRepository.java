package com.jamesrios.crm.repository.pos;

import com.jamesrios.crm.entity.pos.Venta;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class FidelizacionRepository {
    private final JdbcTemplate jdbc;

    public FidelizacionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public long saldo(long cliente) {
        return jdbc.queryForObject(
                "select nvl(max(SALDO_PUNTOS),0) from CLIENTE_METRICA where CLIENTE_ID=?",
                Long.class,
                cliente);
    }

    public void registrar(Venta v, long ganados, long canje) {
        if (v.getClienteId() == null) {
            return;
        }
        if (ganados > 0) {
            movimiento(v, "ACUMULACION", ganados);
        }
        if (canje > 0) {
            movimiento(v, "CANJE", -canje);
        }
        jdbc.update(
                """
                merge into CLIENTE_METRICA m using
                (select CLIENTE_ID,TOTAL,FECHA_COBRO from VENTA where ID=?) v on (m.CLIENTE_ID=v.CLIENTE_ID)
                when matched then update set m.NUM_COMPRAS=m.NUM_COMPRAS+1,
                    m.TOTAL_GASTADO=m.TOTAL_GASTADO+v.TOTAL, m.ULTIMA_COMPRA=greatest(nvl(m.ULTIMA_COMPRA,v.FECHA_COBRO),v.FECHA_COBRO),
                    m.SALDO_PUNTOS=m.SALDO_PUNTOS+?
                when not matched then insert (CLIENTE_ID, NUM_COMPRAS, TOTAL_GASTADO, ULTIMA_COMPRA, SALDO_PUNTOS)
                    values (v.CLIENTE_ID, 1, v.TOTAL, v.FECHA_COBRO, ?)
                """,
                v.getId(),
                ganados - canje,
                ganados - canje);
    }

    private void movimiento(Venta v, String tipo, long puntos) {
        jdbc.update(
                """
                insert into MOV_PUNTOS (CLIENTE_ID,VENTA_ID,TIPO,PUNTOS,FECHA)
                values (?,?,?,?,sys_extract_utc(systimestamp))
                """,
                v.getClienteId(),
                v.getId(),
                tipo,
                puntos);
    }

    public void revertir(Venta v) {
        if (v.getClienteId() == null) {
            return;
        }
        long neto =
                jdbc.queryForObject(
                        "select nvl(sum(PUNTOS),0) from MOV_PUNTOS where VENTA_ID=?",
                        Long.class,
                        v.getId());
        jdbc.update(
                """
                insert into MOV_PUNTOS (CLIENTE_ID,VENTA_ID,ORIGEN_ID,TIPO,PUNTOS,FECHA)
                select CLIENTE_ID,VENTA_ID,ID,'REVERSO',-PUNTOS,sys_extract_utc(systimestamp)
                from MOV_PUNTOS where VENTA_ID=? and ORIGEN_ID is null
                """,
                v.getId());
        jdbc.update(
                """
                update CLIENTE_METRICA set NUM_COMPRAS=NUM_COMPRAS-1,TOTAL_GASTADO=TOTAL_GASTADO-?,
                SALDO_PUNTOS=SALDO_PUNTOS-?, ULTIMA_COMPRA=(select max(FECHA_COBRO) from VENTA
                where CLIENTE_ID=? and ESTADO='PAGADO') where CLIENTE_ID=?
                """,
                v.getTotal(),
                neto,
                v.getClienteId(),
                v.getClienteId());
    }
}
