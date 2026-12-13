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
        description = "U1.S1–S6 · Configuración, CRM, catálogo, POS y reportes empresariales"))
public class OpenApiConfig {
    @Bean
    OpenApiCustomizer autenticacion() {
        return api -> {
            api.getComponents().addSecuritySchemes("sesion", new io.swagger.v3.oas.models.security.SecurityScheme()
                    .type(io.swagger.v3.oas.models.security.SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT"));
            api.getPaths().forEach((ruta, path) -> path.readOperations().forEach(op -> {
                error(op.getResponses(), "401", "Credenciales inválidas o sesión caducada");
                if (!ruta.equals("/api/v1/auth/login")) {
                    op.addSecurityItem(new io.swagger.v3.oas.models.security.SecurityRequirement().addList("sesion"));
                    error(op.getResponses(), "403", "Permiso insuficiente");
                }
            }));
        };
    }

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

    @Bean
    OpenApiCustomizer contratoPos() {
        return api -> api.getPaths().forEach((ruta, path) -> {
            if (!(ruta.startsWith("/api/v1/cajas") || ruta.startsWith("/api/v1/ventas")
                    || ruta.startsWith("/api/v1/cocina/") || ruta.startsWith("/api/v1/salon/")
                    || ruta.equals("/api/v1/productos/{id}/ajustes")
                    || ruta.equals("/api/v1/productos/ajustes/confirmacion")
                    || ruta.equals("/api/v1/catalogo/disponibilidad")
                    || ruta.equals("/api/v1/mesas") || ruta.equals("/api/v1/comandas"))) {
                return;
            }
            path.readOperationsMap().forEach((metodo, operacion) -> {
                var respuestas = operacion.getResponses();
                if (ruta.endsWith("/confirmacion")) {
                    error(respuestas, "400", "Falta la clave de la solicitud o su formato es inválido");
                    error(respuestas, "409", "La clave pertenece a otra cuenta u operación");
                }
                if (metodo != PathItem.HttpMethod.GET || ruta.contains("{id}")) {
                    error(respuestas, "400", "Entrada inválida");
                    error(respuestas, "404", "Recurso o referencia inexistente");
                }
                if (metodo != PathItem.HttpMethod.GET || ruta.endsWith("/abierta")) {
                    error(respuestas, "409", "Estado de negocio incompatible o clave reutilizada");
                }
                error(respuestas, "503", "Oracle indisponible");
            });
        });
    }

    @Bean
    OpenApiCustomizer contratoConsultas() {
        return api -> api.getPaths().forEach((ruta, path) -> {
            if (ruta.startsWith("/api/v1/crm/") || ruta.startsWith("/api/v1/reportes/") || ruta.equals("/api/v1/ventas")) {
                var respuestas = path.getGet().getResponses();
                error(respuestas, "400", "Filtros inválidos");
                if (ruta.endsWith("/perfil-360")) {
                    error(respuestas, "404", "Cliente activo inexistente");
                }
                error(respuestas, "500", "Error interno");
                error(respuestas, "503", "Oracle indisponible");
            }
        });
    }

    private void error(ApiResponses respuestas, String estado, String descripcion) {
        var esquema = new Schema<>().$ref("#/components/schemas/ApiErrorResponseDTO");
        respuestas.addApiResponse(estado, new ApiResponse().description(descripcion)
                .content(new Content().addMediaType("application/json", new MediaType().schema(esquema))));
    }
}
