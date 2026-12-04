package com.jamesrios.crm.dto.response.consulta;

import java.math.BigDecimal;

public record StockBajoItemResponseDTO(
        long productoId,
        String nombre,
        long categoriaId,
        String categoriaNombre,
        BigDecimal stockActual,
        BigDecimal stockMinimo,
        BigDecimal faltante) {}
