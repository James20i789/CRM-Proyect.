package com.jamesrios.crm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jamesrios.crm.service.CacheConsultas;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;

class CacheDegradadaTest {
    @Test
    @SuppressWarnings("unchecked")
    void mantieneLaRespuestaAnteFalloDeLecturaOEscrituraRedis() {
        var redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valores = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(valores);
        var db = mock(JdbcTemplate.class);
        when(db.queryForObject(anyString(), eq(String.class))).thenReturn("prueba:1");
        var metricas = new SimpleMeterRegistry();
        var cache = new CacheConsultas(redis, db, new ObjectMapper(), metricas);
        var caida = new RedisConnectionFailureException("Prueba");
        when(valores.get(anyString())).thenThrow(caida).thenReturn(null);
        doThrow(caida).when(valores).set(anyString(), anyString(), eq(Duration.ofSeconds(60)));
        assertThat(cache.obtener("catalogo", "", Integer.class, () -> 12)).isEqualTo(12);
        assertThat(cache.obtener("catalogo", "", Integer.class, () -> 13)).isEqualTo(13);
        assertThat(
                        metricas.get("crm.cache.consultas")
                                .tags("recurso", "catalogo", "resultado", "redis_no_disponible")
                                .counter()
                                .count())
                .isEqualTo(2);
    }
}
