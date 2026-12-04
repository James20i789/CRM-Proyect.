package com.jamesrios.crm.service;

import com.jamesrios.crm.dto.request.NegocioConfigRequestDTO;
import com.jamesrios.crm.dto.response.NegocioConfigResponseDTO;
import com.jamesrios.crm.entity.ReglaCrm;
import com.jamesrios.crm.exception.ConfiguracionAusenteException;
import com.jamesrios.crm.exception.ConflictoNegocioException;
import com.jamesrios.crm.mapper.NegocioConfigMapper;
import com.jamesrios.crm.repository.NegocioConfigRepository;
import com.jamesrios.crm.repository.ReglaCrmRepository;
import com.jamesrios.crm.repository.pos.CajaRepository;
import com.jamesrios.crm.repository.pos.VentaRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NegocioConfigService {
    private static final long NEGOCIO_ID = 1L;
    private final NegocioConfigRepository negocios;
    private final ReglaCrmRepository reglas;
    private final NegocioConfigMapper mapper;
    private final CajaRepository cajas;
    private final VentaRepository ventas;

    public NegocioConfigService(NegocioConfigRepository negocios, ReglaCrmRepository reglas,
                                NegocioConfigMapper mapper, CajaRepository cajas,
                                VentaRepository ventas) {
        this.ventas = ventas;
        this.cajas = cajas;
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
        if (!regla.getNegocio().getMoneda().equals(dto.moneda()) && (cajas.findByEstado("ABIERTA").isPresent() || ventas.count() > 0)) {
            throw new ConflictoNegocioException("MONEDA_EN_USO",
                    "Los importes de caja ya están expresados en la moneda vigente.");
        }
        mapper.actualizar(regla, dto);
        return mapper.respuesta(regla);
    }

    private ReglaCrm cargarPerfil() {
        return reglas.buscarPerfil(NEGOCIO_ID).orElseThrow(ConfiguracionAusenteException::new);
    }
}
