package com.jamesrios.crm.dto.response.consulta;

import com.jamesrios.crm.dto.request.consulta.PaginaRequestDTO;

import java.util.List;

public record PaginaResponseDTO<T>(
        List<T> items, int pagina, int tamano, long total, long paginas) {
    public static <T> PaginaResponseDTO<T> de(List<T> filas, PaginaRequestDTO p, long total) {
        return new PaginaResponseDTO<>(
                filas, p.pagina(), p.tamano(), total, Math.ceilDiv(total, p.tamano()));
    }
}
