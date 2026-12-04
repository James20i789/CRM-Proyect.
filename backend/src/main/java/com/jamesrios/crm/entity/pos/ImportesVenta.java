package com.jamesrios.crm.entity.pos;

import com.jamesrios.crm.exception.ConflictoNegocioException;

import java.math.BigDecimal;
import java.math.RoundingMode;

public record ImportesVenta(
        BigDecimal bruto,
        BigDecimal descuento,
        BigDecimal subtotal,
        BigDecimal impuesto,
        BigDecimal total) {
    public static ImportesVenta calcular(Pedido pedido, BigDecimal bruto) {
        BigDecimal descuento = pedido.getDescuentoManual();
        if (pedido.getPuntosCanje() > 0) {
            descuento =
                    descuento.add(
                            pedido.getValorPunto()
                                    .multiply(BigDecimal.valueOf(pedido.getPuntosCanje())));
        }
        return calcular(pedido.getTasaImpuesto(), descuento, bruto);
    }

    public static ImportesVenta calcular(BigDecimal tasaImpuesto, BigDecimal descuento, BigDecimal bruto) {
        BigDecimal total = bruto.subtract(descuento);
        if (total.signum() < 0) {
            throw new ConflictoNegocioException(
                    "DESCUENTO_EXCESIVO", "El descuento supera el importe del pedido.");
        }
        BigDecimal divisor = BigDecimal.ONE.add(tasaImpuesto.movePointLeft(2));
        BigDecimal base = total.divide(divisor, 2, RoundingMode.HALF_UP);
        return new ImportesVenta(bruto, descuento, base, total.subtract(base), total);
    }
}
