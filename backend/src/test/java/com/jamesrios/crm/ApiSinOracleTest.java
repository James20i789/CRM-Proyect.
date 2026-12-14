package com.jamesrios.crm;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.time.Instant;
import com.jamesrios.crm.config.JwtConfig;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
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
        "spring.datasource.username=prueba", "spring.datasource.password=${random.uuid}",
        "spring.datasource.hikari.connection-timeout=400"
})
@org.springframework.context.annotation.Import(PeticionesAdmin.class)
@AutoConfigureMockMvc
class ApiSinOracleTest extends ClaveJwtPrueba {
    private static final String CONFIG = "/api/v1/configuracion-negocio";
    @Autowired MockMvc mvc;
    @Autowired JwtEncoder encoder;

    @Test
    void cuentaNoVerificableDevuelve503ConTraza() throws Exception {
        Instant ahora = Instant.now();
        var claims = JwtClaimsSet.builder().issuer(JwtConfig.EMISOR).subject("prueba")
                .issuedAt(ahora).expiresAt(ahora.plusSeconds(60)).claim("uid", 1L).claim("rol", "ADMIN").build();
        var jwt = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims));
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + jwt.getTokenValue()))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.codigo").value("ORACLE_NO_DISPONIBLE"))
                .andExpect(jsonPath("$.traceId").isString());
    }

    @Test
    void corsSoloAceptaElOrigenAngularYLasCabecerasDelPos() throws Exception {
        String ruta = "/api/v1/ventas";
        mvc.perform(options(ruta).header("Origin", "http://localhost:4200")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "Content-Type,Idempotency-Key,Authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:4200"))
                .andExpect(header().string("Access-Control-Allow-Headers", org.hamcrest.Matchers.containsString("Idempotency-Key")))
                .andExpect(header().string("Access-Control-Allow-Headers", org.hamcrest.Matchers.containsString("Authorization")))
                .andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));
        mvc.perform(options(ruta).header("Origin", "http://localhost:4200.example.org")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden()).andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
        mvc.perform(options(ruta).header("Origin", "http://localhost:4200")
                        .header("Access-Control-Request-Method", "TRACE"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/crm/alertas").param("mes", "13").header("Origin", "http://localhost:4200"))
                .andExpect(status().isBadRequest())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:4200"))
                .andExpect(header().string("Access-Control-Expose-Headers", org.hamcrest.Matchers.containsString("X-Trace-Id")))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    @Test
    void filtrosInvalidosDevuelven400AntesDeConsultarOracle() throws Exception {
        for (String ruta : java.util.List.of("/reportes/resumen-ventas?desde=2025-04-01&hasta=2025-04-01",
                "/ventas?desde=2025-04-02&hasta=2025-04-01", "/ventas?metodoPago=CRIPTO",
                "/reportes/resumen-ventas?agrupacion=HORA", "/crm/segmentacion?orden=OTRO",
                "/crm/segmentacion?corte=ayer", "/crm/alertas?tipo=ALGO",
                "/reportes/stock-bajo?categoriaId=0", "/crm/clientes/0/perfil-360")) {
            mvc.perform(get("/api/v1" + ruta)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.traceId").isNotEmpty()).andExpect(jsonPath("$.campos").isNotEmpty());
        }
    }

    @Test
    void openApiPublicaLosFiltrosYErroresDeConsulta() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/ventas'].get.parameters[*].name", hasItem("segmento")))
                .andExpect(jsonPath("$.paths['/api/v1/reportes/resumen-ventas'].get.parameters[*].name", hasItem("hasta")))
                .andExpect(jsonPath("$.paths['/api/v1/crm/clientes/{id}/perfil-360'].get.responses['404']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/crm/alertas'].get.responses['400']").exists());
    }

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

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/ventas/confirmacion", "/api/v1/ventas/cobros/confirmacion"})
    void confirmacionExigeClaveYUnFalloDeOracleNoSignificaQueFalteElTicket(String ruta) throws Exception {
        mvc.perform(get(ruta)).andExpect(status().isBadRequest());
        mvc.perform(get(ruta).header("Idempotency-Key", "x".repeat(65)))
                .andExpect(status().isBadRequest());
        mvc.perform(get(ruta).header("Idempotency-Key", "intento"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("ORACLE_NO_DISPONIBLE"))
                .andExpect(jsonPath("$.registrada").doesNotExist());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['" + ruta + "'].get.responses['409']").exists());
    }

    @Test
    void referenciasParcialesODuplicadasSeRechazanAntesDeConsultarOracle() throws Exception {
        String venta = """
                {"cabecera":{"cajaId":1,"modalidad":"INMEDIATO","canal":"MOSTRADOR"},
                 "detalles":[{"comboId":7,"cantidad":1,"referencia":{"nombre":"Doble","precioUnitario":20,
                 "receta":[{"productoId":2,"cantidad":1}]}}],"pagos":[],
                 "condiciones":{"moneda":"PEN","tasaImpuesto":18,"total":20,"usaPuntos":false}}
                """;
        String item = "{\"productoId\":2,\"cantidad\":1}";
        for (String invalida : java.util.List.of(
                venta.replace("\"cajaId\":1,", ""),
                venta.replace(item, item + "," + item),
                venta.replace(item, ""),
                venta.replace("\"precioUnitario\":20", "\"precioUnitario\":20.001"),
                venta.replace("\"usaPuntos\":false", "\"usaPuntos\":true"),
                venta.replace("\"comboId\":7", "\"productoId\":7"),
                venta.replace("\"detalles\":[", "\"detalles\":[{\"productoId\":3,\"cantidad\":1},"))) {
            mvc.perform(post("/api/v1/ventas").header("Idempotency-Key", "prueba")
                            .contentType(MediaType.APPLICATION_JSON).content(invalida))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("VALIDACION"));
        }
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.components.schemas.VentaRequestDTO.properties.condiciones").exists())
                .andExpect(jsonPath("$.components.schemas.VentaDetalleRequestDTO.properties.referencia").exists())
                .andExpect(jsonPath("$.components.schemas.ReferenciaArticuloRequestDTO.properties.modificadores").exists())
                .andExpect(jsonPath("$.components.schemas.ReferenciaModificadorRequestDTO.properties.nombre.maxLength")
                        .value(80));
    }

    @Test
    void referenciasDeModificadoresDebenCoincidirConLosIdsDeCadaLinea() throws Exception {
        String venta = """
                {"cabecera":{"cajaId":1,"modalidad":"AL_ENTREGAR","canal":"MOSTRADOR"},
                 "detalles":[{"productoId":7,"cantidad":1,"modificadores":[3],
                   "referencia":{"nombre":"Café","precioUnitario":20,"receta":[],
                     "modificadores":[{"id":3,"nombre":"Sin azúcar"}]}}],
                 "pagos":[],"condiciones":{"moneda":"PEN","tasaImpuesto":0,"total":20,"usaPuntos":false}}
                """;
        String indicacion = "{\"id\":3,\"nombre\":\"Sin azúcar\"}";
        String sinRevision = """
                {"productoId":8,"cantidad":1,"modificadores":[4],
                 "referencia":{"nombre":"Té","precioUnitario":0,"receta":[]}}
                """;
        for (String invalida : java.util.List.of(
                venta.replace(indicacion, ""),
                venta.replace(indicacion, "null"),
                venta.replace(indicacion, indicacion + "," + indicacion),
                venta.replace("[3]", "[3,4]"),
                venta.replace("[3]", "[4]"),
                venta.replace("[3]", "null"),
                venta.replace("Sin azúcar", " "),
                venta.replace("Sin azúcar", "a".repeat(81)),
                venta.replace("\"detalles\":[", "\"detalles\":[" + sinRevision + ","))) {
            mvc.perform(post("/api/v1/ventas").header("Idempotency-Key", "prueba")
                            .contentType(MediaType.APPLICATION_JSON).content(invalida))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("VALIDACION"));
        }
    }

    @Test
    void disponibilidadNoInventaUnCatalogoVacioCuandoOracleFalla() throws Exception {
        mvc.perform(get("/api/v1/catalogo/disponibilidad"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("ORACLE_NO_DISPONIBLE"))
                .andExpect(jsonPath("$.productos").doesNotExist());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/catalogo/disponibilidad'].get.responses['503']").exists());
    }

    @Test
    void ajustesExigenClaveYValidanCadaDatoAntesDeLaTransaccion() throws Exception {
        String ruta = "/api/v1/productos/1/ajustes";
        String valido = """
                {"tipo":"SALIDA","cantidad":1,"motivo":"Merma"}
                """;
        mvc.perform(post(ruta).contentType(MediaType.APPLICATION_JSON).content(valido))
                .andExpect(status().isBadRequest());
        for (var invalido : java.util.List.of(valido.replace("Merma", "   "),
                valido.replace(":1", ":0"), valido.replace(":1", ":1.0001"),
                valido.replace("SALIDA", "OTRO"))) {
            mvc.perform(post(ruta).header("Idempotency-Key", "prueba")
                            .contentType(MediaType.APPLICATION_JSON).content(invalido))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/productos/{id}/ajustes'].post.responses['409']").exists());
    }

    @Test
    void confirmacionManualExigeClaveYNoConfundeIndisponibilidadConAusencia() throws Exception {
        String ruta = "/api/v1/cajas/movimientos/confirmacion";
        mvc.perform(get(ruta)).andExpect(status().isBadRequest());
        mvc.perform(get(ruta).header("Idempotency-Key", "x".repeat(65)))
                .andExpect(status().isBadRequest());
        mvc.perform(get(ruta).header("Idempotency-Key", "movimiento"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.registrado").doesNotExist());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/cajas/movimientos/confirmacion'].get.responses['409']").exists());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"contado\":100}",
        "{\"contado\":100,\"revisionLibro\":-1}",
        "{\"contado\":100,\"revisionLibro\":1.5}"
    })
    void rechazaCierreSinRevisionValida(String cuerpo) throws Exception {
        mvc.perform(post("/api/v1/cajas/1/cierre")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "cierre")
                        .content(cuerpo))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rechazaCamposDesconocidos() throws Exception {
        mvc.perform(put(CONFIG).contentType(MediaType.APPLICATION_JSON).content("{\"id\":2}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("JSON_INVALIDO"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        """
        {"cabecera":{"modalidad":"INMEDIATO","canal":"MOSTRADOR","puntosCanje":1.7},
         "detalles":[{"productoId":1,"cantidad":1}],"pagos":[]}
        """,
        """
        {"cabecera":{"modalidad":"INMEDIATO","canal":"MOSTRADOR"},
         "detalles":[{"productoId":1.8,"cantidad":1}],"pagos":[]}
        """
    })
    void noTruncaPuntosNiIdentificadores(String cuerpo) throws Exception {
        exigirJsonInvalido("/api/v1/ventas", cuerpo);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        """
        {"pagos":[{"metodo":"EFECTIVO","recibido":10,"recibido":20}]}
        """,
        """
        {"pagos":[{"metodo":"EFECTIVO","recibido":10}]} {"pagos":[]}
        """
    })
    void rechazaCobrosConCamposDuplicadosODosCuerpos(String cuerpo) throws Exception {
        exigirJsonInvalido("/api/v1/ventas/1/cobro", cuerpo);
    }

    private void exigirJsonInvalido(String ruta, String cuerpo) throws Exception {
        mvc.perform(post(ruta).header("Idempotency-Key", "prueba-json")
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("JSON_INVALIDO"))
                .andExpect(jsonPath("$.ruta").value(ruta))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    @Test
    void validaParametrosYErroresDeEnrutamiento() throws Exception {
        mvc.perform(get("/api/v1/clientes/0")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos[*].campo", hasItem("id")));
        mvc.perform(get("/api/v1/productos/texto")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("TIPO_INVALIDO"));
        mvc.perform(get("/api/v1/ruta-inexistente")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("HTTP_404"));
        mvc.perform(patch("/api/v1/categorias/1")).andExpect(status().isMethodNotAllowed())
                .andExpect(header().exists("Allow")).andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    @Test
    void publicaLosCincoContratosCrudYElErrorUniforme() throws Exception {
        var docs = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
        for (String recurso : java.util.List.of("categorias", "clientes", "productos", "combos", "modificadores")) {
            String coleccion = "$.paths['/api/v1/" + recurso + "']";
            String registro = "$.paths['/api/v1/" + recurso + "/{id}']";
            docs.andExpect(jsonPath(coleccion + ".get.responses['200']").exists())
                    .andExpect(jsonPath(coleccion + ".post.responses['201']").exists())
                    .andExpect(jsonPath(registro + ".get.responses['404']").exists())
                    .andExpect(jsonPath(registro + ".put.responses['400']").exists())
                    .andExpect(jsonPath(registro + ".delete.responses['204']").exists())
                    .andExpect(jsonPath(registro + ".put.responses['409'].content['application/json'].schema['$ref']")
                            .value("#/components/schemas/ApiErrorResponseDTO"));
        }
    }

    @Test
    void documentaOperacionesYPublicaSwagger() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/health'].get.responses['503']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/configuracion-negocio'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/configuracion-negocio'].put").exists())
                .andExpect(jsonPath("$.components.schemas.NegocioConfigRequestDTO").exists());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }
}
