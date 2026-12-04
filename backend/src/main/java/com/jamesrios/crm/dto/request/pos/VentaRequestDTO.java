package com.jamesrios.crm.dto.request.pos;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.util.List;

public record VentaRequestDTO(
        @NotNull @Valid VentaCabeceraRequestDTO cabecera,
        @NotEmpty List<@NotNull @Valid VentaDetalleRequestDTO> detalles,
        @NotNull List<@NotNull @Valid VentaPagoRequestDTO> pagos) {}
