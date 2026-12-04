package com.jamesrios.crm.repository.consulta;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;

import java.math.BigDecimal;
import java.sql.Types;
import java.time.*;

public record ContextoConsulta(
        String moneda,
        ZoneId zona,
        LocalDate corte,
        int ventana,
        int riesgo,
        int inactivo,
        int frecuente,
        int comprasVip,
        BigDecimal gastoVip) {
    public LocalDateTime inicioUtc(LocalDate dia) {
        return LocalDateTime.ofInstant(dia.atStartOfDay(zona).toInstant(), ZoneOffset.UTC);
    }

    public MapSqlParameterSource parametros() {
        return new MapSqlParameterSource()
                .addValue("zona", zona.getId())
                .addValue("corte", corte, Types.DATE)
                .addValue("finCorte", inicioUtc(corte.plusDays(1)), Types.TIMESTAMP)
                .addValue(
                        "inicioVentana", inicioUtc(corte.minusDays(ventana - 1L)), Types.TIMESTAMP)
                .addValue("diasRiesgo", riesgo)
                .addValue("diasInactivo", inactivo)
                .addValue("minFrecuente", frecuente)
                .addValue("comprasVip", comprasVip)
                .addValue("gastoVip", gastoVip);
    }
}
