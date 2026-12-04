package com.jamesrios.crm.dto.request.pos;

import com.jamesrios.crm.entity.pos.*;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record VentaCabeceraRequestDTO(
        @Positive Long cajaId,
        @Positive Long clienteId,
        @NotNull Canal canal,
        @NotNull Modalidad modalidad,
        @Positive Long mesaId,
        @Size(max = 250) String direccionEntrega,
        @PositiveOrZero @Digits(integer = 8, fraction = 2) BigDecimal descuento,
        @PositiveOrZero @Max(999999999999L) Long puntosCanje) {}
