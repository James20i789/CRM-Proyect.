package com.jamesrios.crm.dto.response.consulta;

import java.math.BigDecimal;

public record ConsumoResponseDTO(
        long productoId, String nombre, BigDecimal unidades, long tickets) {}
