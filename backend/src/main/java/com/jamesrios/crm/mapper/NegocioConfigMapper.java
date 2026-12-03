package com.jamesrios.crm.mapper;

import com.jamesrios.crm.dto.request.NegocioConfigRequestDTO;
import com.jamesrios.crm.dto.response.NegocioConfigResponseDTO;
import com.jamesrios.crm.entity.NegocioConfig;
import com.jamesrios.crm.entity.ReglaCrm;
import org.springframework.stereotype.Component;

@Component
public class NegocioConfigMapper {
    public void actualizar(ReglaCrm regla, NegocioConfigRequestDTO dto) {
        NegocioConfig negocio = regla.getNegocio();
        negocio.configurarPerfil(dto.nombreComercial().strip(), dto.rubro(), dto.moneda(),
                dto.tasaImpuesto(), dto.prefijoTicket(), dto.zonaHoraria());
        negocio.configurarFunciones(dto.usaMesas(), dto.usaComanda(), dto.usaDelivery(), dto.usaPuntos());
        regla.configurarPuntos(dto.gastoPorPunto(), dto.valorPunto());
    }

    public NegocioConfigResponseDTO respuesta(ReglaCrm regla) {
        NegocioConfig n = regla.getNegocio();
        return new NegocioConfigResponseDTO(n.getId(), n.getNombreComercial(), n.getRubro(),
                n.getMoneda(), n.getTasaImpuesto(), n.getPrefijoTicket(), n.getZonaHoraria(),
                n.isUsaMesas(), n.isUsaComanda(), n.isUsaDelivery(), n.isUsaPuntos(),
                regla.getGastoPorPunto(), regla.getValorPunto());
    }
}
