package com.jamesrios.crm.service;

import com.jamesrios.crm.dto.request.ModificadorRequestDTO;
import com.jamesrios.crm.dto.response.ModificadorResponseDTO;
import com.jamesrios.crm.dto.response.ListaModificadorResponseDTO;
import com.jamesrios.crm.entity.Modificador;
import com.jamesrios.crm.mapper.MaestrosMapper;
import com.jamesrios.crm.repository.ModificadorRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ModificadorService {
    private final ModificadorRepository registros;
    private final MaestrosMapper mapper;

    public ModificadorService(ModificadorRepository registros, MaestrosMapper mapper) {
        this.registros = registros;
        this.mapper = mapper;
    }

    public ListaModificadorResponseDTO listar() {
        return new ListaModificadorResponseDTO(registros.findByActivoTrueOrderByIdAsc().stream()
                .map(mapper::respuesta).toList());
    }

    public ModificadorResponseDTO consultar(long id) {
        return mapper.respuesta(registros.activo(id, "modificador"));
    }

    @Transactional
    public ModificadorResponseDTO crear(ModificadorRequestDTO dto) {
        var registro = new Modificador();
        registro.nombrar(dto.nombre());
        return mapper.respuesta(registros.saveAndFlush(registro));
    }

    @Transactional
    public ModificadorResponseDTO reemplazar(long id, ModificadorRequestDTO dto) {
        var registro = registros.bloquearActivo(id, "modificador");
        registro.nombrar(dto.nombre());
        registros.flush();
        return mapper.respuesta(registro);
    }

    @Transactional
    public void desactivar(long id) {
        var registro = registros.bloquearActivo(id, "modificador");
        registro.desactivar();
    }
}
