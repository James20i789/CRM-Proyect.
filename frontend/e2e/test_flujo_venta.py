"""Flujo real sobre una instalación de pruebas dedicada con la caja cerrada."""
import os
import unittest
from uuid import uuid4

from playwright.sync_api import expect, sync_playwright


class FlujoVenta(unittest.TestCase):
    def test_cobro_mixto_perfil_reportes_y_arqueo(self):
        base = os.environ["CRM_E2E_URL"].rstrip("/")
        usuario = os.environ["CRM_E2E_USUARIO"]
        clave = os.environ["CRM_E2E_CLAVE"]
        marca = uuid4().hex[:10]
        categoria = f"Bebidas {marca}"
        articulo = f"Café {marca}"
        cliente = f"Cliente {marca}"
        with sync_playwright() as pw:
            navegador = pw.chromium.launch(executable_path=os.getenv("CRM_E2E_CHROMIUM"))
            try:
                pagina = navegador.new_page(locale="es-PE")
                errores = []
                pagina.on("pageerror", lambda error: errores.append(str(error)))
                dialogo = pagina.get_by_role("dialog")

                def ir(ruta):
                    pagina.goto(base + ruta, wait_until="networkidle")

                def boton(nombre, contexto=pagina):
                    return contexto.get_by_role("button", name=nombre, exact=True)

                def campo(nombre, contexto=pagina):
                    return contexto.get_by_label(nombre, exact=True)

                def confirmar(nombre):
                    boton(nombre, dialogo).click()
                    expect(dialogo).to_have_count(0)

                def verificar_precision(entrada, accion, invalido, valido):
                    entrada.fill(invalido)
                    expect(accion).to_be_disabled()
                    expect(pagina.get_by_role("alert").filter(has_text="decimales")).to_be_visible()
                    entrada.fill(valido)
                    expect(accion).to_be_enabled()
                    expect(pagina.get_by_role("alert").filter(has_text="decimales")).to_have_count(0)

                ir("/login")
                campo("Usuario").fill(usuario)
                campo("Contraseña").fill(clave)
                boton("Ingresar").click()
                expect(pagina).to_have_url(base + "/dashboard")

                ir("/configuracion")
                verificar_precision(campo("Impuesto (%)"), boton("Guardar configuración"), "18.001", "18")

                ir("/categorias")
                boton("Crear categoría").click()
                campo("Nombre", dialogo).fill(categoria)
                confirmar("Guardar")
                ir("/productos")
                boton("Crear producto").click()
                campo("Nombre", dialogo).fill(articulo)
                campo("Categoría", dialogo).select_option(label=categoria)
                guardar = boton("Guardar", dialogo)
                verificar_precision(campo("Precio final", dialogo), guardar, "118.001", "118")
                verificar_precision(campo("Stock actual", dialogo), guardar, "1.1234", "1.125")
                confirmar("Guardar")

                ir("/caja")
                boton("Abrir caja").click()
                verificar_precision(campo("Monto inicial", dialogo), boton("Confirmar apertura", dialogo),
                                    "100.001", "100")
                confirmar("Confirmar apertura")
                ir("/clientes")
                boton("Crear cliente").click()
                campo("Nombre", dialogo).fill(cliente)
                campo("Preferencias", dialogo).fill("Sin azúcar")
                confirmar("Guardar")

                lecturas_catalogo = []
                pagina.on("request", lambda req: lecturas_catalogo.append(req.url)
                          if req.url.endswith("/api/v1/catalogo/activo") else None)
                ir("/pos")
                expect(boton("Agregar " + articulo)).to_be_visible()
                self.assertEqual(len(lecturas_catalogo), 1)
                pagina.get_by_role("link", name="Clientes", exact=True).click()
                expect(boton("Crear cliente")).to_be_visible()
                pagina.get_by_role("link", name="Punto de venta", exact=True).click()
                expect(boton("Agregar " + articulo)).to_be_visible()
                self.assertEqual(len(lecturas_catalogo), 1)
                pagina.get_by_role("link", name="Productos", exact=True).click()
                campo("Buscar en el catálogo").fill(articulo)
                boton("Editar " + articulo).click()
                articulo += " especial"
                campo("Nombre", dialogo).fill(articulo)
                confirmar("Guardar")
                pagina.get_by_role("link", name="Punto de venta", exact=True).click()
                expect(boton("Agregar " + articulo)).to_be_visible()
                self.assertEqual(len(lecturas_catalogo), 2)
                campo("Cliente").select_option(label=cliente)
                boton("Agregar " + articulo).click()
                continuar = boton("Continuar al cobro")
                verificar_precision(campo("Cantidad"), continuar, "0.1251", "0.125")
                expect(pagina.locator(".par.total")).to_contain_text("14.75")
                campo("Cantidad").fill("1000000")
                expect(continuar).to_be_disabled()
                expect(pagina.get_by_role("alert")).to_contain_text("El bruto supera el máximo")
                campo("Cantidad").fill("1")
                verificar_precision(campo("Descuento"), continuar, "0.001", "0")
                continuar.click()
                cobrar = boton("Confirmar cobro", dialogo)
                recibido = campo("Importe recibido", dialogo)
                verificar_precision(recibido, cobrar, "118.001", "118")
                campo("Medio de pago", dialogo).select_option("TARJETA")
                recibido.fill("120")
                expect(cobrar).to_be_disabled()
                expect(dialogo.get_by_text("Vuelto en efectivo").locator("..")).to_contain_text("0.00")
                recibido.fill("80")
                expect(cobrar).to_be_disabled()
                boton("Agregar medio de pago", dialogo).click()
                campo("Importe recibido", dialogo).nth(1).fill("50")
                expect(dialogo.get_by_text("Vuelto en efectivo").locator("..")).to_contain_text("12.00")
                cobrar.click()
                expect(dialogo.get_by_role("heading")).to_have_text("Venta registrada")
                ticket = dialogo.locator(".par b").first.inner_text()
                expect(dialogo.get_by_text("Total", exact=True).locator("..")).to_contain_text("118.00")
                confirmar("Finalizar")

                ir("/clientes")
                pagina.get_by_placeholder("Nombre, teléfono o documento").fill(cliente)
                boton("Buscar").click()
                expect(pagina.get_by_role("navigation", name="Paginación")).to_contain_text("1 registro")
                boton(cliente).click()
                expect(dialogo).to_contain_text(ticket)
                expect(dialogo).to_contain_text("118.00")
                expect(dialogo).to_contain_text("Sin azúcar")
                confirmar("Cerrar")
                ir("/reportes")
                campo("Cliente o ticket").fill(cliente)
                boton("Aplicar filtros").click()
                expect(pagina.locator("tfoot")).to_contain_text("118.00")
                boton("Medios de pago").click()
                for medio, aplicado in [("Efectivo", "38.00"), ("Tarjeta", "80.00")]:
                    expect(pagina.get_by_role("row").filter(has_text=medio)).to_contain_text(aplicado)

                ir("/caja")
                boton("Cerrar caja").click()
                expect(dialogo.get_by_text("Esperado en caja", exact=False).locator("..")).to_contain_text("138.00")
                verificar_precision(campo("Efectivo contado", dialogo), boton("Confirmar cierre", dialogo),
                                    "138.001", "138")
                confirmar("Confirmar cierre")
                expect(pagina.get_by_role("status").filter(has_text="Diferencia de arqueo")).to_contain_text("0.00")
                self.assertEqual(errores, [])
            finally:
                navegador.close()
