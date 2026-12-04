package com.jamesrios.crm.repository.pos;

import com.jamesrios.crm.entity.pos.Venta;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface VentaRepository extends JpaRepository<Venta, Long> {
    Optional<Venta> findByPedidoId(long pedidoId);
}
