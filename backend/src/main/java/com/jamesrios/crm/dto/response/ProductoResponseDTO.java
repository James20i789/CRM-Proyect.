package com.jamesrios.crm.dto.response;

import java.math.BigDecimal;

public record ProductoResponseDTO(long id, String nombre, long categoriaId, String categoriaNombre,
                                  BigDecimal precioFinal, boolean controlaStock, BigDecimal stockActual,
                                  BigDecimal stockMinimo, boolean stockBajo, boolean activo) {
}
