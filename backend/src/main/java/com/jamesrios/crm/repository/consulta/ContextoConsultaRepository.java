package com.jamesrios.crm.repository.consulta;

import com.jamesrios.crm.exception.ConfiguracionAusenteException;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.ZoneId;

@Repository
public class ContextoConsultaRepository {
    private final JdbcTemplate jdbc;

    public ContextoConsultaRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public ContextoConsulta obtener(LocalDate corte) {
        return jdbc
                .query(
                        """
select n.MONEDA,n.ZONA_HORARIA,r.VENTANA_DIAS,r.DIAS_RIESGO,r.DIAS_INACTIVO,
       r.MIN_FRECUENTE,r.MIN_COMPRAS_VIP,r.MIN_GASTO_VIP
from NEGOCIO_CONFIG n join REGLA_CRM r on r.NEGOCIO_ID=n.ID where n.ID=1
""",
                        (r, i) -> {
                            var zona = ZoneId.of(r.getString(2));
                            return new ContextoConsulta(
                                    r.getString(1),
                                    zona,
                                    corte == null ? LocalDate.now(zona) : corte,
                                    r.getInt(3),
                                    r.getInt(4),
                                    r.getInt(5),
                                    r.getInt(6),
                                    r.getInt(7),
                                    r.getBigDecimal(8));
                        })
                .stream()
                .findFirst()
                .orElseThrow(ConfiguracionAusenteException::new);
    }
}
