package com.jamesrios.crm.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;

public record DisponibilidadResponseDTO(List<ExistenciaDTO> productos) {
    public record ExistenciaDTO(
            long productoId,
            @Schema(nullable = true, description = "Stock físico menos reservas. Nulo si no se controla stock.")
            BigDecimal disponible) {}
}
