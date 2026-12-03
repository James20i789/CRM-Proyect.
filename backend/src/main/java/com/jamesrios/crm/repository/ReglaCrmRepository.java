package com.jamesrios.crm.repository;

import com.jamesrios.crm.entity.ReglaCrm;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface ReglaCrmRepository extends Repository<ReglaCrm, Long> {
    @Query("select r from ReglaCrm r join fetch r.negocio n where n.id = :id")
    Optional<ReglaCrm> buscarPerfil(@Param("id") long id);
}
