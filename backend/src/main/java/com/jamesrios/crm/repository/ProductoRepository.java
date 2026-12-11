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

    @EntityGraph(attributePaths = "categoria")
    @org.springframework.data.jpa.repository.Query("""
        select p from Producto p join p.categoria c where p.activo = true
        and (:texto is null or locate(lower(:texto), lower(concat(concat(p.nombre, ' '), c.nombre))) > 0)
        and (:bajo = false or (p.controlaStock = true and p.stockActual <= p.stockMinimo))
        order by p.id
        """)
    org.springframework.data.domain.Page<Producto> pagina(String texto, boolean bajo, org.springframework.data.domain.Pageable pagina);

    boolean existsByCategoria_IdAndActivoTrue(long categoriaId);
}
