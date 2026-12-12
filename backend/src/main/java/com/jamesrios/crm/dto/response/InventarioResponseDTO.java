package com.jamesrios.crm.dto.response;

import com.jamesrios.crm.dto.response.consulta.PaginaResponseDTO;
import java.math.BigDecimal;

public record InventarioResponseDTO(
        long productoId, String nombre, boolean activo, boolean controlaStock,
        BigDecimal stockActual, BigDecimal reservado, BigDecimal disponible,
        PaginaResponseDTO<AjusteStockResponseDTO> ajustes) {}
