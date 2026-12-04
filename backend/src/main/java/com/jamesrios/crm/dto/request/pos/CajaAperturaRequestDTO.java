package com.jamesrios.crm.dto.request.pos;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record CajaAperturaRequestDTO(
        @NotNull @PositiveOrZero @Digits(integer = 8, fraction = 2) BigDecimal montoInicial) {}
