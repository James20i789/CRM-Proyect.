package com.jamesrios.crm.dto.response;

import java.time.Instant;
import java.util.List;

public record ApiErrorResponseDTO(String codigo, String mensaje, List<ErrorCampo> campos,
                                  String ruta, Instant fecha, String traceId) {
    public record ErrorCampo(String campo, String mensaje) {
    }
}
