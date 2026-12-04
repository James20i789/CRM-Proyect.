package com.jamesrios.crm.repository.pos;

import com.jamesrios.crm.entity.pos.Caja;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.*;

import java.util.List;
import java.util.Optional;

public interface CajaRepository extends JpaRepository<Caja, Long> {
    Optional<Caja> findByEstado(String estado);

    List<Caja> findAllByOrderByIdDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Caja c where c.id = :id")
    Optional<Caja> bloquear(long id);
}
