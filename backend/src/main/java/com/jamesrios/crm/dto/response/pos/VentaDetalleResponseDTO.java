package com.jamesrios.crm.dto.response.pos;

import java.math.BigDecimal;
import java.util.List;

public record VentaDetalleResponseDTO(
        long id,
        Long productoId,
        Long comboId,
        String nombre,
        BigDecimal cantidad,
        BigDecimal precioUnitario,
        BigDecimal importe,
        String nota,
        List<ModificadorVentaResponseDTO> modificadores) {}
