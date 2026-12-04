package com.jamesrios.crm.dto.request.pos;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;

public record VentaDetalleRequestDTO(
        @Positive Long productoId,
        @Positive Long comboId,
        @NotNull @Positive @Digits(integer = 9, fraction = 3) BigDecimal cantidad,
        List<@NotNull @Positive Long> modificadores,
        @Size(max = 250) String nota) {
    @JsonIgnore
    @AssertTrue(message = "Seleccione exactamente un producto o un combo")
    public boolean isItemValido() {
        return (productoId == null) != (comboId == null);
    }

    @JsonIgnore
    @AssertTrue(message = "Los modificadores de una línea deben ser distintos")
    public boolean isModificadoresValidos() {
        return modificadores == null || new HashSet<>(modificadores).size() == modificadores.size();
    }
}
