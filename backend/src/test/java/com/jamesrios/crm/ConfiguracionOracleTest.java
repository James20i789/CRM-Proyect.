package com.jamesrios.crm;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@EnabledIfEnvironmentVariable(named = "CRM_TEST_ORACLE", matches = "true")
@ActiveProfiles("prod")
@SpringBootTest
@org.springframework.context.annotation.Import(PeticionesAdmin.class)
@AutoConfigureMockMvc
class ConfiguracionOracleTest extends ClaveJwtPrueba {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    @Test
    void oracleRespondeALaSondaDeSalud() throws Exception {
        mvc.perform(get("/api/v1/health")).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("UP"))
                .andExpect(jsonPath("$.baseDatos").value("ORACLE"));
    }

    @Test
    @Transactional
    void actualizaAmbasTablasYRecuperaElPerfil() throws Exception {
        String ruta = "/api/v1/configuracion-negocio";
        String json = """
                {"nombreComercial":"Café de prueba", "rubro":"CAFETERIA", "moneda":"PEN",
                 "tasaImpuesto":18.00, "prefijoTicket":"CAF", "zonaHoraria":"America/Lima",
                 "usaMesas":true, "usaComanda":true, "usaDelivery":false, "usaPuntos":true,
                 "gastoPorPunto":10, "valorPunto":0.50}
                """;
        mvc.perform(put(ruta).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(1));
        mvc.perform(get(ruta)).andExpect(status().isOk())
                .andExpect(jsonPath("$.nombreComercial").value("Café de prueba"))
                .andExpect(jsonPath("$.valorPunto").value(0.5))
                .andExpect(jsonPath("$.negocio").doesNotExist());
        assertThat(jdbc.queryForObject("SELECT USA_PUNTOS FROM NEGOCIO_CONFIG WHERE ID = 1",
                Integer.class)).isOne();
        assertThat(jdbc.queryForObject("SELECT GASTO_POR_PUNTO FROM REGLA_CRM WHERE NEGOCIO_ID = 1",
                Integer.class)).isEqualTo(10);
    }
}
