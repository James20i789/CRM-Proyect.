package com.jamesrios.crm.repository;

import com.jamesrios.crm.entity.NegocioConfig;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface NegocioConfigRepository extends Repository<NegocioConfig, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select n from NegocioConfig n where n.id = :id")
    Optional<NegocioConfig> bloquear(@Param("id") long id);
}
