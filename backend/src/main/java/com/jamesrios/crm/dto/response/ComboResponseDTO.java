package com.jamesrios.crm.dto.response;

import java.math.BigDecimal;
import java.util.List;

public record ComboResponseDTO(long id, String nombre, BigDecimal precioFinal,
                               List<ComboItemResponseDTO> items, boolean activo) {
}
