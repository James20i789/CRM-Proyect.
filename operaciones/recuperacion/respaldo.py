"""Respaldo lógico consistente del CRM y recuperación en un esquema Oracle vacío."""
import argparse
from contextlib import contextmanager
from datetime import datetime
from decimal import Decimal
import hashlib
import json
import os
from pathlib import Path
import re
from uuid import uuid4

import oracledb

TABLAS_V1 = frozenset("""
BITACORA_EVENTO CAJA CATEGORIA CLIENTE CLIENTE_METRICA COMBO COMBO_ITEM MESA
MODIFICADOR MOV_CAJA MOV_PUNTOS NEGOCIO_CONFIG PEDIDO PEDIDO_COMPONENTE PEDIDO_DETALLE
PEDIDO_DET_MOD PRODUCTO REGLA_CRM REVISION_CACHE ROL SOLICITUD_POS USUARIO VENTA
VENTA_COMPONENTE VENTA_DETALLE VENTA_DET_MOD VENTA_PAGO
""".split())
TABLAS = TABLAS_V1 | {"AJUSTE_STOCK"}
VERSIONES = {1: TABLAS_V1, 2: TABLAS}
BLOQUE = 1024 * 1024


def codigo(valor):
    if not re.fullmatch(r"[A-Z][A-Z0-9_]{0,29}", valor):
        raise ValueError(f"Identificador Oracle no admitido: {valor!r}")
    return valor


def valor_json(valor):
    if isinstance(valor, Decimal):
        return format(valor, "f")
    if isinstance(valor, datetime):
        return valor.isoformat(timespec="microseconds")
    raise TypeError(f"Tipo de columna no previsto: {type(valor).__name__}")


def inventario(cur, scn=None, en_restauracion=False, permanentes=TABLAS):
    tablas = dict(cur.execute("select table_name, temporary from user_tables"))
    esperadas = {**dict.fromkeys(permanentes, "N"), "ACTOR_TRANSACCION": "Y"}
    if en_restauracion:
        esperadas["CONTROL_RESTAURACION"] = "N"
    if tablas != esperadas:
        raise ValueError("Las tablas del esquema no corresponden a la versión aprobada del CRM")
    triggers = [r[0] for r in cur.execute("""
        select t.trigger_name from user_triggers t join user_objects o
          on o.object_type='TRIGGER' and o.object_name=t.trigger_name
        where t.status='ENABLED' and o.status='VALID' order by t.trigger_name""")]
    sin_trigger = {"BITACORA_EVENTO", "REVISION_CACHE", "AJUSTE_STOCK"}
    esperados = {"AU_" + tabla for tabla in permanentes - sin_trigger}
    if set(triggers) != esperados:
        raise ValueError("Faltan triggers de auditoría válidos y habilitados")
    if cur.execute("""select count(*) from user_constraints
                      where status<>'ENABLED' or validated<>'VALIDATED'""").fetchone()[0]:
        raise ValueError("Hay restricciones deshabilitadas o pendientes de validación")
    if cur.execute("select count(*) from user_indexes where status<>'VALID'").fetchone()[0]:
        raise ValueError("Hay índices inválidos")
    claves = {}
    for tabla, columna in cur.execute("""
        select c.table_name, k.column_name from user_constraints c join user_cons_columns k
          on k.constraint_name=c.constraint_name where c.constraint_type='P'
        order by c.table_name,k.position"""):
        claves.setdefault(tabla, []).append(codigo(columna))
    resultado = {}
    for tabla in sorted(permanentes):
        orden = ", ".join(claves[tabla])
        vista = " as of scn :corte" if scn is not None else ""
        cur.execute(f"select * from {tabla}{vista} order by {orden}", {"corte": scn} if vista else {})
        sha = hashlib.sha256()
        filas = 0
        for fila in cur:
            # JSON conserva las fronteras entre columnas, los nulos y los saltos de línea.
            linea = json.dumps(fila, ensure_ascii=False, separators=(",", ":"), default=valor_json)
            sha.update(linea.encode("utf-8") + b"\n")
            filas += 1
        resultado[tabla] = dict(filas=filas, sha256=sha.hexdigest(),
                                columnas=[col.name for col in cur.description])
    return resultado


@contextmanager
def archivo_servidor(cur, directorio, nombre):
    archivo = cur.execute("select bfilename(:d,:n) from dual", d=directorio, n=nombre).fetchone()[0]
    archivo.open()
    try:
        yield archivo
    finally:
        archivo.close()


def huella_dump(cur, directorio, nombre, copia=None):
    huella = hashlib.sha256()
    with archivo_servidor(cur, directorio, nombre) as archivo:
        largo = archivo.size()
        for pos in range(0, largo, BLOQUE):
            bloque = archivo.read(pos + 1, min(BLOQUE, largo - pos))
            huella.update(bloque)
            if copia is not None:
                copia.write(bloque)
    return huella.hexdigest()


def data_pump(cur, operacion, directorio, nombre, origen, destino=None, scn=None):
    log = uuid4().hex + ".log"
    estado = cur.var(str, size=40)
    cur.execute("""
        declare
            h number;
        begin
            h := dbms_datapump.open(:operacion,'SCHEMA');
            dbms_datapump.add_file(h,:nombre,:directorio,filetype=>dbms_datapump.ku$_file_type_dump_file);
            dbms_datapump.add_file(h,:log,:directorio,filetype=>dbms_datapump.ku$_file_type_log_file);
            dbms_datapump.metadata_filter(h,'SCHEMA_EXPR','IN ('||dbms_assert.enquote_literal(:origen)||')');
            if :operacion='EXPORT' then
                dbms_datapump.set_parameter(h,'FLASHBACK_SCN',to_number(:scn));
            else
                dbms_datapump.metadata_remap(h,'REMAP_SCHEMA',:origen,:destino);
            end if;
            dbms_datapump.start_job(h);
            dbms_datapump.wait_for_job(h,:estado);
        end;""", operacion=operacion, nombre=nombre, directorio=directorio, log=log,
                origen=origen, destino=destino, scn=scn, estado=estado)
    with archivo_servidor(cur, directorio, log) as archivo:
        registro = archivo.read().decode("utf-8", errors="replace")
    errores = sorted(set(re.findall(r"\b(?:ORA|UDI|UDE)-\d+", registro)))
    if estado.getvalue() != "COMPLETED" or errores:
        raise RuntimeError(f"Data Pump {operacion}: {estado.getvalue()} {errores}. Revisar {directorio}/{log}")
    print(f"Data Pump {operacion}: COMPLETED ({log})", flush=True)


def exportar(cur, esquema, directorio, carpeta):
    carpeta.mkdir(mode=0o700, exist_ok=False)
    scn = int(cur.execute("select sys.dbms_flashback.get_system_change_number from dual").fetchone()[0])
    tablas = inventario(cur, scn)
    nombre = "crm_" + uuid4().hex + ".dmp"
    data_pump(cur, "EXPORT", directorio, nombre, esquema, scn=scn)
    with (carpeta / nombre).open("xb") as copia:
        sha = huella_dump(cur, directorio, nombre, copia)
    manifiesto = dict(version=2, origen=esquema, scn=scn, dump=nombre, sha256=sha, tablas=tablas)
    # El manifiesto solo aparece al terminar de copiar el archivo completo.
    (carpeta / "manifiesto.json").write_text(json.dumps(manifiesto, indent=2) + "\n", encoding="utf-8")
    print(f"Respaldo completado. SCN {scn}, {len(tablas)} tablas, SHA-256 {sha}")


def restaurar(cur, esquema, directorio, carpeta):
    m = json.loads((carpeta / "manifiesto.json").read_text(encoding="utf-8"))
    origen = codigo(m["origen"])
    if m["version"] not in VERSIONES or not re.fullmatch(r"crm_[0-9a-f]{32}\.dmp", m["dump"]):
        raise ValueError("Formato de manifiesto o nombre de dump inválido")
    if esquema == origen or cur.execute("select count(*) from user_objects").fetchone()[0]:
        raise ValueError("Se requiere otro esquema completamente vacío")
    permanentes = VERSIONES[m["version"]]
    if set(m["tablas"]) != permanentes:
        raise ValueError("El manifiesto no contiene todas las tablas de la versión aprobada")
    with (carpeta / m["dump"]).open("rb") as local:
        if hashlib.file_digest(local, "sha256").hexdigest() != m["sha256"]:
            raise ValueError("La copia local no coincide con el manifiesto")
    if huella_dump(cur, directorio, m["dump"]) != m["sha256"]:
        raise ValueError("La copia del servidor Oracle no coincide con el manifiesto")
    # Dos procesos pueden observar el mismo destino vacío. Solo uno puede crear esta tabla.
    cur.execute("create table CONTROL_RESTAURACION (SCN_RESPALDO NUMBER not null)")
    # Una importación anterior pudo terminar mientras se verificaba un dump grande.
    if cur.execute("select count(*) from user_objects where object_name <> 'CONTROL_RESTAURACION'").fetchone()[0]:
        cur.execute("drop table CONTROL_RESTAURACION purge")
        raise ValueError("El destino dejó de estar vacío durante la verificación")
    cur.execute("insert into CONTROL_RESTAURACION values (:scn)", scn=m["scn"])
    cur.connection.commit()
    data_pump(cur, "IMPORT", directorio, m["dump"], origen, destino=esquema)
    cur.connection.commit()
    cur.execute("set transaction read only")
    destino = inventario(cur, en_restauracion=True, permanentes=permanentes)
    diferencias = [tabla for tabla in sorted(permanentes) if destino[tabla] != m["tablas"][tabla]]
    if diferencias:
        raise ValueError("Conciliación fallida en " + ", ".join(diferencias))
    cur.connection.commit()
    # Una copia restaurada necesita su propio espacio de claves cuando comparte Redis.
    cur.execute("update REVISION_CACHE set ORIGEN=rawtohex(sys_guid()) where INSTANCIA=0 and SESION=0")
    if cur.rowcount != 1:
        raise ValueError("Falta la fila de identidad de la caché")
    cur.connection.commit()
    cur.execute("drop table CONTROL_RESTAURACION purge")
    print(f"Conciliación: {len(destino)} tablas idénticas. Nueva identidad de caché confirmada.")
    if m["version"] == 1:
        print("Antes de iniciar la API de Fase 13 aplica database/oracle/fase-13/01_ajustes_stock.sql.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("operacion", choices=["exportar", "restaurar"])
    parser.add_argument("--directorio", required=True, help="Objeto DIRECTORY de Oracle")
    parser.add_argument("--carpeta", type=Path, required=True, help="Copia local y manifiesto")
    args = parser.parse_args()
    os.umask(0o077)
    oracledb.defaults.fetch_decimals = True
    oracledb.defaults.fetch_lobs = False
    with oracledb.connect(user=os.environ["ORACLE_USER"], password=os.environ["ORACLE_PASSWORD"],
                         dsn=os.environ["ORACLE_DSN"]) as conn, conn.cursor() as cur:
        esquema = codigo(cur.execute("select user from dual").fetchone()[0])
        accion = exportar if args.operacion == "exportar" else restaurar
        accion(cur, esquema, codigo(args.directorio.upper()), args.carpeta)


if __name__ == "__main__":
    main()
