package com.jamesrios.crm.dto.request.pos;

import com.jamesrios.crm.entity.pos.*;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record VentaPagoRequestDTO(
        @NotNull MetodoPago metodo,
        @NotNull @Positive @Digits(integer = 8, fraction = 2) BigDecimal recibido) {}
