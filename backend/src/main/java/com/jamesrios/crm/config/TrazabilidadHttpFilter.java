package com.jamesrios.crm.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.*;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@org.springframework.core.annotation.Order(org.springframework.core.Ordered.HIGHEST_PRECEDENCE)
@Component
public class TrazabilidadHttpFilter extends OncePerRequestFilter {
    private static final Logger LOG = LoggerFactory.getLogger(TrazabilidadHttpFilter.class);

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String traceId = UUID.randomUUID().toString();
        response.setHeader("X-Trace-Id", traceId);
        try (var contexto = MDC.putCloseable("traceId", traceId)) {
            long inicio = System.nanoTime();
            try {
                chain.doFilter(request, response);
            } finally {
                LOG.atInfo().addKeyValue("capa", "http")
                        .addKeyValue("metodo", request.getMethod())
                        .addKeyValue("ruta", request.getRequestURI())
                        .addKeyValue("status", response.getStatus())
                        .addKeyValue("duracionMs", (System.nanoTime() - inicio) / 1_000_000)
                        .log("Petición finalizada");
            }
        }
    }
}
