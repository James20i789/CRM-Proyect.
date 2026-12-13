package com.jamesrios.crm.service;

import com.jamesrios.crm.dto.response.CatalogoActivoResponseDTO;
import com.jamesrios.crm.dto.response.DisponibilidadResponseDTO;
import com.jamesrios.crm.repository.pos.DetallePosRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class CatalogoActivoService {
    private final CategoriaService categorias;
    private final ProductoService productos;
    private final ComboService combos;
    private final ModificadorService modificadores;
    private final DetallePosRepository detalles;

    public CatalogoActivoService(
            CategoriaService categorias,
            ProductoService productos,
            ComboService combos,
            ModificadorService modificadores,
            DetallePosRepository detalles) {
        this.categorias = categorias;
        this.productos = productos;
        this.combos = combos;
        this.modificadores = modificadores;
        this.detalles = detalles;
    }

    @Transactional(readOnly = true)
    public DisponibilidadResponseDTO disponibilidad() {
        return new DisponibilidadResponseDTO(detalles.disponibilidad());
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
