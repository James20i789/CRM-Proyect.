package com.jamesrios.crm.dto.request;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record ComboItemRequestDTO(
        @NotNull @Positive Long productoId,
        @NotNull @Positive @Digits(integer = 9, fraction = 3) BigDecimal cantidad) {
}
