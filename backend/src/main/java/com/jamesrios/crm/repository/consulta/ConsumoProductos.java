package com.jamesrios.crm.repository.consulta;

import com.jamesrios.crm.dto.response.consulta.ConsumoResponseDTO;

import org.springframework.jdbc.core.namedparam.*;

import java.util.List;

// La CTE ventas_consulta entrega un ID único por comprobante seleccionado.
final class ConsumoProductos {
    private ConsumoProductos() {}

    static List<ConsumoResponseDTO> obtener(
            NamedParameterJdbcTemplate jdbc, String ctes, MapSqlParameterSource args) {
        return jdbc.query(
                ctes
                        + """
select p.ID, p.NOMBRE, sum(c.CANTIDAD) UNIDADES, count(distinct d.VENTA_ID) TICKETS
from ventas_consulta v join VENTA_DETALLE d on d.VENTA_ID=v.ID
join VENTA_COMPONENTE c on c.DETALLE_ID=d.ID join PRODUCTO p on p.ID=c.PRODUCTO_ID
group by p.ID, p.NOMBRE order by UNIDADES desc, p.ID asc
""",
                args,
                (r, i) ->
                        new ConsumoResponseDTO(
                                r.getLong("ID"),
                                r.getString("NOMBRE"),
                                r.getBigDecimal("UNIDADES"),
                                r.getLong("TICKETS")));
    }
}
