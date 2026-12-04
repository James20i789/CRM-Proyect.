package com.jamesrios.crm.dto.request.pos;

import com.jamesrios.crm.entity.pos.*;

import jakarta.validation.constraints.*;

public record VentaEstadoRequestDTO(@NotNull EstadoServicio estado) {}
