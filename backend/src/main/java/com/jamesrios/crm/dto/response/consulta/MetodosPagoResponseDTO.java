package com.jamesrios.crm.dto.response.consulta;

import java.util.List;

public record MetodosPagoResponseDTO(String moneda, List<MedioPagoResponseDTO> items) {}
