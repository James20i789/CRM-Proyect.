"""Pruebas de inventario con Chromium, transacciones reales y una caja de pruebas cerrada."""
import os
import unittest
from uuid import uuid4

from playwright.sync_api import expect, sync_playwright


class EscenarioInventario(unittest.TestCase):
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
        self.categoria = categoria["id"]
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
        self.base = base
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

    def abrir_caja(self):
        caja = self.solicitar("cajas", {"montoInicial": 100})["id"]
        self.addCleanup(self.cerrar, caja)
        return caja

    def vender(self, modalidad, cantidad):
        caja = self.abrir_caja()
        inmediato = modalidad == "INMEDIATO"
        pedido = self.solicitar("ventas", {
            "cabecera": {"cajaId": caja, "canal": "MOSTRADOR", "modalidad": modalidad},
            "detalles": [{"productoId": self.producto, "cantidad": cantidad}],
            "pagos": [{"metodo": "EFECTIVO", "recibido": cantidad * 18}] if inmediato else [],
        })
        if not inmediato:
            self.addCleanup(self.solicitar, f"ventas/{pedido['id']}/anulacion", {"motivo": "Fin de la prueba"})


class Inventario(EscenarioInventario):
    def setUp(self):
        super().setUp()
        self.pagina.goto(self.base + "/productos", wait_until="networkidle")
        self.campo("Buscar en el catálogo").fill(self.nombre)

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


class DisponibilidadPos(EscenarioInventario):
    def ir_al_pos(self):
        self.pagina.goto(self.base + "/pos", wait_until="networkidle")
        self.campo("Buscar artículo").fill(self.nombre)

    def combo(self, nombre, componentes):
        self.solicitar("combos", {
            "nombre": nombre, "precioFinal": 30,
            "items": [{"productoId": p, "cantidad": c} for p, c in componentes],
        })
        return self.boton("Agregar " + nombre)

    def test_reserva_y_consumo_conjunto_de_producto_y_combo(self):
        doble = self.combo("Doble " + self.nombre, [(self.producto, 2)])
        self.vender("AL_ENTREGAR", 3)
        self.ir_al_pos()
        unidad = self.boton("Agregar " + self.nombre)
        expect(unidad).to_contain_text("Disponible 2")
        expect(doble).to_contain_text("Disponible 1")
        unidad.click()
        doble.click()
        aviso = self.pagina.get_by_role("alert")
        expect(aviso).to_contain_text(self.nombre + " · Disponible 2 · En ticket 3 · Faltante 1")
        expect(self.boton("Continuar al cobro")).to_be_disabled()
        self.campo("Modalidad").select_option("AL_ENTREGAR")
        registrar = self.boton("Registrar pedido")
        expect(registrar).to_be_disabled()
        self.campo("Cantidad").nth(1).fill("0.5")
        expect(aviso).to_have_count(0)
        expect(registrar).to_be_enabled()
        self.campo("Cantidad").nth(0).fill("1.001")
        expect(aviso).to_contain_text("Faltante 0.001")
        expect(registrar).to_be_disabled()
        self.boton("Quitar línea").first.click()
        expect(aviso).to_have_count(0)
        expect(registrar).to_be_enabled()
        self.assertEqual(self.solicitar("cajas/abierta")["esperado"], 100)

    def test_agotados_visibles_y_bloqueados_hasta_reponer(self):
        doble = self.combo("Doble " + self.nombre, [(self.producto, 2)])
        self.vender("AL_ENTREGAR", 5)
        self.ir_al_pos()
        unidad = self.boton("Agregar " + self.nombre)
        for tarjeta in (unidad, doble):
            expect(tarjeta).to_be_visible()
            expect(tarjeta).to_contain_text("Agotado")
            expect(tarjeta).to_be_disabled()
        self.solicitar(self.ruta + "/ajustes", {"tipo": "ENTRADA", "cantidad": 2, "motivo": "Reposición"})
        self.boton("Actualizar stock").click()
        expect(unidad).to_contain_text("Disponible 2")
        expect(doble).to_contain_text("Disponible 1")
        expect(unidad).to_be_enabled()
        expect(doble).to_be_enabled()
        self.assertEqual(self.solicitar(self.ruta + "/ajustes")["reservado"], 5)

    def test_revalidar_antes_de_cobrar_o_pedir_frena_venta_sin_enviarla(self):
        self.abrir_caja()
        self.ir_al_pos()
        self.boton("Agregar " + self.nombre).click()
        self.campo("Cantidad").fill("5")
        envios = []
        self.pagina.on("request", lambda r: envios.append(r.url)
                       if r.method == "POST" and r.url.endswith("/ventas") else None)
        for modalidad, accion, saldo in [
            ("INMEDIATO", "Continuar al cobro", 4),
            ("AL_ENTREGAR", "Registrar pedido", 3),
        ]:
            with self.subTest(modalidad=modalidad):
                self.campo("Modalidad").select_option(modalidad)
                self.solicitar(self.ruta + "/ajustes", {"tipo": "SALIDA", "cantidad": 1, "motivo": "Merma"})
                boton = self.boton(accion)
                expect(boton).to_be_enabled()
                boton.click()
                expect(self.pagina.get_by_role("alert")).to_contain_text(f"Disponible {saldo} · En ticket {saldo + 1} · Faltante 1")
                expect(self.dialogo).to_have_count(0)
                expect(boton).to_be_disabled()
                self.campo("Cantidad").fill(str(saldo))
                expect(boton).to_be_enabled()
        self.assertEqual(envios, [])
        self.assertEqual(self.solicitar(self.ruta + "/ajustes")["reservado"], 0)
        self.assertEqual(self.solicitar("cajas/abierta")["esperado"], 100)
        with self.pagina.expect_response(lambda r: r.url.endswith("/ventas") and r.request.method == "POST") as venta:
            self.boton("Registrar pedido").click()
        self.assertEqual(venta.value.status, 201)
        pedido = venta.value.json()["id"]
        self.addCleanup(self.solicitar, f"ventas/{pedido}/anulacion", {"motivo": "Fin de la prueba"})
        self.assertEqual(len(envios), 1)
        self.assertEqual(self.solicitar(self.ruta + "/ajustes")["reservado"], 3)

    def test_receta_fraccionaria_y_productos_sin_control(self):
        def crear(nombre, stock, control):
            return self.solicitar("productos", {
                "nombre": nombre + self.nombre, "categoriaId": self.categoria, "precioFinal": 2,
                "controlaStock": control, "stockActual": stock, "stockMinimo": 0,
            })["id"]

        leche = crear("Leche ", 0.251, True)
        agua = crear("Agua ", 0, False)
        mixto = self.combo("Latte " + self.nombre, [(self.producto, 1.5), (leche, 0.125), (agua, 1)])
        libre = self.combo("Libre " + self.nombre, [(agua, 2)])
        self.vender("AL_ENTREGAR", 3)
        self.ir_al_pos()
        expect(libre).to_be_enabled()
        expect(libre).not_to_contain_text("Disponible")
        # Solo los múltiplos de 0.008 dejan ambos consumos en milésimas exactas.
        expect(mixto).to_contain_text("Disponible 1.328")
        mixto.click()
        self.campo("Cantidad").fill("1.333")
        expect(self.pagina.get_by_role("alert")).to_contain_text("3 decimales")
        expect(self.boton("Continuar al cobro")).to_be_disabled()
        self.campo("Cantidad").fill("1.328")
        expect(self.pagina.get_by_role("alert")).to_have_count(0)
        self.boton("Continuar al cobro").click()
        self.boton("Confirmar cobro").click()
        expect(self.dialogo).to_contain_text("Venta registrada")
        self.boton("Finalizar").click()
        expect(mixto).to_contain_text("Agotado")
        expect(mixto).to_be_disabled()
        self.assertEqual(self.solicitar(self.ruta + "/ajustes")["disponible"], 0.008)
        self.assertEqual(self.solicitar(f"productos/{leche}")["stockActual"], 0.085)
        self.assertEqual(self.solicitar(f"productos/{agua}")["stockActual"], 0)

    def test_actualizar_tras_ajuste_externo_conserva_el_ticket(self):
        self.abrir_caja()
        self.ir_al_pos()
        unidad = self.boton("Agregar " + self.nombre)
        unidad.click()
        self.campo("Cantidad").fill("3")
        self.pagina.locator("summary").click()
        self.campo("Nota").fill("Sin azúcar")
        self.solicitar(self.ruta + "/ajustes", {"tipo": "SALIDA", "cantidad": 3.125, "motivo": "Merma"})
        self.boton("Actualizar stock").click()
        expect(unidad).to_contain_text("Disponible 1.875")
        expect(self.campo("Cantidad")).to_have_value("3")
        expect(self.campo("Nota")).to_have_value("Sin azúcar")
        expect(self.pagina.get_by_role("alert")).to_contain_text("Faltante 1.125")
        self.assertEqual(self.solicitar("cajas/abierta")["esperado"], 100)

    def test_conflicto_en_el_cobro_actualiza_stock_sin_perder_la_linea(self):
        self.abrir_caja()
        self.ir_al_pos()
        unidad = self.boton("Agregar " + self.nombre)
        unidad.click()
        self.boton("Continuar al cobro").click()
        expect(self.dialogo).to_be_visible()
        self.solicitar(self.ruta + "/ajustes", {"tipo": "SALIDA", "cantidad": 4.5, "motivo": "Merma"})
        with self.pagina.expect_response(lambda r: r.url.endswith("/ventas") and r.request.method == "POST") as venta:
            self.boton("Confirmar cobro").click()
        self.assertEqual(venta.value.status, 409)
        self.assertEqual(venta.value.json()["codigo"], "STOCK_INSUFICIENTE")
        expect(self.dialogo).to_have_count(0)
        expect(unidad).to_contain_text("Disponible 0.5")
        expect(self.campo("Cantidad")).to_have_value("1")
        expect(self.pagina.get_by_text("Faltante 0.5", exact=False)).to_be_visible()
        expect(self.boton("Continuar al cobro")).to_be_disabled()
        self.assertEqual(self.solicitar("cajas/abierta")["esperado"], 100)
        self.assertEqual(self.solicitar(self.ruta)["stockActual"], 0.5)

    def test_corte_al_consultar_stock_no_genera_venta_ni_reintento(self):
        self.abrir_caja()
        self.ir_al_pos()
        self.boton("Agregar " + self.nombre).click()
        self.campo("Cantidad").fill("1.125")
        self.campo("Modalidad").select_option("AL_ENTREGAR")
        envios = []
        self.pagina.on("request", lambda r: envios.append(r.url)
                       if r.method == "POST" and r.url.endswith("/ventas") else None)
        self.pagina.route("**/catalogo/disponibilidad", lambda ruta: ruta.abort(), times=1)
        self.boton("Registrar pedido").click()
        expect(self.pagina.get_by_role("alert")).to_contain_text("No se pudo conectar")
        expect(self.campo("Cantidad")).to_have_value("1.125")
        expect(self.boton("Verificar venta")).to_have_count(0)
        self.boton("Reintentar").click()
        expect(self.pagina.get_by_role("alert")).to_have_count(0)
        expect(self.boton("Registrar pedido")).to_be_enabled()
        expect(self.campo("Cantidad")).to_have_value("1.125")
        self.assertEqual(envios, [])
        self.assertEqual(self.solicitar(self.ruta + "/ajustes")["reservado"], 0)

    def test_tarjeta_y_ticket_sin_desborde_con_nombres_largos(self):
        nombre = self.nombre + "x" * 64
        self.solicitar("productos", {
            "nombre": nombre, "categoriaId": self.categoria, "precioFinal": 99999999.99,
            "controlaStock": True, "stockActual": 999999999.999, "stockMinimo": 0,
        })
        self.abrir_caja()
        self.ir_al_pos()
        tarjeta = self.boton("Agregar " + nombre)
        tarjeta.click()
        expect(tarjeta).to_contain_text("Disponible 999999999.999")
        for ancho in (1440, 1024, 390, 320):
            with self.subTest(ancho=ancho):
                self.pagina.set_viewport_size({"width": ancho, "height": 830})
                self.assertLessEqual(tarjeta.evaluate("e => e.scrollWidth - e.clientWidth"), 0)
                self.assertLessEqual(self.pagina.locator("html").evaluate("e => e.scrollWidth - e.clientWidth"), 0)


class CambiosDuranteCobro(EscenarioInventario):
    def preparar_linea(self, articulo, indicaciones=()):
        self.abrir_caja()
        self.pagina.goto(self.base + "/pos", wait_until="networkidle")
        self.campo("Buscar artículo").fill(articulo)
        self.boton("Agregar " + articulo).click()
        self.pagina.locator("summary").click()
        self.campo("Nota").fill("Sin azúcar")
        if indicaciones:
            self.pagina.get_by_role("listbox", name="Modificadores").select_option(label=list(indicaciones))

    def abrir_cobro(self, articulo, indicaciones=()):
        self.preparar_linea(articulo, indicaciones)
        self.boton("Continuar al cobro").click()
        expect(self.boton("Confirmar cobro")).to_be_visible()

    def actualizar(self, ruta, cuerpo):
        r = self.api.put("/api/v1/" + ruta, data=cuerpo, headers={"Authorization": "Bearer " + self.token})
        self.assertTrue(r.ok, (ruta, r.status))

    def confirmar(self, estado):
        with self.pagina.expect_response(lambda r: r.url.endswith("/ventas") and r.request.method == "POST") as envio:
            self.boton("Confirmar cobro").click()
        self.assertEqual(envio.value.status, estado)
        return envio.value

    def comprobar_rechazo(self, codigo):
        respuesta = self.confirmar(409)
        self.assertEqual(respuesta.json()["codigo"], codigo)
        expect(self.dialogo).to_have_count(0)
        expect(self.campo("Nota")).to_have_value("Sin azúcar")
        expect(self.campo("Cantidad")).to_have_value("1")
        self.assertEqual(self.solicitar("cajas/abierta")["esperado"], 100)
        libro = self.solicitar(self.ruta + "/ajustes")
        self.assertEqual((libro["stockActual"], libro["reservado"]), (5, 0))
        expect(self.boton("Verificar venta")).to_have_count(0)
        return respuesta.request

    def test_baja_de_precio_no_crea_un_vuelto_que_el_cajero_no_vio(self):
        self.abrir_cobro(self.nombre)
        expect(self.campo("Importe recibido")).to_have_value("18")
        self.actualizar(self.ruta, {
            "nombre": self.nombre, "categoriaId": self.categoria, "precioFinal": 15,
            "controlaStock": True, "stockMinimo": 2,
        })
        intento = self.comprobar_rechazo("ARTICULO_MODIFICADO")
        self.assertEqual(intento.post_data_json["condiciones"]["total"], 18)
        expect(self.boton("Continuar al cobro")).to_be_disabled()
        self.boton("Quitar línea").click()
        self.boton("Agregar " + self.nombre).click()
        self.boton("Continuar al cobro").click()
        expect(self.campo("Importe recibido")).to_have_value("15")
        venta = self.confirmar(201)
        self.assertNotEqual(venta.request.headers["idempotency-key"], intento.headers["idempotency-key"])
        self.assertEqual((venta.json()["total"], venta.json()["vuelto"]), (15, 0))
        self.assertEqual(self.solicitar(self.ruta)["stockActual"], 4)
        self.assertEqual(self.solicitar("cajas/abierta")["esperado"], 115)

    def test_renombrar_durante_el_cobro_exige_revisar_solo_la_indicacion_afectada(self):
        anterior = "Sin leche " + self.nombre
        vigente = "Para llevar " + self.nombre
        mod = self.solicitar("modificadores", {"nombre": anterior})
        otro = self.solicitar("modificadores", {"nombre": vigente})
        self.abrir_cobro(self.nombre, [anterior, vigente])
        self.actualizar(f"modificadores/{mod['id']}", {"nombre": "Con leche " + self.nombre})
        intento = self.comprobar_rechazo("MODIFICADOR_MODIFICADO")
        referencias = intento.post_data_json["detalles"][0]["referencia"]["modificadores"]
        self.assertEqual(referencias, [{"id": mod["id"], "nombre": anterior}, {"id": otro["id"], "nombre": vigente}])
        expect(self.boton("Continuar al cobro")).to_be_disabled()
        self.boton("Quitar " + anterior).click()
        expect(self.pagina.locator("select[multiple] option:checked")).to_have_text([vigente])
        self.boton("Continuar al cobro").click()
        respuesta = self.confirmar(201)
        self.assertNotEqual(respuesta.request.headers["idempotency-key"], intento.headers["idempotency-key"])
        linea = respuesta.json()["detalles"][0]
        self.assertEqual(linea["modificadores"], [{"id": otro["id"], "nombre": vigente}])
        expect(self.dialogo).to_contain_text(vigente)
        expect(self.dialogo).to_contain_text("Sin azúcar")
        self.assertEqual(self.solicitar("cajas/abierta")["esperado"], 118)
        self.assertEqual(self.solicitar(self.ruta)["stockActual"], 4)

    def test_baja_antes_del_pedido_impide_enviar_el_combo_hasta_revisar_la_indicacion(self):
        nombre = "Doble " + self.nombre
        self.solicitar("combos", {"nombre": nombre, "precioFinal": 30,
                       "items": [{"productoId": self.producto, "cantidad": 2}]})
        anterior = "Frío " + self.nombre
        mod = self.solicitar("modificadores", {"nombre": anterior})
        self.preparar_linea(nombre, [anterior])
        self.campo("Modalidad").select_option("AL_ENTREGAR")
        self.campo("Cantidad").fill("2")
        self.pagina.locator("summary").click()
        baja = self.api.delete(f"/api/v1/modificadores/{mod['id']}", headers={"Authorization": "Bearer " + self.token})
        self.assertEqual(baja.status, 204)
        envios = []
        self.pagina.on("request", lambda r: envios.append(r) if r.method == "POST" and r.url.endswith("/ventas") else None)
        self.boton("Registrar pedido").click()
        expect(self.pagina.get_by_role("alert")).to_contain_text(anterior)
        expect(self.boton("Registrar pedido")).to_be_disabled()
        self.assertEqual(envios, [])
        self.assertEqual(self.solicitar(self.ruta + "/ajustes")["reservado"], 0)
        self.boton("Quitar " + anterior).click()
        with self.pagina.expect_response(lambda r: r.url.endswith("/ventas") and r.request.method == "POST") as r:
            self.boton("Registrar pedido").click()
        self.assertEqual(r.value.status, 201)
        pedido = r.value.json()
        self.addCleanup(self.solicitar, f"ventas/{pedido['id']}/anulacion", {"motivo": "Fin de la prueba"})
        self.assertEqual(len(envios), 1)
        linea = pedido["detalles"][0]
        self.assertEqual((linea["modificadores"], linea["cantidad"], linea["nota"]), ([], 2, "Sin azúcar"))
        self.assertEqual(self.solicitar(self.ruta + "/ajustes")["reservado"], 4)
        self.assertEqual(self.solicitar("cajas/abierta")["esperado"], 100)

    def test_cambio_de_receta_sin_cambiar_precio_no_consume_stock_extra(self):
        datos = {"nombre": "Doble " + self.nombre, "precioFinal": 30,
                 "items": [{"productoId": self.producto, "cantidad": 2}]}
        combo = self.solicitar("combos", datos)
        self.abrir_cobro(datos["nombre"])
        datos["items"][0]["cantidad"] = 4
        self.actualizar(f"combos/{combo['id']}", datos)
        intento = self.comprobar_rechazo("ARTICULO_MODIFICADO")
        receta = intento.post_data_json["detalles"][0]["referencia"]["receta"]
        self.assertEqual(receta, [{"productoId": self.producto, "cantidad": 2}])
        expect(self.boton("Continuar al cobro")).to_be_disabled()

    def test_nueva_tasa_exige_revisar_el_impuesto_con_el_mismo_precio_final(self):
        config = self.solicitar("configuracion-negocio")
        del config["id"]
        self.addCleanup(self.actualizar, "configuracion-negocio", config)
        self.abrir_cobro(self.nombre)
        tasa = 18 if config["tasaImpuesto"] != 18 else 0
        self.actualizar("configuracion-negocio", {**config, "tasaImpuesto": tasa})
        self.comprobar_rechazo("CONDICIONES_MODIFICADAS")
        self.boton("Continuar al cobro").click()
        venta = self.confirmar(201).json()
        self.assertEqual((venta["tasaImpuesto"], venta["total"]), (tasa, 18))
        self.assertEqual(self.solicitar("cajas/abierta")["esperado"], 118)

    def test_reserva_simultanea_bloquea_el_segundo_canje_y_anular_libera_el_saldo(self):
        config = self.solicitar("configuracion-negocio")
        del config["id"]
        self.addCleanup(self.actualizar, "configuracion-negocio", config)
        self.actualizar("configuracion-negocio", {
            **config, "usaPuntos": True, "gastoPorPunto": 1.80, "valorPunto": 1, "tasaImpuesto": 0,
        })
        cliente = self.solicitar("clientes", {"nombre": self.nombre})["id"]
        caja = self.abrir_caja()
        cabecera = {"cajaId": caja, "clienteId": cliente, "canal": "MOSTRADOR"}
        detalles = [{"productoId": self.producto, "cantidad": 1}]
        self.pagina.goto(self.base + "/pos", wait_until="networkidle")
        self.boton("Agregar " + self.nombre).click()
        self.campo("Cliente").select_option(label=self.nombre)
        self.campo("Modalidad").select_option("AL_ENTREGAR")
        self.campo("Puntos a canjear").fill("8")
        saldos = self.pagina.locator("app-saldo-puntos dd")
        expect(saldos).to_have_text(["0", "0", "0"])
        expect(self.boton("Registrar pedido")).to_be_disabled()

        self.solicitar("ventas", {
            "cabecera": {**cabecera, "modalidad": "INMEDIATO"}, "detalles": detalles,
            "pagos": [{"metodo": "TRANSFERENCIA", "recibido": 18}],
        })
        self.boton("Actualizar puntos").click()
        expect(saldos).to_have_text(["10", "0", "10"])
        self.campo("Modalidad").select_option("INMEDIATO")
        self.boton("Continuar al cobro").click()
        expect(self.campo("Importe recibido")).to_have_value("10")
        pedido = self.solicitar("ventas", {
            "cabecera": {**cabecera, "modalidad": "AL_ENTREGAR", "puntosCanje": 8},
            "detalles": detalles, "pagos": [],
        })
        try:
            self.assertEqual(self.confirmar(409).json()["codigo"], "PUNTOS_INSUFICIENTES")
            expect(self.dialogo).to_have_count(0)
            expect(saldos).to_have_text(["10", "8", "2"])
            expect(self.campo("Puntos a canjear")).to_have_value("8")
            expect(self.boton("Continuar al cobro")).to_be_disabled()
            self.assertEqual(self.solicitar("cajas/abierta")["esperado"], 100)
            self.assertEqual(self.solicitar(self.ruta + "/ajustes")["reservado"], 1)

            self.pagina.goto(self.base + "/clientes", wait_until="networkidle")
            self.campo("Buscar cliente").fill(self.nombre)
            self.boton("Buscar").click()
            self.boton(self.nombre).click()
            expect(saldos).to_have_text(["10", "8", "2"])
        finally:
            self.solicitar(f"ventas/{pedido['id']}/anulacion", {"motivo": "Cancelar reserva de prueba"})
        self.boton("Actualizar puntos").click()
        expect(saldos).to_have_text(["10", "0", "10"])
        self.assertEqual(self.solicitar(self.ruta + "/ajustes")["reservado"], 0)
