package com.jamesrios.crm.repository;

import com.jamesrios.crm.entity.Usuario;

import org.springframework.data.jpa.repository.*;

import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {
    @EntityGraph(attributePaths = "rol")
    Optional<Usuario> findByNombreUsuario(String nombreUsuario);

    @Query(
            "select count(u) from Usuario u where u.nombreUsuario = :nombre and u.id = :id and"
                + " u.activo = true and u.rol.codigo = :rol")
    long cuentasVigentes(String nombre, Long id, com.jamesrios.crm.entity.Rol.Codigo rol);
}
