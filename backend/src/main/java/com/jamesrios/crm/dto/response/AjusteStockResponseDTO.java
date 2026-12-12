package com.jamesrios.crm.dto.response;

import com.jamesrios.crm.entity.TipoAjuste;
import java.math.BigDecimal;
import java.time.Instant;

public record AjusteStockResponseDTO(
        long id, long productoId, TipoAjuste tipo, BigDecimal cantidad,
        BigDecimal stockAnterior, BigDecimal stockPosterior, String motivo,
        String creadoPor, Instant fechaCreacion) {}
