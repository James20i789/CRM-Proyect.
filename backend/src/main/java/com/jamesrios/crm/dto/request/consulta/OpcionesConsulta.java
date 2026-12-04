package com.jamesrios.crm.dto.request.consulta;

public final class OpcionesConsulta {
    private OpcionesConsulta() {}

    public enum Segmento {
        NUEVO,
        FRECUENTE,
        VIP,
        EN_RIESGO,
        INACTIVO
    }

    public enum Estado {
        PENDIENTE,
        EN_PREPARACION,
        LISTO,
        ENTREGADO,
        PAGADO,
        ANULADO
    }

    public enum Direccion {
        ASC,
        DESC
    }

    public enum OrdenVenta {
        ID,
        FECHA,
        TOTAL
    }

    public enum OrdenCrm {
        NOMBRE,
        RECENCIA,
        FRECUENCIA,
        GASTO
    }

    public enum OrdenStock {
        FALTANTE,
        NOMBRE,
        STOCK
    }

    public enum Agrupacion {
        DIA,
        SEMANA,
        MES
    }

    public enum Alerta {
        EN_RIESGO,
        CUMPLEANOS
    }
}
