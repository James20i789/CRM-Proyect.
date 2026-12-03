package com.jamesrios.crm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("dev")
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:oracle:thin:@//127.0.0.1:1/INACCESIBLE",
        "spring.datasource.username=prueba", "spring.datasource.password=prueba",
        "spring.datasource.hikari.connection-timeout=400"
})
@AutoConfigureMockMvc
class ApiSinOracleTest {
    private static final String CONFIG = "/api/v1/configuracion-negocio";
    @Autowired MockMvc mvc;

    @Test
    void saludInformaIndisponibilidadReal() throws Exception {
        mvc.perform(get("/api/v1/health")).andExpect(status().isServiceUnavailable())
                .andExpect(header().exists("X-Trace-Id"))
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andExpect(jsonPath("$.codigo").value("ORACLE_NO_DISPONIBLE"));
    }

    @Test
    void leerConfiguracionSinOracleDevuelve503() throws Exception {
        mvc.perform(get(CONFIG)).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.ruta").value(CONFIG));
    }

    @Test
    void camposRequeridosSeValidanAntesDeAbrirLaTransaccion() throws Exception {
        mvc.perform(put(CONFIG).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos[*].campo", hasItem("usaPuntos")))
                .andExpect(jsonPath("$.campos[*].campo", hasItem("nombreComercial")));
    }

    @Test
    void validaMonedaZonaTasaYEquivalencias() throws Exception {
        String json = """
                {"nombreComercial":"Café", "rubro":"CAFETERIA", "moneda":"ZZZ",
                 "tasaImpuesto":101, "prefijoTicket":"T", "zonaHoraria":"Zona/invalida",
                 "usaMesas":false, "usaComanda":false, "usaDelivery":false, "usaPuntos":true}
                """;
        mvc.perform(put(CONFIG).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos[*].campo", hasItem("monedaReconocida")))
                .andExpect(jsonPath("$.campos[*].campo", hasItem("zonaReconocida")))
                .andExpect(jsonPath("$.campos[*].campo", hasItem("tasaImpuesto")))
                .andExpect(jsonPath("$.campos[*].campo", hasItem("reglaPuntosValida")));
    }

    @Test
    void rechazaCamposDesconocidos() throws Exception {
        mvc.perform(put(CONFIG).contentType(MediaType.APPLICATION_JSON).content("{\"id\":2}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("JSON_INVALIDO"));
    }

    @Test
    void documentaLasTresOperacionesYPublicaSwagger() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/health'].get.responses['503']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/configuracion-negocio'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/configuracion-negocio'].put").exists())
                .andExpect(jsonPath("$.components.schemas.NegocioConfigRequestDTO").exists());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }
}
