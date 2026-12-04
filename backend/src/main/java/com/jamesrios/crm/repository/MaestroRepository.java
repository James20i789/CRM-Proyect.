package com.jamesrios.crm.repository;

import com.jamesrios.crm.entity.MaestroActivo;
import com.jamesrios.crm.exception.RecursoAusenteException;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.NoRepositoryBean;
import org.springframework.data.repository.query.Param;

@NoRepositoryBean
public interface MaestroRepository<T extends MaestroActivo> extends JpaRepository<T, Long> {
    List<T> findByActivoTrueOrderByIdAsc();
    Optional<T> findByIdAndActivoTrue(long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from #{#entityName} m where m.id = :id")
    Optional<T> bloquear(@Param("id") long id);

    default T activo(long id, String recurso) {
        return findByIdAndActivoTrue(id).orElseThrow(() -> new RecursoAusenteException(recurso, id));
    }

    default T bloquearActivo(long id, String recurso) {
        return bloquear(id).filter(MaestroActivo::isActivo)
                .orElseThrow(() -> new RecursoAusenteException(recurso, id));
    }
}
