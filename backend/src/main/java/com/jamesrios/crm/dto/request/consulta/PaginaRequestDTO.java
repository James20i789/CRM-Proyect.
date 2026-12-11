package com.jamesrios.crm.dto.request.consulta;

import jakarta.validation.constraints.*;

import org.springframework.data.domain.PageRequest;

public record PaginaRequestDTO(@Min(0) Integer pagina, @Min(1) @Max(100) Integer tamano) {
    public PaginaRequestDTO {
        if (pagina == null) pagina = 0;
        if (tamano == null) tamano = 20;
    }

    public PageRequest pageable() {
        return PageRequest.of(pagina, tamano);
    }

    public long inicio() {
        return (long) pagina * tamano;
    }
}
