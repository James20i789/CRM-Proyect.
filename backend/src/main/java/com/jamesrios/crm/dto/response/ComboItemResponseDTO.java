package com.jamesrios.crm.dto.response;

import java.math.BigDecimal;

public record ComboItemResponseDTO(long productoId, String productoNombre, BigDecimal cantidad) {
}
