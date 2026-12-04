package com.jamesrios.crm.service;

import com.jamesrios.crm.dto.request.ComboRequestDTO;
import com.jamesrios.crm.dto.response.ComboResponseDTO;
import com.jamesrios.crm.dto.response.ListaComboResponseDTO;
import com.jamesrios.crm.entity.Combo;
import com.jamesrios.crm.entity.Producto;
import com.jamesrios.crm.exception.ConflictoNegocioException;
import com.jamesrios.crm.mapper.MaestrosMapper;
import com.jamesrios.crm.repository.ComboRepository;
import com.jamesrios.crm.repository.ProductoRepository;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.TreeMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ComboService {
    private final ComboRepository registros;
    private final MaestrosMapper mapper;
    private final ProductoRepository productos;

    public ComboService(ComboRepository registros, MaestrosMapper mapper, ProductoRepository productos) {
        this.registros = registros;
        this.mapper = mapper;
        this.productos = productos;
    }

    public ListaComboResponseDTO listar() {
        return new ListaComboResponseDTO(registros.findByActivoTrueOrderByIdAsc().stream()
                .map(mapper::respuesta).toList());
    }

    public ComboResponseDTO consultar(long id) {
        return mapper.respuesta(registros.activo(id, "combo"));
    }

    @Transactional
    public ComboResponseDTO crear(ComboRequestDTO dto) {
        var registro = new Combo();
        aplicar(registro, dto);
        return mapper.respuesta(registros.saveAndFlush(registro));
    }

    @Transactional
    public ComboResponseDTO reemplazar(long id, ComboRequestDTO dto) {
        var registro = registros.bloquearActivo(id, "combo");
        aplicar(registro, dto);
        registros.flush();
        return mapper.respuesta(registro);
    }

    @Transactional
    public void desactivar(long id) {
        var registro = registros.bloquearActivo(id, "combo");
        registro.desactivar();
    }

    private void aplicar(Combo registro, ComboRequestDTO dto) {
        registro.nombrar(dto.nombre());
        var cantidades = new TreeMap<Long, BigDecimal>();
        for (var item : dto.items()) {
            if (cantidades.putIfAbsent(item.productoId(), item.cantidad()) != null) {
                throw new ConflictoNegocioException("PRODUCTO_REPETIDO", "La receta contiene un producto repetido.");
            }
        }
        // Todos los escritores de recetas bloquean productos en orden de ID.
        var receta = new LinkedHashMap<Producto, BigDecimal>();
        cantidades.forEach((id, cantidad) -> receta.put(productos.bloquearActivo(id, "producto"), cantidad));
        registro.reemplazarReceta(dto.precioFinal(), receta);
    }
}
