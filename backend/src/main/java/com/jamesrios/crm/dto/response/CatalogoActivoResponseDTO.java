package com.jamesrios.crm.dto.response;

import java.util.List;

public record CatalogoActivoResponseDTO(
        List<CategoriaResponseDTO> categorias,
        List<ProductoResponseDTO> productos,
        List<ComboResponseDTO> combos,
        List<ModificadorResponseDTO> modificadores) {}
