"""Integridad de Caja en Chromium contra la API real y un esquema exclusivo de pruebas."""
import os
import unittest
from uuid import uuid4

from playwright.sync_api import expect, sync_playwright


class CajaInterrumpida(unittest.TestCase):
    def setUp(self):
        base = os.environ["CRM_E2E_URL"].rstrip("/")
        datos = {"usuario": os.environ["CRM_E2E_USUARIO"], "clave": os.environ["CRM_E2E_CLAVE"]}
        motor = sync_playwright().start()
        self.addCleanup(motor.stop)
        self.api = motor.request.new_context(base_url=base)
        self.addCleanup(self.api.dispose)
        sesion = self.api.post("/api/v1/auth/login", data=datos)
        self.assertEqual(sesion.status, 200)
        self.token = sesion.json()["accessToken"]
        self.caja = self.abrir(100)
        self.ruta = f"cajas/{self.caja}"
        self.motivo = "Cambio " + uuid4().hex[:10]

        navegador = motor.chromium.launch(executable_path=os.getenv("CRM_E2E_CHROMIUM"))
        self.addCleanup(navegador.close)
        self.pagina = navegador.new_page(locale="es-PE")
        self.pagina.goto(base + "/login")
        expect(self.pagina.locator("form.ng-invalid")).to_be_visible()
        self.campo("Usuario").fill(datos["usuario"])
        self.campo("Contraseña").fill(datos["clave"])
        self.boton("Ingresar").click()
        expect(self.pagina).to_have_url(base + "/dashboard")
        self.pagina.goto(base + "/caja", wait_until="networkidle")
        self.envios = []
        self.consultas = []
        self.pagina.on("request", self.anotar)

    def solicitar(self, ruta, cuerpo=None):
        respuesta = self.api.fetch(
            "/api/v1/" + ruta, method="GET" if cuerpo is None else "POST", data=cuerpo,
            headers={"Authorization": "Bearer " + self.token, "Idempotency-Key": uuid4().hex},
        )
        self.assertTrue(respuesta.ok, (ruta, respuesta.status))
        return respuesta.json()

    def abrir(self, monto):
        caja = self.solicitar("cajas", {"montoInicial": monto})["id"]
        self.addCleanup(self.cerrar, caja)
        return caja

    def cerrar(self, identificador):
        caja = self.solicitar(f"cajas/{identificador}")
        if caja["estado"] == "ABIERTA":
            self.solicitar(f"cajas/{identificador}/cierre", {
                "contado": caja["esperado"], "revisionLibro": caja["revisionLibro"],
            })

    def boton(self, nombre):
        return self.pagina.get_by_role("button", name=nombre, exact=True)

    def campo(self, nombre):
        return self.pagina.get_by_label(nombre, exact=True)

    def anotar(self, peticion):
        if peticion.method == "POST" and peticion.url.endswith("/movimientos"):
            self.envios.append((peticion.url, peticion.headers["idempotency-key"], peticion.post_data_json))
        if peticion.method == "GET" and peticion.url.endswith("/movimientos/confirmacion"):
            self.consultas.append(peticion.headers["idempotency-key"])

    def preparar_movimiento(self, tipo, importe):
        self.boton("Registrar movimiento").click()
        self.campo("Tipo de movimiento").select_option(tipo)
        self.campo("Motivo").fill(self.motivo)
        self.campo("Importe").fill(importe)

    def interrumpir(self, corte, tipo="INGRESO", importe="10"):
        self.preparar_movimiento(tipo, importe)
        self.pagina.route("**/movimientos", corte, times=1)
        self.boton("Guardar movimiento").click()
        expect(self.boton("Verificar movimiento")).to_be_visible()
        expect(self.boton("Cerrar caja")).to_have_count(0)
        self.assertEqual(len(self.envios), 1)
        self.assertFalse(self.pagina.evaluate("m => JSON.stringify(sessionStorage).includes(m)", self.motivo))

    def comprobar_asiento(self, esperado):
        caja = self.solicitar(self.ruta)
        self.assertEqual(caja["esperado"], esperado)
        self.assertEqual(caja["revisionLibro"], 1)
        filas = self.solicitar(self.ruta + "/movimientos")["items"]
        self.assertEqual(len(filas), 1)
        self.assertEqual(filas[0]["motivo"], self.motivo)

    def retirar_cobro(self):
        categoria = self.solicitar("categorias", {"nombre": self.motivo})
        producto = self.solicitar("productos", {
            "nombre": self.motivo, "categoriaId": categoria["id"], "precioFinal": 30,
            "controlaStock": True, "stockActual": 1, "stockMinimo": 0,
        })
        venta = self.solicitar("ventas", {
            "cabecera": {"cajaId": self.caja, "canal": "MOSTRADOR", "modalidad": "INMEDIATO"},
            "detalles": [{"productoId": producto["id"], "cantidad": 1}],
            "pagos": [{"metodo": "EFECTIVO", "recibido": 30}],
        })
        self.solicitar(self.ruta + "/movimientos", {
            "tipo": "EGRESO", "importe": 130, "motivo": "Retiro del efectivo y el fondo inicial",
        })
        self.addCleanup(self.reponer_retiro_de_prueba)
        return venta

    def anular_cobro(self, venta):
        self.solicitar(f"ventas/{venta['id']}/anulacion", {
            "motivo": "Devolución del cobro retirado",
            "estadoCobroEsperado": venta["estadoCobro"],
            "estadoServicioEsperado": venta["estadoServicio"],
        })
        self.assertEqual(self.solicitar(self.ruta)["esperado"], -30)

    def reponer_retiro_de_prueba(self):
        caja = self.solicitar(self.ruta)
        if caja["estado"] == "ABIERTA" and caja["esperado"] < 0:
            self.solicitar(self.ruta + "/movimientos", {
                "tipo": "INGRESO", "importe": -caja["esperado"], "motivo": "Retorno del retiro de prueba",
            })

    def test_e01_advierte_del_efectivo_negativo_al_consultar_la_caja(self):
        self.anular_cobro(self.retirar_cobro())
        self.pagina.reload(wait_until="networkidle")
        aviso = self.pagina.get_by_role("status").filter(has_text="Cierre bloqueado")
        expect(aviso).to_contain_text("efectivo esperado negativo")
        expect(aviso).to_contain_text("movimientos reales con su motivo")
        expect(self.boton("Registrar movimiento")).to_be_enabled()
        self.assertEqual(self.solicitar(self.ruta)["revisionLibro"], 3)

    def test_e02_la_lectura_previa_al_conteo_bloquea_el_cierre_sin_enviar(self):
        self.anular_cobro(self.retirar_cobro())
        cierres = []
        self.pagina.on("request", lambda r: cierres.append(r) if r.url.endswith("/cierre") else None)
        self.boton("Cerrar caja").click()
        expect(self.boton("Cerrar caja")).to_be_disabled()
        expect(self.boton("Confirmar cierre")).to_have_count(0)
        self.assertEqual(cierres, [])
        self.assertEqual(self.solicitar(self.ruta)["estado"], "ABIERTA")

    def test_e03_anulacion_durante_el_arqueo_descarta_el_conteo_y_bloquea_otro_cierre(self):
        venta = self.retirar_cobro()
        self.boton("Cerrar caja").click()
        self.campo("Efectivo contado").fill("0")
        self.anular_cobro(venta)
        with self.pagina.expect_response("**/cierre") as respuesta:
            self.boton("Confirmar cierre").click()
        self.assertEqual(respuesta.value.status, 409)
        self.assertEqual(respuesta.value.json()["codigo"], "LIBRO_MODIFICADO")
        expect(self.pagina.get_by_role("dialog")).to_have_count(0)
        expect(self.boton("Cerrar caja")).to_be_disabled()
        expect(self.boton("Actualizar libro")).to_be_visible()
        self.assertEqual(self.solicitar(self.ruta)["estado"], "ABIERTA")

    def test_e04_conciliar_exige_motivo_lectura_vigente_y_nueva_confirmacion(self):
        self.anular_cobro(self.retirar_cobro())
        self.pagina.reload(wait_until="networkidle")
        self.preparar_movimiento("INGRESO", "10")
        self.campo("Motivo").fill("   ")
        expect(self.boton("Guardar movimiento")).to_be_disabled()
        self.campo("Motivo").fill("Retorno parcial del retiro")
        self.boton("Guardar movimiento").click()
        expect(self.pagina.get_by_role("row").filter(has_text="Retorno parcial")).to_be_visible()
        expect(self.boton("Cerrar caja")).to_be_disabled()
        self.solicitar(self.ruta + "/movimientos", {
            "tipo": "INGRESO", "importe": 20, "motivo": "Retorno del importe restante",
        })
        expect(self.boton("Cerrar caja")).to_be_disabled()
        self.boton("Actualizar libro").click()
        expect(self.boton("Cerrar caja")).to_be_enabled()
        expect(self.boton("Actualizar libro")).to_have_count(0)
        self.boton("Cerrar caja").click()
        expect(self.campo("Efectivo contado")).to_have_value("")
        self.campo("Efectivo contado").fill("0")
        with self.pagina.expect_response("**/cierre") as respuesta:
            self.boton("Confirmar cierre").click()
        self.assertEqual(respuesta.value.request.post_data_json["revisionLibro"], 5)
        self.assertEqual(respuesta.value.status, 200)
        self.assertEqual(respuesta.value.json()["diferencia"], 0)
        expect(self.boton("Abrir caja")).to_be_visible()

    def test_egreso_actualiza_el_saldo_bloquea_el_exceso_y_permite_el_importe_exacto(self):
        self.solicitar(self.ruta + "/movimientos", {
            "tipo": "EGRESO", "importe": 79.99, "motivo": "Retiro previo",
        })
        self.preparar_movimiento("EGRESO", "20.02")
        dialogo = self.pagina.get_by_role("dialog")
        expect(dialogo.get_by_text("Efectivo disponible", exact=True).locator("..")).to_contain_text("20.01")
        expect(dialogo.get_by_role("alert")).to_contain_text("supera el efectivo disponible")
        guardar = self.boton("Guardar movimiento")
        expect(guardar).to_be_disabled()
        self.campo("Importe").press("Enter")
        self.assertEqual(self.envios, [])
        self.campo("Tipo de movimiento").select_option("INGRESO")
        expect(guardar).to_be_enabled()
        self.campo("Tipo de movimiento").select_option("EGRESO")
        self.campo("Importe").fill("20.01")
        expect(guardar).to_be_enabled()
        guardar.click()
        expect(self.pagina.get_by_text("Movimiento registrado.", exact=False)).to_be_visible()
        self.assertEqual(len(self.envios), 1)
        self.assertEqual(self.solicitar(self.ruta)["esperado"], 0)

    def test_cobros_digitales_no_habilitan_el_egreso_en_una_caja_sin_efectivo(self):
        self.solicitar(self.ruta + "/movimientos", {
            "tipo": "EGRESO", "importe": 100, "motivo": "Retiro inicial",
        })
        categoria = self.solicitar("categorias", {"nombre": self.motivo})
        producto = self.solicitar("productos", {
            "nombre": self.motivo, "categoriaId": categoria["id"], "precioFinal": 30,
            "controlaStock": False, "stockActual": 0, "stockMinimo": 0,
        })
        self.solicitar("ventas", {
            "cabecera": {"cajaId": self.caja, "canal": "MOSTRADOR", "modalidad": "INMEDIATO"},
            "detalles": [{"productoId": producto["id"], "cantidad": 1}],
            "pagos": [{"metodo": m, "recibido": 10} for m in ("TARJETA", "TRANSFERENCIA", "BILLETERA_QR")],
        })
        self.preparar_movimiento("EGRESO", "0.01")
        expect(self.pagina.get_by_role("alert")).to_contain_text("supera el efectivo disponible")
        expect(self.boton("Guardar movimiento")).to_be_disabled()
        self.assertEqual(self.envios, [])
        self.assertEqual(self.solicitar(self.ruta)["esperado"], 0)

    def test_egreso_de_otra_terminal_durante_el_formulario_actualiza_el_libro_tras_el_rechazo(self):
        self.preparar_movimiento("EGRESO", "80")
        self.solicitar(self.ruta + "/movimientos", {
            "tipo": "EGRESO", "importe": 80, "motivo": "Retiro en otra terminal",
        })
        with self.pagina.expect_response(lambda r: r.url.endswith("/movimientos") and r.request.method == "POST") as envio:
            self.boton("Guardar movimiento").click()
        self.assertEqual(envio.value.status, 409)
        self.assertEqual(envio.value.json()["codigo"], "EFECTIVO_INSUFICIENTE")
        expect(self.pagina.get_by_role("alert")).to_contain_text("supera el efectivo disponible")
        expect(self.pagina.get_by_role("row").filter(has_text="Retiro en otra terminal")).to_be_visible()
        expect(self.pagina.get_by_role("row").filter(has_text=self.motivo)).to_have_count(0)
        self.assertEqual(self.solicitar(self.ruta)["esperado"], 20)
        self.assertEqual(len(self.solicitar(self.ruta + "/movimientos")["items"]), 1)
        self.pagina.reload(wait_until="networkidle")
        expect(self.boton("Verificar movimiento")).to_have_count(0)
        self.assertEqual(len(self.envios), 1)

    def test_recupera_el_egreso_confirmado_aunque_el_saldo_sea_cero(self):
        def cortar_respuesta(ruta):
            self.assertEqual(ruta.fetch().status, 201)
            ruta.abort()

        self.interrumpir(cortar_respuesta, "EGRESO", "100")
        self.boton("Verificar movimiento").click()
        expect(self.pagina.get_by_text("Movimiento recuperado.", exact=False)).to_be_visible()
        self.assertEqual(len(self.envios), 1)
        self.comprobar_asiento(0)

    def test_egreso_sin_confirmar_no_se_reenvia_si_otra_terminal_agoto_el_saldo(self):
        self.interrumpir(lambda ruta: ruta.abort(), "EGRESO")
        self.solicitar(self.ruta + "/movimientos", {
            "tipo": "EGRESO", "importe": 100, "motivo": "Retiro en otra terminal",
        })
        self.boton("Verificar movimiento").click()
        expect(self.pagina.get_by_role("alert")).to_contain_text("supera el efectivo disponible")
        expect(self.boton("Reintentar el mismo movimiento")).to_have_count(0)
        self.boton("Ya revisé el libro").click()
        expect(self.boton("Registrar movimiento")).to_be_visible()
        self.assertEqual(len(self.envios), 1)
        self.assertEqual(self.solicitar(self.ruta)["revisionLibro"], 1)

    def test_recupera_ingreso_confirmado_sin_duplicar_tras_corte_y_recarga(self):
        def cortar_respuesta(ruta):
            self.assertEqual(ruta.fetch().status, 201)
            ruta.abort()

        self.interrumpir(cortar_respuesta)
        self.pagina.route("**/movimientos/confirmacion", lambda ruta: ruta.abort(), times=1)
        self.pagina.reload(wait_until="networkidle")
        expect(self.boton("Reintentar el mismo movimiento")).to_have_count(0)
        self.boton("Verificar movimiento").click()
        expect(self.pagina.get_by_text("Movimiento recuperado.", exact=False)).to_be_visible()
        expect(self.pagina.get_by_role("row").filter(has_text=self.motivo)).to_have_count(1)
        self.pagina.reload(wait_until="networkidle")
        expect(self.boton("Registrar movimiento")).to_be_visible()
        self.assertEqual(self.consultas, [self.envios[0][1]] * 2)
        self.assertEqual(len(self.envios), 1)
        self.comprobar_asiento(110)

    def test_reintenta_egreso_solo_bajo_confirmacion_con_la_misma_clave(self):
        self.interrumpir(lambda ruta: ruta.abort(), "EGRESO")
        self.pagina.reload(wait_until="networkidle")
        boton = self.boton("Reintentar el mismo movimiento")
        expect(boton).to_be_visible()
        self.assertEqual(self.consultas, [self.envios[0][1]])
        self.assertEqual(len(self.envios), 1)
        self.assertEqual(self.solicitar(self.ruta)["esperado"], 100)
        boton.click()
        expect(self.pagina.get_by_text("Movimiento registrado.", exact=False)).to_be_visible()
        self.assertEqual(len(self.envios), 2)
        self.assertEqual(self.envios[0], self.envios[1])
        self.comprobar_asiento(90)

    def test_no_traslada_el_intento_a_una_caja_nueva(self):
        self.interrumpir(lambda ruta: ruta.abort())
        self.cerrar(self.caja)
        siguiente = self.abrir(200)
        self.pagina.reload(wait_until="networkidle")
        revisar = self.boton("Ya revisé el libro")
        expect(revisar).to_be_visible()
        expect(self.boton("Reintentar el mismo movimiento")).to_have_count(0)
        expect(self.pagina.get_by_role("heading", name=f"Caja #{self.caja}", exact=True)).to_be_visible()
        revisar.click()
        self.boton(f"Ver caja abierta #{siguiente}").click()
        expect(self.boton("Registrar movimiento")).to_be_visible()
        self.assertEqual(len(self.envios), 1)
        self.assertEqual(self.solicitar(f"cajas/{siguiente}")["esperado"], 200)
        self.assertEqual(self.solicitar(self.ruta + "/movimientos")["items"], [])

    def test_nuevo_asiento_invalida_el_conteo_y_exige_otro_arqueo(self):
        self.boton("Cerrar caja").click()
        self.campo("Efectivo contado").fill("100")
        self.solicitar(self.ruta + "/movimientos", {
            "tipo": "EGRESO", "motivo": self.motivo, "importe": 4,
        })
        with self.pagina.expect_response("**/cierre") as cierre:
            self.boton("Confirmar cierre").click()
        self.assertEqual(cierre.value.status, 409)
        self.assertEqual(cierre.value.json()["codigo"], "LIBRO_MODIFICADO")
        expect(self.pagina.get_by_role("alert")).to_contain_text("vuelve a contar")
        expect(self.pagina.get_by_role("row").filter(has_text=self.motivo)).to_be_visible()
        self.assertEqual(self.solicitar(self.ruta)["estado"], "ABIERTA")
        self.boton("Cerrar caja").click()
        expect(self.campo("Efectivo contado")).to_have_value("")
        expect(self.pagina.get_by_role("dialog")).to_contain_text("96.00")
        self.campo("Efectivo contado").fill("96")
        self.boton("Confirmar cierre").click()
        expect(self.boton("Abrir caja")).to_be_visible()
        caja = self.solicitar(self.ruta)
        self.assertEqual((caja["estado"], caja["contado"], caja["diferencia"]), ("CERRADA", 96, 0))

    def test_al_iniciar_el_arqueo_lee_los_movimientos_previos_al_conteo(self):
        self.solicitar(self.ruta + "/movimientos", {
            "tipo": "INGRESO", "motivo": self.motivo, "importe": 10,
        })
        self.boton("Cerrar caja").click()
        expect(self.pagina.get_by_role("dialog")).to_contain_text("110.00")
        self.campo("Efectivo contado").fill("110")
        with self.pagina.expect_response("**/cierre") as cierre:
            self.boton("Confirmar cierre").click()
        self.assertEqual(cierre.value.status, 200)
        self.assertEqual(cierre.value.json()["diferencia"], 0)

    def test_cierre_entre_consulta_y_reintento_impide_aplicar_el_egreso(self):
        self.interrumpir(lambda ruta: ruta.abort(), "EGRESO")
        self.boton("Verificar movimiento").click()
        reintentar = self.boton("Reintentar el mismo movimiento")
        expect(reintentar).to_be_visible()
        self.cerrar(self.caja)
        with self.pagina.expect_response(lambda r: r.url.endswith("/movimientos") and r.request.method == "POST") as respuesta:
            reintentar.click()
        self.assertEqual(respuesta.value.status, 409)
        self.assertEqual(respuesta.value.json()["codigo"], "CAJA_CERRADA")
        expect(self.boton("Abrir caja")).to_be_visible()
        self.assertEqual(self.solicitar(self.ruta + "/movimientos")["items"], [])
        self.assertEqual(self.solicitar(self.ruta)["esperado"], 100)
