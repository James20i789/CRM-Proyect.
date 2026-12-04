package com.jamesrios.crm.dto.response.pos;

import com.jamesrios.crm.entity.pos.*;

import java.math.BigDecimal;

public record VentaPagoResponseDTO(
        long id, MetodoPago metodo, BigDecimal recibido, BigDecimal aplicado, BigDecimal vuelto) {}
