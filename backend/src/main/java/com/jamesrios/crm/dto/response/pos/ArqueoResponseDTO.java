package com.jamesrios.crm.dto.response.pos;

import java.math.BigDecimal;
import java.time.Instant;

public record ArqueoResponseDTO(
        long cajaId,
        BigDecimal esperado,
        BigDecimal contado,
        BigDecimal diferencia,
        Instant cierre) {}
