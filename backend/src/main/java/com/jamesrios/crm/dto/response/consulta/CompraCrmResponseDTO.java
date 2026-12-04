package com.jamesrios.crm.dto.response.consulta;

import java.math.BigDecimal;
import java.time.Instant;

public record CompraCrmResponseDTO(
        long pedidoId, String ticket, Instant fechaCobro, String canal, BigDecimal total) {}
