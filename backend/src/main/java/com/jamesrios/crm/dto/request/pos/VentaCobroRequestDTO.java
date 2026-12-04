package com.jamesrios.crm.dto.request.pos;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.util.List;

public record VentaCobroRequestDTO(@NotNull List<@NotNull @Valid VentaPagoRequestDTO> pagos) {}
