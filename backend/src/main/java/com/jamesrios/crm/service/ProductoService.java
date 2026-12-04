package com.jamesrios.crm.service;

import com.jamesrios.crm.dto.request.ProductoRequestDTO;
import com.jamesrios.crm.dto.response.ProductoResponseDTO;
import com.jamesrios.crm.dto.response.ListaProductoResponseDTO;
import com.jamesrios.crm.entity.Producto;
import com.jamesrios.crm.exception.ConflictoNegocioException;
import com.jamesrios.crm.mapper.MaestrosMapper;
import com.jamesrios.crm.repository.ProductoRepository;
import com.jamesrios.crm.repository.CategoriaRepository;
import com.jamesrios.crm.repository.ComboRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ProductoService {
    private final ProductoRepository registros;
    private final MaestrosMapper mapper;
    private final CategoriaRepository categorias;
    private final ComboRepository combos;

    public ProductoService(ProductoRepository registros, MaestrosMapper mapper, CategoriaRepository categorias, ComboRepository combos) {
        this.registros = registros;
        this.mapper = mapper;
        this.categorias = categorias;
        this.combos = combos;
    }

    public ListaProductoResponseDTO listar() {
        return new ListaProductoResponseDTO(registros.findByActivoTrueOrderByIdAsc().stream()
                .map(mapper::respuesta).toList());
    }

    public ProductoResponseDTO consultar(long id) {
        return mapper.respuesta(registros.activo(id, "producto"));
    }

    @Transactional
    public ProductoResponseDTO crear(ProductoRequestDTO dto) {
        var registro = new Producto();
        aplicar(registro, dto);
        return mapper.respuesta(registros.saveAndFlush(registro));
    }

    @Transactional
    public ProductoResponseDTO reemplazar(long id, ProductoRequestDTO dto) {
        var registro = registros.bloquearActivo(id, "producto");
        aplicar(registro, dto);
        registros.flush();
        return mapper.respuesta(registro);
    }

    @Transactional
    public void desactivar(long id) {
        var registro = registros.bloquearActivo(id, "producto");
        if (combos.existsByItems_Producto_IdAndActivoTrue(id)) {
            throw new ConflictoNegocioException("PRODUCTO_EN_USO", "El producto pertenece a un combo activo.");
        }
        registro.desactivar();
    }

    private void aplicar(Producto registro, ProductoRequestDTO dto) {
        registro.nombrar(dto.nombre());
        var categoria = categorias.bloquearActivo(dto.categoriaId(), "categoría");
        registro.configurar(categoria, dto.precioFinal(), dto.controlaStock(), dto.stockActual(),
                dto.stockMinimo());
    }
}
