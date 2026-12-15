package com.jamesrios.crm.repository.pos;

import com.jamesrios.crm.entity.pos.EstadoServicio;
import com.jamesrios.crm.entity.pos.Pedido;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;

import java.util.List;
import java.util.Optional;

public interface PedidoRepository extends JpaRepository<Pedido, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Pedido p where p.id = :id")
    Optional<Pedido> bloquear(long id);

    @Query("select p from Pedido p where p.estadoServicio = :listo or (p.estadoServicio = :pendiente and p.usaComanda = false) order by p.id")
    List<Pedido> paraEntregar(EstadoServicio listo, EstadoServicio pendiente);

    @Query(
            "select p from Pedido p where p.usaComanda = true and p.estadoServicio in :estados"
                + " order by p.id")
    List<Pedido> comandas(List<EstadoServicio> estados);
}
