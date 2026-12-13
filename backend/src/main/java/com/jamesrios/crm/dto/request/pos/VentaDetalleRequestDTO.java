package com.jamesrios.crm.dto.request.pos;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;

public record VentaDetalleRequestDTO(
        @Positive Long productoId,
        @Positive Long comboId,
        @NotNull @Positive @Digits(integer = 9, fraction = 3) BigDecimal cantidad,
        List<@NotNull @Positive Long> modificadores,
        @Size(max = 250) String nota,
        @Valid @JsonInclude(JsonInclude.Include.NON_NULL) ReferenciaArticuloRequestDTO referencia) {
    @JsonIgnore
    @AssertTrue(message = "Seleccione exactamente un producto o un combo")
    public boolean isItemValido() {
        return (productoId == null) != (comboId == null);
    }

    @JsonIgnore
    @AssertTrue(message = "Solo los combos requieren una receta de referencia")
    public boolean isRecetaValida() {
        return referencia == null || referencia.receta() == null
                || (comboId == null) == referencia.receta().isEmpty();
    }

    @JsonIgnore
    @AssertTrue(message = "Los modificadores de una línea deben ser distintos")
    public boolean isModificadoresValidos() {
        return modificadores == null || new HashSet<>(modificadores).size() == modificadores.size();
    }

    @JsonIgnore
    @AssertTrue(message = "La referencia debe incluir una vez cada modificador seleccionado")
    public boolean isReferenciaModificadoresValida() {
        if (referencia == null || referencia.modificadores() == null) return true;
        var pendientes = new HashSet<Long>();
        if (modificadores != null) pendientes.addAll(modificadores);
        for (var indicado : referencia.modificadores()) {
            if (indicado == null || !pendientes.remove(indicado.id())) return false;
        }
        return pendientes.isEmpty();
    }
}
