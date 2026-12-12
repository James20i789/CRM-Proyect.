package com.jamesrios.crm.dto.response.pos;

public record ConfirmacionMovimientoResponseDTO(
        boolean registrado, MovimientoCajaResponseDTO movimiento) {}
