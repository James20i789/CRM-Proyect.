package com.jamesrios.crm.dto.response.pos;

import com.jamesrios.crm.entity.pos.*;

import java.time.Instant;
import java.util.List;

public record ComandaResponseDTO(
        long pedidoId,
        Long mesaId,
        Canal canal,
        EstadoServicio estadoServicio,
        Instant apertura,
        List<VentaDetalleResponseDTO> detalles) {}
