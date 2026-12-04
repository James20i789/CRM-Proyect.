package com.jamesrios.crm.repository.pos;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Component;

import java.sql.PreparedStatement;

@Component
public class InsertOracle {
    private final JdbcTemplate jdbc;

    public InsertOracle(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public long insertar(String sql, Object... valores) {
        var clave = new GeneratedKeyHolder();
        jdbc.update(
                conexion -> {
                    PreparedStatement sentencia =
                            conexion.prepareStatement(sql, new String[] {"ID"});
                    for (int i = 0; i < valores.length; i++) {
                        sentencia.setObject(i + 1, valores[i]);
                    }
                    return sentencia;
                },
                clave);
        Number id = clave.getKey();
        if (id == null) {
            throw new IllegalStateException(
                    "Oracle no devolvió la identidad de la fila insertada.");
        }
        return id.longValue();
    }
}
