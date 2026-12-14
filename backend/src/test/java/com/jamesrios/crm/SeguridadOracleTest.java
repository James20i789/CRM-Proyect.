package com.jamesrios.crm;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jamesrios.crm.config.JwtConfig;
import com.jamesrios.crm.entity.Rol.Codigo;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Instant;
import java.util.*;

@EnabledIfEnvironmentVariable(named = "CRM_TEST_ORACLE", matches = "true")
@ActiveProfiles("prod")
@SpringBootTest
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SeguridadOracleTest extends ClaveJwtPrueba {
    private static final String API = "/api/v1/";
    private final String prefijo = "test." + UUID.randomUUID() + ".";
    private final String clave = UUID.randomUUID().toString();
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired BCryptPasswordEncoder bcrypt;
    @Autowired JwtEncoder encoder;

    String nombre(Codigo rol) {
        return prefijo + rol.name().toLowerCase(Locale.ROOT);
    }

    @BeforeAll
    void crearCuentas() {
        String hash = bcrypt.encode(clave);
        for (var rol : Codigo.values()) {
            jdbc.update(
                    "insert into USUARIO (NOMBRE_USUARIO, CLAVE_HASH, ROL_ID, ACTIVO) select ?, ?,"
                        + " ID, 1 from ROL where CODIGO = ?",
                    nombre(rol),
                    hash,
                    rol.name());
        }
    }

    @AfterAll
    void limpiar() {
        for (var rol : Codigo.values())
            jdbc.update("delete from USUARIO where NOMBRE_USUARIO = ?", nombre(rol));
    }

    ResultActions login(String usuario, String password) throws Exception {
        String body = json.writeValueAsString(Map.of("usuario", usuario, "clave", password));
        return mvc.perform(
                post(API + "auth/login").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    String bearer(Codigo rol) throws Exception {
        var respuesta =
                login(nombre(rol), clave)
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.cuenta.rol").value(rol.name()))
                        .andExpect(jsonPath("$.expiraEn").isString())
                        .andExpect(jsonPath("$.cuenta.claveHash").doesNotExist())
                        .andReturn()
                        .getResponse();
        return "Bearer "
                + json.readTree(respuesta.getContentAsByteArray()).path("accessToken").asText();
    }

    void denegado(MockHttpServletRequestBuilder req, String token) throws Exception {
        mvc.perform(req.header("Authorization", token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("ACCESO_DENEGADO"))
                .andExpect(jsonPath("$.traceId").isString());
    }

    @Test
    void requiereSesionYRechazaCredencialesInvalidas() throws Exception {
        mvc.perform(get(API + "cajas"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(jsonPath("$.traceId").isString());
        login(nombre(Codigo.ADMIN), "incorrecta")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        login("desconocido", clave)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        login(nombre(Codigo.CAJERO), "ñ".repeat(37)).andExpect(status().isBadRequest());
    }

    @Test
    void validaCaducidadYFirma() throws Exception {
        Instant ahora = Instant.now();
        var claims =
                JwtClaimsSet.builder()
                        .subject(nombre(Codigo.ADMIN))
                        .issuer(JwtConfig.EMISOR)
                        .issuedAt(ahora.minusSeconds(180))
                        .expiresAt(ahora.minusSeconds(60))
                        .claim("rol", "ADMIN")
                        .claim("uid", 1L)
                        .build();
        String caducado =
                encoder.encode(
                                JwtEncoderParameters.from(
                                        JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                        .getTokenValue();
        String valido = bearer(Codigo.ADMIN);
        int indice = valido.lastIndexOf('.') + 1;
        String alterado =
                valido.substring(0, indice)
                        + (valido.charAt(indice) == 'a' ? 'b' : 'a')
                        + valido.substring(indice + 1);
        for (String token : List.of("Bearer " + caducado, alterado)) {
            mvc.perform(get(API + "auth/me").header("Authorization", token))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        }
    }

    @Test
    void cuentaInactivaOCambioDeRolInvalidaElTokenEmitido() throws Exception {
        String nombre = nombre(Codigo.CAJERO);
        String token = bearer(Codigo.CAJERO);
        try {
            jdbc.update("update USUARIO set ACTIVO=0 where NOMBRE_USUARIO=?", nombre);
            mvc.perform(get(API + "auth/me").header("Authorization", token))
                    .andExpect(status().isUnauthorized());
            login(nombre, clave).andExpect(status().isUnauthorized());
            jdbc.update(
                    "update USUARIO set ACTIVO=1, ROL_ID=(select ID from ROL where CODIGO='COCINA')"
                        + " where NOMBRE_USUARIO=?",
                    nombre);
            mvc.perform(get(API + "cajas").header("Authorization", token))
                    .andExpect(status().isUnauthorized());
        } finally {
            jdbc.update(
                    "update USUARIO set ACTIVO=1, ROL_ID=(select ID from ROL where CODIGO='CAJERO')"
                        + " where NOMBRE_USUARIO=?",
                    nombre);
        }
    }

    @Test
    void consultarUnaConfirmacionExigeSesionYPermisoDeRegistro() throws Exception {
        String ruta = API + "ventas/confirmacion";
        String llave = UUID.randomUUID().toString();
        mvc.perform(get(ruta).header("Idempotency-Key", llave)).andExpect(status().isUnauthorized());
        denegado(get(ruta).header("Idempotency-Key", llave), bearer(Codigo.COCINA));
        for (var rol : List.of(Codigo.ADMIN, Codigo.CAJERO, Codigo.MESERO_VENDEDOR)) {
            mvc.perform(get(ruta).header("Idempotency-Key", llave).header("Authorization", bearer(rol)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.registrada").value(false));
        }
    }

    @Test
    void ajustesEHistorialSonExclusivosDeAdministracion() throws Exception {
        String ruta = API + "productos/1/ajustes";
        String confirmar = API + "productos/ajustes/confirmacion";
        String llave = UUID.randomUUID().toString();
        mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
        for (var rol : List.of(Codigo.COCINA, Codigo.MESERO_VENDEDOR, Codigo.CAJERO)) {
            String token = bearer(rol);
            denegado(get(ruta), token);
            denegado(post(ruta).header("Idempotency-Key", llave), token);
            denegado(get(confirmar).header("Idempotency-Key", llave), token);
        }
        mvc.perform(get(confirmar).header("Idempotency-Key", llave)
                        .header("Authorization", bearer(Codigo.ADMIN)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.registrado").value(false));
    }

    @Test
    void soloRolesDeCajaPuedenVerificarElCobroAlEntregar() throws Exception {
        String ruta = API + "ventas/cobros/confirmacion";
        String llave = UUID.randomUUID().toString();
        mvc.perform(get(ruta).header("Idempotency-Key", llave)).andExpect(status().isUnauthorized());
        for (var rol : List.of(Codigo.COCINA, Codigo.MESERO_VENDEDOR)) {
            denegado(get(ruta).header("Idempotency-Key", llave), bearer(rol));
        }
        for (var rol : List.of(Codigo.ADMIN, Codigo.CAJERO)) {
            mvc.perform(get(ruta).header("Idempotency-Key", llave).header("Authorization", bearer(rol)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.registrada").value(false))
                    .andExpect(jsonPath("$.venta").isEmpty());
        }
    }

    @Test
    void confirmacionDeMovimientoSoloParaRolesDeCaja() throws Exception {
        String ruta = API + "cajas/movimientos/confirmacion";
        String llave = UUID.randomUUID().toString();
        mvc.perform(get(ruta).header("Idempotency-Key", llave)).andExpect(status().isUnauthorized());
        for (var rol : List.of(Codigo.COCINA, Codigo.MESERO_VENDEDOR)) {
            denegado(get(ruta).header("Idempotency-Key", llave), bearer(rol));
        }
        for (var rol : List.of(Codigo.ADMIN, Codigo.CAJERO)) {
            mvc.perform(get(ruta).header("Idempotency-Key", llave).header("Authorization", bearer(rol)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.registrado").value(false));
        }
    }

    @Test
    void soloQuienesTomanPedidosPuedenVerLaDisponibilidad() throws Exception {
        String ruta = API + "catalogo/disponibilidad";
        mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
        denegado(get(ruta), bearer(Codigo.COCINA));
        for (var rol : List.of(Codigo.ADMIN, Codigo.CAJERO, Codigo.MESERO_VENDEDOR)) {
            mvc.perform(get(ruta).header("Authorization", bearer(rol)))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                    .andExpect(jsonPath("$.productos").isArray());
        }
    }

    @Test
    void adminYCajeroTienenFuncionesDistintas() throws Exception {
        for (var rol : List.of(Codigo.ADMIN, Codigo.CAJERO)) {
            String token = bearer(rol);
            mvc.perform(get(API + "auth/me").header("Authorization", token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.usuario").value(nombre(rol)))
                    .andExpect(jsonPath("$.rol").value(rol.name()));
            mvc.perform(get(API + "cajas").header("Authorization", token))
                    .andExpect(status().isOk());
            if (rol == Codigo.ADMIN) {
                mvc.perform(get("/actuator/metrics").header("Authorization", token)).andExpect(status().isOk());
                mvc.perform(get(API + "reportes/resumen-ventas").header("Authorization", token))
                        .andExpect(status().isOk());
            } else {
                denegado(get("/actuator/metrics"), token);
                denegado(get(API + "reportes/resumen-ventas"), token);
                denegado(put(API + "configuracion-negocio"), token);
                denegado(post(API + "productos"), token);
            }
        }
    }

    @Test
    void meseroPuedeTomarPedidosYConsultarEntregasSinCobrar() throws Exception {
        String token = bearer(Codigo.MESERO_VENDEDOR);
        for (String ruta :
                List.of("salon/caja", "salon/clientes", "salon/entregas", "catalogo/activo", "productos", "mesas")) {
            mvc.perform(get(API + ruta).header("Authorization", token)).andExpect(status().isOk());
        }
        for (String ruta : List.of("cajas", "ventas", "clientes", "reportes/metodos-pago"))
            denegado(get(API + ruta), token);
        denegado(post(API + "ventas/1/cobro"), token);
        denegado(post(API + "ventas/1/anulacion"), token);
        var immediate =
                """
{"cabecera":{"canal":"MOSTRADOR","modalidad":"INMEDIATO"},"detalles":[{"productoId":1,"cantidad":1}],"pagos":[]}
""";
        denegado(
                post(API + "ventas")
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(immediate),
                token);
    }

    @Test
    void cocinaSoloConsultaYPreparaComandas() throws Exception {
        String token = bearer(Codigo.COCINA);
        mvc.perform(get(API + "cocina/comandas").header("Authorization", token))
                .andExpect(status().isOk());
        for (String ruta :
                List.of("ventas", "clientes", "catalogo/activo", "comandas", "cajas/abierta", "salon/entregas"))
            denegado(get(API + ruta), token);
        denegado(patch(API + "salon/pedidos/1/entrega"), token);
        denegado(
                patch(API + "cocina/comandas/1/estado")
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estado\":\"ENTREGADO\"}"),
                token);
    }
}
