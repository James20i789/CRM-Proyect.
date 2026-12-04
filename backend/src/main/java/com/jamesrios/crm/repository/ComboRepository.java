package com.jamesrios.crm.repository;

import com.jamesrios.crm.entity.Combo;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;

public interface ComboRepository extends MaestroRepository<Combo> {
    @Override
    @EntityGraph(attributePaths = {"items", "items.producto"})
    List<Combo> findByActivoTrueOrderByIdAsc();

    @Override
    @EntityGraph(attributePaths = {"items", "items.producto"})
    Optional<Combo> findByIdAndActivoTrue(long id);

    boolean existsByItems_Producto_IdAndActivoTrue(long productoId);
}
