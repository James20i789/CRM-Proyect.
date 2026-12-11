package com.jamesrios.crm;

import static org.assertj.core.api.Assertions.assertThat;

import com.jamesrios.crm.service.CacheConsultas;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

@EnabledIfEnvironmentVariable(named = "CRM_TEST_ORACLE", matches = "true")
@EnabledIfEnvironmentVariable(named = "CRM_TEST_REDIS", matches = "true")
@ActiveProfiles("prod")
@SpringBootTest
@Import(PeticionesAdmin.class)
@AutoConfigureMockMvc
class CacheRedisOracleTest extends ClaveJwtPrueba {
    @Autowired CacheConsultas cache;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate transaccion;

    @Test
    void reutilizaLaLecturaEInvalidaSoloConCommit() {
        var filtro = UUID.randomUUID().toString();
        var cargas = new AtomicInteger();
        Supplier<Integer> consultar =
                () -> cache.obtener("prueba", filtro, Integer.class, cargas::incrementAndGet);
        String nombre = "Redis-" + filtro;
        try {
            assertThat(consultar.get()).isEqualTo(1);
            assertThat(consultar.get()).isEqualTo(1);
            transaccion.executeWithoutResult(
                    tx -> {
                        jdbc.update("insert into CATEGORIA (NOMBRE, ACTIVO) values (?,1)", nombre);
                        tx.setRollbackOnly();
                    });
            assertThat(consultar.get()).isEqualTo(1);
            jdbc.update("insert into CATEGORIA (NOMBRE, ACTIVO) values (?,1)", nombre);
            assertThat(consultar.get()).isEqualTo(2);
            assertThat(consultar.get()).isEqualTo(2);
        } finally {
            jdbc.update("delete from CATEGORIA where NOMBRE=?", nombre);
        }
    }
}
