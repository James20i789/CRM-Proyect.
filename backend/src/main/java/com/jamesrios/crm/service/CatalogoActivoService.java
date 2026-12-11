package com.jamesrios.crm.service;

import com.jamesrios.crm.dto.response.CatalogoActivoResponseDTO;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class CatalogoActivoService {
    private final CategoriaService categorias;
    private final ProductoService productos;
    private final ComboService combos;
    private final ModificadorService modificadores;

    public CatalogoActivoService(
            CategoriaService categorias,
            ProductoService productos,
            ComboService combos,
            ModificadorService modificadores) {
        this.categorias = categorias;
        this.productos = productos;
        this.combos = combos;
        this.modificadores = modificadores;
    }

    @Transactional(readOnly = true, isolation = Isolation.SERIALIZABLE)
    public CatalogoActivoResponseDTO consultar() {
        return new CatalogoActivoResponseDTO(
                categorias.listar().items(),
                productos.listar().items(),
                combos.listar().items(),
                modificadores.listar().items());
    }
}
