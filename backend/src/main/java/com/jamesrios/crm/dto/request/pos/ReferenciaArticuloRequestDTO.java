package com.jamesrios.crm.dto.request.pos;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.jamesrios.crm.dto.request.ComboItemRequestDTO;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;

public record ReferenciaArticuloRequestDTO(
        @NotBlank @Size(max = 120) String nombre,
        @NotNull @PositiveOrZero @Digits(integer = 8, fraction = 2) BigDecimal precioUnitario,
        @Schema(description = "Cantidades por un combo. Lista vacía para productos individuales.")
        @NotNull List<@NotNull @Valid ComboItemRequestDTO> receta,
        @Schema(description = "ID y nombre de cada indicación seleccionada. Lista vacía si no hay indicaciones.")
        @JsonInclude(JsonInclude.Include.NON_NULL)
        List<@NotNull @Valid ReferenciaModificadorRequestDTO> modificadores) {

    @JsonIgnore
    @AssertTrue(message = "No repita productos en la receta de referencia")
    public boolean isRecetaUnica() {
        if (receta == null) return true;
        var ids = new HashSet<Long>();
        for (var item : receta) {
            if (item != null && !ids.add(item.productoId())) return false;
        }
        return true;
    }
}
