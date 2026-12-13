package com.jamesrios.crm.dto.request.pos;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;

@Schema(description = "Valores que vio el operador. El servidor calcula los importes con datos de Oracle.")
public record CondicionesVentaRequestDTO(
        @NotNull @Pattern(regexp = "[A-Z]{3}") String moneda,
        @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2)
        BigDecimal tasaImpuesto,
        @NotNull @PositiveOrZero @Digits(integer = 8, fraction = 2) BigDecimal total,
        @NotNull Boolean usaPuntos,
        @Positive @Digits(integer = 8, fraction = 2) BigDecimal gastoPorPunto,
        @Positive @Digits(integer = 8, fraction = 2) BigDecimal valorPunto) {

    @JsonIgnore
    @AssertTrue(message = "Indique ambas equivalencias si el programa de puntos está activo")
    public boolean isPuntosValidos() {
        return !Boolean.TRUE.equals(usaPuntos) || (gastoPorPunto != null && valorPunto != null);
    }
}
