package com.jamesrios.crm.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.micrometer.core.instrument.MeterRegistry;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.function.Supplier;

@Service
public class CacheConsultas {
    private static final Logger LOG = LoggerFactory.getLogger(CacheConsultas.class);
    private final StringRedisTemplate redis;
    private final JdbcTemplate oracle;
    private final ObjectMapper json;
    private final MeterRegistry metricas;

    public CacheConsultas(
            StringRedisTemplate redis,
            JdbcTemplate oracle,
            ObjectMapper json,
            MeterRegistry metricas) {
        this.redis = redis;
        this.oracle = oracle;
        this.json = json;
        this.metricas = metricas;
    }

    public <T> T obtener(String recurso, Object filtro, Class<T> tipo, Supplier<T> cargar) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) return cargar.get();
        String revision =
                oracle.queryForObject(
                        "select max(ORIGEN)||':'||to_char(sum(CONTADOR),'TM9') from REVISION_CACHE",
                        String.class);
        String clave = "crm:v1:" + revision + ":" + recurso + ":" + huella(filtro);
        String almacenado;
        try {
            almacenado = redis.opsForValue().get(clave);
        } catch (DataAccessException fallo) {
            degradacion(recurso, "lectura", fallo);
            contar(recurso, "lectura_oracle");
            return cargar.get();
        }
        if (almacenado != null) {
            try {
                T valor = json.readValue(almacenado, tipo);
                contar(recurso, "acierto");
                return valor;
            } catch (JsonProcessingException e) {
                contar(recurso, "incompatible");
            }
        }
        contar(recurso, "lectura_oracle");
        T valor = cargar.get();
        try {
            redis.opsForValue().set(clave, serializar(valor), Duration.ofSeconds(60));
        } catch (DataAccessException fallo) {
            degradacion(recurso, "escritura", fallo);
        }
        return valor;
    }

    private void degradacion(String recurso, String operacion, DataAccessException fallo) {
        contar(recurso, "redis_no_disponible");
        LOG.warn(
                "Redis indisponible durante {} de {} ({})",
                operacion,
                recurso,
                fallo.getClass().getSimpleName());
    }

    private String huella(Object filtro) {
        try {
            return HexFormat.of()
                    .formatHex(
                            MessageDigest.getInstance("SHA-256")
                                    .digest(serializar(filtro).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no está disponible", e);
        }
    }

    private String serializar(Object valor) {
        try {
            return json.writeValueAsString(valor);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("No se pudo serializar la consulta", e);
        }
    }

    private void contar(String recurso, String resultado) {
        metricas.counter("crm.cache.consultas", "recurso", recurso, "resultado", resultado)
                .increment();
    }
}
