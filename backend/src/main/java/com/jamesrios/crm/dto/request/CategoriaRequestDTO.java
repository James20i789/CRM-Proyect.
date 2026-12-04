package com.jamesrios.crm.dto.request;

import jakarta.validation.constraints.*;

public record CategoriaRequestDTO(@NotBlank @Size(max = 80) String nombre) {
}
