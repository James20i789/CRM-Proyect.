package com.jamesrios.crm.dto.request.pos;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record CajaCierreRequestDTO(
        @NotNull @PositiveOrZero @Digits(integer = 8, fraction = 2) BigDecimal contado,
        @NotNull @PositiveOrZero @Digits(integer = 12, fraction = 0) Long revisionLibro) {}
