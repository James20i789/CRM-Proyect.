package com.jamesrios.crm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@EnabledIfEnvironmentVariable(named = "CRM_TEST_ORACLE", matches = "true")
@ActiveProfiles("prod")
@SpringBootTest
@org.springframework.context.annotation.Import(PeticionesAdmin.class)
@AutoConfigureMockMvc
class MaestrosOracleTest extends ClaveJwtPrueba {
    private static final String API = "/api/v1/";
    private static final Map<String, String> TABLAS = Map.of("combos", "COMBO", "productos", "PRODUCTO",
            "categorias", "CATEGORIA", "clientes", "CLIENTE", "modificadores", "MODIFICADOR");
    private static final long AUSENTE = 999999999999L;

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    private final String prefijo = "Prueba-" + UUID.randomUUID() + "-";
    private final Map<String, List<Long>> creados = new HashMap<>();

    // Cada petición usa su propia transacción. Se limpian exclusivamente los ID creados por este caso.
    @AfterEach
    void retirarDatosDePrueba() {
        for (String recurso : List.of("combos", "productos", "categorias", "clientes", "modificadores")) {
            for (long id : creados.getOrDefault(recurso, List.of())) {
                if (recurso.equals("combos")) {
                    jdbc.update("delete from COMBO_ITEM where COMBO_ID = ?", id);
                }
                jdbc.update("delete from " + TABLAS.get(recurso) + " where ID = ?", id);
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"categorias", "clientes", "productos", "combos", "modificadores"})
    void cicloCrudCompleto(String recurso) throws Exception {
        ObjectNode dto = switch (recurso) {
            case "productos" -> producto(categoria());
            case "combos" -> combo(productoNuevo(categoria()), 2);
            default -> nombre("Original");
        };
        long id = crear(recurso, dto);
        String ruta = API + recurso + "/" + id;
        var consulta = ejecutar(get(ruta), 200);
        assertThat(consulta.path("activo").asBoolean()).isTrue();
        assertThat(listado(recurso)).contains(id);

        dto.put("nombre", prefijo + "Editado");
        if (recurso.equals("productos")) dto.remove("stockActual");
        ejecutar(conDto(put(ruta), dto), 200);
        assertThat(ejecutar(get(ruta), 200).path("nombre").asText()).isEqualTo(prefijo + "Editado");
        ejecutar(delete(ruta), 204);
        assertThat(listado(recurso)).doesNotContain(id);
        comprobarError(get(ruta), 404, "RECURSO_AUSENTE");
        assertThat(jdbc.queryForObject("select ACTIVO from " + TABLAS.get(recurso) + " where ID = ?",
                Integer.class, id)).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"categorias", "modificadores"})
    void oracleProtegeNombresNormalizadosEnAltaYEdicion(String recurso) throws Exception {
        crear(recurso, nombre("Miel"));
        long otro = crear(recurso, nombre("Otro"));
        var duplicado = json.createObjectNode().put("nombre", " " + (prefijo + "Miel").toUpperCase(Locale.ROOT) + " ");
        comprobarError(conDto(post(API + recurso), duplicado), 409, "DUPLICADO");
        comprobarError(conDto(put(API + recurso + "/" + otro), duplicado), 409, "DUPLICADO");
        assertThat(ejecutar(get(API + recurso + "/" + otro), 200).path("nombre").asText())
                .isEqualTo(prefijo + "Otro");
    }

    @Test
    void clienteNormalizaTelefonoYConservaSuPerfil() throws Exception {
        long id = crear("clientes", nombre("Camila"));
        long segundo = crear("clientes", nombre("Sin teléfono").put("telefono", "  "));
        String local = String.format(Locale.ROOT, "9%08d", id % 100000000);
        String agrupado = local.substring(0, 3) + "-" + local.substring(3, 6) + " " + local.substring(6);
        String preferencias = "Sin ají y con leche deslactosada. ".repeat(180);
        var dto = nombre("Camila").put("telefono", agrupado).put("documento", "DOC-1")
                .put("cumpleanos", "1992-02-29").put("direccion", "Calle Central 10")
                .put("preferencias", preferencias);
        ejecutar(conDto(put(API + "clientes/" + id), dto), 200);
        var perfil = ejecutar(get(API + "clientes/" + id), 200);
        assertThat(perfil.path("telefono").asText()).isEqualTo("+51" + local);
        assertThat(perfil.path("preferencias").asText()).isEqualTo(preferencias.strip());
        assertThat(perfil.path("cumpleanos").asText()).isEqualTo("1992-02-29");
        assertThat(perfil.path("documento").asText()).isEqualTo("DOC-1");
        assertThat(perfil.path("direccion").asText()).isEqualTo("Calle Central 10");
        var repetido = nombre("Otro").put("telefono", "+51 " + agrupado);
        comprobarError(conDto(put(API + "clientes/" + segundo), repetido), 409, "DUPLICADO");
        comprobarError(conDto(post(API + "clientes"), nombre("Inválido").put("telefono", "812345678")), 400, "VALIDACION");
    }

    @Test
    void productoValidaCategoriaYCalculaAlertaDeStock() throws Exception {
        long cat = categoria();
        var dto = producto(cat);
        dto.put("stockActual", 2).put("stockMinimo", 2);
        long id = crear("productos", dto);
        String ruta = API + "productos/" + id;
        var p = ejecutar(get(ruta), 200);
        assertThat(p.path("stockBajo").asBoolean()).isTrue();
        assertThat(p.path("categoriaId").asLong()).isEqualTo(cat);
        assertThat(p.path("categoriaNombre").asText()).isEqualTo(prefijo + "Categoria");
        assertThat(p.has("categoria")).isFalse();
        dto.put("controlaStock", false);
        var edicion = dto.deepCopy();
        edicion.remove("stockActual");
        assertThat(ejecutar(conDto(put(ruta), edicion), 200).path("stockBajo").asBoolean()).isFalse();
        dto.put("categoriaId", AUSENTE);
        comprobarError(conDto(put(ruta), edicion.put("categoriaId", AUSENTE)), 404, "RECURSO_AUSENTE");
        comprobarError(conDto(post(API + "productos"), dto), 404, "RECURSO_AUSENTE");
        comprobarError(delete(API + "categorias/" + cat), 409, "CATEGORIA_EN_USO");
        dto.put("categoriaId", cat).put("precioFinal", -1);
        comprobarError(conDto(post(API + "productos"), dto), 400, "VALIDACION");
    }

    @Test
    void recetaSeReemplazaSinCiclosYNuncaQuedaParcial() throws Exception {
        long cat = categoria();
        long a = productoNuevo(cat);
        long b = productoNuevo(cat);
        long c = productoNuevo(cat);
        var dto = combo(a, 1);
        dto.withArray("items").add(item(b, 2));
        long id = crear("combos", dto);
        String ruta = API + "combos/" + id;
        var modificada = combo(a, 3);
        modificada.withArray("items").add(item(c, 4));
        ejecutar(conDto(put(ruta), modificada), 200);
        var antes = ejecutar(get(ruta), 200);
        assertThat(antes.path("items").size()).isEqualTo(2);
        assertThat(antes.at("/items/0/productoId").asLong()).isEqualTo(a);
        assertThat(antes.at("/items/0/cantidad").asInt()).isEqualTo(3);
        assertThat(antes.at("/items/1/productoId").asLong()).isEqualTo(c);
        assertThat(antes.at("/items/0").size()).isEqualTo(3);
        assertThat(antes.at("/items/0").has("productoNombre")).isTrue();
        assertThat(antes.at("/items/0").has("combo")).isFalse();
        comprobarError(delete(API + "productos/" + a), 409, "PRODUCTO_EN_USO");
        ejecutar(delete(API + "productos/" + b), 204);

        var invalida = combo(a, 8).put("nombre", "Cambio rechazado");
        invalida.withArray("items").add(item(AUSENTE, 1));
        comprobarError(conDto(put(ruta), invalida), 404, "RECURSO_AUSENTE");
        assertThat(ejecutar(get(ruta), 200)).isEqualTo(antes);
        var repetido = combo(a, 2);
        repetido.withArray("items").add(item(a, 1));
        comprobarError(conDto(post(API + "combos"), repetido), 409, "PRODUCTO_REPETIDO");
        ejecutar(delete(ruta), 204);
        ejecutar(delete(API + "productos/" + a), 204);
    }

    @Test
    void rechazaColeccionesVaciasLineasNulasYCantidadesInvalidas() throws Exception {
        var dto = nombre("Receta").put("precioFinal", 18);
        dto.putArray("items");
        comprobarError(conDto(post(API + "combos"), dto), 400, "VALIDACION");
        dto.withArray("items").addNull();
        comprobarError(conDto(post(API + "combos"), dto), 400, "VALIDACION");
        dto.putArray("items").add(item(1, 0));
        comprobarError(conDto(post(API + "combos"), dto), 400, "VALIDACION");
    }

    @Test
    void referenciasInactivasSonInaccesibles() throws Exception {
        long cat = categoria();
        long prod = productoNuevo(cat);
        ejecutar(delete(API + "productos/" + prod), 204);
        ejecutar(delete(API + "categorias/" + cat), 204);
        comprobarError(conDto(post(API + "productos"), producto(cat)), 404, "RECURSO_AUSENTE");
        comprobarError(conDto(post(API + "combos"), combo(prod, 1)), 404, "RECURSO_AUSENTE");
    }

    @Test
    void dosSolicitudesConcurrentesConservanLaIntegridadDeCategoria() throws Exception {
        long cat = categoria();
        var salida = new CyclicBarrier(2);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            var alta = hilos.submit(() -> {
                salida.await(5, TimeUnit.SECONDS);
                return mvc.perform(conDto(post(API + "productos"), producto(cat))).andReturn().getResponse();
            });
            var baja = hilos.submit(() -> {
                salida.await(5, TimeUnit.SECONDS);
                return mvc.perform(delete(API + "categorias/" + cat)).andReturn().getResponse();
            });
            var respuesta = alta.get(15, TimeUnit.SECONDS);
            int estadoBaja = baja.get(15, TimeUnit.SECONDS).getStatus();
            if (respuesta.getStatus() == 201) {
                long id = json.readTree(respuesta.getContentAsByteArray()).path("id").asLong();
                anotar("productos", id);
                assertThat(estadoBaja).isEqualTo(409);
                ejecutar(get(API + "categorias/" + cat), 200);
            } else {
                assertThat(respuesta.getStatus()).isEqualTo(404);
                assertThat(estadoBaja).isEqualTo(204);
            }
        }
    }

    private ObjectNode nombre(String valor) {
        return json.createObjectNode().put("nombre", prefijo + valor);
    }

    private long categoria() throws Exception { return crear("categorias", nombre("Categoria")); }
    private long productoNuevo(long cat) throws Exception { return crear("productos", producto(cat)); }

    private ObjectNode producto(long cat) {
        return nombre("Producto").put("categoriaId", cat).put("precioFinal", 12.50)
                .put("controlaStock", true).put("stockActual", 5).put("stockMinimo", 2);
    }

    private ObjectNode combo(long producto, int cantidad) {
        var dto = nombre("Combo").put("precioFinal", 18);
        dto.putArray("items").add(item(producto, cantidad));
        return dto;
    }

    private ObjectNode item(long producto, int cantidad) {
        return json.createObjectNode().put("productoId", producto).put("cantidad", cantidad);
    }

    private void anotar(String recurso, long id) {
        creados.computeIfAbsent(recurso, clave -> new ArrayList<>()).add(id);
    }

    private long crear(String recurso, ObjectNode dto) throws Exception {
        var respuesta = mvc.perform(conDto(post(API + recurso), dto)).andExpect(status().isCreated())
                .andExpect(header().exists("Location")).andReturn().getResponse();
        long id = json.readTree(respuesta.getContentAsByteArray()).path("id").asLong();
        anotar(recurso, id);
        assertThat(respuesta.getHeader("Location")).endsWith(API + recurso + "/" + id);
        return id;
    }

    private List<Long> listado(String recurso) throws Exception {
        var filas = ejecutar(get(API + recurso), 200).get("items");
        assertThat(filas.isArray()).isTrue();
        return filas.findValues("id").stream().map(JsonNode::asLong).toList();
    }

    private MockHttpServletRequestBuilder conDto(MockHttpServletRequestBuilder peticion, ObjectNode dto) {
        return peticion.contentType(MediaType.APPLICATION_JSON).content(dto.toString());
    }

    private JsonNode ejecutar(MockHttpServletRequestBuilder peticion, int estado) throws Exception {
        var respuesta = mvc.perform(peticion).andExpect(status().is(estado))
                .andExpect(header().exists("X-Trace-Id")).andReturn().getResponse();
        return json.readTree(respuesta.getContentAsByteArray());
    }

    private void comprobarError(MockHttpServletRequestBuilder peticion, int estado, String codigo) throws Exception {
        var respuesta = mvc.perform(peticion).andExpect(status().is(estado)).andReturn().getResponse();
        var error = json.readTree(respuesta.getContentAsByteArray());
        assertThat(error.path("codigo").asText()).isEqualTo(codigo);
        assertThat(error.path("traceId").asText()).isNotBlank().isEqualTo(respuesta.getHeader("X-Trace-Id"));
    }
}
