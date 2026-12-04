package com.jamesrios.crm.dto.response.consulta;

import com.jamesrios.crm.entity.pos.MetodoPago;

import java.math.BigDecimal;

public record MedioPagoResponseDTO(MetodoPago metodo, long ventas, BigDecimal importeAplicado) {}
