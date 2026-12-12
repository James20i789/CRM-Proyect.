"""Crea una bóveda KeePass privada e inicia el backend sin escribir secretos en texto plano."""

import argparse
import base64
import binascii
import getpass
import os
import secrets
import shutil
import stat
import sys
import tempfile
import warnings
from io import BytesIO
from pathlib import Path

import bcrypt
from pykeepass import PyKeePass, create_database


RAIZ = Path(__file__).resolve().parents[2]
DIRECTORIO = RAIZ / ".privado"
ARCHIVO = DIRECTORIO / "credenciales.kdbx"
JAR = RAIZ / "backend" / "target" / "crm-0.1.0.jar"
OBLIGATORIOS = ("ORACLE_URL", "ORACLE_USER", "ORACLE_PASSWORD", "JWT_SECRET_BASE64")
OPCIONALES = ("REDIS_HOST", "REDIS_PORT", "REDIS_TLS", "REDIS_USER", "REDIS_PASSWORD")
DEMOS = ("demo.admin", "demo.cajero", "demo.mesero", "demo.cocina")


class ErrorBoveda(Exception):
    """Mensajes seguros para el operador, sin valores de la bóveda."""


def leer_maestra(nueva=False):
    if not sys.stdin.isatty() or not sys.stderr.isatty():
        raise ErrorBoveda("Usa un terminal privado e interactivo.")
    with warnings.catch_warnings():
        warnings.simplefilter("error", getpass.GetPassWarning)
        frase = getpass.getpass("Frase maestra: ")
        if not frase.strip():
            raise ErrorBoveda("La frase maestra es obligatoria.")
        if nueva:
            if len(frase.strip()) < 16:
                raise ErrorBoveda("Usa una frase única de al menos 16 caracteres.")
            if frase != getpass.getpass("Repite la frase maestra: "):
                raise ErrorBoveda("Las frases no coinciden.")
        return frase


def comprobar_ruta(ruta, carpeta=False):
    datos = ruta.lstat()
    tipo = stat.S_ISDIR if carpeta else stat.S_ISREG
    if not tipo(datos.st_mode) or ruta.is_symlink() or ruta.is_junction():
        raise ErrorBoveda("La ruta privada debe ser local y sin enlaces.")
    if os.name == "posix" and (datos.st_uid != os.getuid() or datos.st_mode & 0o077):
        raise ErrorBoveda("Restringe la carpeta a 700 y el archivo a 600 para su propietario.")


def crear(frase, generar_jwt, demo):
    DIRECTORIO.mkdir(mode=0o700, exist_ok=True)
    comprobar_ruta(DIRECTORIO, carpeta=True)
    if os.path.lexists(ARCHIVO):
        raise ErrorBoveda("La bóveda ya existe. No se ha sobrescrito.")
    bd = create_database(BytesIO(), password=frase)
    grupo = bd.add_group(bd.root_group, "Backend")
    for nombre in OBLIGATORIOS + OPCIONALES:
        valor = ""
        if nombre == "JWT_SECRET_BASE64" and generar_jwt:
            valor = base64.b64encode(secrets.token_bytes(32)).decode("ascii")
        bd.add_entry(grupo, nombre, "", valor)
    if demo:
        grupo = bd.add_group(bd.root_group, "Solo pruebas")
        for usuario in DEMOS:
            clave = secrets.token_urlsafe(24)
            entrada = bd.add_entry(grupo, usuario, usuario, clave)
            huella = bcrypt.hashpw(clave.encode(), bcrypt.gensalt(rounds=12))
            entrada.set_custom_property("BCrypt", huella.decode("ascii"), protect=True)

    # Publicar el archivo cifrado completo sin reemplazar otra bóveda creada en paralelo.
    with tempfile.TemporaryDirectory(dir=DIRECTORIO) as temporal:
        archivo = Path(temporal) / "nueva.kdbx"
        with archivo.open("xb") as salida:
            archivo.chmod(0o600)
            bd.save(salida)
            salida.flush()
            os.fsync(salida.fileno())
        os.link(archivo, ARCHIVO)


def leer_backend(frase):
    comprobar_ruta(DIRECTORIO, carpeta=True)
    comprobar_ruta(ARCHIVO)
    try:
        bd = PyKeePass(ARCHIVO, password=frase)
    except Exception as error:
        # Un archivo alterado puede producir errores distintos según el bloque afectado.
        raise ErrorBoveda("No se pudo abrir la bóveda. Comprueba la frase y el archivo.") from error
    grupos = bd.find_groups(name="Backend", group=bd.root_group, recursive=False)
    if len(grupos) != 1:
        raise ErrorBoveda("Se requiere un único grupo Backend en la raíz.")
    valores = {}
    for nombre in OBLIGATORIOS + OPCIONALES:
        entradas = bd.find_entries(group=grupos[0], title=nombre, recursive=False)
        if len(entradas) > 1:
            raise ErrorBoveda(f"Entrada duplicada en Backend: {nombre}.")
        valor = entradas[0].password if entradas else None
        if not valor:
            if nombre in OBLIGATORIOS:
                raise ErrorBoveda(f"Falta completar {nombre} en KeePassXC.")
            continue
        if not valor.strip() or any(c in valor for c in "\r\n\0"):
            raise ErrorBoveda(f"Formato incorrecto para {nombre}.")
        valores[nombre] = valor

    if not valores["ORACLE_URL"].startswith("jdbc:oracle:thin:@"):
        raise ErrorBoveda("Usa una URL JDBC Thin sin usuario ni contraseña.")
    try:
        clave = base64.b64decode(valores["JWT_SECRET_BASE64"], validate=True)
    except (ValueError, binascii.Error) as error:
        raise ErrorBoveda("La clave JWT debe estar en Base64.") from error
    if len(clave) < 32:
        raise ErrorBoveda("La clave JWT debe contener al menos 32 bytes.")
    puerto = valores.get("REDIS_PORT", "6379")
    if not (puerto.isascii() and puerto.isdigit() and len(puerto) <= 5 and 1 <= int(puerto) <= 65535):
        raise ErrorBoveda("REDIS_PORT debe ser un puerto válido.")
    if valores.get("REDIS_TLS", "false").lower() not in ("true", "false"):
        raise ErrorBoveda("REDIS_TLS debe ser true o false.")
    if "REDIS_USER" in valores and "REDIS_PASSWORD" not in valores:
        raise ErrorBoveda("Falta la contraseña del usuario Redis.")
    if "REDIS_PASSWORD" in valores and "REDIS_HOST" not in valores:
        raise ErrorBoveda("Especifica el destino REDIS_HOST para la contraseña de Redis.")
    return valores


def entorno_backend(valores):
    # Evita reutilizar credenciales, destinos y propiedades de Spring de otra sesión.
    excluidos = ("ORACLE_", "REDIS_", "JWT_SECRET_", "CRM_", "SPRING_DATASOURCE_",
                 "SPRING_DATA_REDIS_", "SPRING_APPLICATION_JSON", "SEGURIDAD_JWT")
    entorno = {k: v for k, v in os.environ.items() if not k.upper().startswith(excluidos)}
    entorno.update(valores)
    return entorno


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    acciones = parser.add_subparsers(dest="accion", required=True)
    alta = acciones.add_parser("crear", help="Inicializar la bóveda local una sola vez")
    alta.add_argument("--generar-jwt", action="store_true", help="Generar una firma para una instalación nueva")
    alta.add_argument("--demo", action="store_true", help="Generar las cuatro cuentas de prueba y sus hashes")
    acciones.add_parser("verificar", help="Comprobar las entradas sin mostrarlas ni conectar")
    acciones.add_parser("backend", help="Iniciar el JAR usando solo las entradas del backend")
    args = parser.parse_args()
    if args.accion == "crear":
        crear(leer_maestra(nueva=True), args.generar_jwt, args.demo)
        print("Bóveda creada. Completa .privado/credenciales.kdbx con KeePassXC.")
        return
    valores = leer_backend(leer_maestra())
    if args.accion == "verificar":
        print("Bóveda abierta y campos obligatorios válidos. Sin conexión a servicios.")
        return
    java = shutil.which("java")
    if not java or not JAR.is_file():
        raise ErrorBoveda("Se requiere Java 21 en PATH y el JAR compilado del backend.")
    os.execve(java, [java, "-jar", str(JAR)], entorno_backend(valores))


if __name__ == "__main__":
    try:
        main()
    except ErrorBoveda as error:
        sys.exit(str(error))
    except (EOFError, KeyboardInterrupt, getpass.GetPassWarning):
        sys.exit("Entrada cancelada o terminal sin ocultación segura.")
    except OSError:
        sys.exit("Comprueba permisos, espacio disponible, compatibilidad del disco y archivos locales.")
