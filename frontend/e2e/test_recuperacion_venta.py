"""Cortes de red en Chromium contra la API real, con caja de pruebas inicialmente cerrada."""
import os
import unittest
from uuid import uuid4

from playwright.sync_api import expect, sync_playwright


class RecuperacionVenta(unittest.TestCase):
    def setUp(self):
        self.base = os.environ["CRM_E2E_URL"].rstrip("/")
        self.credenciales = {"usuario": os.environ["CRM_E2E_USUARIO"], "clave": os.environ["CRM_E2E_CLAVE"]}
        motor = sync_playwright().start()
        self.addCleanup(motor.stop)
        self.api = motor.request.new_context(base_url=self.base)
        self.addCleanup(self.api.dispose)
        sesion = self.api.post("/api/v1/auth/login", data=self.credenciales)
        self.assertEqual(sesion.status, 200)
        self.headers = {"Authorization": "Bearer " + sesion.json()["accessToken"]}

        self.nombre = "Café prueba " + uuid4().hex[:10]
        categoria = self.crear("categorias", {"nombre": self.nombre})
        producto = self.crear("productos", {
            "nombre": self.nombre, "categoriaId": categoria["id"], "precioFinal": 18,
            "controlaStock": True, "stockActual": 5, "stockMinimo": 1,
        })
        self.producto_id = producto["id"]
        self.caja_id = self.crear("cajas", {"montoInicial": 100})["id"]
        self.addCleanup(self.cerrar_caja)

        navegador = motor.chromium.launch(executable_path=os.getenv("CRM_E2E_CHROMIUM"))
        self.addCleanup(navegador.close)
        self.pagina = navegador.new_page(locale="es-PE")
        self.pagina.goto(self.base + "/login")
        self.entrar_al_pos()
        self.envios = []
        self.consultas = []
        self.pagina.on("request", self.registrar_envio)

    def entrar_al_pos(self):
        expect(self.pagina.locator("form.ng-invalid")).to_be_visible()
        self.pagina.get_by_label("Usuario", exact=True).fill(self.credenciales["usuario"])
        self.pagina.get_by_label("Contraseña", exact=True).fill(self.credenciales["clave"])
        self.boton("Ingresar").click()
        expect(self.pagina).to_have_url(self.base + "/dashboard")
        self.pagina.get_by_role("link", name="Punto de venta", exact=True).click()

    def crear(self, ruta, datos):
        respuesta = self.api.post("/api/v1/" + ruta, data=datos,
                                  headers={**self.headers, "Idempotency-Key": uuid4().hex})
        self.assertTrue(respuesta.ok, ruta)
        return respuesta.json()

    def leer(self, ruta):
        respuesta = self.api.get("/api/v1/" + ruta, headers=self.headers)
        self.assertEqual(respuesta.status, 200)
        return respuesta.json()

    def cerrar_caja(self):
        caja = self.leer(f"cajas/{self.caja_id}")
        if caja["estado"] == "ABIERTA":
            self.crear(f"cajas/{self.caja_id}/cierre", {
                "contado": caja["esperado"], "revisionLibro": caja["revisionLibro"],
            })

    def boton(self, nombre):
        return self.pagina.get_by_role("button", name=nombre, exact=True)

    def registrar_envio(self, peticion):
        if peticion.method == "POST" and peticion.url.endswith("/api/v1/ventas"):
            self.envios.append((peticion.headers["idempotency-key"], peticion.post_data_json))
        if peticion.method == "GET" and peticion.url.endswith("/api/v1/ventas/confirmacion"):
            self.consultas.append(peticion.headers["idempotency-key"])

    def cobrar_con_corte(self, corte, indicacion=None):
        self.pagina.route("**/api/v1/ventas", corte, times=1)
        self.boton("Agregar " + self.nombre).click()
        nota = "Preferencia " + uuid4().hex
        self.pagina.locator("summary").click()
        self.pagina.get_by_label("Nota", exact=True).fill(nota)
        if indicacion:
            self.pagina.get_by_role("listbox", name="Modificadores").select_option(label=indicacion)
        self.boton("Continuar al cobro").click()
        self.boton("Confirmar cobro").click()
        expect(self.boton("Verificar venta")).to_be_visible()
        self.assertEqual(len(self.envios), 1)
        self.assertEqual(self.envios[0][1]["detalles"][0]["nota"], nota)
        self.assertFalse(self.pagina.evaluate("n => JSON.stringify(sessionStorage).includes(n)", nota))
        return nota

    def verificar_un_cobro(self):
        self.assertEqual(self.leer(f"cajas/{self.caja_id}")["esperado"], 118)
        self.assertEqual(self.leer(f"productos/{self.producto_id}")["stockActual"], 4)
        movimientos = self.leer(f"cajas/{self.caja_id}/movimientos")["items"]
        self.assertEqual(len(movimientos), 1)
        self.assertEqual(movimientos[0]["importe"], 18)

    def test_respuesta_perdida_recupera_ticket_sin_otro_post(self):
        tickets = []

        def cortar_despues_de_confirmar(ruta):
            respuesta = ruta.fetch()
            self.assertEqual(respuesta.status, 201)
            tickets.append(respuesta.json()["ticket"])
            ruta.abort()

        nombre = "Sin hielo " + uuid4().hex[:10]
        mod = self.crear("modificadores", {"nombre": nombre})
        self.boton("Actualizar stock").click()
        expect(self.pagina.get_by_text("Disponibilidad actualizada.", exact=True)).to_be_visible()
        nota = self.cobrar_con_corte(cortar_despues_de_confirmar, nombre)
        cambio = self.api.put(f"/api/v1/modificadores/{mod['id']}", data={"nombre": "Nuevo " + nombre},
                              headers=self.headers)
        self.assertEqual(cambio.status, 200)
        self.pagina.route("**/api/v1/ventas/confirmacion", lambda ruta: ruta.abort(), times=1)
        self.pagina.reload(wait_until="networkidle")
        expect(self.boton("Verificar venta")).to_be_visible()
        expect(self.boton("Reintentar la misma venta")).to_have_count(0)
        self.boton("Verificar venta").click()
        dialogo = self.pagina.get_by_role("dialog")
        expect(dialogo.get_by_role("heading")).to_have_text("Registro recuperado")
        expect(dialogo).to_contain_text(tickets[0])
        expect(dialogo.get_by_text(nombre, exact=True)).to_be_visible()
        expect(dialogo.get_by_text(nota, exact=True)).to_be_visible()
        self.boton("Finalizar").click()
        self.pagina.reload(wait_until="networkidle")
        expect(self.boton("Agregar " + self.nombre)).to_be_visible()
        self.assertEqual(len(self.envios), 1)
        self.assertEqual(self.consultas, [self.envios[0][0]] * 2)
        self.verificar_un_cobro()

    def test_corte_antes_del_envio_recupera_cuerpo_y_clave_solo_al_confirmar(self):
        self.cobrar_con_corte(lambda ruta: ruta.abort())
        self.pagina.reload(wait_until="networkidle")
        reintentar = self.boton("Reintentar la misma venta")
        expect(reintentar).to_be_visible()
        self.assertEqual(self.consultas, [self.envios[0][0]])
        self.assertEqual(len(self.envios), 1)
        self.assertEqual(self.leer(f"cajas/{self.caja_id}")["esperado"], 100)
        reintentar.click()
        expect(self.pagina.get_by_role("heading", name="Venta registrada")).to_be_visible()
        self.assertEqual(len(self.envios), 2)
        self.assertEqual(self.envios[0], self.envios[1])
        self.verificar_un_cobro()

    def test_sesion_nueva_consulta_pero_no_reenvia_un_borrador_indescifrable(self):
        self.cobrar_con_corte(lambda ruta: ruta.abort())
        self.boton("Salir").click()
        expect(self.pagina).to_have_url(self.base + "/login")
        self.entrar_al_pos()
        revisar = self.boton("Ya revisé la caja")
        expect(revisar).to_be_visible()
        self.assertEqual(self.consultas, [self.envios[0][0]])
        expect(self.boton("Reintentar la misma venta")).to_have_count(0)
        self.assertEqual(self.leer(f"cajas/{self.caja_id}")["esperado"], 100)
        self.assertEqual(self.leer(f"productos/{self.producto_id}")["stockActual"], 5)
        revisar.click()
        expect(self.boton("Agregar " + self.nombre)).to_be_visible()
        self.assertEqual(len(self.envios), 1)
