package com.jamesrios.crm.service;

import com.jamesrios.crm.dto.response.HealthResponseDTO;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class HealthService {
    private final JdbcTemplate jdbc;

    public HealthService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public HealthResponseDTO verificar() {
        Integer resultado;
        try {
            resultado = jdbc.queryForObject("SELECT 1 FROM DUAL", Integer.class);
        } catch (DataAccessException ex) {
            throw new DataAccessResourceFailureException("La consulta de salud de Oracle falló", ex);
        }
        if (!Integer.valueOf(1).equals(resultado)) {
            throw new DataAccessResourceFailureException("Resultado inesperado en la consulta de salud");
        }
        return new HealthResponseDTO("UP", "ORACLE");
    }
}
