package com.jamesrios.crm.dto.request.pos;

import jakarta.validation.constraints.*;

public record VentaAnulacionRequestDTO(@NotBlank @Size(max = 250) String motivo) {}
