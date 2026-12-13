package com.jamesrios.crm.dto.request.pos;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.util.List;

public record VentaRequestDTO(
        @NotNull @Valid VentaCabeceraRequestDTO cabecera,
        @NotEmpty List<@NotNull @Valid VentaDetalleRequestDTO> detalles,
        @NotNull List<@NotNull @Valid VentaPagoRequestDTO> pagos,
        @Valid @JsonInclude(JsonInclude.Include.NON_NULL) CondicionesVentaRequestDTO condiciones) {

    // Omitir los campos nuevos cuando son nulos conserva la huella de los reintentos anteriores.
    @JsonIgnore
    @AssertTrue(message = "Envíe condiciones, cajaId y referencias de todas las líneas juntos")
    public boolean isRevisionCompleta() {
        if (condiciones != null && cabecera != null && cabecera.cajaId() == null) return false;
        if (detalles == null) return true;
        for (var detalle : detalles) {
            if (detalle != null && (detalle.referencia() == null) != (condiciones == null)) return false;
        }
        return true;
    }

    @JsonIgnore
    @AssertTrue(message = "Incluya los modificadores de referencia en todas las líneas o en ninguna")
    public boolean isRevisionModificadoresCompleta() {
        if (detalles == null) return true;
        boolean conReferencia = false;
        boolean sinReferencia = false;
        for (var detalle : detalles) {
            if (detalle == null || detalle.referencia() == null) continue;
            if (detalle.referencia().modificadores() == null) sinReferencia = true;
            else conReferencia = true;
        }
        return !(conReferencia && sinReferencia);
    }
}
