package com.jamesrios.crm.dto.response.pos;

import com.jamesrios.crm.entity.pos.*;

import java.math.BigDecimal;
import java.time.Instant;

public record MovimientoCajaResponseDTO(
        long id,
        long cajaId,
        Long pagoId,
        Long origenId,
        String tipo,
        MetodoPago metodo,
        BigDecimal importe,
        String motivo,
        Instant fecha) {}
