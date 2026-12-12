# Recuperar el CRM en otro esquema Oracle

Este procedimiento exporta el esquema de Fase 13 con Oracle Data Pump. El resultado es un archivo `.dmp` y un `manifiesto.json` que se guardan fuera de la PDB. Sirve para recuperar los datos y objetos del CRM en otra cuenta Oracle.

La versión 2 del manifiesto incluye las 28 tablas permanentes, entre ellas `AJUSTE_STOCK`. Los ajustes conservan el operador y la fecha registrados por la aplicación. Las 25 tablas que ya tenían triggers de auditoría conservan sus controles.

Para respaldar un esquema previo a Fase 13, usa el exportador de su versión. El restaurador actual también acepta manifiestos de versión 1 con 27 tablas. Primero concilia la copia en su formato original. Si vas a actualizar la aplicación restaurada a Fase 13, ejecuta [01_ajustes_stock.sql](../../database/oracle/fase-13/01_ajustes_stock.sql) en el destino después de la conciliación y antes de arrancar la nueva API.

## Preparar el ensayo

- Usa una PDB que admita exportación e importación de esquema con Data Pump, dos cuentas distintas y un tablespace con cuota suficiente. El destino debe estar vacío y dedicado a la recuperación. Durante el ensayo mantén la aplicación y los demás escritores desconectados del destino.
- Proporciona al destino los permisos de instalación del backend descritos en el README principal. El nombre del tablespace de origen debe existir en el destino con cuota para la cuenta restaurada. Si usas otra PDB, comprueba que su versión y su juego de caracteres sean compatibles.
- El DBA crea dos objetos `DIRECTORY` en sus PDB respectivas. Las rutas corresponden al **servidor Oracle**, y el usuario del sistema operativo que ejecuta Oracle necesita acceso. Estos son ejemplos de nombres que el DBA puede sustituir por los suyos.

```sql
CREATE DIRECTORY CRM_EXPORT AS '/datos/oracle/crm/export';
GRANT READ, WRITE ON DIRECTORY CRM_EXPORT TO CRM_ORIGEN;
GRANT EXECUTE ON SYS.DBMS_FLASHBACK TO CRM_ORIGEN;

CREATE DIRECTORY CRM_IMPORT AS '/datos/oracle/crm/import';
GRANT READ, WRITE ON DIRECTORY CRM_IMPORT TO CRM_RESTAURADO;
```

Desde la raíz del repositorio, usa Python 3.11 o posterior en un entorno virtual e instala el controlador oficial.

```sh
python -m pip install -r operaciones/recuperacion/requirements.txt
```

## Exportar

Configura `ORACLE_DSN` con `HOST:PUERTO/SERVICIO_PDB`, `ORACLE_USER` con el esquema origen e inyecta `ORACLE_PASSWORD` desde el gestor de secretos. Detén los cambios de estructura durante el proceso. La exportación de datos usa una lectura consistente a un SCN. El periodo de retención de UNDO debe cubrir todo el ensayo.

```sh
python operaciones/recuperacion/respaldo.py exportar --directorio CRM_EXPORT --carpeta /respaldos/crm/ensayo-01
```

La carpeta final debe ser nueva. El manifiesto contiene el SCN, el nombre del dump, su SHA-256 y una huella de las columnas y filas de cada tabla. El cálculo conserva nulos, CLOB, decimales, marcas de tiempo y el orden de clave primaria. Los registros de auditoría, permisos, movimientos de caja y movimientos de puntos forman parte del respaldo. El contenido temporal de cada sesión de Oracle expira con la transacción.

Conserva el dump y el manifiesto juntos en almacenamiento privado y protegido contra modificaciones. El dump incluye datos de clientes y hashes de contraseñas. El manifiesto permite detectar corrupción accidental. La custodia del original garantiza la confianza en sus huellas.

Antes de desconectar la API origen puedes capturar una referencia de los DTO de negocio. Inyecta las credenciales de una cuenta ADMIN en `CRM_USUARIO` y `CRM_CLAVE`. Sustituye los IDs y la fecha por los de tus datos de ensayo. Cada `--pedido` identifica una operación por su ID de pedido.

```sh
python operaciones/recuperacion/comprobar_api.py capturar --base http://localhost:8080/api/v1 --pedido 1 --pedido 2 --caja 1 --producto 1 --cliente 1 --corte 2026-12-11 --referencia /respaldos/crm/ensayo-01/api.json
```

Mientras generas la referencia, conserva los mismos datos que respaldaste. El archivo guarda las rutas y sus huellas. Usa HTTPS cuando se acceda a las API fuera de la máquina local.

## Restaurar y comprobar

1. Copia **el dump guardado fuera de Oracle** a la ruta física de `CRM_IMPORT` con una cuenta autorizada en el servidor. Conserva la carpeta local del respaldo y su manifiesto.
2. Configura las tres variables `ORACLE_*` para la cuenta destino. Mantén el nombre del esquema destino distinto del de origen. El programa comprueba que esté vacío y verifica las dos copias del dump antes de importar.
3. Ejecuta la recuperación. Data Pump aplica `REMAP_SCHEMA`. Después, el verificador compara todas las filas de las tablas exigidas por la versión del manifiesto, verifica los triggers y revisa el estado de índices y restricciones. Solo después de conciliar renueva la identidad de la caché Redis del destino.

```sh
python operaciones/recuperacion/respaldo.py restaurar --directorio CRM_IMPORT --carpeta /respaldos/crm/ensayo-01
```

4. Arranca el JAR de la versión respaldada con `SPRING_PROFILES_ACTIVE=prod`, la URL JDBC y las credenciales **del destino**. Sirve la compilación Angular de esa versión y dirige su ruta `/api/` a este backend. El proxy debe preservar el host público con su puerto. Si termina TLS, transmite también el esquema HTTPS y configura el backend para aceptar esas cabeceras exclusivamente desde el proxy de confianza. La clave JWT y las credenciales de Redis se suministran como secretos del entorno.
5. Inicia sesión con una cuenta recuperada. Verifica `GET /api/v1/health`, el ticket y sus medios de pago, el arqueo y sus movimientos, las unidades del producto y el saldo de puntos del perfil 360°. Repite el comando de la referencia con `comparar` y la URL del backend restaurado, conservando los IDs, la fecha y el archivo. El resultado identifica las rutas que difieren.

```sh
python operaciones/recuperacion/comprobar_api.py comparar --base http://localhost:8080/api/v1 --pedido 1 --pedido 2 --caja 1 --producto 1 --cliente 1 --corte 2026-12-11 --referencia /respaldos/crm/ensayo-01/api.json
```

Si Data Pump informa errores, conserva el log de su `DIRECTORY`. El programa crea `CONTROL_RESTAURACION` para impedir una segunda importación simultánea. Vuelve a comprobar que el destino esté vacío antes de importar y elimina la tabla de control al completar la conciliación. Una importación fallida puede dejar esa marca y otros objetos creados porque Oracle confirma DDL. Para repetir el ensayo, utiliza un nuevo esquema vacío. La aplicación solo debe apuntar al destino después de que la conciliación finalice correctamente.

## Ensayo del 12 de diciembre de 2026

En la PDB de pruebas de Oracle 23ai Free, se restauraron dos exportaciones en esquemas vacíos distintos. La copia previa a la migración coincidió en las 27 tablas del manifiesto de versión 1. La exportación de Fase 13 coincidió en las 28 tablas de versión 2. La consulta de `AJUSTE_STOCK` en el destino devolvió los seis ajustes del origen, cuatro entradas y dos salidas.

## Ensayo del 11 de diciembre de 2026

Se instaló el esquema de la revisión `8b674da` en una PDB de pruebas de Oracle 23ai Free. Se cobraron dos tickets de 118 PEN y se anuló el segundo. Cada cobro aplicó 80 PEN a tarjeta y 38 PEN a efectivo, con 12 PEN de vuelto. La caja abrió con 100 PEN y el producto tenía ocho unidades. Data Pump exportó un dump de 2 568 192 bytes al SCN `5157130`. La copia externa tuvo SHA-256 `7f6393e69909f75901bcfdcad117458245b8506de189ffac52d503ae4f103a88`.

| Comprobación | Resultado |
|---|---|
| Importación y conciliación | 27 tablas permanentes, 47 filas y 25 triggers válidos y habilitados |
| Venta y caja | 2 tickets, 4 pagos, 6 movimientos de caja. Ingreso vigente 118, efectivo esperado y contado 138, diferencia 0 |
| Inventario y CRM | 7 unidades, 3 movimientos de puntos, saldo 10 y 2 eventos de auditoría |
| Aplicación recuperada | Perfil Spring `prod`, login de la cuenta restaurada, 11 lecturas REST coincidentes y consulta de perfil y arqueo en Chromium |
| Controles de fallo | Se rechazaron una copia local alterada, un dump de servidor distinto, el esquema de origen y un destino poblado. Dos intentos concurrentes produjeron una única restauración |

La imagen Lite del laboratorio necesitó la biblioteca XDB de la distribución oficial Oracle 23.7 de la misma versión para completar Data Pump. Para repetirlo, selecciona una instalación de Oracle que incluya esa funcionalidad.
