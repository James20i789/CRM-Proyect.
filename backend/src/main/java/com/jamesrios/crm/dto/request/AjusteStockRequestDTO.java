package com.jamesrios.crm.dto.request;

import com.jamesrios.crm.entity.TipoAjuste;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record AjusteStockRequestDTO(
        @NotNull TipoAjuste tipo,
        @NotNull @Positive @Digits(integer = 9, fraction = 3) BigDecimal cantidad,
        @NotBlank @Size(max = 250) String motivo) {}
