"""Pruebas de inventario con Chromium, transacciones reales y una caja de pruebas cerrada."""
import os
import unittest
from uuid import uuid4

from playwright.sync_api import expect, sync_playwright


class Inventario(unittest.TestCase):
    def setUp(self):
        base = os.environ["CRM_E2E_URL"].rstrip("/")
        acceso = {"usuario": os.environ["CRM_E2E_USUARIO"], "clave": os.environ["CRM_E2E_CLAVE"]}
        motor = sync_playwright().start()
        self.addCleanup(motor.stop)
        self.api = motor.request.new_context(base_url=base)
        self.addCleanup(self.api.dispose)
        sesion = self.api.post("/api/v1/auth/login", data=acceso)
        self.assertEqual(sesion.status, 200)
        self.token = sesion.json()["accessToken"]
        self.nombre = "Café " + uuid4().hex[:10]
        categoria = self.solicitar("categorias", {"nombre": self.nombre})
        self.producto = self.solicitar("productos", {
            "nombre": self.nombre, "categoriaId": categoria["id"], "precioFinal": 18,
            "controlaStock": True, "stockActual": 5, "stockMinimo": 2,
        })["id"]
        self.ruta = f"productos/{self.producto}"
        navegador = motor.chromium.launch(executable_path=os.getenv("CRM_E2E_CHROMIUM"))
        self.addCleanup(navegador.close)
        self.pagina = navegador.new_page(locale="es-PE")
        self.pagina.goto(base + "/login")
        expect(self.pagina.locator("form.ng-invalid")).to_be_visible()
        self.campo("Usuario").fill(acceso["usuario"])
        self.campo("Contraseña").fill(acceso["clave"])
        self.boton("Ingresar").click()
        expect(self.pagina).to_have_url(base + "/dashboard")
        self.pagina.goto(base + "/productos", wait_until="networkidle")
        self.campo("Buscar en el catálogo").fill(self.nombre)
        self.dialogo = self.pagina.get_by_role("dialog")

    def solicitar(self, ruta, cuerpo=None):
        respuesta = self.api.fetch(
            "/api/v1/" + ruta, method="GET" if cuerpo is None else "POST", data=cuerpo,
            headers={"Authorization": "Bearer " + self.token, "Idempotency-Key": uuid4().hex},
        )
        self.assertTrue(respuesta.ok, (ruta, respuesta.status))
        return respuesta.json()

    def campo(self, etiqueta):
        return self.pagina.get_by_label(etiqueta, exact=True)

    def boton(self, nombre):
        return self.pagina.get_by_role("button", name=nombre, exact=True)

    def cerrar(self, caja):
        actual = self.solicitar(f"cajas/{caja}")
        self.solicitar(f"cajas/{caja}/cierre", {
            "contado": actual["esperado"], "revisionLibro": actual["revisionLibro"],
        })

    def vender(self, modalidad, cantidad):
        caja = self.solicitar("cajas", {"montoInicial": 100})["id"]
        self.addCleanup(self.cerrar, caja)
        inmediato = modalidad == "INMEDIATO"
        pedido = self.solicitar("ventas", {
            "cabecera": {"cajaId": caja, "canal": "MOSTRADOR", "modalidad": modalidad},
            "detalles": [{"productoId": self.producto, "cantidad": cantidad}],
            "pagos": [{"metodo": "EFECTIVO", "recibido": cantidad * 18}] if inmediato else [],
        })
        if not inmediato:
            self.addCleanup(self.solicitar, f"ventas/{pedido['id']}/anulacion", {"motivo": "Fin de la prueba"})

    def test_edicion_abierta_antes_de_vender_no_repone_stock(self):
        self.boton("Editar " + self.nombre).click()
        expect(self.campo("Stock actual")).to_have_count(0)
        self.vender("INMEDIATO", 1)
        self.campo("Precio final").fill("19")
        with self.pagina.expect_request(lambda r: r.method == "PUT" and r.url.endswith(self.ruta)) as envio:
            self.boton("Guardar").click()
        self.assertNotIn("stockActual", envio.value.post_data_json)
        expect(self.dialogo).to_have_count(0)
        p = self.solicitar(self.ruta)
        self.assertEqual((p["stockActual"], p["precioFinal"]), (4, 19))
        self.assertEqual(self.solicitar("cajas/abierta")["esperado"], 118)

    def test_salida_respeta_reservas_precision_y_motivo(self):
        self.vender("AL_ENTREGAR", 3)
        self.boton("Inventario de " + self.nombre).click()
        expect(self.dialogo.get_by_text("Reservado").locator("..")).to_contain_text("3")
        expect(self.dialogo.get_by_text("Disponible").locator("..")).to_contain_text("2")
        self.campo("Tipo de ajuste").select_option("SALIDA")
        guardar = self.boton("Registrar ajuste")
        self.campo("Cantidad").fill("2.001")
        expect(self.dialogo.get_by_role("alert")).to_contain_text("supera")
        expect(guardar).to_be_disabled()
        self.campo("Cantidad").fill("0.0001")
        expect(self.dialogo.get_by_role("alert")).to_contain_text("decimales")
        self.campo("Cantidad").fill("1.125")
        self.campo("Motivo").fill("   ")
        expect(guardar).to_be_disabled()
        self.campo("Motivo").fill("Merma comprobada")
        guardar.click()
        expect(self.dialogo.get_by_role("article")).to_contain_text("Merma comprobada")
        libro = self.solicitar(self.ruta + "/ajustes")
        self.assertEqual((libro["stockActual"], libro["reservado"], libro["disponible"]), (3.875, 3, 0.875))
        self.assertEqual(self.solicitar("cajas/abierta")["esperado"], 100)

    def interrumpir(self, despues):
        self.boton("Inventario de " + self.nombre).click()
        motivo = "Recepción " + uuid4().hex[:10]
        self.campo("Cantidad").fill("1.125")
        self.campo("Motivo").fill(motivo)
        self.envios = []
        self.consultas = []

        def anotar(r):
            if r.method == "POST" and r.url.endswith("/ajustes"):
                self.envios.append((r.url, r.headers["idempotency-key"], r.post_data_json))
            if r.url.endswith("/ajustes/confirmacion"):
                self.consultas.append(r.headers["idempotency-key"])

        def cortar(ruta):
            if despues:
                self.assertEqual(ruta.fetch().status, 201)
            ruta.abort()

        self.pagina.on("request", anotar)
        self.pagina.route("**/ajustes", cortar, times=1)
        self.boton("Registrar ajuste").click()
        expect(self.boton("Verificar ajuste")).to_be_visible()
        self.assertFalse(self.pagina.evaluate("m => JSON.stringify(sessionStorage).includes(m)", motivo))
        self.pagina.reload(wait_until="networkidle")
        self.assertEqual(len(self.envios), 1)
        self.assertEqual(self.consultas, [self.envios[0][1]])

    def test_respuesta_perdida_recupera_un_unico_ajuste(self):
        self.interrumpir(True)
        expect(self.dialogo).to_contain_text("Ajuste recuperado")
        expect(self.dialogo.get_by_role("article")).to_have_count(1)
        self.assertEqual(self.solicitar(self.ruta)["stockActual"], 6.125)
        self.assertEqual(len(self.envios), 1)

    def test_corte_previo_permite_reintento_manual_con_la_misma_clave(self):
        self.interrumpir(False)
        self.assertEqual(self.solicitar(self.ruta)["stockActual"], 5)
        self.boton("Reintentar el mismo ajuste").click()
        expect(self.dialogo).to_contain_text("Ajuste registrado")
        self.assertEqual(len(self.envios), 2)
        self.assertEqual(self.envios[0], self.envios[1])
        self.assertEqual(self.solicitar(self.ruta)["stockActual"], 6.125)
