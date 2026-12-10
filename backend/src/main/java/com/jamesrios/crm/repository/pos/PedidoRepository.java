package com.jamesrios.crm.repository.pos;

import com.jamesrios.crm.entity.pos.EstadoServicio;
import com.jamesrios.crm.entity.pos.Pedido;

import org.springframework.data.jpa.repository.*;

import java.util.List;

public interface PedidoRepository extends JpaRepository<Pedido, Long> {

    @Query("select p from Pedido p where p.estadoServicio = :listo or (p.estadoServicio = :pendiente and p.usaComanda = false) order by p.id")
    List<Pedido> paraEntregar(EstadoServicio listo, EstadoServicio pendiente);

    @Query(
            "select p from Pedido p where p.usaComanda = true and p.estadoServicio in :estados"
                + " order by p.id")
    List<Pedido> comandas(List<EstadoServicio> estados);
}
