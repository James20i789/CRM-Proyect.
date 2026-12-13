package com.jamesrios.crm.dto.request.pos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ReferenciaModificadorRequestDTO(
        @NotNull @Positive Long id, @NotBlank @Size(max = 80) String nombre) {}
