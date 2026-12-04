package com.jamesrios.crm.dto.request;

import jakarta.validation.constraints.*;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.util.List;

public record ComboRequestDTO(
        @NotBlank @Size(max = 120) String nombre,
        @NotNull @PositiveOrZero @Digits(integer = 8, fraction = 2) BigDecimal precioFinal,
        @NotEmpty List<@NotNull @Valid ComboItemRequestDTO> items) {
}
