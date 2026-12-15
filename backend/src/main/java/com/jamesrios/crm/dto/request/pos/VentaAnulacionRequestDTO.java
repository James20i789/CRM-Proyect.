package com.jamesrios.crm.dto.request.pos;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.jamesrios.crm.entity.pos.EstadoServicio;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;

import java.io.IOException;
import java.util.Arrays;

public record VentaAnulacionRequestDTO(
        @NotBlank @Size(max = 250) String motivo,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        @JsonDeserialize(using = EstadoObservado.class)
        @Schema(allowableValues = {"PENDIENTE", "PAGADO", "ANULADO"})
        @Pattern(regexp = "PENDIENTE|PAGADO|ANULADO", message = "Estado de cobro inválido")
        String estadoCobroEsperado,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        @JsonDeserialize(using = EstadoObservado.class)
        @Schema(implementation = EstadoServicio.class)
        String estadoServicioEsperado) {

    @JsonIgnore
    @AssertTrue(message = "Envíe ambos estados observados u omita los dos")
    public boolean isRevisionCompleta() {
        return (estadoCobroEsperado == null) == (estadoServicioEsperado == null);
    }

    @JsonIgnore
    @AssertTrue(message = "Estado de servicio inválido")
    public boolean isEstadoServicioValido() {
        return estadoServicioEsperado == null || Arrays.stream(EstadoServicio.values())
                .anyMatch(estado -> estado.name().equals(estadoServicioEsperado));
    }

    // Solo la omisión conserva el contrato anterior. Todo valor no textual llega a Bean Validation.
    static final class EstadoObservado extends JsonDeserializer<String> {
        @Override
        public String deserialize(JsonParser parser, DeserializationContext contexto) throws IOException {
            if (parser.hasToken(JsonToken.VALUE_STRING)) return parser.getText();
            parser.skipChildren();
            return "";
        }

        @Override
        public String getNullValue(DeserializationContext contexto) {
            return "";
        }

        @Override
        public String getAbsentValue(DeserializationContext contexto) {
            return null;
        }
    }
}
