package com.jamesrios.crm.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.jamesrios.crm.entity.Rubro;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.ZoneId;
import java.util.Currency;

public record NegocioConfigRequestDTO(
        @NotBlank @Size(max = 120) String nombreComercial,
        @NotNull Rubro rubro,
        @NotBlank @Pattern(regexp = "[A-Z]{3}") String moneda,
        @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2)
        BigDecimal tasaImpuesto,
        @NotBlank @Pattern(regexp = "[A-Z0-9]{1,12}") String prefijoTicket,
        @NotBlank @Size(max = 64) String zonaHoraria,
        @NotNull Boolean usaMesas,
        @NotNull Boolean usaComanda,
        @NotNull Boolean usaDelivery,
        @NotNull Boolean usaPuntos,
        @Positive @Digits(integer = 8, fraction = 2) BigDecimal gastoPorPunto,
        @Positive @Digits(integer = 8, fraction = 2) BigDecimal valorPunto) {

    @JsonIgnore @Schema(hidden = true)
    @AssertTrue(message = "La moneda debe ser un código ISO 4217 reconocido")
    public boolean isMonedaReconocida() {
        return moneda == null || Currency.getAvailableCurrencies().stream()
                .anyMatch(divisa -> divisa.getCurrencyCode().equals(moneda));
    }

    @JsonIgnore @Schema(hidden = true)
    @AssertTrue(message = "La zona horaria debe ser un identificador regional válido")
    public boolean isZonaReconocida() {
        return zonaHoraria == null || ZoneId.getAvailableZoneIds().contains(zonaHoraria);
    }

    @JsonIgnore @Schema(hidden = true)
    @AssertTrue(message = "Indique ambas equivalencias de puntos, obligatorias al activar el programa")
    public boolean isReglaPuntosValida() {
        if (gastoPorPunto != null && valorPunto != null) {
            return true;
        }
        return !Boolean.TRUE.equals(usaPuntos) && gastoPorPunto == null && valorPunto == null;
    }
}
