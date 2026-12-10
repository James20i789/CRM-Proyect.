package com.jamesrios.crm.config;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;

import java.time.Duration;
import java.util.Base64;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

@Configuration
public class JwtConfig {
    public static final String EMISOR = "urn:jamesrios:crm";

    @Bean
    SecretKey claveJwt(@Value("${seguridad.jwt-clave}") String valor) {
        byte[] clave = Base64.getDecoder().decode(valor);
        if (clave.length < 32)
            throw new IllegalArgumentException("JWT_SECRET_BASE64 requiere al menos 32 bytes.");
        return new SecretKeySpec(clave, "HmacSHA256");
    }

    @Bean
    Duration vigenciaJwt(@Value("${seguridad.jwt-minutos}") int minutos) {
        if (minutos < 1 || minutos > 1440)
            throw new IllegalArgumentException("JWT_TTL_MINUTES debe estar entre 1 y 1440.");
        return Duration.ofMinutes(minutos);
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey clave) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(clave));
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey clave) {
        var decoder =
                NimbusJwtDecoder.withSecretKey(clave).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(
                new DelegatingOAuth2TokenValidator<>(
                        new JwtTimestampValidator(Duration.ZERO),
                        new JwtIssuerValidator(EMISOR),
                        new JwtClaimValidator<>("exp", java.util.Objects::nonNull)));
        return decoder;
    }

    @Bean
    BCryptPasswordEncoder claves() {
        return new BCryptPasswordEncoder(12);
    }
}
