package com.jamesrios.crm.service;

import com.jamesrios.crm.dto.request.CategoriaRequestDTO;
import com.jamesrios.crm.dto.response.CategoriaResponseDTO;
import com.jamesrios.crm.dto.response.ListaCategoriaResponseDTO;
import com.jamesrios.crm.entity.Categoria;
import com.jamesrios.crm.exception.ConflictoNegocioException;
import com.jamesrios.crm.mapper.MaestrosMapper;
import com.jamesrios.crm.repository.CategoriaRepository;
import com.jamesrios.crm.repository.ProductoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class CategoriaService {
    private final CategoriaRepository registros;
    private final MaestrosMapper mapper;
    private final ProductoRepository productos;

    public CategoriaService(CategoriaRepository registros, MaestrosMapper mapper, ProductoRepository productos) {
        this.registros = registros;
        this.mapper = mapper;
        this.productos = productos;
    }

    public ListaCategoriaResponseDTO listar() {
        return new ListaCategoriaResponseDTO(registros.findByActivoTrueOrderByIdAsc().stream()
                .map(mapper::respuesta).toList());
    }

    public CategoriaResponseDTO consultar(long id) {
        return mapper.respuesta(registros.activo(id, "categoría"));
    }

    @Transactional
    public CategoriaResponseDTO crear(CategoriaRequestDTO dto) {
        var registro = new Categoria();
        registro.nombrar(dto.nombre());
        return mapper.respuesta(registros.saveAndFlush(registro));
    }

    @Transactional
    public CategoriaResponseDTO reemplazar(long id, CategoriaRequestDTO dto) {
        var registro = registros.bloquearActivo(id, "categoría");
        registro.nombrar(dto.nombre());
        registros.flush();
        return mapper.respuesta(registro);
    }

    @Transactional
    public void desactivar(long id) {
        var registro = registros.bloquearActivo(id, "categoría");
        if (productos.existsByCategoria_IdAndActivoTrue(id)) {
            throw new ConflictoNegocioException("CATEGORIA_EN_USO", "La categoría tiene productos activos.");
        }
        registro.desactivar();
    }
}
