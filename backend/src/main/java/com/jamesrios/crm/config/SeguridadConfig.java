package com.jamesrios.crm.config;

import com.jamesrios.crm.service.AuthService;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.*;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Configuration
@EnableMethodSecurity
public class SeguridadConfig {
    private static final String API = "/api/v1/";
    private static final String[] CAJA = {"ADMIN", "CAJERO"};
    private static final String[] SALON = {"ADMIN", "CAJERO", "MESERO_VENDEDOR"};

    @Bean
    SecurityFilterChain api(
            HttpSecurity http,
            AuthService auth,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errores)
            throws Exception {
        AuthenticationEntryPoint sesion =
                (req, res, ex) -> errores.resolveException(req, res, null, ex);
        AccessDeniedHandler denegado =
                (req, res, ex) -> errores.resolveException(req, res, null, ex);
        return http.csrf(c -> c.disable())
                .cors(Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(c -> c.disable())
                .authorizeHttpRequests(
                        r ->
                                r.requestMatchers(HttpMethod.POST, API + "auth/login")
                                        .permitAll()
                                        .requestMatchers(
                                                HttpMethod.GET,
                                                "/swagger-ui/**",
                                                "/swagger-ui.html",
                                                "/v3/api-docs",
                                                "/v3/api-docs/**")
                                        .permitAll()
                                        .requestMatchers(
                                                HttpMethod.GET,
                                                API + "auth/me",
                                                API + "configuracion-negocio")
                                        .authenticated()
                                        .requestMatchers(HttpMethod.GET, API + "comandas")
                                        .hasAnyRole(CAJA)
                                        .requestMatchers(HttpMethod.GET, API + "cocina/comandas")
                                        .hasAnyRole("ADMIN", "CAJERO", "COCINA")
                                        .requestMatchers(
                                                HttpMethod.PATCH, API + "cocina/comandas/*/estado")
                                        .hasAnyRole("ADMIN", "CAJERO", "COCINA")
                                        .requestMatchers(
                                                HttpMethod.GET,
                                                API + "catalogo/activo",
                                                API + "catalogo/disponibilidad",
                                                API + "ventas/confirmacion",
                                                API + "mesas",
                                                API + "salon/**",
                                                API + "productos",
                                                API + "combos",
                                                API + "modificadores")
                                        .hasAnyRole(SALON)
                                        .requestMatchers(HttpMethod.POST, API + "ventas")
                                        .hasAnyRole(SALON)
                                        .requestMatchers(
                                                HttpMethod.PATCH, API + "salon/pedidos/*/entrega")
                                        .hasAnyRole(SALON)
                                        .requestMatchers(
                                                API + "cajas",
                                                API + "cajas/**",
                                                API + "ventas",
                                                API + "ventas/**",
                                                API + "clientes",
                                                API + "clientes/**")
                                        .hasAnyRole(CAJA)
                                        .requestMatchers(
                                                HttpMethod.GET,
                                                API + "crm/segmentacion",
                                                API + "crm/alertas",
                                                API + "crm/clientes/*/perfil-360")
                                        .hasAnyRole(CAJA)
                                        .requestMatchers(API + "**")
                                        .hasRole("ADMIN")
                                        .requestMatchers(HttpMethod.GET, "/actuator", "/actuator/health", "/actuator/metrics", "/actuator/metrics/**")
                                        .hasRole("ADMIN")
                                        .anyRequest()
                                        .denyAll())
                .exceptionHandling(
                        e -> e.authenticationEntryPoint(sesion).accessDeniedHandler(denegado))
                .oauth2ResourceServer(
                        s ->
                                s.authenticationEntryPoint(sesion)
                                        .accessDeniedHandler(denegado)
                                        .jwt(j -> j.jwtAuthenticationConverter(auth::autenticar)))
                .build();
    }
}
