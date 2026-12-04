package com.jamesrios.crm.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import java.util.Set;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@OpenAPIDefinition(info = @Info(title = "CRM + Gestión de Ventas", version = "v1",
        description = "U1.S1–S3 · Salud de Oracle, configuración del negocio, CRM y catálogo"))
public class OpenApiConfig {
    @Bean
    OpenApiCustomizer erroresDeMaestros() {
        var colecciones = Set.of("/api/v1/categorias", "/api/v1/clientes", "/api/v1/productos",
                "/api/v1/combos", "/api/v1/modificadores");
        return api -> api.getPaths().forEach((ruta, path) -> {
            boolean porId = ruta.endsWith("/{id}");
            String coleccion = porId ? ruta.substring(0, ruta.length() - "/{id}".length()) : ruta;
            if (!colecciones.contains(coleccion)) {
                return;
            }
            path.readOperationsMap().forEach((metodo, operacion) -> {
                var respuestas = operacion.getResponses();
                boolean escritura = metodo != PathItem.HttpMethod.GET;
                if (porId || escritura) {
                    error(respuestas, "400", "Datos de entrada inválidos");
                }
                if (porId || (metodo == PathItem.HttpMethod.POST
                        && (coleccion.endsWith("/productos") || coleccion.endsWith("/combos")))) {
                    error(respuestas, "404", "Registro o referencia activa inexistente");
                }
                if (escritura) {
                    error(respuestas, "409", "Duplicado o conflicto con un registro dependiente");
                }
                error(respuestas, "503", "Oracle indisponible");
                error(respuestas, "500", "Error interno");
            });
        });
    }

    private void error(ApiResponses respuestas, String estado, String descripcion) {
        var esquema = new Schema<>().$ref("#/components/schemas/ApiErrorResponseDTO");
        respuestas.addApiResponse(estado, new ApiResponse().description(descripcion)
                .content(new Content().addMediaType("application/json", new MediaType().schema(esquema))));
    }
}
