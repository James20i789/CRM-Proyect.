package com.jamesrios.crm.service;

import com.jamesrios.crm.dto.request.NegocioConfigRequestDTO;
import com.jamesrios.crm.dto.response.NegocioConfigResponseDTO;
import com.jamesrios.crm.entity.ReglaCrm;
import com.jamesrios.crm.exception.ConfiguracionAusenteException;
import com.jamesrios.crm.mapper.NegocioConfigMapper;
import com.jamesrios.crm.repository.NegocioConfigRepository;
import com.jamesrios.crm.repository.ReglaCrmRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NegocioConfigService {
    private static final long NEGOCIO_ID = 1L;
    private final NegocioConfigRepository negocios;
    private final ReglaCrmRepository reglas;
    private final NegocioConfigMapper mapper;

    public NegocioConfigService(NegocioConfigRepository negocios, ReglaCrmRepository reglas,
                                NegocioConfigMapper mapper) {
        this.negocios = negocios;
        this.reglas = reglas;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public NegocioConfigResponseDTO consultar() {
        return mapper.respuesta(cargarPerfil());
    }

    @Transactional
    public NegocioConfigResponseDTO reemplazar(NegocioConfigRequestDTO dto) {
        negocios.bloquear(NEGOCIO_ID).orElseThrow(ConfiguracionAusenteException::new);
        ReglaCrm regla = cargarPerfil();
        mapper.actualizar(regla, dto);
        return mapper.respuesta(regla);
    }

    private ReglaCrm cargarPerfil() {
        return reglas.buscarPerfil(NEGOCIO_ID).orElseThrow(ConfiguracionAusenteException::new);
    }
}
