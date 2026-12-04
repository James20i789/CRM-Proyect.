package com.jamesrios.crm.dto.request;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record ProductoRequestDTO(
        @NotBlank @Size(max = 120) String nombre,
        @NotNull @Positive Long categoriaId,
        @NotNull @PositiveOrZero @Digits(integer = 8, fraction = 2) BigDecimal precioFinal,
        @NotNull Boolean controlaStock,
        @NotNull @PositiveOrZero @Digits(integer = 9, fraction = 3) BigDecimal stockActual,
        @NotNull @PositiveOrZero @Digits(integer = 9, fraction = 3) BigDecimal stockMinimo) {
}
