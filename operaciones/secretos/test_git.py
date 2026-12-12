"""Comprueba las barreras locales sobre un índice temporal y datos aleatorios."""

import secrets
import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path


class PruebaGit(unittest.TestCase):
    def setUp(self):
        self.assertIsNotNone(shutil.which("gitleaks"), "Se requiere Gitleaks en PATH")
        temporal = tempfile.TemporaryDirectory()
        self.addCleanup(temporal.cleanup)
        self.repo = Path(temporal.name)
        origen = Path(__file__).resolve().parents[2]
        for nombre in (".gitignore", ".gitleaks.toml", ".githooks/pre-commit"):
            destino = self.repo / nombre
            destino.parent.mkdir(exist_ok=True)
            shutil.copy2(origen / nombre, destino)
        self.git("init", "-q")
        self.git("config", "--local", "core.hooksPath", ".githooks")

    def git(self, *args, comprobar=True):
        return subprocess.run(["git", *args], cwd=self.repo, capture_output=True, check=comprobar)

    def test_bloquea_incluso_un_archivo_privado_forzado(self):
        for ruta in (".privado/notas.txt", "otras/claves.kdbx", "backend/.env.prod",
                     "datos/crm.dmp", "api.json", "wallet/cwallet.sso"):
            with self.subTest(ruta=ruta):
                archivo = self.repo / ruta
                archivo.parent.mkdir(parents=True, exist_ok=True)
                archivo.write_bytes(secrets.token_bytes(48))
                self.git("check-ignore", "--", ruta)
                self.git("add", "-f", "--", ruta)
                intento = self.git("hook", "run", "pre-commit", comprobar=False)
                self.assertNotEqual(intento.returncode, 0)
                self.assertIn(b"Commit bloqueado", intento.stderr)
                self.git("rm", "-qf", "--", ruta)

    def test_analiza_la_version_preparada_y_no_imprime_el_secreto(self):
        archivo = self.repo / "config.txt"
        valor = secrets.token_urlsafe(25)
        archivo.write_text("ORACLE_PASSWORD" + "=" + valor + "\n")
        self.git("add", "config.txt")
        archivo.write_text("password: ${ORACLE_PASSWORD}\n")
        intento = self.git("hook", "run", "pre-commit", comprobar=False)
        self.assertNotEqual(intento.returncode, 0)
        self.assertFalse(valor.encode() in intento.stdout + intento.stderr)
        self.git("add", "config.txt")
        self.git("hook", "run", "pre-commit")

    def test_rechaza_un_secreto_literal_o_predeterminado_en_spring(self):
        archivo = self.repo / "application-prod.yml"
        valor = secrets.token_urlsafe(12)
        for linea in ("password: " + valor, "jwt-clave: ${JWT_SECRET_BASE64:" + valor + "}"):
            archivo.write_text(linea + "\n")
            self.git("add", archivo.name)
            intento = self.git("hook", "run", "pre-commit", comprobar=False)
            self.assertNotEqual(intento.returncode, 0)
            self.assertFalse(valor.encode() in intento.stdout + intento.stderr)
