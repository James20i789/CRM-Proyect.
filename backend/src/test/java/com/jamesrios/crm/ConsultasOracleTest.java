package com.jamesrios.crm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.*;
import com.jamesrios.crm.repository.pos.InsertOracle;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

@EnabledIfEnvironmentVariable(named = "CRM_TEST_ORACLE", matches = "true")
@ActiveProfiles("prod")
@SpringBootTest
@org.springframework.context.annotation.Import(PeticionesAdmin.class)
@AutoConfigureMockMvc
@Transactional
class ConsultasOracleTest extends ClaveJwtPrueba {
    private static final LocalDate CORTE = LocalDate.of(2025, 6, 30);
    private static final String API = "/api/v1/";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired InsertOracle insertar;
    private final String marca = "F4-" + UUID.randomUUID();
    private long caja, cliente, categoria, producto;

    record Ticket(long pedido, long venta) {}

    @BeforeEach
    void preparar() {
        db.update("update NEGOCIO_CONFIG set ZONA_HORARIA='America/Lima' where ID=1");
        caja =
                insertar.insertar(
                        """
                        insert into CAJA(MONEDA,ESTADO,APERTURA,MONTO_INICIAL)
                        values ('PEN','ABIERTA',timestamp '2024-01-01 00:00:00',0)
                        """);
        cliente = cliente("Ana");
        categoria = insertar.insertar("insert into CATEGORIA(NOMBRE,ACTIVO) values (?,1)", marca);
        producto = producto("café", 1, 2, 2, 1);
    }

    private long cliente(String nombre) {
        return insertar.insertar(
                "insert into CLIENTE(NOMBRE,ACTIVO,CUMPLEANOS,PREFERENCIAS) values (?,1,date"
                    + " '1990-06-02','sin ají')",
                marca + nombre);
    }

    private long producto(String nombre, int control, int stock, int minimo, int activo) {
        return insertar.insertar(
                """
insert into PRODUCTO(CATEGORIA_ID,NOMBRE,PRECIO_FINAL,CONTROLA_STOCK,STOCK_ACTUAL,STOCK_MINIMO,ACTIVO)
values (?,?,10,?,?,?,?)
""",
                categoria,
                marca + nombre,
                control,
                stock,
                minimo,
                activo);
    }

    private LocalDateTime fecha(int diasAntes) {
        return CORTE.minusDays(diasAntes).atTime(17, 0);
    }

    private long pedido(Long clienteId, LocalDateTime fecha, String estado) {
        return insertar.insertar(
                """
insert into PEDIDO(CAJA_ID,CLIENTE_ID,CANAL,MODALIDAD,ESTADO_SERVICIO,FECHA_APERTURA,MONEDA,
    RUBRO,PREFIJO_TICKET,TASA_IMPUESTO,DESCUENTO_MANUAL,PUNTOS_CANJE)
values (?,?,'MOSTRADOR','INMEDIATO',?,?,'PEN','CAFETERIA','F4',0,0,0)
""",
                caja,
                clienteId,
                estado,
                fecha);
    }

    private Ticket cobrar(
            Long clienteId, LocalDateTime fecha, BigDecimal total, LocalDateTime anulacion) {
        String estado = anulacion == null ? "PAGADO" : "ANULADO";
        long p = pedido(clienteId, fecha, anulacion == null ? "ENTREGADO" : "ANULADO");
        long v =
                insertar.insertar(
                        """
insert into VENTA(PEDIDO_ID,CAJA_ID,CLIENTE_ID,TICKET,FECHA_COBRO,FECHA_ANULACION,MOTIVO_ANULACION,
    ESTADO,RUBRO,MONEDA,TASA_IMPUESTO,BRUTO,DESCUENTO,SUBTOTAL,IMPUESTO,TOTAL)
values (?,?,?,?,?,?,?,?,'CAFETERIA','PEN',0,?,0,?,0,?)
""",
                        p,
                        caja,
                        clienteId,
                        "F4-" + p,
                        fecha,
                        anulacion,
                        anulacion == null ? null : "Devolución",
                        estado,
                        total,
                        total,
                        total);
        return new Ticket(p, v);
    }

    private void pagada(long clienteId, int dias, String importe) {
        cobrar(clienteId, fecha(dias), new BigDecimal(importe), null);
    }

    private void componente(Ticket t, Long combo, int unidades) {
        Long idProducto = combo == null ? producto : null;
        long linea =
                insertar.insertar(
                        """
insert into PEDIDO_DETALLE(PEDIDO_ID,PRODUCTO_ID,COMBO_ID,NOMBRE_ITEM,CANTIDAD,PRECIO_UNITARIO,IMPORTE)
values (?,?,?,'Línea original',1,10,10)
""",
                        t.pedido,
                        idProducto,
                        combo);
        long vendido =
                insertar.insertar(
                        """
insert into VENTA_DETALLE(VENTA_ID,PEDIDO_DETALLE_ID,PRODUCTO_ID,COMBO_ID,NOMBRE_ITEM,CANTIDAD,PRECIO_UNITARIO,IMPORTE)
values (?,?,?,?,'Línea original',1,10,10)
""",
                        t.venta,
                        linea,
                        idProducto,
                        combo);
        db.update(
                "insert into VENTA_COMPONENTE(DETALLE_ID,PRODUCTO_ID,CANTIDAD,CANT_DESCONTADA)"
                    + " values (?,?,?,0)",
                vendido,
                producto,
                unidades);
    }

    private void pago(Ticket t, String metodo, int recibido, int aplicado) {
        db.update(
                "insert into VENTA_PAGO(VENTA_ID,METODO,RECIBIDO,APLICADO,VUELTO) values"
                    + " (?,?,?,?,?)",
                t.venta,
                metodo,
                recibido,
                aplicado,
                recibido - aplicado);
    }

    private JsonNode leer(String ruta) throws Exception {
        var respuesta =
                mvc.perform(get(API + ruta))
                        .andExpect(status().isOk())
                        .andExpect(header().exists("X-Trace-Id"))
                        .andReturn()
                        .getResponse();
        return json.readTree(respuesta.getContentAsByteArray());
    }

    private void numero(JsonNode nodo, String clave, String esperado) {
        assertThat(nodo.get(clave).decimalValue()).as(clave).isEqualByComparingTo(esperado);
    }

    private JsonNode perfil(long id, LocalDate corte) throws Exception {
        return leer("crm/clientes/" + id + "/perfil-360?corte=" + corte);
    }

    @Test
    void resumenTicketPonderadoAnulacionesYCorteLocal() throws Exception {
        var mixto = cobrar(cliente, CORTE.atTime(5, 0), new BigDecimal("118"), null);
        db.update(
                "update VENTA set BRUTO=120,DESCUENTO=2,SUBTOTAL=100,IMPUESTO=18,TASA_IMPUESTO=18"
                    + " where ID=?",
                mixto.venta);
        pago(mixto, "EFECTIVO", 50, 38);
        pago(mixto, "TARJETA", 40, 40);
        pago(mixto, "TARJETA", 40, 40);
        cobrar(cliente, CORTE.plusDays(1).atTime(4, 59), BigDecimal.ZERO, null);
        cobrar(null, CORTE.plusDays(1).atTime(5, 0), new BigDecimal("240"), null);
        cobrar(cliente, CORTE.atTime(4, 59), new BigDecimal("33"), null);
        var anulada = cobrar(cliente, fecha(0), new BigDecimal("60"), fecha(-1));
        pago(anulada, "EFECTIVO", 60, 60);
        pedido(cliente, fecha(0), "PENDIENTE");
        String dia = "?desde=2025-06-30&hasta=2025-07-01";
        var r = leer("reportes/resumen-ventas" + dia);
        numero(r, "ventas", "2");
        numero(r, "ingreso", "118");
        numero(r, "ticketPromedio", "59");
        numero(r, "subtotal", "100");
        numero(r, "impuesto", "18");
        numero(r, "descuento", "2");
        numero(r, "ventasAnuladas", "1");
        numero(r, "importeAnulado", "60");
        assertThat(r.at("/periodos/0/periodo").asText()).isEqualTo("2025-06-30");
        var mes = leer("reportes/resumen-ventas?desde=2025-06-30&hasta=2025-07-02&agrupacion=MES");
        numero(mes, "ticketPromedio", "119.33");
        assertThat(mes.path("periodos").size()).isEqualTo(2);
        numero(mes.at("/periodos/1"), "importeAnulado", "0");
        var medio = leer("reportes/metodos-pago" + dia);
        numero(medio.at("/items/0"), "ventas", "1");
        numero(medio.at("/items/0"), "importeAplicado", "80");
        numero(medio.at("/items/1"), "importeAplicado", "38");
        var tarjeta = leer("reportes/metodos-pago" + dia + "&metodoPago=TARJETA");
        assertThat(tarjeta.path("items").size()).isOne();
        numero(leer("reportes/resumen-ventas" + dia + "&metodoPago=TARJETA"), "ingreso", "118");
        var vacio = leer("reportes/resumen-ventas" + dia + "&canal=MESA");
        assertThat(vacio.path("periodos").isEmpty()).isTrue();
        numero(vacio, "ingreso", "0");
    }

    @Test
    void perfilPuntosYRecetaCongeladaConAnulacionPosterior() throws Exception {
        var t = cobrar(cliente, fecha(2), new BigDecimal("30"), null);
        var anulada = cobrar(cliente, fecha(0), new BigDecimal("70"), fecha(-1));
        var combo =
                insertar.insertar(
                        "insert into COMBO(NOMBRE,PRECIO_FINAL,ACTIVO) values (?,20,1)", marca);
        db.update(
                "insert into COMBO_ITEM(COMBO_ID,PRODUCTO_ID,CANTIDAD) values (?,?,99)",
                combo,
                producto);
        componente(t, null, 1);
        componente(t, combo, 3);
        componente(anulada, combo, 8);
        long mov =
                insertar.insertar(
                        "insert into MOV_PUNTOS(CLIENTE_ID,VENTA_ID,TIPO,PUNTOS,FECHA) values"
                            + " (?,?,'ACUMULACION',7,?)",
                        cliente,
                        anulada.venta,
                        fecha(0));
        db.update(
                "insert into MOV_PUNTOS(CLIENTE_ID,VENTA_ID,ORIGEN_ID,TIPO,PUNTOS,FECHA) values"
                    + " (?,?,?,'REVERSO',-7,?)",
                cliente,
                anulada.venta,
                mov,
                fecha(-1));
        var antes = perfil(cliente, CORTE);
        numero(antes, "saldoPuntos", "7");
        numero(antes, "compras", "2");
        numero(antes, "totalGastado", "100");
        numero(antes, "ticketPromedio", "50");
        numero(antes, "intervaloMedioDias", "2");
        assertThat(antes.path("preferencias").asText()).isEqualTo("sin ají");
        assertThat(antes.at("/historial/0/pedidoId").asLong()).isEqualTo(anulada.pedido);
        numero(antes.at("/productosMasConsumidos/0"), "unidades", "12");
        var despues = perfil(cliente, CORTE.plusDays(1));
        numero(despues, "saldoPuntos", "0");
        numero(despues, "compras", "1");
        numero(despues, "totalGastado", "30");
        assertThat(despues.path("intervaloMedioDias").isNull()).isTrue();
        var ranking = leer("reportes/top-productos?texto=" + marca);
        numero(ranking.at("/items/0"), "unidades", "4");
        numero(ranking.at("/items/0"), "tickets", "1");
        db.update("update CLIENTE set ACTIVO=0 where ID=?", cliente);
        mvc.perform(get(API + "crm/clientes/" + cliente + "/perfil-360"))
                .andExpect(status().isNotFound());
    }

    @Test
    void segmentosUmbralesConfigurablesVentanaYAlertas() throws Exception {
        long vip = cliente("VIP"),
                riesgo = cliente("riesgo"),
                inactivo = cliente("inactivo"),
                frecuente = cliente("frecuente");
        for (int i = 0; i < 8; i++) pagada(vip, 59, "62.50");
        for (int i = 0; i < 4; i++) pagada(frecuente, i == 0 ? 179 : 1, "10");
        pagada(frecuente, 180, "900");
        pagada(riesgo, 60, "100");
        pagada(inactivo, 120, "100");
        String filtros = "?corte=" + CORTE + "&texto=" + marca;
        var seg = leer("crm/segmentacion" + filtros + "&orden=FRECUENCIA&direccion=DESC");
        assertThat(seg.at("/items/0/segmento").asText()).isEqualTo("VIP");
        assertThat(seg.at("/items/1/segmento").asText()).isEqualTo("FRECUENTE");
        numero(seg.at("/items/1"), "gastoVentana", "40");
        assertThat(perfil(inactivo, CORTE.minusDays(1)).path("segmento").asText())
                .isEqualTo("EN_RIESGO");
        var kpi = leer("crm/kpis" + filtros);
        for (String s : List.of("NUEVO", "VIP", "EN_RIESGO", "INACTIVO", "FRECUENTE"))
            numero(kpi.path("clientesPorSegmento"), s, "1");
        numero(kpi, "clientes", "5");
        numero(kpi, "sinCompras", "1");
        numero(kpi, "compras", "15");
        numero(kpi, "gasto", "1640");
        numero(kpi, "ticketPromedio", "109.33");
        var alertas = leer("crm/alertas" + filtros + "&segmento=EN_RIESGO");
        assertThat(alertas.path("items").size()).isEqualTo(2);
        assertThat(leer("crm/alertas" + filtros + "&tipo=CUMPLEANOS&mes=7").path("items").isEmpty())
                .isTrue();
        db.update("update REGLA_CRM set MIN_GASTO_VIP=501 where NEGOCIO_ID=1");
        assertThat(perfil(vip, CORTE).path("segmento").asText()).isEqualTo("FRECUENTE");
        var nuevo = perfil(cliente, CORTE);
        assertThat(nuevo.path("recenciaDias").isNull()).isTrue();
        assertThat(nuevo.path("historial").isEmpty()).isTrue();
    }

    @Test
    void filtrosCombinadosConservanElContratoDetalladoDelPos() throws Exception {
        var t = cobrar(cliente, fecha(0), new BigDecimal("50"), null);
        pago(t, "EFECTIVO", 60, 50);
        componente(t, null, 1);
        var mod = insertar.insertar("insert into MODIFICADOR(NOMBRE,ACTIVO) values (?,1)", marca);
        db.update(
                """
                insert into VENTA_DET_MOD(DETALLE_ID,MODIFICADOR_ID,NOMBRE)
                select ID,?,'Sin azúcar' from VENTA_DETALLE where VENTA_ID=?
                """,
                mod,
                t.venta);
        long pendiente = pedido(cliente, fecha(0), "PENDIENTE");
        String filtros =
                "desde=2025-06-30&hasta=2025-07-01&canal=MOSTRADOR&rubro=CAFETERIA&segmento=NUEVO&corteSegmento="
                        + CORTE
                        + "&texto="
                        + marca;
        var lista =
                leer(
                        "ventas?"
                                + filtros
                                + "&estado=PAGADO&metodoPago=EFECTIVO&orden=FECHA&direccion=ASC");
        assertThat(lista.path("items").size()).isOne();
        assertThat(lista.at("/items/0")).isEqualTo(leer("ventas/" + t.pedido));
        String paginas = "ventas?" + filtros + "&orden=TOTAL&direccion=ASC&tamano=1&pagina=";
        var primera = leer(paginas + "0");
        assertThat(primera.path("total").asLong()).isEqualTo(2);
        assertThat(primera.path("paginas").asInt()).isEqualTo(2);
        assertThat(primera.at("/items/0")).isEqualTo(leer("ventas/" + pendiente));
        assertThat(leer(paginas + "1").at("/items/0")).isEqualTo(leer("ventas/" + t.pedido));
        var fuera = leer(paginas + "2");
        assertThat(fuera.path("items").isEmpty()).isTrue();
        assertThat(fuera.path("total").asLong()).isEqualTo(2);
        assertThat(leer("ventas?" + filtros + "&estado=ANULADO").path("items").isEmpty()).isTrue();
        assertThat(leer("ventas?texto=%25").path("items").isEmpty()).isTrue();
        var semana =
                leer(
                        "reportes/resumen-ventas?"
                                + filtros
                                + "&estado=PAGADO&metodoPago=EFECTIVO&agrupacion=SEMANA");
        assertThat(semana.at("/periodos/0/periodo").asText()).isEqualTo("2025-06-30");
        numero(semana, "ingreso", "50");
    }

    @Test
    void directorioYProductosFiltranAntesDePaginar() throws Exception {
        long segundo = cliente("Beto");
        cliente("Carla");
        var directorio = leer("clientes?texto=" + marca + "&segmento=NUEVO&corte=" + CORTE
                + "&orden=NOMBRE&direccion=ASC&pagina=1&tamano=1");
        assertThat(directorio.at("/items/0/id").asLong()).isEqualTo(segundo);
        assertThat(directorio.path("total").asInt()).isEqualTo(3);
        long repuesto = producto("reposición", 1, 0, 1, 1);
        producto("libre", 0, 0, 0, 1);
        var articulos = leer("productos?texto=" + marca + "&soloBajo=true&pagina=1&tamano=1");
        assertThat(articulos.at("/items/0/id").asLong()).isEqualTo(repuesto);
        assertThat(articulos.path("total").asInt()).isEqualTo(2);
        for (String ruta : List.of("clientes", "productos", "ventas")) {
            for (String invalido : List.of("pagina=-1", "tamano=0", "tamano=101")) {
                mvc.perform(get(API + ruta + "?" + invalido)).andExpect(status().isBadRequest());
            }
        }
    }

    @Test
    void reposicionEnElMinimoExcluyeInactivosYStockLibre() throws Exception {
        long falta = producto("faltante", 1, 1, 4, 1);
        producto("libre", 0, 0, 3, 1);
        producto("inactivo", 1, 0, 4, 0);
        producto("disponible", 1, 6, 4, 1);
        var stock = leer("reportes/stock-bajo?categoriaId=" + categoria + "&texto=" + marca);
        assertThat(stock.path("items").size()).isEqualTo(2);
        numero(stock.at("/items/0"), "productoId", Long.toString(falta));
        numero(stock.at("/items/1"), "faltante", "0");
        assertThat(
                        leer("reportes/stock-bajo?categoriaId="
                                        + categoria
                                        + "&orden=STOCK&direccion=DESC")
                                .at("/items/0/productoId")
                                .asLong())
                .isEqualTo(producto);
    }
}
