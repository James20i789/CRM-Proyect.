"""Comprueba el cambio de página del directorio con un conjunto exclusivo del caso."""
import os
import unittest
from uuid import uuid4

from playwright.sync_api import expect, sync_playwright


class Directorio(unittest.TestCase):
    def test_filtros_y_navegacion_entre_paginas(self):
        base = os.environ["CRM_E2E_URL"].rstrip("/")
        prefijo = f"Paginación {uuid4().hex[:10]}"
        with sync_playwright() as pw:
            navegador = pw.chromium.launch(executable_path=os.getenv("CRM_E2E_CHROMIUM"))
            api = pw.request.new_context(base_url=base)
            ids = []
            try:
                credenciales = {"usuario": os.environ["CRM_E2E_USUARIO"], "clave": os.environ["CRM_E2E_CLAVE"]}
                sesion = api.post("/api/v1/auth/login", data=credenciales)
                self.assertEqual(sesion.status, 200)
                cabeceras = {"Authorization": "Bearer " + sesion.json()["accessToken"]}
                for indice in range(21):
                    alta = api.post("/api/v1/clientes", headers=cabeceras, data={"nombre": f"{prefijo} {indice:02}"})
                    self.assertEqual(alta.status, 201)
                    ids.append(alta.json()["id"])

                pagina = navegador.new_page()
                pagina.goto(base + "/login")
                pagina.get_by_label("Usuario", exact=True).fill(credenciales["usuario"])
                pagina.get_by_label("Contraseña", exact=True).fill(credenciales["clave"])
                pagina.get_by_role("button", name="Ingresar").click()
                expect(pagina).to_have_url(base + "/dashboard")
                pagina.get_by_role("link", name="Clientes", exact=True).click()
                busqueda = pagina.get_by_placeholder("Nombre, teléfono o documento")
                buscar = pagina.get_by_role("button", name="Buscar", exact=True)
                controles = pagina.get_by_role("navigation", name="Paginación")
                busqueda.fill(prefijo)
                buscar.click()
                expect(controles).to_contain_text("21 registros · Página 1 de 2")
                expect(pagina.locator("tbody tr")).to_have_count(20)
                controles.get_by_role("button", name="Siguiente").click()
                expect(pagina.locator("tbody tr")).to_have_count(1)
                expect(pagina.locator("tbody")).to_contain_text(prefijo + " 20")
                expect(controles.get_by_role("button", name="Siguiente")).to_be_disabled()
                busqueda.fill(prefijo + " 03")
                buscar.click()
                expect(controles).to_contain_text("1 registro · Página 1 de 1")
                expect(pagina.locator("tbody")).to_contain_text(prefijo + " 03")
            finally:
                try:
                    for cliente_id in ids:
                        baja = api.delete(f"/api/v1/clientes/{cliente_id}", headers=cabeceras)
                        self.assertEqual(baja.status, 204)
                finally:
                    api.dispose()
                    navegador.close()
