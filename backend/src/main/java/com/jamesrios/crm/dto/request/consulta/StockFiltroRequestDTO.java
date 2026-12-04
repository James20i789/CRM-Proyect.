package com.jamesrios.crm.dto.request.consulta;

import com.jamesrios.crm.dto.request.consulta.OpcionesConsulta.*;

import jakarta.validation.constraints.*;

public record StockFiltroRequestDTO(
        @Positive Long categoriaId,
        @Size(max = 120) String texto,
        OrdenStock orden,
        Direccion direccion) {}
