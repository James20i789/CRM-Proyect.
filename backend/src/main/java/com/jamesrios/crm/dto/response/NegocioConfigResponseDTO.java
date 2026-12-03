package com.jamesrios.crm.dto.response;

import com.jamesrios.crm.entity.Rubro;
import java.math.BigDecimal;

public record NegocioConfigResponseDTO(long id, String nombreComercial, Rubro rubro, String moneda,
        BigDecimal tasaImpuesto, String prefijoTicket, String zonaHoraria, boolean usaMesas,
        boolean usaComanda, boolean usaDelivery, boolean usaPuntos, BigDecimal gastoPorPunto,
        BigDecimal valorPunto) {
}
