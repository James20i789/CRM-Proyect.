package com.jamesrios.crm.repository;

import com.jamesrios.crm.entity.Cliente;

import com.jamesrios.crm.dto.response.pos.OperacionSalonDTO.ClientePos;
import java.util.List;
import org.springframework.data.jpa.repository.Query;

public interface ClienteRepository extends MaestroRepository<Cliente> {
    @Query("select new com.jamesrios.crm.dto.response.pos.OperacionSalonDTO$ClientePos(c.id, c.nombre, c.direccion) from Cliente c where c.activo = true order by c.nombre, c.id")
    List<ClientePos> contactosPos();
}
