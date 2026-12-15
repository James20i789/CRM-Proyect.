package com.jamesrios.crm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jamesrios.crm.repository.pos.InsertOracle;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;

@EnabledIfEnvironmentVariable(named = "CRM_TEST_ORACLE", matches = "true")
@ActiveProfiles("prod")
@SpringBootTest
@org.springframework.context.annotation.Import(PeticionesAdmin.class)
@AutoConfigureMockMvc
class PosOracleTest extends ClaveJwtPrueba {
    static final String API = "/api/v1/";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired InsertOracle insertar;
    @Autowired TransactionTemplate transacciones;
    final String prefijo = "p3-" + UUID.randomUUID() + "-";
    final List<Long> productos = new ArrayList<>();
    ObjectNode original;
    long categoria, cliente, caja, combo, mesa, modificador;

    @BeforeEach
    void preparar() throws Exception {
        assertThat(numero("select count(*) from CAJA where ESTADO='ABIERTA'"))
                .as("Ejecute los tests en un esquema de pruebas sin caja abierta")
                .isZero();
        original = (ObjectNode) leer("configuracion-negocio");
        original.remove("id");
        var config = original.deepCopy();
        config.put("tasaImpuesto", 18)
                .put("usaPuntos", true)
                .put("gastoPorPunto", 10)
                .put("valorPunto", 1)
                .put("usaMesas", true)
                .put("usaComanda", true)
                .put("usaDelivery", true);
        enviar(put(API + "configuracion-negocio"), config, 200, clave());
        categoria = insertar.insertar("insert into CATEGORIA(NOMBRE,ACTIVO) values (?,1)", prefijo);
        cliente =
                insertar.insertar(
                        "insert into CLIENTE(NOMBRE,DIRECCION,ACTIVO) values (?,'Calle Uno',1)",
                        prefijo);
    }

    @AfterEach
    void limpiarSoloDatosDelCaso() throws Exception {
        if (caja != 0) {
            String ventas = "select ID from VENTA where CAJA_ID=?";
            String pedidos = "select ID from PEDIDO where CAJA_ID=?";
            db.update("delete from BITACORA_EVENTO where EVENTO='CIERRE_CAJA' and REGISTRO_ID=?", caja);
            db.update("delete from BITACORA_EVENTO where EVENTO='ANULACION' and REGISTRO_ID in (" + pedidos + ")", caja);
            for (String grupo : List.of("VENTA", "PEDIDO")) {
                String sub = grupo.equals("VENTA") ? ventas : pedidos;
                String lineas =
                        "select ID from "
                                + grupo
                                + "_DETALLE where "
                                + grupo
                                + "_ID in ("
                                + sub
                                + ")";
                for (String hijos : List.of("_DET_MOD", "_COMPONENTE")) {
                    db.update(
                            "delete from "
                                    + grupo
                                    + hijos
                                    + " where DETALLE_ID in ("
                                    + lineas
                                    + ")",
                            caja);
                }
                db.update(
                        "delete from " + grupo + "_DETALLE where " + grupo + "_ID in (" + sub + ")",
                        caja);
            }
            db.update("delete from MOV_CAJA where CAJA_ID=?", caja);
            db.update("delete from MOV_PUNTOS where VENTA_ID in (" + ventas + ")", caja);
            db.update("delete from VENTA_PAGO where VENTA_ID in (" + ventas + ")", caja);
            db.update("delete from VENTA where CAJA_ID=?", caja);
            db.update("delete from PEDIDO where CAJA_ID=?", caja);
            db.update("delete from CAJA where ID=?", caja);
        }
        db.update("delete from SOLICITUD_POS where CLAVE like ?", prefijo + "%");
        db.update("delete from CLIENTE_METRICA where CLIENTE_ID=?", cliente);
        db.update("delete from CLIENTE where ID=?", cliente);
        db.update("delete from COMBO_ITEM where COMBO_ID=?", combo);
        db.update("delete from COMBO where ID=?", combo);
        for (long id : productos) {
            db.update("delete from AJUSTE_STOCK where PRODUCTO_ID=?", id);
            db.update("delete from PRODUCTO where ID=?", id);
        }
        db.update("delete from CATEGORIA where ID=?", categoria);
        db.update("delete from MESA where ID=?", mesa);
        db.update("delete from MODIFICADOR where ID=?", modificador);
        if (original != null) {
            enviar(put(API + "configuracion-negocio"), original, 200, clave());
        }
    }

    @Test
    void precioModificadoEnSegundaLineaRevierteLaPrimeraYNoConsumeLaClave() throws Exception {
        abrir();
        long a = producto(12, 4), b = producto(15, 3);
        var dto = conReferencia(a, 12, "INMEDIATO");
        var segunda = linea(b, 1);
        segunda.set("referencia", referencia(18));
        dto.withArray("detalles").add(segunda);
        dto.withObject("/condiciones").put("total", 30);
        pagos(dto, pago("EFECTIVO", 30));
        String llave = clave();
        var antes = conteos();
        var error = enviar(post(API + "ventas"), dto, 409, llave);
        assertThat(error.path("codigo").asText()).isEqualTo("ARTICULO_MODIFICADO");
        assertThat(conteos()).isEqualTo(antes);
        assertThat(disponible(a)).isEqualByComparingTo("4");
        assertThat(disponible(b)).isEqualByComparingTo("3");
        dinero(leer("cajas/abierta"), "esperado", "100");
        mvc.perform(get(API + "ventas/confirmacion").header("Idempotency-Key", llave))
                .andExpect(status().isOk()).andExpect(jsonPath("$.registrada").value(false));

        segunda.set("referencia", referencia(15));
        dto.withObject("/condiciones").put("total", 27);
        var venta = enviar(post(API + "ventas"), dto, 201, llave);
        dinero(venta, "total", "27");
        dinero(venta, "vuelto", "3");
        db.update("update PRODUCTO set PRECIO_FINAL=24 where ID=?", b);
        assertThat(enviar(post(API + "ventas"), dto, 201, llave)).isEqualTo(venta);
        assertThat(stock(a)).isEqualByComparingTo("3");
        assertThat(stock(b)).isEqualByComparingTo("2");
        dinero(leer("cajas/abierta"), "esperado", "127");
        dto.withObject("/condiciones").put("total", 28);
        assertThat(enviar(post(API + "ventas"), dto, 409, llave).path("codigo").asText())
                .isEqualTo("CLAVE_REUTILIZADA");
    }

    @Test
    void cambioDeIndicacionEnSegundaLineaRevierteReservasYPermiteCorregir() throws Exception {
        abrir();
        long p = producto(12, 4);
        modificador = insertar.insertar("insert into MODIFICADOR(NOMBRE,ACTIVO) values (?,1)", prefijo);
        var dto = conReferencia(p, 12, "INMEDIATO");
        var primera = dto.withObject("/detalles/0");
        primera.putArray("modificadores").add(modificador);
        primera.withObject("/referencia").putArray("modificadores").addObject()
                .put("id", modificador).put("nombre", prefijo);
        var segunda = primera.deepCopy().put("nota", "Para llevar");
        var seleccion = segunda.withObject("/referencia/modificadores/0");
        seleccion.put("nombre", "Indicación anterior");
        dto.withArray("detalles").add(segunda);
        dto.withObject("/condiciones").put("total", 24);
        pagos(dto, pago("EFECTIVO", 24));
        var antes = conteos();
        String llave = clave();
        var error = enviar(post(API + "ventas"), dto, 409, llave);
        assertThat(error.path("codigo").asText()).isEqualTo("MODIFICADOR_MODIFICADO");
        assertThat(conteos()).isEqualTo(antes);
        assertThat(disponible(p)).isEqualByComparingTo("4");
        dinero(leer("cajas/abierta"), "esperado", "100");
        mvc.perform(get(API + "ventas/confirmacion").header("Idempotency-Key", llave))
                .andExpect(status().isOk()).andExpect(jsonPath("$.registrada").value(false));

        seleccion.put("nombre", prefijo);
        var venta = enviar(post(API + "ventas"), dto, 201, llave);
        assertThat(venta.at("/detalles/1/nota").asText()).isEqualTo("Para llevar");
        assertThat(venta.at("/detalles/1/modificadores/0/nombre").asText()).isEqualTo(prefijo);
        db.update("update MODIFICADOR set ACTIVO=0 where ID=?", modificador);
        assertThat(enviar(post(API + "ventas"), dto, 201, llave)).isEqualTo(venta);
        seleccion.put("nombre", "Otra indicación");
        assertThat(enviar(post(API + "ventas"), dto, 409, llave).path("codigo").asText())
                .isEqualTo("CLAVE_REUTILIZADA");
        assertThat(stock(p)).isEqualByComparingTo("2");
        dinero(leer("cajas/abierta"), "esperado", "124");
    }

    @Test
    void bajaDeModificadorRechazaElPedidoSinReservarYRespetaElContratoAnterior() throws Exception {
        abrir();
        long p = producto(18, 5);
        modificador = insertar.insertar("insert into MODIFICADOR(NOMBRE,ACTIVO) values (?,0)", prefijo);
        var dto = conReferencia(p, 18, "AL_ENTREGAR");
        var linea = dto.withObject("/detalles/0");
        linea.putArray("modificadores").add(modificador);
        var referencia = linea.withObject("/referencia");
        referencia.putArray("modificadores").addObject().put("id", modificador).put("nombre", prefijo);
        var antes = conteos();
        assertThat(enviar(post(API + "ventas"), dto, 409, clave()).path("codigo").asText())
                .isEqualTo("MODIFICADOR_MODIFICADO");
        referencia.remove("modificadores");
        enviar(post(API + "ventas"), dto, 404, clave());
        assertThat(conteos()).isEqualTo(antes);
        assertThat(disponible(p)).isEqualByComparingTo("5");
    }

    @Test
    void recetaConMismoPrecioSeVerificaPorProductoYCantidadAntesDeReservar() throws Exception {
        abrir();
        long a = producto(12, 8), b = producto(15, 4);
        combo = insertar.insertar("insert into COMBO(NOMBRE,PRECIO_FINAL,ACTIVO) values (?,30,1)", prefijo);
        db.update("insert into COMBO_ITEM(COMBO_ID,PRODUCTO_ID,CANTIDAD) values (?,?,2)", combo, a);
        db.update("insert into COMBO_ITEM(COMBO_ID,PRODUCTO_ID,CANTIDAD) values (?,?,0.125)", combo, b);
        var dto = conReferencia(a, 30, "AL_ENTREGAR");
        var linea = dto.withObject("/detalles/0");
        linea.remove("productoId");
        linea.put("comboId", combo);
        var receta = linea.withObject("/referencia").withArray("receta");
        var antes = conteos();
        receta.addObject().put("productoId", b).put("cantidad", new BigDecimal("0.125"));
        assertThat(enviar(post(API + "ventas"), dto, 409, clave()).path("codigo").asText())
                .isEqualTo("ARTICULO_MODIFICADO");
        var item = receta.addObject().put("productoId", a).put("cantidad", 1);
        enviar(post(API + "ventas"), dto, 409, clave());
        assertThat(conteos()).isEqualTo(antes);
        item.put("cantidad", new BigDecimal("2.000"));
        var pedido = enviar(post(API + "ventas"), dto, 201, clave());
        assertThat(disponible(a)).isEqualByComparingTo("6");
        assertThat(disponible(b)).isEqualByComparingTo("3.875");
        long id = pedido.get("id").asLong();
        db.update("update COMBO set PRECIO_FINAL=99 where ID=?", combo);
        entregar(id);
        var cobro = nodo();
        pagos(cobro, pago("EFECTIVO", 30));
        dinero(enviar(post(API + "ventas/" + id + "/cobro"), cobro, 200, clave()), "total", "30");
    }

    @Test
    void condicionesYTotalSonComprobacionesNuncaPreciosImpuestosPorElCliente() throws Exception {
        abrir();
        long p = producto(18, 5);
        var antes = conteos();
        for (String campo : List.of("tasaImpuesto", "valorPunto", "gastoPorPunto", "total")) {
            var dto = conReferencia(p, 18, "AL_ENTREGAR");
            dto.withObject("/condiciones").put(campo, 2);
            String codigo = campo.equals("total") ? "TOTAL_MODIFICADO" : "CONDICIONES_MODIFICADAS";
            assertThat(enviar(post(API + "ventas"), dto, 409, clave()).path("codigo").asText())
                    .isEqualTo(codigo);
            assertThat(conteos()).isEqualTo(antes);
        }
        var dto = conReferencia(p, 18, "INMEDIATO");
        dto.withObject("/cabecera").put("descuento", 18);
        dto.withObject("/condiciones").put("total", 0);
        dinero(enviar(post(API + "ventas"), dto, 201, clave()), "total", "0");
        assertThat(stock(p)).isEqualByComparingTo("4");
        dinero(leer("cajas/abierta"), "esperado", "100");
    }

    @Test
    void consultarLaClaveRecuperaElTicketSinUnSegundoCobro() throws Exception {
        abrir();
        long productoId = producto(18, 5);
        String llave = clave();
        var dto = solicitud(productoId, "INMEDIATO");
        pagos(dto, pago("EFECTIVO", 20));
        var antes = conteos();
        mvc.perform(get(API + "ventas/confirmacion").header("Idempotency-Key", llave))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registrada").value(false))
                .andExpect(jsonPath("$.venta").isEmpty());
        assertThat(conteos()).isEqualTo(antes);

        var venta = enviar(post(API + "ventas"), dto, 201, llave);
        var despues = conteos();
        var respuesta = mvc.perform(get(API + "ventas/confirmacion").header("Idempotency-Key", llave))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registrada").value(true))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                .andReturn().getResponse();
        assertThat(json.readTree(respuesta.getContentAsByteArray()).get("venta")).isEqualTo(venta);
        assertThat(enviar(post(API + "ventas"), dto, 201, llave)).isEqualTo(venta);
        assertThat(conteos()).isEqualTo(despues);
        dinero(leer("cajas/abierta"), "esperado", "118");
        assertThat(stock(productoId)).isEqualByComparingTo("4");
        assertThat(metrica("NUM_COMPRAS")).isOne();
    }

    @Test
    void otraCuentaNoPuedeConsultarNiRepetirElRegistroAunqueTengaElMismoRol() throws Exception {
        abrir();
        long productoId = producto(18, 5);
        var dto = solicitud(productoId, "INMEDIATO");
        pagos(dto, pago("EFECTIVO", 18));
        String llave = clave();
        var venta = enviar(post(API + "ventas"), dto, 201, llave);
        for (var peticion : List.of(get(API + "ventas/confirmacion"),
                post(API + "ventas").contentType(MediaType.APPLICATION_JSON).content(dto.toString()))) {
            rechazarOtraCuenta(peticion, llave);
        }
        mvc.perform(get(API + "ventas/" + venta.path("id").asLong()).with(otroOperador()))
                .andExpect(status().isOk());
        assertThat(stock(productoId)).isEqualByComparingTo("4");
        dinero(leer("cajas/abierta"), "esperado", "118");
    }

    @Test
    void cobroMixtoSeRecuperaSoloPorSuClaveYCuentaInclusoDespuesDelCierre() throws Exception {
        abrir();
        long p = producto(18, 5);
        String registro = clave();
        long id = enviar(post(API + "ventas"), solicitud(p, "AL_ENTREGAR"), 201, registro).get("id").asLong();
        entregar(id);
        String cobro = API + "ventas/" + id + "/cobro";
        String confirmacion = API + "ventas/cobros/confirmacion";
        String llave = clave();
        var antes = conteos();
        mvc.perform(get(confirmacion).header("Idempotency-Key", registro))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.venta").doesNotExist());
        var cuerpo = nodo();
        pagos(cuerpo, pago("EFECTIVO", 1));
        enviar(post(cobro), cuerpo, 409, llave);
        mvc.perform(get(confirmacion).header("Idempotency-Key", llave))
                .andExpect(status().isOk()).andExpect(jsonPath("$.registrada").value(false));
        assertThat(conteos()).isEqualTo(antes);
        assertThat(stock(p)).isEqualByComparingTo("5");
        assertThat(disponible(p)).isEqualByComparingTo("4");

        pagos(cuerpo, pago("TARJETA", 10), pago("EFECTIVO", 12));
        var ticket = enviar(post(cobro), cuerpo, 200, llave);
        dinero(ticket, "vuelto", "4");
        dinero(leer("cajas/abierta"), "esperado", "108");
        cerrar(108, 200);
        var despues = conteos();
        rechazarOtraCuenta(get(confirmacion), llave);
        mvc.perform(get(API + "ventas/confirmacion").header("Idempotency-Key", llave))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.venta").doesNotExist());
        var resultado = mvc.perform(get(confirmacion).header("Idempotency-Key", llave))
                .andExpect(status().isOk()).andExpect(jsonPath("$.registrada").value(true))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                .andReturn().getResponse();
        assertThat(json.readTree(resultado.getContentAsByteArray()).get("venta")).isEqualTo(ticket);
        assertThat(enviar(post(cobro), cuerpo, 200, llave)).isEqualTo(ticket);
        assertThat(enviar(post(API + "ventas/" + (id + 1) + "/cobro"), cuerpo, 409, llave)
                .path("codigo").asText()).isEqualTo("CLAVE_REUTILIZADA");
        pagos(cuerpo, pago("EFECTIVO", 18));
        assertThat(enviar(post(cobro), cuerpo, 409, llave).path("codigo").asText())
                .isEqualTo("CLAVE_REUTILIZADA");
        assertThat(conteos()).isEqualTo(despues);
        assertThat(stock(p)).isEqualByComparingTo("4");
        assertThat(metrica("NUM_COMPRAS")).isOne();
    }

    @Test
    void cobroAnteriorAdmiteSoloElPostIdenticoDeLaCuentaOriginal() throws Exception {
        abrir();
        long p = producto(18, 5);
        long id = enviar(post(API + "ventas"), solicitud(p, "AL_ENTREGAR"), 201, clave()).get("id").asLong();
        entregar(id);
        String ruta = API + "ventas/" + id + "/cobro";
        String llave = clave();
        var dto = nodo();
        pagos(dto, pago("EFECTIVO", 18));
        var ticket = enviar(post(ruta), dto, 200, llave);
        var entrada = nodo().put("usuarioId", 1);
        entrada.set("datos", dto);
        var hash = java.security.MessageDigest.getInstance("SHA-256").digest(json.writeValueAsBytes(entrada));
        db.update("update SOLICITUD_POS set OPERACION=?, HUELLA=? where CLAVE=?",
                "COBRO/" + id, HexFormat.of().formatHex(hash), llave);
        mvc.perform(get(API + "ventas/cobros/confirmacion").header("Idempotency-Key", llave))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.venta").doesNotExist());
        rechazarOtraCuenta(post(ruta).contentType(MediaType.APPLICATION_JSON).content(dto.toString()), llave);
        assertThat(enviar(post(ruta), dto, 200, llave)).isEqualTo(ticket);
        dinero(leer("cajas/abierta"), "esperado", "118");
        assertThat(stock(p)).isEqualByComparingTo("4");
    }

    @Test
    void lasClavesDeEstadoCobroYAnulacionTambienPertenecenAlOperador() throws Exception {
        abrir();
        long productoId = producto(18, 5);
        var pedido = enviar(post(API + "ventas"), solicitud(productoId, "AL_ENTREGAR"), 201, clave());
        long id = pedido.path("id").asLong();
        String ruta = API + "ventas/" + id;
        var preparo = nodo().put("estado", "EN_PREPARACION");
        String preparar = clave();
        enviar(patch(ruta + "/estado"), preparo, 200, preparar);
        rechazarOtraCuenta(patch(ruta + "/estado")
                .contentType(MediaType.APPLICATION_JSON).content(preparo.toString()), preparar);
        estado(id, "LISTO", 200);
        estado(id, "ENTREGADO", 200);

        var pago = nodo();
        pagos(pago, pago("EFECTIVO", 18));
        String cobrar = clave();
        var ticket = enviar(post(ruta + "/cobro"), pago, 200, cobrar);
        assertThat(enviar(post(ruta + "/cobro"), pago, 200, cobrar)).isEqualTo(ticket);
        rechazarOtraCuenta(post(ruta + "/cobro")
                .contentType(MediaType.APPLICATION_JSON).content(pago.toString()), cobrar);
        String anular = clave();
        var razon = motivo();
        enviar(post(ruta + "/anulacion"), razon, 200, anular);
        rechazarOtraCuenta(post(ruta + "/anulacion")
                .contentType(MediaType.APPLICATION_JSON).content(razon.toString()), anular);
        dinero(leer("cajas/abierta"), "esperado", "100");
        assertThat(stock(productoId)).isEqualByComparingTo("5");
    }

    @Test
    void unaClaveHistoricaSinCuentaNoSeAtribuyeAlPrimerUsuarioQueLaConsulta() throws Exception {
        abrir();
        String llave = clave();
        var dto = solicitud(producto(18, 5), "INMEDIATO");
        pagos(dto, pago("EFECTIVO", 18));
        var venta = enviar(post(API + "ventas"), dto, 201, llave);
        db.update("update SOLICITUD_POS set OPERACION='REGISTRAR' where CLAVE=?", llave);
        mvc.perform(get(API + "ventas/confirmacion").header("Idempotency-Key", llave))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.venta").doesNotExist());
        enviar(post(API + "ventas"), dto, 409, llave);
        assertThat(leer("ventas/" + venta.path("id").asLong()).get("ticket")).isEqualTo(venta.get("ticket"));
        dinero(leer("cajas/abierta"), "esperado", "118");
    }

    private RequestPostProcessor otroOperador() {
        return jwt().jwt(j -> j.subject("segundo-operador").claim("uid", 2L).claim("rol", "ADMIN"))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }

    private void rechazarOtraCuenta(MockHttpServletRequestBuilder peticion, String llave)
            throws Exception {
        mvc.perform(peticion.with(otroOperador()).header("Idempotency-Key", llave))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CLAVE_REUTILIZADA"))
                .andExpect(jsonPath("$.venta").doesNotExist())
                .andExpect(jsonPath("$.movimiento").doesNotExist())
                .andExpect(jsonPath("$.ajuste").doesNotExist())
                .andExpect(jsonPath("$.motivo").doesNotExist())
                .andExpect(jsonPath("$.ticket").doesNotExist());
    }

    @Test
    void unPedidoAlEntregarTambienSeRecuperaSinRepetirLaReserva() throws Exception {
        abrir();
        String llave = clave();
        long productoId = producto(18, 1);
        var dto = solicitud(productoId, "AL_ENTREGAR");
        var pedido = enviar(post(API + "ventas"), dto, 201, llave);
        var despues = conteos();
        mvc.perform(get(API + "ventas/confirmacion").header("Idempotency-Key", llave))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.venta.id").value(pedido.get("id").asLong()))
                .andExpect(jsonPath("$.venta.estadoCobro").value("PENDIENTE"));
        assertThat(enviar(post(API + "ventas"), dto, 201, llave)).isEqualTo(pedido);
        assertThat(conteos()).isEqualTo(despues);
        dinero(leer("cajas/abierta"), "esperado", "100");
    }

    @Test
    void corregirDecimalesNoDuplicaElTicketNiMueveStockAntesDeTiempo() throws Exception {
        abrir();
        long productoId = producto(11, 2);
        var dto = solicitud(productoId, "INMEDIATO");
        var detalle = dto.withObject("/detalles/0");
        var efectivo = pago("EFECTIVO", 2);
        pagos(dto, efectivo);
        String solicitud = clave();
        var antes = conteos();

        detalle.put("cantidad", new BigDecimal("0.1251"));
        enviar(post(API + "ventas"), dto, 400, solicitud);
        detalle.put("cantidad", new BigDecimal("0.125"));
        efectivo.put("recibido", new BigDecimal("1.401"));
        enviar(post(API + "ventas"), dto, 400, solicitud);
        assertThat(conteos()).isEqualTo(antes);
        assertThat(stock(productoId)).isEqualByComparingTo("2");
        dinero(leer("cajas/abierta"), "esperado", "100");

        efectivo.put("recibido", new BigDecimal("1.40"));
        var venta = enviar(post(API + "ventas"), dto, 201, solicitud);
        assertThat(enviar(post(API + "ventas"), dto, 201, solicitud)).isEqualTo(venta);
        dinero(venta, "total", "1.38");
        dinero(venta, "vuelto", "0.02");
        dinero(leer("cajas/abierta"), "esperado", "101.38");
        assertThat(stock(productoId)).isEqualByComparingTo("1.875");
    }

    @Test
    void cobroMixtoArqueoYReversionExacta() throws Exception {
        abrir();
        movimiento("INGRESO", 7);
        movimiento("EGRESO", 2);
        long p = producto(118, 5);
        var dto = solicitud(p, "INMEDIATO");
        pagos(dto, pago("TARJETA", 80), pago("EFECTIVO", 50));
        String llave = clave();
        var venta = enviar(post(API + "ventas"), dto, 201, llave);
        long id = venta.path("id").asLong();
        assertThat(enviar(post(API + "ventas"), dto, 201, llave)).isEqualTo(venta);
        dto.withObject("/cabecera").put("descuento", 1);
        assertThat(enviar(post(API + "ventas"), dto, 409, llave).path("codigo").asText())
                .isEqualTo("CLAVE_REUTILIZADA");
        dinero(venta, "bruto", "118");
        dinero(venta, "subtotal", "100");
        dinero(venta, "impuesto", "18");
        dinero(venta, "total", "118");
        dinero(venta, "vuelto", "12");
        dinero(venta.at("/pagos/1"), "aplicado", "38");
        dinero(leer("cajas/abierta"), "esperado", "143");
        assertThat(stock(p)).isEqualByComparingTo("4");
        assertThat(metrica("SALDO_PUNTOS")).isEqualByComparingTo("10");
        assertThat(metrica("TOTAL_GASTADO")).isEqualByComparingTo("118");
        assertThat(metrica("NUM_COMPRAS")).isEqualByComparingTo("1");
        assertThat(leer("cajas/" + caja + "/movimientos").get("items").size()).isEqualTo(4);
        String claveAnular = clave();
        var anulada = enviar(post(API + "ventas/" + id + "/anulacion"), motivo(), 200, claveAnular);
        assertThat(anulada.path("estado").asText()).isEqualTo("ANULADO");
        assertThat(enviar(post(API + "ventas/" + id + "/anulacion"), motivo(), 200, claveAnular))
                .isEqualTo(anulada);
        enviar(post(API + "ventas/" + id + "/anulacion"), motivo(), 409, clave());
        assertThat(stock(p)).isEqualByComparingTo("5");
        assertThat(metrica("NUM_COMPRAS")).isZero();
        assertThat(metrica("TOTAL_GASTADO")).isZero();
        assertThat(metrica("SALDO_PUNTOS")).isZero();
        assertThat(
                        numero(
                                "select count(ULTIMA_COMPRA) from CLIENTE_METRICA where"
                                        + " CLIENTE_ID=?",
                                cliente))
                .isZero();
        assertThat(
                        numero(
                                "select count(*) from MOV_CAJA where CAJA_ID=? and ORIGEN_ID is not"
                                        + " null",
                                caja))
                .isEqualTo(2);
        var arqueo = cerrar(103, 200);
        dinero(arqueo, "esperado", "105");
        dinero(arqueo, "diferencia", "-2");
        String evento = "select count(*) from BITACORA_EVENTO where EVENTO=? and REGISTRO_ID=?";
        assertThat(numero(evento, "ANULACION", id)).isOne();
        var registro = db.queryForMap("select ACTOR, TRAZA, MOTIVO from BITACORA_EVENTO where EVENTO='ANULACION' and REGISTRO_ID=?", id);
        assertThat(registro).containsEntry("ACTOR", "operador-prueba").containsEntry("MOTIVO", "Solicitud de prueba");
        assertThat(registro.get("TRAZA")).isNotNull();
        assertThat(numero(evento + " and ACTOR=? and ESPERADO=105 and CONTADO=103 and DIFERENCIA=-2",
                "CIERRE_CAJA", caja, "operador-prueba")).isOne();
        assertThat(numero("select count(*) from CAJA where ID=? and CREADO_POR=? and ACTUALIZADO_POR=?"
                + " and FECHA_ACTUALIZACION>=FECHA_CREACION", caja, "operador-prueba", "operador-prueba")).isOne();
    }

    @Test
    void rollbackDespuesDeReservarLaPrimeraLineaYDespuesDeInsertarPagos() throws Exception {
        abrir();
        long a = producto(20, 3), b = producto(90, 0);
        var dto = solicitud(a, "INMEDIATO");
        dto.withArray("detalles").add(linea(b, 1));
        pagos(dto, pago("TARJETA", 110));
        var antes = conteos();
        assertThat(enviar(post(API + "ventas"), dto, 409, clave()).path("codigo").asText())
                .isEqualTo("STOCK_INSUFICIENTE");
        assertThat(conteos()).isEqualTo(antes);
        var incompleta = solicitud(a, "INMEDIATO");
        pagos(incompleta, pago("TARJETA", 5), pago("EFECTIVO", 3));
        assertThat(enviar(post(API + "ventas"), incompleta, 409, clave()).path("codigo").asText())
                .isEqualTo("PAGO_INSUFICIENTE");
        assertThat(conteos()).isEqualTo(antes);
        assertThat(stock(a)).isEqualByComparingTo("3");
        assertThat(stock(b)).isZero();
        dinero(leer("cajas/abierta"), "esperado", "100");
    }

    @Test
    void disponibilidadDistingueAgotadoSinControlYBaja() throws Exception {
        long agotado = producto(1, 0), libre = producto(2, 0), baja = producto(3, 1);
        db.update("update PRODUCTO set CONTROLA_STOCK=0 where ID=?", libre);
        db.update("update PRODUCTO set ACTIVO=0 where ID=?", baja);
        var filas = leer("catalogo/disponibilidad").path("productos");
        Map<Long, JsonNode> porProducto = new HashMap<>();
        for (var fila : filas) {
            assertThat(fila.size()).isEqualTo(2);
            assertThat(porProducto.put(fila.get("productoId").asLong(), fila.get("disponible"))).isNull();
        }
        assertThat(porProducto.get(agotado).decimalValue()).isZero();
        assertThat(porProducto.get(libre).isNull()).isTrue();
        assertThat(porProducto).doesNotContainKey(baja);
    }

    @Test
    void disponibilidadSumaReservasDePedidosYLiberaSoloElAnulado() throws Exception {
        abrir();
        long p = producto(12, 5);
        var dto = solicitud(p, "AL_ENTREGAR");
        ((ObjectNode) dto.at("/detalles/0")).put("cantidad", new BigDecimal("1.125"));
        long primero = enviar(post(API + "ventas"), dto, 201, clave()).get("id").asLong();
        enviar(post(API + "ventas"), dto, 201, clave());
        assertThat(stock(p)).isEqualByComparingTo("5");
        assertThat(disponible(p)).isEqualByComparingTo("2.750");
        var excesivo = solicitud(p, "AL_ENTREGAR");
        excesivo.withArray("detalles").add(linea(p, 2));
        var antes = conteos();
        var rechazo = enviar(post(API + "ventas"), excesivo, 409, clave());
        assertThat(rechazo.get("codigo").asText()).isEqualTo("STOCK_INSUFICIENTE");
        assertThat(conteos()).isEqualTo(antes);
        assertThat(disponible(p)).isEqualByComparingTo("2.750");
        enviar(post(API + "ventas/" + primero + "/anulacion"), motivo(), 200, clave());
        assertThat(disponible(p)).isEqualByComparingTo("3.875");
        dinero(leer("cajas/abierta"), "esperado", "100");
    }

    @Test
    void cobroDiferidoRespetaLaRecetaLosModificadoresYElImpuestoCongelados() throws Exception {
        abrir();
        long a = producto(12, 8), b = producto(15, 4);
        combo =
                insertar.insertar(
                        "insert into COMBO(NOMBRE,PRECIO_FINAL,ACTIVO) values (?,118,1)", prefijo);
        db.update("insert into COMBO_ITEM(COMBO_ID,PRODUCTO_ID,CANTIDAD) values (?,?,2)", combo, a);
        modificador =
                insertar.insertar("insert into MODIFICADOR(NOMBRE,ACTIVO) values (?,1)", prefijo);
        mesa = insertar.insertar("insert into MESA(NOMBRE,ACTIVO) values (?,1)", prefijo);
        assertThat(leer("mesas").path("items").findValues("id").stream().map(JsonNode::asLong))
                .contains(mesa);
        var dto = conReferencia(a, 118, "AL_ENTREGAR");
        dto.withObject("/cabecera").put("canal", "MESA").put("mesaId", mesa);
        var linea = (ObjectNode) dto.at("/detalles/0");
        linea.remove("productoId");
        linea.put("comboId", combo)
                .put("nota", "sin sal")
                .putArray("modificadores")
                .add(modificador);
        var referencia = linea.withObject("/referencia");
        referencia.withArray("receta").addObject().put("productoId", a).put("cantidad", 2);
        referencia.putArray("modificadores").addObject().put("id", modificador).put("nombre", prefijo);
        var pedido = enviar(post(API + "ventas"), dto, 201, clave());
        long id = pedido.path("id").asLong();
        enviar(put(API + "modificadores/" + modificador), nodo().put("nombre", prefijo + "Nuevo"), 200, clave());
        assertThat(stock(a)).isEqualByComparingTo("8");
        assertThat(disponible(a)).isEqualByComparingTo("6");
        assertThat(
                        numero(
                                "select sum(CANT_RESERVADA) from PEDIDO_COMPONENTE where"
                                        + " PRODUCTO_ID=?",
                                a))
                .isEqualTo(2);
        var salida = nodo();
        pagos(salida, pago("BILLETERA_QR", 118));
        enviar(post(API + "ventas/" + id + "/cobro"), salida, 409, clave());
        cerrar(100, 409);
        var receta = nodo().put("nombre", prefijo).put("precioFinal", 250);
        receta.putArray("items").add(nodo().put("productoId", b).put("cantidad", 3));
        enviar(put(API + "combos/" + combo), receta, 200, clave());
        assertThat(disponible(a)).isEqualByComparingTo("6");
        assertThat(disponible(b)).isEqualByComparingTo("4");
        var config = (ObjectNode) leer("configuracion-negocio");
        config.remove("id");
        config.put("tasaImpuesto", 0);
        enviar(put(API + "configuracion-negocio"), config, 200, clave());
        var comanda = leer("comandas").get("items").findParents("pedidoId").stream()
                .filter(c -> c.path("pedidoId").asLong() == id).findFirst().orElseThrow();
        assertThat(comanda.at("/detalles/0/nota").asText()).isEqualTo("sin sal");
        assertThat(comanda.at("/detalles/0/modificadores/0/nombre").asText()).isEqualTo(prefijo);
        estado(id, "LISTO", 409);
        entregar(id);
        var cobrada = enviar(post(API + "ventas/" + id + "/cobro"), salida, 200, clave());
        dinero(cobrada, "total", "118");
        dinero(cobrada, "impuesto", "18");
        assertThat(cobrada.at("/detalles/0/nota").asText()).isEqualTo("sin sal");
        assertThat(cobrada.at("/detalles/0/modificadores/0/nombre").asText()).isEqualTo(prefijo);
        assertThat(stock(a)).isEqualByComparingTo("6");
        assertThat(disponible(a)).isEqualByComparingTo("6");
        assertThat(stock(b)).isEqualByComparingTo("4");
        assertThat(
                        numero(
                                "select count(*) from VENTA_COMPONENTE c join VENTA_DETALLE d on"
                                    + " c.DETALLE_ID=d.ID join VENTA v on v.ID=d.VENTA_ID where"
                                    + " v.PEDIDO_ID=? and c.PRODUCTO_ID=? and c.CANT_DESCONTADA=2",
                                id,
                                a))
                .isOne();
        enviar(post(API + "ventas/" + id + "/anulacion"), motivo(), 200, clave());
        assertThat(stock(a)).isEqualByComparingTo("8");
        assertThat(disponible(a)).isEqualByComparingTo("8");
    }

    @Test
    void elPedidoReservaSoloUnaVezYElCobroConsumeSoloSuPropioCanje() throws Exception {
        abrir();
        long premio = producto(8, 3);
        var pedido = conCanje(premio, "AL_ENTREGAR", 8);
        var antes = conteos();
        assertThat(enviar(post(API + "ventas"), pedido, 409, clave()).path("codigo").asText())
                .isEqualTo("PUNTOS_INSUFICIENTES");
        assertThat(conteos()).isEqualTo(antes);
        assertThat(disponible(premio)).isEqualByComparingTo("3");
        verificarPuntos(0, 0);

        long origen = acumularDiezPuntos();
        String llave = clave();
        var registro = enviar(post(API + "ventas"), pedido, 201, llave);
        assertThat(enviar(post(API + "ventas"), pedido, 201, llave)).isEqualTo(registro);
        long id = registro.get("id").asLong();
        verificarPuntos(10, 8);
        assertThat(disponible(premio)).isEqualByComparingTo("2");
        entregar(id);
        var reservado = conteos();
        var otra = conCanje(premio, "INMEDIATO", 8);
        assertThat(enviar(post(API + "ventas"), otra, 409, clave()).path("codigo").asText())
                .isEqualTo("PUNTOS_INSUFICIENTES");
        var rechazo = enviar(post(API + "ventas/" + origen + "/anulacion"), motivo(), 409, clave());
        assertThat(rechazo.path("codigo").asText()).isEqualTo("PUNTOS_RESERVADOS");
        assertThat(conteos()).isEqualTo(reservado);
        assertThat(leer("ventas/" + origen).path("estadoCobro").asText()).isEqualTo("PAGADO");
        verificarPuntos(10, 8);

        String cobro = clave();
        var sinPago = nodo();
        pagos(sinPago);
        String ruta = API + "ventas/" + id + "/cobro";
        var ticket = enviar(post(ruta), sinPago, 200, cobro);
        assertThat(enviar(post(ruta), sinPago, 200, cobro)).isEqualTo(ticket);
        dinero(ticket, "total", "0");
        verificarPuntos(2, 0);
        assertThat(stock(premio)).isEqualByComparingTo("2");
        assertThat(numero("select count(*) from MOV_PUNTOS where CLIENTE_ID=? and TIPO='CANJE'", cliente)).isOne();
        enviar(post(API + "ventas/" + id + "/anulacion"), motivo(), 200, clave());
        verificarPuntos(10, 0);
        assertThat(stock(premio)).isEqualByComparingTo("3");
        dinero(leer("cajas/abierta"), "esperado", "100");
    }

    @Test
    void cobroFallidoConservaLaReservaYCancelarLiberaSinCrearMovimientos() throws Exception {
        abrir();
        acumularDiezPuntos();
        long p = producto(18, 4);
        var dto = conCanje(p, "AL_ENTREGAR", 8);
        long id = enviar(post(API + "ventas"), dto, 201, clave()).get("id").asLong();
        entregar(id);
        var antes = conteos();
        var pagoParcial = nodo();
        pagos(pagoParcial, pago("EFECTIVO", 1));
        var rechazo = enviar(post(API + "ventas/" + id + "/cobro"), pagoParcial, 409, clave());
        assertThat(rechazo.path("codigo").asText()).isEqualTo("PAGO_INSUFICIENTE");
        assertThat(conteos()).isEqualTo(antes);
        verificarPuntos(10, 8);
        assertThat(stock(p)).isEqualByComparingTo("4");
        assertThat(disponible(p)).isEqualByComparingTo("3");
        dinero(leer("cajas/abierta"), "esperado", "100");
        enviar(post(API + "ventas/" + id + "/anulacion"), motivo(), 200, clave());
        verificarPuntos(10, 0);
        assertThat(disponible(p)).isEqualByComparingTo("4");
        assertThat(numero("select count(*) from MOV_PUNTOS where CLIENTE_ID=?", cliente)).isOne();
    }

    @Test
    void dosTerminalesNoPuedenReservarOchoPuntosCadaUnaConUnSaldoDeDiez() throws Exception {
        abrir();
        acumularDiezPuntos();
        long p = producto(8, 4);
        String solicitud = conCanje(p, "AL_ENTREGAR", 8).toString();
        var inicio = new CyclicBarrier(2);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            Callable<Integer> reservar = () -> {
                inicio.await(5, TimeUnit.SECONDS);
                var respuesta = mvc.perform(post(API + "ventas").header("Idempotency-Key", clave())
                                .contentType(MediaType.APPLICATION_JSON).content(solicitud))
                        .andReturn().getResponse();
                if (respuesta.getStatus() == 409) {
                    assertThat(json.readTree(respuesta.getContentAsByteArray()).path("codigo").asText())
                            .isEqualTo("PUNTOS_INSUFICIENTES");
                }
                return respuesta.getStatus();
            };
            var a = hilos.submit(reservar);
            var b = hilos.submit(reservar);
            assertThat(List.of(a.get(15, TimeUnit.SECONDS), b.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201, 409);
        }
        verificarPuntos(10, 8);
        assertThat(disponible(p)).isEqualByComparingTo("3");
        assertThat(numero("select count(*) from MOV_PUNTOS where CLIENTE_ID=?", cliente)).isOne();
        assertThat(numero("select count(*) from PEDIDO where CLIENTE_ID=? and PUNTOS_CANJE>0", cliente)).isOne();
    }

    @Test
    void pedidoAnteriorSinRespaldoNoPuedeSobregirarElSaldoAlCobrar() throws Exception {
        abrir();
        long p = producto(8, 2);
        var dto = solicitud(p, "AL_ENTREGAR");
        long id = enviar(post(API + "ventas"), dto, 201, clave()).get("id").asLong();
        // Reproduce un pedido aceptado en F17 cuando aún no se validaba el canje al registrar.
        db.update("update PEDIDO set PUNTOS_CANJE=8 where ID=?", id);
        entregar(id);
        var antes = conteos();
        var sinPago = nodo();
        pagos(sinPago);
        var respuesta = enviar(post(API + "ventas/" + id + "/cobro"), sinPago, 409, clave());
        assertThat(respuesta.path("codigo").asText()).isEqualTo("RESERVA_SIN_SALDO");
        assertThat(conteos()).isEqualTo(antes);
        verificarPuntos(0, 8);
        assertThat(stock(p)).isEqualByComparingTo("2");
        assertThat(disponible(p)).isOne();
        enviar(post(API + "ventas/" + id + "/anulacion"), motivo(), 200, clave());
        verificarPuntos(0, 0);
    }

    @Test
    void canjePosteriorPermiteReversionConSaldoNegativo() throws Exception {
        abrir();
        long p = producto(118, 4), premio = producto(10, 3);
        var primera = solicitud(p, "INMEDIATO");
        pagos(primera, pago("TRANSFERENCIA", 118));
        long id = enviar(post(API + "ventas"), primera, 201, clave()).path("id").asLong();
        var segunda = solicitud(premio, "INMEDIATO");
        segunda.withObject("/cabecera").put("puntosCanje", 10);
        var conPago = segunda.deepCopy();
        pagos(conPago, pago("EFECTIVO", 1));
        assertThat(enviar(post(API + "ventas"), conPago, 409, clave()).path("codigo").asText())
                .isEqualTo("TICKET_SIN_SALDO");
        var canje = enviar(post(API + "ventas"), segunda, 201, clave());
        assertThat(canje.get("pagos")).isEmpty();
        assertThat(numero("select count(*) from MOV_CAJA where CAJA_ID=?", caja)).isOne();
        dinero(canje, "descuento", "10");
        dinero(canje, "total", "0");
        assertThat(metrica("SALDO_PUNTOS")).isZero();
        enviar(post(API + "ventas/" + id + "/anulacion"), motivo(), 200, clave());
        assertThat(metrica("SALDO_PUNTOS")).isEqualByComparingTo("-10");
        assertThat(metrica("NUM_COMPRAS")).isEqualByComparingTo("1");
        assertThat(
                        numero(
                                "select count(ULTIMA_COMPRA) from CLIENTE_METRICA where"
                                        + " CLIENTE_ID=?",
                                cliente))
                .isOne();
        assertThat(enviar(post(API + "ventas"), segunda, 409, clave()).path("codigo").asText())
                .isEqualTo("PUNTOS_INSUFICIENTES");
        enviar(
                post(API + "ventas/" + canje.path("id").asLong() + "/anulacion"),
                motivo(),
                200,
                clave());
        assertThat(metrica("SALDO_PUNTOS")).isZero();
    }

    @Test
    void cierreProtegeElArqueoHistoricoYSeExigeCajaParaVender() throws Exception {
        long p = producto(118, 2);
        var dto = solicitud(p, "INMEDIATO");
        pagos(dto, pago("EFECTIVO", 120));
        assertThat(enviar(post(API + "ventas"), dto, 409, clave()).path("codigo").asText())
                .isEqualTo("CAJA_NO_ABIERTA");
        abrir();
        enviar(post(API + "cajas"), nodo().put("montoInicial", 0), 409, clave());
        long id = enviar(post(API + "ventas"), dto, 201, clave()).path("id").asLong();
        dinero(cerrar(218, 200), "diferencia", "0");
        var antes = conteos();
        assertThat(
                        enviar(post(API + "ventas/" + id + "/anulacion"), motivo(), 409, clave())
                                .path("codigo")
                                .asText())
                .isEqualTo("CAJA_CERRADA");
        assertThat(conteos()).isEqualTo(antes);
        dinero(leer("cajas/" + caja), "esperado", "218");
    }

    @Test
    void ultimaUnidadSoloSeVendeUnaVezConDosSolicitudesConcurrentes() throws Exception {
        abrir();
        var dto = solicitud(producto(10, 1), "INMEDIATO");
        pagos(dto, pago("EFECTIVO", 10));
        var inicio = new CyclicBarrier(2);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            Callable<Integer> venta =
                    () -> {
                        inicio.await(5, TimeUnit.SECONDS);
                        return mvc.perform(
                                        post(API + "ventas")
                                                .header("Idempotency-Key", clave())
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content(dto.toString()))
                                .andReturn()
                                .getResponse()
                                .getStatus();
                    };
            var a = hilos.submit(venta);
            var b = hilos.submit(venta);
            assertThat(List.of(a.get(15, TimeUnit.SECONDS), b.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201, 409);
        }
        assertThat(numero("select count(*) from VENTA where CAJA_ID=?", caja)).isOne();
    }

    @Test
    void falloEnLaSegundaReposicionRevierteTodaLaAnulacion() throws Exception {
        abrir();
        long primero = producto(20, 4);
        long segundo = producto(30, 5);
        var dto = solicitud(primero, "INMEDIATO");
        dto.withArray("detalles").add(linea(segundo, 1));
        pagos(dto, pago("EFECTIVO", 50));
        long id = enviar(post(API + "ventas"), dto, 201, clave()).path("id").asLong();
        db.update("update PRODUCTO set STOCK_ACTUAL=999999999.999 where ID=?", segundo);
        var antes = conteos();
        assertThat(
                        enviar(post(API + "ventas/" + id + "/anulacion"), motivo(), 409, clave())
                                .path("codigo")
                                .asText())
                .isEqualTo("STOCK_FUERA_DE_RANGO");
        assertThat(conteos()).isEqualTo(antes);
        assertThat(stock(primero)).isEqualByComparingTo("3");
        assertThat(leer("ventas/" + id).path("estadoCobro").asText()).isEqualTo("PAGADO");
        assertThat(numero("select count(*) from BITACORA_EVENTO where EVENTO='ANULACION' and REGISTRO_ID=?", id)).isZero();
        assertThat(metrica("TOTAL_GASTADO")).isEqualByComparingTo("50");
        dinero(leer("cajas/abierta"), "esperado", "150");
    }

    @Test
    void pedidoDiferidoFallidoConservaReservaYCancelarloLaLibera() throws Exception {
        abrir();
        long p = producto(118, 1);
        var dto = solicitud(p, "AL_ENTREGAR");
        dto.withObject("/cabecera").put("canal", "DELIVERY");
        var pedido = enviar(post(API + "ventas"), dto, 201, clave());
        assertThat(pedido.get("direccionEntrega").asText()).isEqualTo("Calle Uno");
        long id = pedido.get("id").asLong();
        var fisico =
                nodo().put("nombre", prefijo)
                        .put("categoriaId", categoria)
                        .put("precioFinal", 118)
                        .put("stockMinimo", 0)
                        .put("controlaStock", false);
        assertThat(
                        enviar(put(API + "productos/" + p), fisico, 409, clave())
                                .path("codigo")
                                .asText())
                .isEqualTo("STOCK_RESERVADO");
        var segunda = solicitud(p, "INMEDIATO");
        pagos(segunda, pago("TARJETA", 118));
        assertThat(enviar(post(API + "ventas"), segunda, 409, clave()).path("codigo").asText())
                .isEqualTo("STOCK_INSUFICIENTE");
        entregar(id);
        var pagoInsuficiente = nodo();
        pagos(pagoInsuficiente, pago("TARJETA", 117));
        var antes = conteos();
        enviar(post(API + "ventas/" + id + "/cobro"), pagoInsuficiente, 409, clave());
        assertThat(conteos()).isEqualTo(antes);
        assertThat(stock(p)).isEqualByComparingTo("1");
        assertThat(
                        numero(
                                "select sum(CANT_RESERVADA) from PEDIDO_COMPONENTE where"
                                        + " PRODUCTO_ID=?",
                                p))
                .isOne();
        enviar(post(API + "ventas/" + id + "/anulacion"), motivo(), 200, clave());
        assertThat(
                        numero(
                                "select sum(CANT_RESERVADA) from PEDIDO_COMPONENTE where"
                                        + " PRODUCTO_ID=?",
                                p))
                .isZero();
        dinero(cerrar(100, 200), "diferencia", "0");
    }

    @Test
    void reintentosSimultaneosObtienenUnSoloTicket() throws Exception {
        abrir();
        var dto = solicitud(producto(118, 2), "INMEDIATO");
        pagos(dto, pago("TARJETA", 118));
        String llave = clave();
        var inicio = new CyclicBarrier(2);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            Callable<JsonNode> intento =
                    () -> {
                        inicio.await(5, TimeUnit.SECONDS);
                        return enviar(post(API + "ventas"), dto, 201, llave);
                    };
            var a = hilos.submit(intento);
            var b = hilos.submit(intento);
            assertThat(a.get(15, TimeUnit.SECONDS)).isEqualTo(b.get(15, TimeUnit.SECONDS));
        }
        assertThat(numero("select count(*) from VENTA where CAJA_ID=?", caja)).isOne();
        assertThat(numero("select count(*) from MOV_CAJA where CAJA_ID=?", caja)).isOne();
        assertThat(metrica("SALDO_PUNTOS")).isEqualByComparingTo("10");
    }

    @Test
    void banderasEntradaYCotizacionExoneradaParaVentaAnonima() throws Exception {
        abrir();
        long p = producto(10, 5);
        var config = (ObjectNode) leer("configuracion-negocio");
        config.remove("id");
        config.put("tasaImpuesto", 0)
                .put("usaMesas", false)
                .put("usaComanda", false)
                .put("usaDelivery", false)
                .put("usaPuntos", false);
        enviar(put(API + "configuracion-negocio"), config, 200, clave());
        var dto = solicitud(p, "INMEDIATO");
        pagos(dto, pago("EFECTIVO", 20));
        dto.withObject("/cabecera").put("canal", "DELIVERY");
        enviar(post(API + "ventas"), dto, 409, clave());
        dto.withObject("/cabecera").put("canal", "MESA").put("mesaId", 1);
        enviar(post(API + "ventas"), dto, 409, clave());
        dto.withObject("/cabecera").remove("mesaId");
        dto.withObject("/cabecera")
                .put("canal", "MOSTRADOR")
                .put("descuento", 2)
                .remove("clienteId");
        mvc.perform(
                        post(API + "ventas")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(dto.toString()))
                .andExpect(status().isBadRequest());
        var linea = (ObjectNode) dto.at("/detalles/0");
        linea.put("comboId", 1);
        enviar(post(API + "ventas"), dto, 400, clave());
        linea.remove("comboId");
        var venta = enviar(post(API + "ventas"), dto, 201, clave());
        dinero(venta, "bruto", "10");
        dinero(venta, "subtotal", "8");
        dinero(venta, "impuesto", "0");
        dinero(venta, "vuelto", "12");
        assertThat(venta.path("clienteId").isNull()).isTrue();
        assertThat(venta.path("estadoServicio").asText()).isEqualTo("ENTREGADO");
        assertThat(numero("select count(*) from CLIENTE_METRICA where CLIENTE_ID=?", cliente))
                .isZero();
    }

    @Test
    void restriccionOracleEnCrmRevierteInclusoLosAsientosDeCaja() throws Exception {
        abrir();
        long p = producto(118, 2);
        db.update(
                "insert into CLIENTE_METRICA (CLIENTE_ID,NUM_COMPRAS,TOTAL_GASTADO,SALDO_PUNTOS)"
                    + " values (?,0,0,999999999999)",
                cliente);
        var antes = conteos();
        var dto = solicitud(p, "INMEDIATO");
        pagos(dto, pago("TARJETA", 80), pago("EFECTIVO", 50));
        assertThat(enviar(post(API + "ventas"), dto, 409, clave()).path("codigo").asText())
                .isEqualTo("LIMITE_NUMERICO");
        assertThat(conteos()).isEqualTo(antes);
        assertThat(stock(p)).isEqualByComparingTo("2");
        assertThat(metrica("SALDO_PUNTOS")).isEqualByComparingTo("999999999999");
        assertThat(metrica("TOTAL_GASTADO")).isZero();
        dinero(leer("cajas/abierta"), "esperado", "100");
    }

    @Test
    void editarUnaFichaAbiertaAntesDeLaVentaConservaElStockVendido() throws Exception {
        abrir();
        long p = producto(18, 5);
        String ruta = API + "productos/" + p;
        var ficha = nodo().put("nombre", prefijo).put("categoriaId", categoria)
                .put("precioFinal", 19).put("controlaStock", true).put("stockMinimo", 1);
        var venta = solicitud(p, "INMEDIATO");
        pagos(venta, pago("EFECTIVO", 18));
        enviar(post(API + "ventas"), venta, 201, clave());
        enviar(put(ruta), ficha.deepCopy().put("stockActual", 5), 400, clave());
        var resultado = enviar(put(ruta), ficha, 200, clave());
        dinero(resultado, "stockActual", "4");
        dinero(resultado, "precioFinal", "19");
        dinero(leer("cajas/abierta"), "esperado", "118");
    }

    @Test
    void entradasYSalidasTienenHistorialPaginadoYReintentosPorCuenta() throws Exception {
        long p = producto(18, 5);
        String ruta = API + "productos/" + p + "/ajustes";
        String confirmar = API + "productos/ajustes/confirmacion";
        String llave = clave();
        var dto = ajuste("ENTRADA", "1.125");
        mvc.perform(get(confirmar).header("Idempotency-Key", llave))
                .andExpect(status().isOk()).andExpect(jsonPath("$.registrado").value(false));
        var entrada = enviar(post(ruta), dto, 201, llave);
        dinero(entrada, "stockAnterior", "5");
        dinero(entrada, "stockPosterior", "6.125");
        assertThat(entrada.path("creadoPor").asText()).isEqualTo("operador-prueba");
        assertThat(entrada.path("fechaCreacion").asText()).isNotBlank();
        assertThat(enviar(post(ruta), dto, 201, llave)).isEqualTo(entrada);
        mvc.perform(get(confirmar).header("Idempotency-Key", llave))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ajuste.id").value(entrada.path("id").asLong()));
        rechazarOtraCuenta(get(confirmar), llave);
        rechazarOtraCuenta(post(ruta).contentType(MediaType.APPLICATION_JSON).content(dto.toString()), llave);
        enviar(post(ruta), ajuste("SALIDA", "1.125"), 409, llave);
        enviar(post(API + "productos/" + (p + 1) + "/ajustes"), dto, 409, llave);
        var salida = enviar(post(ruta), ajuste("SALIDA", "0.125"), 201, clave());
        dinero(salida, "stockPosterior", "6");
        String historial = "productos/" + p + "/ajustes?tamano=1&pagina=";
        var primera = leer(historial + 0);
        assertThat(primera.at("/ajustes/total").asLong()).isEqualTo(2);
        assertThat(primera.at("/ajustes/items/0")).isEqualTo(salida);
        assertThat(leer(historial + 1).at("/ajustes/items/0")).isEqualTo(entrada);
        assertThat(stock(p)).isEqualByComparingTo("6");
    }

    @Test
    void salidaSoloConsumeLoDisponibleYRespetaElCobroDiferido() throws Exception {
        abrir();
        long p = producto(18, 3);
        String ruta = "productos/" + p + "/ajustes";
        long pedido = enviar(post(API + "ventas"), solicitud(p, "AL_ENTREGAR"), 201, clave())
                .path("id").asLong();
        var inventario = leer(ruta);
        dinero(inventario, "reservado", "1");
        dinero(inventario, "disponible", "2");
        var antes = conteos();
        var rechazo = enviar(post(API + ruta), ajuste("SALIDA", "2.001"), 409, clave());
        assertThat(rechazo.path("codigo").asText()).isEqualTo("STOCK_RESERVADO");
        assertThat(conteos()).isEqualTo(antes);
        assertThat(stock(p)).isEqualByComparingTo("3");
        enviar(post(API + ruta), ajuste("SALIDA", "2"), 201, clave());
        entregar(pedido);
        var pago = nodo();
        pagos(pago, pago("EFECTIVO", 18));
        enviar(post(API + "ventas/" + pedido + "/cobro"), pago, 200, clave());
        assertThat(stock(p)).isZero();
        assertThat(leer(ruta).at("/ajustes/total").asLong()).isOne();
        dinero(leer("cajas/abierta"), "esperado", "118");
    }

    @Test
    void limitesDeStockControlYBajaConservanElHistorial() throws Exception {
        long p = producto(18, 1);
        String ruta = "productos/" + p + "/ajustes";
        var antes = conteos();
        enviar(post(API + ruta), ajuste("SALIDA", "1.001"), 409, clave());
        enviar(post(API + ruta), ajuste("ENTRADA", "999999999.999"), 409, clave());
        db.update("update PRODUCTO set CONTROLA_STOCK=0 where ID=?", p);
        enviar(post(API + ruta), ajuste("ENTRADA", "1"), 409, clave());
        assertThat(conteos()).isEqualTo(antes);
        db.update("update PRODUCTO set CONTROLA_STOCK=1 where ID=?", p);
        enviar(post(API + ruta), ajuste("SALIDA", "1"), 201, clave());
        mvc.perform(delete(API + "productos/" + p)).andExpect(status().isNoContent());
        enviar(post(API + ruta), ajuste("ENTRADA", "1"), 404, clave());
        assertThat(leer(ruta).at("/ajustes/total").asLong()).isOne();
    }

    @Test
    void rollbackDelAjusteRevierteExistenciasAsientoYClave() throws Exception {
        long p = producto(18, 5);
        String ruta = API + "productos/" + p + "/ajustes";
        String llave = clave();
        var dto = ajuste("SALIDA", "1");
        var antes = conteos();
        transacciones.executeWithoutResult(tx -> {
            try {
                enviar(post(ruta), dto, 201, llave);
            } catch (Exception ex) {
                throw new AssertionError("El ajuste debe registrarse antes de revertir", ex);
            }
            assertThat(stock(p)).isEqualByComparingTo("4");
            assertThat(numero("select count(*) from AJUSTE_STOCK where PRODUCTO_ID=?", p)).isOne();
            assertThat(numero("select count(*) from SOLICITUD_POS where CLAVE=?", llave)).isOne();
            tx.setRollbackOnly();
        });
        assertThat(stock(p)).isEqualByComparingTo("5");
        assertThat(conteos()).isEqualTo(antes);
        enviar(post(ruta), dto, 201, llave);
        assertThat(stock(p)).isEqualByComparingTo("4");
    }

    @Test
    void dosSalidasCompitenPorLaUltimaUnidadSinDuplicarAsientos() throws Exception {
        long p = producto(18, 1);
        String ruta = API + "productos/" + p + "/ajustes";
        String dto = ajuste("SALIDA", "1").toString();
        var inicio = new CyclicBarrier(2);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            Callable<Integer> salida = () -> {
                inicio.await(5, TimeUnit.SECONDS);
                return mvc.perform(post(ruta).header("Idempotency-Key", clave())
                                .contentType(MediaType.APPLICATION_JSON).content(dto))
                        .andReturn().getResponse().getStatus();
            };
            var a = hilos.submit(salida);
            var b = hilos.submit(salida);
            assertThat(List.of(a.get(15, TimeUnit.SECONDS), b.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201, 409);
        }
        assertThat(stock(p)).isZero();
        assertThat(numero("select count(*) from AJUSTE_STOCK where PRODUCTO_ID=?", p)).isOne();
    }

    private ObjectNode ajuste(String tipo, String cantidad) {
        return nodo().put("tipo", tipo).put("cantidad", new BigDecimal(cantidad)).put("motivo", "Revisión");
    }

    private ObjectNode egreso(String importe) {
        return nodo().put("tipo", "EGRESO").put("importe", new BigDecimal(importe))
                .put("motivo", "Retiro de prueba");
    }

    private JsonNode retirar(String importe, int estado, String llave) throws Exception {
        return enviar(post(API + "cajas/" + caja + "/movimientos"), egreso(importe), estado, llave);
    }

    @Test
    void egresoMenorUsaSoloElEfectivoAplicadoDelPagoMixto() throws Exception {
        abrir();
        movimiento("INGRESO", 7);
        movimiento("EGRESO", 2);
        var dto = solicitud(producto(18, 1), "INMEDIATO");
        pagos(dto, pago("TARJETA", 8), pago("EFECTIVO", 15));
        dinero(enviar(post(API + "ventas"), dto, 201, clave()), "vuelto", "5");
        dinero(leer("cajas/abierta"), "esperado", "115");
        retirar("114.99", 201, clave());
        dinero(leer("cajas/abierta"), "esperado", "0.01");
    }

    @Test
    void egresoIgualAlDisponiblePermiteRetirarElUltimoCentavo() throws Exception {
        abrir();
        retirar("99.99", 201, clave());
        retirar("0.01", 201, clave());
        dinero(leer("cajas/abierta"), "esperado", "0");
        dinero(cerrar(0, 200), "diferencia", "0");
    }

    @Test
    void egresoMayorAlDisponiblePorUnCentavoSeRechaza() throws Exception {
        abrir();
        assertThat(retirar("100.01", 409, clave()).path("codigo").asText())
                .isEqualTo("EFECTIVO_INSUFICIENTE");
        dinero(leer("cajas/abierta"), "esperado", "100");
    }

    @Test
    void egresosConcurrentesNoPuedenRetirarDosVecesElMismoEfectivo() throws Exception {
        abrir();
        String ruta = API + "cajas/" + caja + "/movimientos";
        String solicitud = egreso("80").toString();
        var inicio = new CyclicBarrier(2);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            Callable<Integer> retiro = () -> {
                inicio.await(5, TimeUnit.SECONDS);
                var respuesta = mvc.perform(post(ruta).header("Idempotency-Key", clave())
                                .contentType(MediaType.APPLICATION_JSON).content(solicitud))
                        .andReturn().getResponse();
                if (respuesta.getStatus() == 409) {
                    assertThat(json.readTree(respuesta.getContentAsByteArray()).path("codigo").asText())
                            .isEqualTo("EFECTIVO_INSUFICIENTE");
                }
                return respuesta.getStatus();
            };
            var a = hilos.submit(retiro);
            var b = hilos.submit(retiro);
            assertThat(List.of(a.get(15, TimeUnit.SECONDS), b.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201, 409);
        }
        assertThat(revision()).isOne();
        dinero(leer("cajas/abierta"), "esperado", "20");
        dinero(cerrar(20, 200), "diferencia", "0");
    }

    @Test
    void egresoNoSeRespaldaConTarjetaTransferenciaNiBilletera() throws Exception {
        abrir();
        movimiento("EGRESO", 100);
        var dto = solicitud(producto(18, 1), "INMEDIATO");
        pagos(dto, pago("TARJETA", 5), pago("TRANSFERENCIA", 6), pago("BILLETERA_QR", 7));
        enviar(post(API + "ventas"), dto, 201, clave());
        assertThat(retirar("0.01", 409, clave()).path("codigo").asText())
                .isEqualTo("EFECTIVO_INSUFICIENTE");
        dinero(leer("cajas/abierta"), "esperado", "0");
    }

    @Test
    void egresoConfirmadoSeRecuperaConLaMismaClaveAunqueYaNoHayaSaldo() throws Exception {
        abrir();
        String llave = clave();
        var asiento = retirar("100", 201, llave);
        assertThat(retirar("100", 201, llave)).isEqualTo(asiento);
        assertThat(revision()).isOne();
        dinero(leer("cajas/abierta"), "esperado", "0");
    }

    @Test
    void egresoRechazadoTrasReversionNoModificaLaCajaNiConsumeLaClave() throws Exception {
        abrir();
        var dto = solicitud(producto(18, 1), "INMEDIATO");
        pagos(dto, pago("EFECTIVO", 10), pago("TRANSFERENCIA", 8));
        long id = enviar(post(API + "ventas"), dto, 201, clave()).get("id").asLong();
        dinero(leer("cajas/abierta"), "esperado", "110");
        enviar(post(API + "ventas/" + id + "/anulacion"), motivo(), 200, clave());
        var cajaAntes = leer("cajas/abierta");
        dinero(cajaAntes, "esperado", "100");
        var antes = conteos();
        String llave = clave();
        assertThat(retirar("110", 409, llave).path("codigo").asText()).isEqualTo("EFECTIVO_INSUFICIENTE");
        assertThat(leer("cajas/abierta")).isEqualTo(cajaAntes);
        assertThat(conteos()).isEqualTo(antes);
        mvc.perform(get(API + "cajas/movimientos/confirmacion").header("Idempotency-Key", llave))
                .andExpect(status().isOk()).andExpect(jsonPath("$.registrado").value(false));
    }

    @Test
    void egresoDeCajaCerradaConservaElArqueoYRechazaPorCierre() throws Exception {
        abrir();
        cerrar(100, 200);
        var arqueo = leer("cajas/" + caja);
        assertThat(retirar("101", 409, clave()).path("codigo").asText()).isEqualTo("CAJA_CERRADA");
        assertThat(leer("cajas/" + caja)).isEqualTo(arqueo);
        assertThat(numero("select count(*) from MOV_CAJA where CAJA_ID=?", caja)).isZero();
    }

    @Test
    void movimientoRepetidoSoloRecuperaElAsientoDeLaMismaCuentaYCaja() throws Exception {
        abrir();
        String confirmar = API + "cajas/movimientos/confirmacion";
        String ruta = API + "cajas/" + caja + "/movimientos";
        String llave = clave();
        var dto = nodo().put("tipo", "INGRESO").put("importe", 10).put("motivo", "Cambio");
        mvc.perform(get(confirmar).header("Idempotency-Key", llave))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registrado").value(false))
                .andExpect(jsonPath("$.movimiento").isEmpty());
        var movimiento = enviar(post(ruta), dto, 201, llave);
        var despues = conteos();
        var respuesta = mvc.perform(get(confirmar).header("Idempotency-Key", llave))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                .andExpect(jsonPath("$.registrado").value(true))
                .andReturn().getResponse();
        assertThat(json.readTree(respuesta.getContentAsByteArray()).get("movimiento")).isEqualTo(movimiento);
        assertThat(enviar(post(ruta), dto, 201, llave)).isEqualTo(movimiento);
        rechazarOtraCuenta(get(confirmar), llave);
        rechazarOtraCuenta(post(ruta).contentType(MediaType.APPLICATION_JSON).content(dto.toString()), llave);
        enviar(post(ruta), dto.deepCopy().put("importe", 12), 409, llave);
        enviar(post(API + "cajas/" + (caja + 1) + "/movimientos"), dto, 409, llave);
        mvc.perform(get(API + "ventas/confirmacion").header("Idempotency-Key", llave))
                .andExpect(status().isConflict());
        assertThat(conteos()).isEqualTo(despues);
        assertThat(revision()).isOne();
        dinero(leer("cajas/abierta"), "esperado", "110");
        cerrar(110, 200);
        mvc.perform(get(confirmar).header("Idempotency-Key", llave))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.movimiento.cajaId").value(caja));
        assertThat(enviar(post(ruta), dto, 409, clave()).path("codigo").asText()).isEqualTo("CAJA_CERRADA");
        assertThat(leer("cajas/" + caja + "/movimientos").get("items").size()).isOne();
    }

    @Test
    void elArqueoCaducaAunqueDosMovimientosSeCompensen() throws Exception {
        abrir();
        String ruta = API + "cajas/" + caja + "/cierre";
        var dto = nodo().put("contado", 100).put("revisionLibro", revision());
        movimiento("INGRESO", 12);
        movimiento("EGRESO", 12);
        dinero(leer("cajas/abierta"), "esperado", "100");
        var antes = conteos();
        assertThat(enviar(post(ruta), dto, 409, clave()).path("codigo").asText())
                .isEqualTo("LIBRO_MODIFICADO");
        assertThat(conteos()).isEqualTo(antes);
        assertThat(cierresEnBitacora()).isZero();
        assertThat(revision()).isEqualTo(2);
        dto.put("revisionLibro", revision());
        String llave = clave();
        var cierre = enviar(post(ruta), dto, 200, llave);
        dinero(cierre, "diferencia", "0");
        assertThat(enviar(post(ruta), dto, 200, llave)).isEqualTo(cierre);
        rechazarOtraCuenta(post(ruta).contentType(MediaType.APPLICATION_JSON).content(dto.toString()), llave);
        assertThat(cierresEnBitacora()).isOne();
    }

    @Test
    void unPagoConTarjetaCambiaLaRevisionSinCambiarElEfectivo() throws Exception {
        abrir();
        long inicial = revision();
        var dto = solicitud(producto(18, 1), "INMEDIATO");
        pagos(dto, pago("TARJETA", 18));
        enviar(post(API + "ventas"), dto, 201, clave());
        dinero(leer("cajas/abierta"), "esperado", "100");
        var rechazo = enviar(post(API + "cajas/" + caja + "/cierre"),
                nodo().put("contado", 100).put("revisionLibro", inicial), 409, clave());
        assertThat(rechazo.path("codigo").asText()).isEqualTo("LIBRO_MODIFICADO");
        dinero(cerrar(100, 200), "diferencia", "0");
    }

    private long cierresEnBitacora() {
        return numero("select count(*) from BITACORA_EVENTO where EVENTO='CIERRE_CAJA' and REGISTRO_ID=?", caja);
    }

    private long cobrarEnCaja(long producto, ObjectNode... medios) throws Exception {
        var dto = solicitud(producto, "INMEDIATO");
        pagos(dto, medios);
        return enviar(post(API + "ventas"), dto, 201, clave()).get("id").asLong();
    }

    private void dejarSaldoNegativo() throws Exception {
        abrir();
        long id = cobrarEnCaja(producto(118, 1), pago("EFECTIVO", 118));
        retirar("218", 201, clave());
        anular(id, anulacion("PAGADO", "PENDIENTE"), 200, clave());
        dinero(leer("cajas/abierta"), "esperado", "-118");
    }

    @Test
    void f21b01UnCentavoNegativoImpideCerrarAunqueSeCuenteEfectivo() throws Exception {
        abrir();
        long id = cobrarEnCaja(producto(118, 1), pago("EFECTIVO", 118));
        retirar("100.01", 201, clave());
        anular(id, anulacion("PAGADO", "PENDIENTE"), 200, clave());
        dinero(leer("cajas/abierta"), "esperado", "-0.01");
        assertThat(cerrar(10, 409).path("codigo").asText()).isEqualTo("EFECTIVO_ESPERADO_NEGATIVO");
        assertThat(leer("cajas/abierta").get("id").asLong()).isEqualTo(caja);
    }

    @Test
    void f21b02EsperadoCeroAdmiteUnSobranteReal() throws Exception {
        abrir();
        retirar("100", 201, clave());
        var arqueo = cerrar(2, 200);
        dinero(arqueo, "esperado", "0");
        dinero(arqueo, "diferencia", "2");
    }

    @Test
    void f21b03EsperadoPositivoAdmiteUnFaltanteReal() throws Exception {
        abrir();
        var arqueo = cerrar(97, 200);
        dinero(arqueo, "esperado", "100");
        dinero(arqueo, "diferencia", "-3");
    }

    @Test
    void f21b04RetiroYAnulacionSimultaneosNuncaConsolidanUnSaldoNegativo() throws Exception {
        abrir();
        long p = producto(118, 1);
        long id = cobrarEnCaja(p, pago("EFECTIVO", 118));
        var inicio = new CyclicBarrier(2);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            var retiro = hilos.submit(() -> {
                inicio.await(5, TimeUnit.SECONDS);
                return mvc.perform(post(API + "cajas/" + caja + "/movimientos").with(otroOperador())
                                .header("Idempotency-Key", clave()).contentType(MediaType.APPLICATION_JSON)
                                .content(egreso("218").toString()))
                        .andReturn().getResponse();
            });
            var reverso = hilos.submit(() -> {
                inicio.await(5, TimeUnit.SECONDS);
                return anular(id, anulacion("PAGADO", "PENDIENTE"), 200, clave());
            });
            var respuesta = retiro.get(15, TimeUnit.SECONDS);
            assertThat(reverso.get(15, TimeUnit.SECONDS).path("estadoCobro").asText()).isEqualTo("ANULADO");
            assertThat(anulaciones(id)).isOne();
            assertThat(stock(p)).isOne();
            verificarPuntos(0, 0);
            if (respuesta.getStatus() == 201) {
                dinero(leer("cajas/abierta"), "esperado", "-118");
                assertThat(cerrar(0, 409).path("codigo").asText()).isEqualTo("EFECTIVO_ESPERADO_NEGATIVO");
                assertThat(cierresEnBitacora()).isZero();
            } else {
                assertThat(respuesta.getStatus()).isEqualTo(409);
                assertThat(json.readTree(respuesta.getContentAsByteArray()).path("codigo").asText())
                        .isEqualTo("EFECTIVO_INSUFICIENTE");
                dinero(cerrar(100, 200), "diferencia", "0");
            }
        }
    }

    @Test
    void f21b05PagoMixtoRevierteSoloElEfectivoAplicadoSinElVuelto() throws Exception {
        abrir();
        long id = cobrarEnCaja(producto(118, 1), pago("TARJETA", 80), pago("EFECTIVO", 50));
        dinero(leer("ventas/" + id), "vuelto", "12");
        retirar("138", 201, clave());
        anular(id, anulacion("PAGADO", "PENDIENTE"), 200, clave());
        dinero(leer("cajas/abierta"), "esperado", "-38");
        assertThat(cerrar(0, 409).path("codigo").asText()).isEqualTo("EFECTIVO_ESPERADO_NEGATIVO");
    }

    @Test
    void f21b06UnaRevisionCaducadaTienePrioridadSobreElSaldoNegativo() throws Exception {
        abrir();
        long id = cobrarEnCaja(producto(118, 1), pago("EFECTIVO", 118));
        retirar("218", 201, clave());
        var conteo = nodo().put("revisionLibro", revision()).put("contado", 0);
        anular(id, anulacion("PAGADO", "PENDIENTE"), 200, clave());
        var rechazo = enviar(post(API + "cajas/" + caja + "/cierre"), conteo, 409, clave());
        assertThat(rechazo.path("codigo").asText()).isEqualTo("LIBRO_MODIFICADO");
        assertThat(cerrar(0, 409).path("codigo").asText()).isEqualTo("EFECTIVO_ESPERADO_NEGATIVO");
    }

    @Test
    void f21b07CierreRechazadoConservaCajaLibroBitacoraYClave() throws Exception {
        dejarSaldoNegativo();
        String ruta = "cajas/" + caja;
        String llave = clave();
        var abierta = leer(ruta);
        var libro = leer(ruta + "/movimientos");
        var antes = conteos();
        var dto = nodo().put("contado", 0).put("revisionLibro", revision());
        var rechazo = enviar(post(API + ruta + "/cierre"), dto, 409, llave);
        assertThat(rechazo.path("codigo").asText()).isEqualTo("EFECTIVO_ESPERADO_NEGATIVO");
        assertThat(leer(ruta)).isEqualTo(abierta);
        assertThat(leer(ruta + "/movimientos")).isEqualTo(libro);
        assertThat(cierresEnBitacora()).isZero();
        assertThat(numero("select count(*) from SOLICITUD_POS where CLAVE=?", llave)).isZero();
        assertThat(conteos()).isEqualTo(antes);
    }

    @Test
    void f21b08SoloUnNuevoArqueoTrasConciliarPermiteCerrarUnaVez() throws Exception {
        dejarSaldoNegativo();
        String ruta = API + "cajas/" + caja;
        String llave = clave();
        var dto = nodo().put("contado", 0).put("revisionLibro", revision());
        enviar(post(ruta + "/cierre"), dto, 409, llave);
        movimiento("INGRESO", 100);
        assertThat(cerrar(0, 409).path("codigo").asText()).isEqualTo("EFECTIVO_ESPERADO_NEGATIVO");
        var ingreso = nodo().put("tipo", "INGRESO").put("importe", 18).put("motivo", "Retorno del retiro");
        enviar(post(ruta + "/movimientos"), ingreso, 201, clave());
        assertThat(enviar(post(ruta + "/cierre"), dto, 409, llave).path("codigo").asText())
                .isEqualTo("LIBRO_MODIFICADO");
        dto.put("revisionLibro", revision());
        var cierre = enviar(post(ruta + "/cierre"), dto, 200, llave);
        dinero(cierre, "esperado", "0");
        dinero(cierre, "diferencia", "0");
        assertThat(enviar(post(ruta + "/cierre"), dto, 200, llave)).isEqualTo(cierre);
        assertThat(cierresEnBitacora()).isOne();
    }

    @Test
    void cierreYAnulacionConcurrentesDejanUnArqueoConciliado() throws Exception {
        abrir();
        long productoId = producto(118, 1);
        var dto = solicitud(productoId, "INMEDIATO");
        pagos(dto, pago("EFECTIVO", 118));
        long pedidoId = enviar(post(API + "ventas"), dto, 201, clave()).path("id").asLong();
        var conteo = nodo().put("contado", 218).put("revisionLibro", revision());
        var inicio = new CyclicBarrier(2);
        int estado;
        try (var hilos = Executors.newFixedThreadPool(2)) {
            var cierre =
                    hilos.submit(
                            () -> {
                                inicio.await(5, TimeUnit.SECONDS);
                                return mvc.perform(post(API + "cajas/" + caja + "/cierre")
                                                .header("Idempotency-Key", clave())
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content(conteo.toString()))
                                        .andReturn().getResponse();
                            });
            var anulacion =
                    hilos.submit(
                            () -> {
                                inicio.await(5, TimeUnit.SECONDS);
                                return mvc.perform(
                                                post(API + "ventas/" + pedidoId + "/anulacion")
                                                        .header("Idempotency-Key", clave())
                                                        .contentType(MediaType.APPLICATION_JSON)
                                                        .content(motivo().toString()))
                                        .andReturn()
                                        .getResponse()
                                        .getStatus();
                            });
            var respuesta = cierre.get(15, TimeUnit.SECONDS);
            var arqueo = json.readTree(respuesta.getContentAsByteArray());
            estado = anulacion.get(15, TimeUnit.SECONDS);
            assertThat(estado).isIn(200, 409);
            if (estado == 200) {
                assertThat(respuesta.getStatus()).isEqualTo(409);
                assertThat(arqueo.path("codigo").asText()).isEqualTo("LIBRO_MODIFICADO");
                assertThat(cierresEnBitacora()).isZero();
                arqueo = cerrar(100, 200);
            } else {
                assertThat(respuesta.getStatus()).isEqualTo(200);
            }
            dinero(arqueo, "esperado", estado == 200 ? "100" : "218");
            dinero(arqueo, "diferencia", "0");
            assertThat(cierresEnBitacora()).isOne();
        }
        assertThat(stock(productoId)).isEqualByComparingTo(estado == 200 ? "1" : "0");
        assertThat(metrica("NUM_COMPRAS")).isEqualByComparingTo(estado == 200 ? "0" : "1");
        assertThat(leer("cajas/" + caja).path("estado").asText()).isEqualTo("CERRADA");
    }

    private long pedidoParaAnular(long producto) throws Exception {
        return enviar(post(API + "ventas"), solicitud(producto, "AL_ENTREGAR"), 201, clave())
                .get("id").asLong();
    }

    private ObjectNode anulacion(String cobro, String servicio) {
        return motivo().put("estadoCobroEsperado", cobro).put("estadoServicioEsperado", servicio);
    }

    private ObjectNode pagoEnEfectivo(int importe) {
        var dto = nodo();
        pagos(dto, pago("EFECTIVO", importe));
        return dto;
    }

    private JsonNode anular(long id, ObjectNode dto, int estado, String llave) throws Exception {
        return enviar(post(API + "ventas/" + id + "/anulacion"), dto, estado, llave);
    }

    private void rechazarAnulacion(long id, ObjectNode dto, String llave) throws Exception {
        assertThat(anular(id, dto, 409, llave).path("codigo").asText())
                .isEqualTo("ESTADO_PEDIDO_MODIFICADO");
    }

    private long anulaciones(long id) {
        return numero("select count(*) from BITACORA_EVENTO where EVENTO='ANULACION' and REGISTRO_ID=?", id);
    }

    @Test
    void b01AnulacionSoloConMotivoConservaElContratoAnterior() throws Exception {
        abrir();
        long id = pedidoParaAnular(producto(18, 2));
        entregar(id);
        enviar(post(API + "ventas/" + id + "/cobro"), pagoEnEfectivo(18), 200, clave());
        assertThat(anular(id, motivo(), 200, clave()).path("estadoCobro").asText()).isEqualTo("ANULADO");
        assertThat(anular(id, motivo(), 409, clave()).path("codigo").asText()).isEqualTo("YA_ANULADO");
        dinero(leer("cajas/abierta"), "esperado", "100");
    }

    @Test
    void b02AnulacionPendienteLiberaSoloLasReservasDelPedido() throws Exception {
        abrir();
        acumularDiezPuntos();
        long p = producto(18, 2);
        long id = enviar(post(API + "ventas"), conCanje(p, "AL_ENTREGAR", 8), 201, clave()).get("id").asLong();
        verificarPuntos(10, 8);
        assertThat(disponible(p)).isOne();
        long libro = revision();
        anular(id, anulacion("PENDIENTE", "PENDIENTE"), 200, clave());
        verificarPuntos(10, 0);
        assertThat(disponible(p)).isEqualByComparingTo("2");
        assertThat(revision()).isEqualTo(libro);
        assertThat(anulaciones(id)).isOne();
    }

    @Test
    void b03AnulacionPagadaConfirmadaRevierteUnaSolaVez() throws Exception {
        abrir();
        long p = producto(118, 3);
        long id = pedidoParaAnular(p);
        entregar(id);
        var pago = nodo();
        pagos(pago, pago("EFECTIVO", 18), pago("TARJETA", 100));
        enviar(post(API + "ventas/" + id + "/cobro"), pago, 200, clave());
        verificarPuntos(10, 0);
        var dto = anulacion("PAGADO", "ENTREGADO");
        String llave = clave();
        var respuesta = anular(id, dto, 200, llave);
        assertThat(anular(id, dto, 200, llave)).isEqualTo(respuesta);
        assertThat(respuesta.path("estadoCobro").asText()).isEqualTo("ANULADO");
        assertThat(anulaciones(id)).isOne();
        assertThat(revision()).isEqualTo(4);
        dinero(leer("cajas/abierta"), "esperado", "100");
        assertThat(stock(p)).isEqualByComparingTo("3");
        verificarPuntos(0, 0);
    }

    @Test
    void b04CobroDeOtraTerminalImpideAnularConElEstadoAnterior() throws Exception {
        abrir();
        long id = pedidoParaAnular(producto(18, 2));
        entregar(id);
        var observada = anulacion("PENDIENTE", "ENTREGADO");
        var ticket = enviar(post(API + "ventas/" + id + "/cobro").with(otroOperador()),
                pagoEnEfectivo(18), 200, clave());
        rechazarAnulacion(id, observada, clave());
        var actual = leer("ventas/" + id);
        assertThat(actual.get("ticket")).isEqualTo(ticket.get("ticket"));
        assertThat(actual.get("estadoCobro").asText()).isEqualTo("PAGADO");
        dinero(leer("cajas/abierta"), "esperado", "118");
    }

    @Test
    void b05CambioSoloEnCocinaMantieneElPedidoYLaReserva() throws Exception {
        abrir();
        long p = producto(18, 2);
        long id = pedidoParaAnular(p);
        estado(id, "EN_PREPARACION", 200);
        rechazarAnulacion(id, anulacion("PENDIENTE", "PENDIENTE"), clave());
        assertThat(leer("ventas/" + id).get("estadoServicio").asText()).isEqualTo("EN_PREPARACION");
        assertThat(disponible(p)).isOne();
        assertThat(revision()).isZero();
    }

    @Test
    void b06CambioDeAmbosEstadosExigeNuevaConfirmacion() throws Exception {
        abrir();
        long id = pedidoParaAnular(producto(18, 2));
        entregar(id);
        enviar(post(API + "ventas/" + id + "/cobro"), pagoEnEfectivo(18), 200, clave());
        rechazarAnulacion(id, anulacion("PENDIENTE", "PENDIENTE"), clave());
        assertThat(anulaciones(id)).isZero();
        anular(id, anulacion("PAGADO", "ENTREGADO"), 200, clave());
        rechazarAnulacion(id, anulacion("PAGADO", "ENTREGADO"), clave());
        assertThat(anulaciones(id)).isOne();
    }

    @Test
    void b07AnulacionConEstadosIncompletosOInvalidosEsErrorDeValidacion() throws Exception {
        abrir();
        long id = pedidoParaAnular(producto(18, 2));
        var antes = conteos();
        var servicioNoTextual = motivo().put("estadoCobroEsperado", "PENDIENTE");
        servicioNoTextual.putObject("estadoServicioEsperado");
        for (var dto : List.of(
                motivo().put("estadoCobroEsperado", "PENDIENTE"),
                motivo().put("estadoServicioEsperado", "PENDIENTE"),
                anulacion("COBRADO", "ENTREGADO"), anulacion("PENDIENTE", "PAGADO"),
                anulacion("", ""), anulacion("PENDIENTE", null), anulacion(null, null),
                motivo().putNull("estadoCobroEsperado"),
                anulacion("PENDIENTE", "LISTO").put("estadoCobroEsperado", false),
                servicioNoTextual,
                anulacion("PENDIENTE", "LISTO").put("estadoServicioEsperado", 1))) {
            assertThat(anular(id, dto, 400, clave()).get("codigo").asText()).isEqualTo("VALIDACION");
        }
        assertThat(conteos()).isEqualTo(antes);
        assertThat(anulaciones(id)).isZero();
    }

    @Test
    void b08CobroYAnulacionSimultaneosSoloPermitenUnaOperacion() throws Exception {
        abrir();
        long p = producto(118, 2);
        long id = pedidoParaAnular(p);
        entregar(id);
        String ruta = API + "ventas/" + id;
        var inicio = new CyclicBarrier(2);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            var cobro = hilos.submit(() -> {
                inicio.await(5, TimeUnit.SECONDS);
                return mvc.perform(post(ruta + "/cobro").with(otroOperador())
                                .header("Idempotency-Key", clave()).contentType(MediaType.APPLICATION_JSON)
                                .content(pagoEnEfectivo(118).toString()))
                        .andReturn().getResponse();
            });
            var cancelacion = hilos.submit(() -> {
                inicio.await(5, TimeUnit.SECONDS);
                return mvc.perform(post(ruta + "/anulacion")
                                .header("Idempotency-Key", clave()).contentType(MediaType.APPLICATION_JSON)
                                .content(anulacion("PENDIENTE", "ENTREGADO").toString()))
                        .andReturn().getResponse();
            });
            var pago = cobro.get(15, TimeUnit.SECONDS);
            var anular = cancelacion.get(15, TimeUnit.SECONDS);
            assertThat(List.of(pago.getStatus(), anular.getStatus())).containsExactlyInAnyOrder(200, 409);
            boolean pagado = pago.getStatus() == 200;
            var rechazo = pagado ? anular : pago;
            assertThat(json.readTree(rechazo.getContentAsByteArray()).get("codigo").asText())
                    .isEqualTo(pagado ? "ESTADO_PEDIDO_MODIFICADO" : "COBRO_NO_PERMITIDO");
            assertThat(leer("ventas/" + id).get("estadoCobro").asText()).isEqualTo(pagado ? "PAGADO" : "ANULADO");
            assertThat(anulaciones(id)).isEqualTo(pagado ? 0 : 1);
            assertThat(revision()).isEqualTo(pagado ? 1 : 0);
            dinero(leer("cajas/abierta"), "esperado", pagado ? "218" : "100");
            assertThat(stock(p)).isEqualByComparingTo(pagado ? "1" : "2");
            assertThat(disponible(p)).isEqualByComparingTo(stock(p));
            verificarPuntos(pagado ? 10 : 0, 0);
        }
    }

    @Test
    void b09AnulacionDesactualizadaNoDeshaceUnCanjeNiDesprotegeLasReservas() throws Exception {
        abrir();
        long origen = acumularDiezPuntos();
        long p = producto(8, 2);
        long id = enviar(post(API + "ventas"), conCanje(p, "AL_ENTREGAR", 8), 201, clave()).get("id").asLong();
        var rechazo = anular(origen, anulacion("PAGADO", "PENDIENTE"), 409, clave());
        assertThat(rechazo.get("codigo").asText()).isEqualTo("PUNTOS_RESERVADOS");
        verificarPuntos(10, 8);
        entregar(id);
        var pago = nodo();
        pagos(pago);
        enviar(post(API + "ventas/" + id + "/cobro"), pago, 200, clave());
        rechazarAnulacion(id, anulacion("PENDIENTE", "ENTREGADO"), clave());
        verificarPuntos(2, 0);
        assertThat(metrica("NUM_COMPRAS")).isEqualByComparingTo("2");
        assertThat(metrica("TOTAL_GASTADO")).isEqualByComparingTo("118");
        assertThat(numero("select count(*) from MOV_PUNTOS where CLIENTE_ID=? and TIPO='REVERSO'", cliente)).isZero();
    }

    @Test
    void b10ConflictoNoDejaEfectosParcialesNiConsumeLaClave() throws Exception {
        abrir();
        long p = producto(118, 2);
        long id = pedidoParaAnular(p);
        entregar(id);
        enviar(post(API + "ventas/" + id + "/cobro"), pagoEnEfectivo(118), 200, clave());
        var antes = conteos();
        var venta = leer("ventas/" + id);
        var libro = leer("cajas/" + caja + "/movimientos");
        String llave = clave();
        rechazarAnulacion(id, anulacion("PENDIENTE", "ENTREGADO"), llave);
        assertThat(conteos()).isEqualTo(antes);
        assertThat(leer("ventas/" + id)).isEqualTo(venta);
        assertThat(leer("cajas/" + caja + "/movimientos")).isEqualTo(libro);
        assertThat(stock(p)).isOne();
        assertThat(anulaciones(id)).isZero();
        assertThat(numero("select count(*) from SOLICITUD_POS where CLAVE=?", llave)).isZero();
        verificarPuntos(10, 0);
    }

    @Test
    void b11LaHuellaHistoricaConSoloMotivoPermiteRecuperarLaRespuesta() throws Exception {
        abrir();
        long id = pedidoParaAnular(producto(18, 2));
        String llave = clave();
        var respuesta = anular(id, motivo(), 200, llave);
        var anterior = nodo().put("usuarioId", 1);
        anterior.set("datos", motivo());
        var hash = java.security.MessageDigest.getInstance("SHA-256").digest(json.writeValueAsBytes(anterior));
        assertThat(db.queryForObject("select HUELLA from SOLICITUD_POS where CLAVE=?", String.class, llave))
                .isEqualTo(HexFormat.of().formatHex(hash));
        assertThat(anular(id, motivo(), 200, llave)).isEqualTo(respuesta);
        assertThat(anulaciones(id)).isOne();
    }

    @Test
    void b12ClaveConfirmadaNoAdmiteCambiosDeEstadoNiDeCuenta() throws Exception {
        abrir();
        long id = pedidoParaAnular(producto(18, 2));
        String llave = clave();
        var dto = anulacion("PENDIENTE", "PENDIENTE");
        anular(id, dto, 200, llave);
        for (var cambio : List.of(anulacion("PAGADO", "PENDIENTE"), anulacion("PENDIENTE", "LISTO"), motivo())) {
            assertThat(anular(id, cambio, 409, llave).get("codigo").asText()).isEqualTo("CLAVE_REUTILIZADA");
        }
        rechazarOtraCuenta(post(API + "ventas/" + id + "/anulacion")
                .contentType(MediaType.APPLICATION_JSON).content(dto.toString()), llave);
        assertThat(anulaciones(id)).isOne();
    }

    private List<Long> conteos() {
        return List.of(
                        "PEDIDO",
                        "PEDIDO_DETALLE",
                        "PEDIDO_DET_MOD",
                        "PEDIDO_COMPONENTE",
                        "VENTA",
                        "VENTA_DETALLE",
                        "VENTA_COMPONENTE",
                        "VENTA_DET_MOD",
                        "VENTA_PAGO",
                        "MOV_CAJA",
                        "MOV_PUNTOS",
                        "CLIENTE_METRICA",
                        "SOLICITUD_POS",
                        "AJUSTE_STOCK")
                .stream()
                .map(t -> numero("select count(*) from " + t))
                .toList();
    }

    private void abrir() throws Exception {
        caja =
                enviar(post(API + "cajas"), nodo().put("montoInicial", 100), 201, clave())
                        .path("id")
                        .asLong();
    }

    private long revision() throws Exception {
        return leer("cajas/abierta").get("revisionLibro").longValue();
    }

    private JsonNode cerrar(int contado, int status) throws Exception {
        return enviar(
                post(API + "cajas/" + caja + "/cierre"),
                nodo().put("contado", contado).put("revisionLibro", revision()),
                status,
                clave());
    }

    private void movimiento(String tipo, int importe) throws Exception {
        enviar(
                post(API + "cajas/" + caja + "/movimientos"),
                nodo().put("tipo", tipo).put("importe", importe).put("motivo", "Ajuste de prueba"),
                201,
                clave());
    }

    private void estado(long id, String estado, int status) throws Exception {
        enviar(
                patch(API + "ventas/" + id + "/estado"),
                nodo().put("estado", estado),
                status,
                clave());
    }

    private void entregar(long id) throws Exception {
        estado(id, "EN_PREPARACION", 200);
        estado(id, "LISTO", 200);
        estado(id, "ENTREGADO", 200);
    }

    private long producto(int precio, int stock) {
        long id =
                insertar.insertar(
                        """
                        insert into PRODUCTO(NOMBRE,CATEGORIA_ID,PRECIO_FINAL,CONTROLA_STOCK,STOCK_ACTUAL,STOCK_MINIMO,ACTIVO)
                        values (?,?,?,1,?,0,1)
                        """,
                        prefijo,
                        categoria,
                        precio,
                        stock);
        productos.add(id);
        return id;
    }

    private long numero(String sql, Object... args) {
        return db.queryForObject(sql, Long.class, args);
    }

    private BigDecimal disponible(long producto) throws Exception {
        for (var fila : leer("catalogo/disponibilidad").get("productos")) {
            if (fila.get("productoId").asLong() == producto) {
                return fila.get("disponible").decimalValue();
            }
        }
        throw new AssertionError("Falta el producto " + producto);
    }

    private BigDecimal stock(long p) {
        return db.queryForObject(
                "select STOCK_ACTUAL from PRODUCTO where ID=?", BigDecimal.class, p);
    }

    private long acumularDiezPuntos() throws Exception {
        var dto = solicitud(producto(118, 2), "INMEDIATO");
        pagos(dto, pago("TRANSFERENCIA", 118));
        return enviar(post(API + "ventas"), dto, 201, clave()).get("id").asLong();
    }

    private ObjectNode conCanje(long productoId, String modalidad, int puntos) {
        var dto = solicitud(productoId, modalidad);
        dto.withObject("/cabecera").put("puntosCanje", puntos);
        return dto;
    }

    private void verificarPuntos(long acumulado, long reservado) throws Exception {
        var datos = leer("salon/clientes?clienteId=" + cliente);
        assertThat(datos.at("/items/0/id").longValue()).isEqualTo(cliente);
        var puntos = datos.get("puntos");
        assertThat(puntos.get("saldoAcumulado").longValue()).isEqualTo(acumulado);
        assertThat(puntos.get("saldoReservado").longValue()).isEqualTo(reservado);
        assertThat(puntos.get("saldoDisponible").longValue()).isEqualTo(acumulado - reservado);
    }

    private BigDecimal metrica(String campo) {
        return db.queryForObject(
                "select " + campo + " from CLIENTE_METRICA where CLIENTE_ID=?",
                BigDecimal.class,
                cliente);
    }

    private void dinero(JsonNode n, String campo, String esperado) {
        assertThat(n.get(campo).decimalValue()).isEqualByComparingTo(esperado);
    }

    private ObjectNode referencia(int precio) {
        var referencia = nodo().put("nombre", prefijo).put("precioUnitario", precio);
        referencia.putArray("receta");
        return referencia;
    }

    private ObjectNode conReferencia(long p, int precio, String modalidad) {
        var dto = solicitud(p, modalidad);
        dto.withObject("/cabecera").put("cajaId", caja);
        dto.putObject("condiciones").put("moneda", original.get("moneda").asText())
                .put("tasaImpuesto", 18).put("total", precio).put("usaPuntos", true)
                .put("valorPunto", 1).put("gastoPorPunto", 10);
        dto.withObject("/detalles/0").set("referencia", referencia(precio));
        return dto;
    }

    private ObjectNode solicitud(long p, String modalidad) {
        var dto = nodo();
        dto.putObject("cabecera")
                .put("clienteId", cliente)
                .put("modalidad", modalidad)
                .put("canal", "MOSTRADOR");
        dto.putArray("detalles").add(linea(p, 1));
        dto.putArray("pagos");
        return dto;
    }

    private ObjectNode linea(long p, int cantidad) {
        return nodo().put("productoId", p).put("cantidad", cantidad);
    }

    private ObjectNode pago(String metodo, int recibido) {
        return nodo().put("metodo", metodo).put("recibido", recibido);
    }

    private void pagos(ObjectNode dto, ObjectNode... pagos) {
        dto.putArray("pagos").addAll(List.of(pagos));
    }

    private ObjectNode motivo() {
        return nodo().put("motivo", "Solicitud de prueba");
    }

    private ObjectNode nodo() {
        return json.createObjectNode();
    }

    private String clave() {
        return prefijo + UUID.randomUUID().toString().substring(0, 16);
    }

    private JsonNode leer(String ruta) throws Exception {
        return json.readTree(
                mvc.perform(get(API + ruta))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsByteArray());
    }

    private JsonNode enviar(
            MockHttpServletRequestBuilder peticion, ObjectNode dto, int status, String clave)
            throws Exception {
        return json.readTree(
                mvc.perform(
                                peticion.header("Idempotency-Key", clave)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(dto.toString()))
                        .andExpect(status().is(status))
                        .andReturn()
                        .getResponse()
                        .getContentAsByteArray());
    }
}
