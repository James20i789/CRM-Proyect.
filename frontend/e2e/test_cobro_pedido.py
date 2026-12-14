"""Cobro de pedidos entregados con interrupciones reales del tráfico de Chromium."""
import os
from uuid import uuid4

from playwright.sync_api import expect
from test_inventario import EscenarioInventario


class CobroAlEntregar(EscenarioInventario):
    def preparar_pedido(self, descuento=0):
        self.caja = self.abrir_caja()
        pedido = self.solicitar("ventas", {
            "cabecera": {"cajaId": self.caja, "canal": "MOSTRADOR", "modalidad": "AL_ENTREGAR",
                         "descuento": descuento},
            "detalles": [{"productoId": self.producto, "cantidad": 1, "nota": "Sin azúcar"}],
            "pagos": [],
        })
        self.ruta_pedido = f"ventas/{pedido['id']}"
        self.addCleanup(self.cancelar_si_pendiente)
        estados = ["ENTREGADO"]
        if self.solicitar("configuracion-negocio")["usaComanda"]:
            estados = ["EN_PREPARACION", "LISTO", "ENTREGADO"]
        for estado in estados:
            respuesta = self.api.patch(
                f"/api/v1/{self.ruta_pedido}/estado", data={"estado": estado},
                headers={"Authorization": "Bearer " + self.token, "Idempotency-Key": uuid4().hex},
            )
            self.assertEqual(respuesta.status, 200)
        self.envios = []
        self.consultas = []
        self.pagina.on("request", self.registrar)
        self.pagina.goto(self.base + "/ventas", wait_until="networkidle")
        self.boton(f"Pedido #{pedido['id']}").click()
        self.boton("Cobrar pedido").click()

    def cancelar_si_pendiente(self):
        if self.solicitar(self.ruta_pedido)["estadoCobro"] == "PENDIENTE":
            self.solicitar(self.ruta_pedido + "/anulacion", {"motivo": "Fin de la prueba"})

    def registrar(self, peticion):
        if peticion.method == "POST" and peticion.url.endswith("/cobro"):
            self.envios.append((peticion.url, peticion.headers["idempotency-key"], peticion.post_data_json))
        if peticion.method == "GET" and peticion.url.endswith("/ventas/cobros/confirmacion"):
            self.consultas.append(peticion.headers["idempotency-key"])

    def cortar(self, despues=False):
        def interrumpir(ruta):
            if despues:
                respuesta = ruta.fetch()
                self.assertEqual(respuesta.status, 200)
                self.ticket = respuesta.json()["ticket"]
            ruta.abort()

        self.pagina.route("**/api/v1/ventas/*/cobro", interrumpir, times=1)
        self.boton("Confirmar cobro").click()
        expect(self.boton("Verificar cobro")).to_be_visible()
        expect(self.boton("Confirmar cobro")).to_have_count(0)
        expect(self.boton("Reintentar el mismo cobro")).to_have_count(0)
        self.assertEqual(len(self.envios), 1)
        self.assertFalse(self.pagina.evaluate("() => JSON.stringify(sessionStorage).includes('recibido')"))

    def comprobar_caja(self, esperado, movimientos, stock, reservado):
        self.assertEqual(self.solicitar("cajas/abierta")["esperado"], esperado)
        self.assertEqual(len(self.solicitar(f"cajas/{self.caja}/movimientos")["items"]), movimientos)
        libro = self.solicitar(self.ruta + "/ajustes")
        self.assertEqual((libro["stockActual"], libro["reservado"]), (stock, reservado))

    def test_respuesta_perdida_y_consulta_interrumpida_recuperan_el_ticket_mixto(self):
        self.preparar_pedido()
        self.campo("Importe recibido").fill("12")
        expect(self.boton("Confirmar cobro")).to_be_disabled()
        self.boton("Agregar medio de pago").click()
        self.campo("Importe recibido").nth(1).fill("10")
        expect(self.dialogo.get_by_text("Vuelto en efectivo").locator("..")).to_contain_text("4.00")
        self.cortar(despues=True)
        self.pagina.route("**/ventas/cobros/confirmacion", lambda ruta: ruta.abort(), times=1)
        self.pagina.reload(wait_until="networkidle")
        expect(self.boton("Reintentar el mismo cobro")).to_have_count(0)
        self.boton("Verificar cobro").click()
        expect(self.dialogo).to_contain_text(self.ticket)
        expect(self.dialogo).to_contain_text("Sin azúcar")
        expect(self.dialogo.get_by_text("Vuelto en efectivo").locator("..")).to_contain_text("4.00")
        expect(self.boton("Anular")).to_have_count(0)
        self.boton("Finalizar").click()
        self.pagina.reload(wait_until="networkidle")
        self.assertEqual(self.consultas, [self.envios[0][1]] * 2)
        self.assertEqual(len(self.envios), 1)
        self.comprobar_caja(108, 2, 4, 0)

    def test_corte_antes_del_envio_reutiliza_clave_pedido_y_pagos(self):
        self.preparar_pedido()
        self.campo("Importe recibido").fill("20")
        self.cortar()
        self.pagina.reload(wait_until="networkidle")
        expect(self.pagina.get_by_text("Efectivo recibido")).to_be_visible()
        self.assertEqual(len(self.envios), 1)
        self.comprobar_caja(100, 0, 5, 1)
        self.boton("Reintentar el mismo cobro").click()
        expect(self.dialogo).to_contain_text("Cobro verificado")
        self.assertEqual(self.consultas, [self.envios[0][1]] * 2)
        self.assertEqual(self.envios, [self.envios[0]] * 2)
        self.comprobar_caja(118, 1, 4, 0)

    def test_otra_terminal_cobra_durante_la_revision_y_se_detiene_el_reenvio(self):
        self.preparar_pedido()
        self.cortar()
        self.boton("Verificar cobro").click()
        reintentar = self.boton("Reintentar el mismo cobro")
        expect(reintentar).to_be_visible()
        self.solicitar(self.ruta_pedido + "/cobro", {"pagos": [{"metodo": "TARJETA", "recibido": 18}]})
        reintentar.click()
        expect(self.boton("Ya revisé la caja")).to_be_visible()
        expect(reintentar).to_have_count(0)
        self.assertEqual(len(self.envios), 1)
        self.comprobar_caja(100, 1, 4, 0)

    def test_cobro_con_total_cero_se_recupera_sin_asientos(self):
        self.preparar_pedido(descuento=18)
        self.cortar(despues=True)
        self.pagina.reload(wait_until="networkidle")
        expect(self.dialogo).to_contain_text(self.ticket)
        self.assertEqual(len(self.envios), 1)
        self.assertEqual(self.envios[0][2], {"pagos": []})
        self.comprobar_caja(100, 0, 4, 0)

    def test_nueva_sesion_sin_borrador_legible_impide_reenviar(self):
        self.preparar_pedido()
        self.cortar()
        self.boton("Salir").click()
        expect(self.pagina).to_have_url(self.base + "/login")
        self.campo("Usuario").fill(os.environ["CRM_E2E_USUARIO"])
        self.campo("Contraseña").fill(os.environ["CRM_E2E_CLAVE"])
        self.boton("Ingresar").click()
        expect(self.pagina).to_have_url(self.base + "/dashboard")
        self.pagina.goto(self.base + "/ventas", wait_until="networkidle")
        expect(self.boton("Ya revisé la caja")).to_be_visible()
        expect(self.boton("Reintentar el mismo cobro")).to_have_count(0)
        self.assertEqual(len(self.envios), 1)
        self.comprobar_caja(100, 0, 5, 1)
