"""Contrasta lecturas REST del origen y del destino sin guardar respuestas de clientes."""
import argparse
from datetime import date, timedelta
import hashlib
import json
import os
from pathlib import Path
from urllib.request import Request, urlopen


def identificador(valor):
    numero = int(valor)
    if numero <= 0:
        raise argparse.ArgumentTypeError("Se requiere un ID positivo")
    return numero


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("accion", choices=["capturar", "comparar"])
    parser.add_argument("--base", required=True, help="URL base, incluida /api/v1")
    parser.add_argument("--pedido", type=identificador, action="append", required=True)
    for campo in ("cliente", "caja", "producto"):
        parser.add_argument("--" + campo, type=identificador, required=True)
    parser.add_argument("--corte", type=date.fromisoformat, required=True)
    parser.add_argument("--referencia", type=Path, required=True)
    args = parser.parse_args()
    os.umask(0o077)
    base = args.base.rstrip("/") + "/"
    cuenta = {"usuario": os.environ["CRM_USUARIO"], "clave": os.environ["CRM_CLAVE"]}
    login = Request(base + "auth/login", data=json.dumps(cuenta).encode("utf-8"),
                    headers={"Content-Type": "application/json"})
    with urlopen(login, timeout=30) as respuesta:
        token = json.load(respuesta)["accessToken"]

    hasta = args.corte + timedelta(days=1)
    rutas = ["health", "configuracion-negocio", "catalogo/activo",
             *[f"ventas/{pedido}" for pedido in args.pedido],
             f"cajas/{args.caja}", f"cajas/{args.caja}/movimientos", f"productos/{args.producto}",
             f"crm/clientes/{args.cliente}/perfil-360?corte={args.corte}",
             f"reportes/resumen-ventas?hasta={hasta}", f"reportes/metodos-pago?hasta={hasta}"]
    huellas = {}
    for ruta in rutas:
        req = Request(base + ruta, headers={"Authorization": "Bearer " + token})
        with urlopen(req, timeout=30) as respuesta:
            dto = json.load(respuesta, parse_float=str)
        if ruta == "health" and (dto["estado"], dto["baseDatos"]) != ("UP", "ORACLE"):
            raise RuntimeError("Oracle no respondió a la sonda de salud")
        datos = json.dumps(dto, ensure_ascii=False, sort_keys=True, separators=(",", ":")).encode("utf-8")
        huellas[ruta] = hashlib.sha256(datos).hexdigest()

    if args.accion == "capturar":
        with args.referencia.open("x", encoding="utf-8") as archivo:
            json.dump(huellas, archivo, indent=2)
    else:
        referencia = json.loads(args.referencia.read_text(encoding="utf-8"))
        diferencias = [ruta for ruta in sorted(huellas.keys() | referencia.keys())
                       if huellas.get(ruta) != referencia.get(ruta)]
        if diferencias:
            raise RuntimeError("Diferencias REST en " + ", ".join(diferencias))
    print(f"PASS {args.accion}: {len(huellas)} respuestas REST")


if __name__ == "__main__":
    main()
