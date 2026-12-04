package com.jamesrios.crm.dto.response.consulta;

import java.time.LocalDate;
import java.util.List;

public record AlertasCrmResponseDTO(
        LocalDate corte, int mesCumpleanos, List<AlertaClienteResponseDTO> items) {}
