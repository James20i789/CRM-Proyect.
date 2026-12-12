import base64
import os
import secrets
import stat
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

import bcrypt
from pykeepass import PyKeePass

import boveda


class PruebaBoveda(unittest.TestCase):
    def setUp(self):
        temporal = tempfile.TemporaryDirectory()
        self.addCleanup(temporal.cleanup)
        self.dir = Path(temporal.name) / ".privado"
        self.ruta = self.dir / "credenciales.kdbx"
        rutas = patch.multiple(boveda, DIRECTORIO=self.dir, ARCHIVO=self.ruta)
        rutas.start()
        self.addCleanup(rutas.stop)
        self.frase = secrets.token_urlsafe(32)

    def completar(self, **extras):
        bd = PyKeePass(self.ruta, password=self.frase)
        campos = {
            "ORACLE_URL": "jdbc:oracle:thin:@//127.0.0.1:1/PRUEBAS",
            "ORACLE_USER": "pruebas",
            "ORACLE_PASSWORD": secrets.token_urlsafe(24),
            **extras,
        }
        for nombre, valor in campos.items():
            bd.find_entries(title=nombre, first=True).password = valor
        bd.save()
        self.ruta.chmod(0o600)
        return campos

    def test_cifrado_jwt_y_cuatro_hashes_de_coste_12(self):
        boveda.crear(self.frase, True, True)
        bd = PyKeePass(self.ruta, password=self.frase)
        self.assertEqual(bd.version[0], 4)
        self.assertEqual(bd.encryption_algorithm, "aes256")
        self.assertIn(bd.kdf_algorithm, ("argon2", "argon2id"))
        jwt = bd.find_entries(title="JWT_SECRET_BASE64", first=True).password
        self.assertEqual(len(base64.b64decode(jwt, validate=True)), 32)
        privados = [self.frase, jwt]
        claves = set()
        for cuenta in boveda.DEMOS:
            entrada = bd.find_entries(title=cuenta, first=True)
            huella = entrada.get_custom_property("BCrypt")
            self.assertTrue(huella.startswith("$2b$12$"))
            self.assertTrue(bcrypt.checkpw(entrada.password.encode(), huella.encode()))
            claves.add(entrada.password)
            privados.extend([entrada.password, huella])
        self.assertEqual(len(claves), 4)
        contenido = self.ruta.read_bytes()
        self.assertFalse(any(v.encode() in contenido for v in privados))
        self.assertEqual(list(self.dir.iterdir()), [self.ruta])
        if os.name == "posix":
            self.assertEqual(stat.S_IMODE(self.dir.stat().st_mode), 0o700)
            self.assertEqual(stat.S_IMODE(self.ruta.stat().st_mode), 0o600)

    def test_rechaza_frase_incorrecta_y_archivo_alterado(self):
        boveda.crear(self.frase, True, False)
        with self.assertRaisesRegex(boveda.ErrorBoveda, "No se pudo abrir"):
            boveda.leer_backend(secrets.token_urlsafe(32))
        datos = bytearray(self.ruta.read_bytes())
        datos[-48] ^= 1
        self.ruta.write_bytes(datos)
        with self.assertRaisesRegex(boveda.ErrorBoveda, "No se pudo abrir"):
            boveda.leer_backend(self.frase)

    def test_no_reemplaza_una_boveda(self):
        boveda.crear(self.frase, False, False)
        inicial = self.ruta.read_bytes()
        with self.assertRaises(boveda.ErrorBoveda):
            boveda.crear(secrets.token_urlsafe(32), True, True)
        self.assertTrue(self.ruta.read_bytes() == inicial)

    def test_solo_inyecta_el_grupo_y_los_campos_autorizados(self):
        boveda.crear(self.frase, True, False)
        campos = self.completar(REDIS_HOST="127.0.0.1", REDIS_PASSWORD=secrets.token_urlsafe(24))
        bd = PyKeePass(self.ruta, password=self.frase)
        grupo = bd.find_groups(name="Backend", first=True)
        bd.add_entry(grupo, "JAVA_TOOL_OPTIONS", "", secrets.token_urlsafe(20))
        bd.add_entry(bd.root_group, "ORACLE_PASSWORD", "", secrets.token_urlsafe(20))
        bd.save()
        self.ruta.chmod(0o600)
        valores = boveda.leer_backend(self.frase)
        self.assertEqual(set(valores), set(campos) | {"JWT_SECRET_BASE64"})
        with patch.dict(os.environ, {
            "CRM_CLAVE": secrets.token_urlsafe(16),
            "SPRING_DATASOURCE_PASSWORD": secrets.token_urlsafe(16),
            "REDIS_PORT": "1", "SPRING_PROFILES_ACTIVE": "prod",
        }, clear=True):
            entorno = boveda.entorno_backend(valores)
            self.assertEqual(set(entorno), set(valores) | {"SPRING_PROFILES_ACTIVE"})
            self.assertTrue(all(entorno[k] == v for k, v in campos.items()))

    def test_rechaza_incompletos_y_firma_corta(self):
        boveda.crear(self.frase, False, False)
        with self.assertRaisesRegex(boveda.ErrorBoveda, "ORACLE_URL"):
            boveda.leer_backend(self.frase)
        self.completar(JWT_SECRET_BASE64=base64.b64encode(secrets.token_bytes(12)).decode())
        with self.assertRaisesRegex(boveda.ErrorBoveda, "32 bytes"):
            boveda.leer_backend(self.frase)

    def test_prohibe_entrada_redirigida(self):
        with patch("sys.stdin.isatty", return_value=False):
            with self.assertRaises(boveda.ErrorBoveda):
                boveda.leer_maestra()

    @unittest.skipUnless(os.name == "posix", "Permisos y enlaces POSIX")
    def test_rechaza_enlaces_y_permisos_compartidos(self):
        self.dir.symlink_to(self.dir.parent, target_is_directory=True)
        with self.assertRaises(boveda.ErrorBoveda):
            boveda.crear(self.frase, True, False)
        self.dir.unlink()
        boveda.crear(self.frase, True, False)
        self.ruta.chmod(0o640)
        with self.assertRaises(boveda.ErrorBoveda):
            boveda.leer_backend(self.frase)
