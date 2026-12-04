package com.jamesrios.crm.dto.request.consulta;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.jamesrios.crm.dto.request.consulta.OpcionesConsulta.*;
import com.jamesrios.crm.entity.Rubro;
import com.jamesrios.crm.entity.pos.*;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.AssertTrue;

import java.time.LocalDate;

public interface CriteriosVentas {
    LocalDate desde();

    LocalDate hasta();

    Rubro rubro();

    Canal canal();

    Estado estado();

    MetodoPago metodoPago();

    Segmento segmento();

    LocalDate corteSegmento();

    String texto();

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "Hasta debe ser posterior a desde (límite exclusivo)")
    default boolean isRangoValido() {
        return desde() == null || hasta() == null || desde().isBefore(hasta());
    }
}
