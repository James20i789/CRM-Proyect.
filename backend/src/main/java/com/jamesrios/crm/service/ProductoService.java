package com.jamesrios.crm.service;

import com.jamesrios.crm.dto.request.consulta.*;
import com.jamesrios.crm.dto.response.consulta.*;
import com.jamesrios.crm.dto.request.ProductoRequestDTO;
import com.jamesrios.crm.dto.request.ProductoEdicionRequestDTO;
import com.jamesrios.crm.dto.response.ListaProductoResponseDTO;
import com.jamesrios.crm.dto.response.ProductoResponseDTO;
import com.jamesrios.crm.entity.Producto;
import com.jamesrios.crm.exception.ConflictoNegocioException;
import com.jamesrios.crm.mapper.MaestrosMapper;
import com.jamesrios.crm.repository.CategoriaRepository;
import com.jamesrios.crm.repository.ComboRepository;
import com.jamesrios.crm.repository.ProductoRepository;
import com.jamesrios.crm.repository.pos.DetallePosRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ProductoService {
    private final ProductoRepository registros;
    private final MaestrosMapper mapper;
    private final CategoriaRepository categorias;
    private final ComboRepository combos;
    private final DetallePosRepository reservas;

    public ProductoService(ProductoRepository registros, MaestrosMapper mapper, CategoriaRepository categorias, ComboRepository combos, DetallePosRepository reservas) {
        this.reservas = reservas;
        this.registros = registros;
        this.mapper = mapper;
        this.categorias = categorias;
        this.combos = combos;
    }

    public ListaProductoResponseDTO listar() {
        return new ListaProductoResponseDTO(registros.findByActivoTrueOrderByIdAsc().stream()
                .map(mapper::respuesta).toList());
    }

    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.SERIALIZABLE)
    public PaginaResponseDTO<ProductoResponseDTO> pagina(PaginaRequestDTO p, String texto, boolean bajo) {
        var datos = registros.pagina(texto == null ? null : texto.strip(), bajo, p.pageable());
        return PaginaResponseDTO.de(datos.stream().map(mapper::respuesta).toList(), p, datos.getTotalElements());
    }

    public ProductoResponseDTO consultar(long id) {
        return mapper.respuesta(registros.activo(id, "producto"));
    }

    @Transactional
    public ProductoResponseDTO crear(ProductoRequestDTO dto) {
        var registro = new Producto(dto.stockActual());
        aplicar(registro, new ProductoEdicionRequestDTO(dto.nombre(), dto.categoriaId(),
                dto.precioFinal(), dto.controlaStock(), dto.stockMinimo()));
        return mapper.respuesta(registros.saveAndFlush(registro));
    }

    @Transactional
    public ProductoResponseDTO reemplazar(long id, ProductoEdicionRequestDTO dto) {
        var registro = registros.bloquearActivo(id, "producto");
        if (!dto.controlaStock() && reservas.reservado(id).signum() > 0) {
            throw new ConflictoNegocioException("STOCK_RESERVADO", "El pedido pendiente necesita este stock.");
        }
        aplicar(registro, dto);
        registros.flush();
        return mapper.respuesta(registro);
    }

    @Transactional
    public void desactivar(long id) {
        var registro = registros.bloquearActivo(id, "producto");
        if (reservas.reservado(id).signum() > 0) {
            throw new ConflictoNegocioException("STOCK_RESERVADO", "El producto tiene reservas pendientes.");
        }
        if (combos.existsByItems_Producto_IdAndActivoTrue(id)) {
            throw new ConflictoNegocioException("PRODUCTO_EN_USO", "El producto pertenece a un combo activo.");
        }
        registro.desactivar();
    }

    private void aplicar(Producto registro, ProductoEdicionRequestDTO dto) {
        registro.nombrar(dto.nombre());
        var categoria = categorias.bloquearActivo(dto.categoriaId(), "categoría");
        registro.configurar(categoria, dto.precioFinal(), dto.controlaStock(), dto.stockMinimo());
    }
}
