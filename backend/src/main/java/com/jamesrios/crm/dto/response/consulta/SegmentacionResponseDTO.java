package com.jamesrios.crm.dto.response.consulta;

import java.time.LocalDate;
import java.util.List;

public record SegmentacionResponseDTO(
        LocalDate corte, String moneda, List<SegmentoClienteResponseDTO> items) {}
