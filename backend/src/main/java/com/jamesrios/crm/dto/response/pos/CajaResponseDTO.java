package com.jamesrios.crm.dto.response.pos;

import java.math.BigDecimal;
import java.time.Instant;

public record CajaResponseDTO(
        long id,
        String estado,
        String moneda,
        Instant apertura,
        Instant cierre,
        BigDecimal montoInicial,
        BigDecimal esperado,
        BigDecimal contado,
        BigDecimal diferencia,
        Long revisionLibro) {}
