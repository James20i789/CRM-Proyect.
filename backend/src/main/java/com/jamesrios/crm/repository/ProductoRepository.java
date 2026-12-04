package com.jamesrios.crm.repository;

import com.jamesrios.crm.entity.Producto;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;

public interface ProductoRepository extends MaestroRepository<Producto> {
    @Override
    @EntityGraph(attributePaths = "categoria")
    List<Producto> findByActivoTrueOrderByIdAsc();

    @Override
    @EntityGraph(attributePaths = "categoria")
    Optional<Producto> findByIdAndActivoTrue(long id);

    boolean existsByCategoria_IdAndActivoTrue(long categoriaId);
}
