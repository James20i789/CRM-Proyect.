package com.jamesrios.crm.service;

import com.jamesrios.crm.dto.request.ClienteRequestDTO;
import com.jamesrios.crm.dto.response.ClienteResponseDTO;
import com.jamesrios.crm.dto.response.ListaClienteResponseDTO;
import com.jamesrios.crm.entity.Cliente;
import com.jamesrios.crm.mapper.MaestrosMapper;
import com.jamesrios.crm.repository.ClienteRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ClienteService {
    private final ClienteRepository registros;
    private final MaestrosMapper mapper;

    public ClienteService(ClienteRepository registros, MaestrosMapper mapper) {
        this.registros = registros;
        this.mapper = mapper;
    }

    public ListaClienteResponseDTO listar() {
        return new ListaClienteResponseDTO(registros.findByActivoTrueOrderByIdAsc().stream()
                .map(mapper::respuesta).toList());
    }

    public ClienteResponseDTO consultar(long id) {
        return mapper.respuesta(registros.activo(id, "cliente"));
    }

    @Transactional
    public ClienteResponseDTO crear(ClienteRequestDTO dto) {
        var registro = new Cliente();
        aplicar(registro, dto);
        return mapper.respuesta(registros.saveAndFlush(registro));
    }

    @Transactional
    public ClienteResponseDTO reemplazar(long id, ClienteRequestDTO dto) {
        var registro = registros.bloquearActivo(id, "cliente");
        aplicar(registro, dto);
        registros.flush();
        return mapper.respuesta(registro);
    }

    @Transactional
    public void desactivar(long id) {
        var registro = registros.bloquearActivo(id, "cliente");
        registro.desactivar();
    }

    private void aplicar(Cliente registro, ClienteRequestDTO dto) {
        registro.nombrar(dto.nombre());
        registro.actualizarPerfil(dto.telefono(), dto.documento(), dto.cumpleanos(),
                dto.direccion(), dto.preferencias());
    }
}
