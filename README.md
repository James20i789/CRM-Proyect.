# CRM + Gestión de Ventas

Sistema modular para cafeterías, pollerías, restaurantes y pequeños comercios. Una configuración en Oracle define el rubro, la moneda, el impuesto, el prefijo del ticket y las funciones disponibles. El proyecto avanza por fases verificables.

| Etapa | Alcance | Estado del código |
|---|---|---|
| F1 · U1.S1 | Conexión a Oracle, salud, configuración del negocio, DTOs y OpenAPI | Disponible |
| F2 · U1.S2–S3 | CRUD de categorías, clientes, productos, combos con receta y modificadores | Disponible |
| F3 · U1.S4 | Caja, POS, cocina, reservas, cobros mixtos, puntos, métricas CRM y anulación atómica | Disponible |
| F4 · U1.S5–S6 | Perfil 360°, segmentación, reportes y CORS | Disponible |
| F5 · U2.S1–S3 | SPA Angular 21 LTS, catálogo y CRM, POS, caja, dashboard y reportes | Disponible |
| F6 · U2.S4–S6 | Autenticación JWT, BCrypt, rutas protegidas y permisos por rol | Disponible |
| F7 · U3 | Paginación Oracle, Redis, auditoría, pruebas E2E y despliegue | Planificado |

El POS admite cobro inmediato o al entregar, con precios que incluyen impuesto. Una anulación requiere la caja original abierta. La reversión íntegra de los puntos puede dejar saldo negativo y el próximo canje exige saldo suficiente.

## Ejecutar el backend

Se requiere JDK 21, Maven 3.9 y una instancia Oracle 19c, 21c XE o 23ai Free. El esquema de aplicación requiere `CREATE SESSION`, `CREATE TABLE`, `CREATE SEQUENCE` para las columnas de identidad y cuota en su tablespace. El backend usa Spring Boot 3.5.16, Spring Web MVC, Hibernate/JPA, Bean Validation, Oracle JDBC 21.24.0.0 y SpringDoc 2.10.1. La rama Spring Boot 3.5 terminó su soporte abierto con la versión seleccionada. [Anuncio de Spring](https://spring.io/blog/2026/06/25/spring-boot-3-5-16-available-now/)

1. En Oracle SQL Developer, conecta al **esquema de la aplicación en la PDB** y ejecuta con **F5** `database/oracle/01_schema.sql` una vez en un esquema nuevo. Oracle confirma cada DDL. Si falla una sentencia, revisa el error y el estado de los objetos antes de continuar.
2. Ejecuta con **F5** `database/oracle/02_seed.sql`. La semilla de ejemplo crea un comercio con moneda PEN, tasa cero, zona America/Lima y funciones desactivadas. Reejecutarla conserva la configuración vigente.
3. Ejecuta con **F5** `database/oracle/fase-2/01_catalogo_crm.sql` una vez. Omite este paso si ya aplicaste la Fase 2.
4. Ejecuta con **F5** `database/oracle/fase-3/01_caja_ventas.sql` una vez. Omite este paso si ya aplicaste la Fase 3.
5. Ejecuta con **F5** `database/oracle/fase-4/01_consultas.sql` una vez para añadir los umbrales RFM y el índice de fecha de cobro a la instalación de Fase 3.
6. Ejecuta con **F5** `database/oracle/fase-6/01_seguridad.sql` una vez. Este script crea las tablas de identidad y los cuatro roles. Para habilitar cuentas de prueba, sigue las instrucciones de acceso de esta página.
7. Proporciona las variables del siguiente cuadro al proceso del backend. La contraseña puede inyectarse desde el gestor de secretos del entorno.
8. Desde `backend/`, ejecuta `mvn clean verify` y luego `java -jar target/crm-0.1.0.jar`. El puerto predeterminado es 8080.

| Variable | Uso |
|---|---|
| `ORACLE_URL` | URL JDBC Thin de tu servicio con formato `jdbc:oracle:thin:@//HOST:PUERTO/SERVICIO_PDB` |
| `ORACLE_USER` | Usuario propietario del esquema preparado |
| `ORACLE_PASSWORD` | Contraseña del usuario, inyectada en ejecución |
| `SPRING_PROFILES_ACTIVE` | `dev` por defecto. Permite iniciar la API con la instancia apagada. `prod` exige la conexión y valida el esquema al arrancar. |
| `JWT_SECRET_BASE64` | Clave aleatoria Base64 de al menos 32 bytes, compartida por las instancias de la API. Genera una con `openssl rand -base64 32` e inyéctala desde tu gestor de secretos. |
| `JWT_TTL_MINUTES` | Duración del token en minutos. Predeterminado 30, rango 1–1440. |
| `SERVER_PORT` | Puerto HTTP opcional |
| `CRM_TEST_ORACLE` | Usa `true` para incluir las pruebas que necesitan un esquema Oracle de pruebas inicializado |

## Contrato de la API

| Método y ruta | Resultado |
|---|---|
| `GET /api/v1/health` | Ejecuta `SELECT 1 FROM DUAL` en cada petición. Devuelve `200` con `{"estado":"UP","baseDatos":"ORACLE"}` si Oracle responde o `503` cuando la consulta no puede conectarse. |
| `GET /api/v1/configuracion-negocio` | Lee el perfil único con sus banderas y equivalencias de puntos. Devuelve `404` si falta la semilla. |
| `PUT /api/v1/configuracion-negocio` | Reemplaza el perfil y sus equivalencias en una transacción. Valida el rubro, la moneda ISO, el impuesto entre 0 y 100, el prefijo, la zona y las banderas. Activar puntos exige dos equivalencias positivas. |
| `GET /v3/api-docs` | Contrato OpenAPI generado desde los controladores y DTOs |
| `GET /swagger-ui/index.html` | Swagger UI interactiva |

### CRM y catálogo

Todas las colecciones admiten `GET` y `POST`. Cada registro admite `GET`, `PUT` y `DELETE` por ID. El alta devuelve `201` con `Location`. El listado usa el formato `{"items":[...]}` y ordena por ID ascendente.

| Colección | Datos y reglas |
|---|---|
| `/api/v1/categorias` | Nombre único, independientemente de mayúsculas y espacios exteriores. Una categoría con productos activos devuelve `409` al intentar darla de baja. |
| `/api/v1/clientes` | Nombre, teléfono opcional único, documento, cumpleaños, dirección y preferencias. El móvil peruano local de nueve dígitos empieza por 9 y se guarda con `+51`. Los internacionales deben incluir `+` y código de país. Se aceptan espacios, guiones y paréntesis de formato. |
| `/api/v1/productos` | Requiere categoría activa, precio final, bandera de control y cantidades de stock. La respuesta incluye ID y nombre de categoría. `stockBajo` se activa cuando se controla stock y la existencia es menor o igual al mínimo. |
| `/api/v1/combos` | Precio propio y al menos una línea con `productoId` y `cantidad` positiva. El PUT reemplaza la receta en una transacción. Un producto repetido devuelve `409`. Un producto inexistente o inactivo devuelve `404`. |
| `/api/v1/modificadores` | Nombre único normalizado para indicaciones como «sin cremas». |

La baja lógica devuelve `204`. El registro queda fuera de listados, consultas y ediciones. Oracle conserva la fila y reserva los teléfonos y nombres sujetos a unicidad. Para dar de baja un producto de un combo activo, primero actualiza o desactiva el combo. Las referencias nuevas requieren maestros activos.

Las colecciones de ejemplos están en [fase-1.http](backend/http/fase-1.http) y [fase-2.http](backend/http/fase-2.http). Cada petición recibe un `X-Trace-Id`. El JSON de error incluye `codigo`, `mensaje`, `campos`, `ruta`, `fecha` y el mismo `traceId`. La consola emite logs JSON ECS. En `dev`, las entradas de servicio y repositorio permiten seguir la operación con ese identificador. Las trazas de capa registran el método y omiten los valores del DTO. Las colecciones HTTP aceptan el token del cliente REST en la variable de entorno local `CRM_TOKEN`.

### Caja y POS

Toda escritura en `/api/v1/cajas` o `/api/v1/ventas` requiere una cabecera `Idempotency-Key` de hasta 64 caracteres. Usa una clave por operación. Si se pierde la respuesta, repite la misma petición y clave para recuperar el resultado confirmado. Reutilizar la clave con otra ruta o contenido devuelve `409`. La clave y la respuesta se confirman junto con los datos de negocio.

| Método y ruta bajo `/api/v1` | Uso |
|---|---|
| `POST /cajas`, `GET /cajas`, `GET /cajas/abierta`, `GET /cajas/{id}` | Abrir una única caja por negocio y consultar saldo o cierre. La caja conserva su moneda. |
| `POST /cajas/{id}/movimientos`, `GET /cajas/{id}/movimientos` | Registrar ingresos/egresos manuales de efectivo con motivo y consultar el libro por medio de pago. |
| `POST /cajas/{id}/cierre` | Enviar el efectivo contado. El sistema guarda esperado, contado y diferencia. Hay que resolver los pedidos pendientes de cobro antes de cerrar. |
| `POST /ventas`, `GET /ventas`, `GET /ventas/{id}` | Registrar o consultar una operación por su ID de pedido. Para cada línea envía un `productoId` o un `comboId`, cantidad y, opcionalmente, nota e IDs de modificadores. El servidor obtiene los precios del catálogo. |
| `PATCH /ventas/{id}/estado`, `POST /ventas/{id}/cobro` | Avanzar el servicio y cobrar el pedido entregado. Cada pago lleva `metodo` y `recibido`. |
| `POST /ventas/{id}/anulacion` | Enviar el motivo. El backend exige la caja original abierta y registra los contrasientos. |
| `GET /mesas`, `GET /comandas` | Consultar mesas activas habilitadas y comandas de cocina pendientes de entrega. |

**Cobro inmediato.** La modalidad `INMEDIATO` crea y cobra el ticket en una transacción. `AL_ENTREGAR` abre el pedido con `pagos: []`, reserva stock y congela condiciones comerciales, modificadores y composición. Al cobrar, las reservas se convierten en consumo físico. Un fallo conserva el pedido previo y sus reservas. Cancelarlo libera las unidades.

**Servicio y cocina.** Con comanda habilitada, el recorrido es `PENDIENTE → EN_PREPARACION → LISTO → ENTREGADO`. Con la comanda desactivada se permite la entrega directa. `estadoServicio` y `estadoCobro` permiten preparar un pedido ya pagado. La dirección de delivery se congela a partir de la petición o de la ficha del cliente.

**Importes y fidelización.** El servidor redondea cada línea a dos decimales con `HALF_UP`. Del bruto resta el descuento manual y el valor del canje. El subtotal es el total dividido entre `1 + tasa/100`, redondeado a dos decimales. El impuesto es la diferencia. Por cada tramo completo de **subtotal sin impuesto después de descuentos** se gana un punto. Un ticket cubierto al 100 % se cierra con una lista vacía de pagos, conserva el canje y deja el cajón intacto.

**Arqueo y anulación.** Un ticket de 118 con tasa del 18 % tiene base 100 e impuesto 18. Si se aplican 80 a tarjeta y se reciben 50 en efectivo, el cajón aumenta 38 y el vuelto es 12. La anulación de esa venta revierte 80 en tarjeta y 38 en efectivo. La reposición usa las cantidades efectivamente descontadas. La reversión también corrige puntos, número de compras, gasto y última compra vigente. Si el cliente ya gastó los puntos, puede quedar con saldo negativo.

**Oracle.** Los comandos usan la transacción de Spring Data JPA. Las consultas SQL y las copias de cabecera/detalle usan la misma conexión transaccional. Se bloquea la fila del negocio para ordenar escrituras de su caja y sus reintentos. Las recetas y los productos se bloquean en orden de ID. La tabla `MESA` empieza vacía. Registra cada mesa real en SQL Developer con su `NOMBRE` y `ACTIVO=1`, y confirma los cambios antes de habilitarla en el POS.

El ejemplo HTTP recorre apertura, movimiento manual, venta mixta, pedido diferido, devolución y cierre en un esquema de pruebas. [Colección de Fase 3](backend/http/fase-3.http)

### Consultas empresariales

Las fechas usan el calendario de la zona del negocio. En ventas y reportes, `desde` incluye el día indicado y `hasta` lo excluye. Para consultar junio completo usa `desde=2026-06-01&hasta=2026-07-01`. El filtro toma la fecha de cobro, o la apertura del pedido si sigue sin comprobante. Los resultados se entregan completos.

| GET bajo `/api/v1` | Lectura |
|---|---|
| `/ventas` | Combina `desde`, `hasta`, `rubro`, `canal`, `estado`, `metodoPago`, `segmento`, `corteSegmento` y `texto`. Busca por ticket, ID de pedido, nombre, teléfono o documento. Ordena por `ID`, `FECHA` o `TOTAL` con `direccion=ASC\|DESC`. Cada pedido conserva cabecera, detalles, modificadores y pagos. |
| `/reportes/resumen-ventas` | Acepta los mismos filtros comerciales. `agrupacion=DIA\|SEMANA\|MES` agrupa por fecha de cobro. La semana empieza el lunes. Incluye unidades monetarias, cantidad de ventas y ticket promedio del periodo. |
| `/reportes/top-productos` | Suma unidades facturadas de cada producto, incluidas las de la receta congelada de cada combo. Cuenta los tickets distintos y ordena por unidades descendentes. |
| `/reportes/metodos-pago` | Agrupa el importe aplicado por método y cuenta tickets distintos. Con un filtro de medio, el resumen comercial devuelve el importe del ticket completo y este desglose devuelve la porción aplicada al medio seleccionado. |
| `/reportes/stock-bajo` | Productos activos con stock controlado y existencias al nivel mínimo o por debajo. Acepta categoría, texto, orden por faltante, nombre o stock, y dirección. |
| `/crm/clientes/{id}/perfil-360` | Compras vigentes al corte, preferencias, puntos, consumo por producto, última compra y métricas. El intervalo medio entre compras se expresa en días y requiere al menos dos compras. |
| `/crm/segmentacion` | Admite `corte`, `segmento`, búsqueda literal por `texto` y orden por nombre, recencia, frecuencia o gasto en la ventana. |
| `/crm/alertas` | Admite los filtros de segmentación y los parámetros `tipo=EN_RIESGO\|CUMPLEANOS` y `mes=1…12`. Un cliente puede generar dos alertas. El mes predeterminado es el de corte. |
| `/crm/kpis` | Clientes activos por segmento, con y sin compras, gasto histórico y ticket promedio sobre todas sus compras vigentes. Acepta `corte`, `segmento` y `texto`. |

**Cierre comercial.** Los reportes incluyen cobros anónimos y tickets de total cero. El resumen presenta por separado cantidad e importe de anulaciones en la fecha del cobro original. Un comprobante anulado queda fuera del ingreso, del número de ventas vigentes, del ticket promedio, del consumo de productos y del desglose por método. El arqueo conserva su libro de movimientos.

**Segmentación.** Al cierre del día `corte` (por defecto, hoy en la zona del negocio), Oracle incluye cobros registrados hasta entonces y descarta los que ya estaban anulados ese día. La ficha de contacto y los umbrales corresponden a la configuración vigente. El saldo suma los movimientos de puntos hasta el corte. La ventana móvil incluye el día del corte y los 179 días anteriores.

| Orden de evaluación | Segmento |
|---|---|
| Sin compras vigentes | `NUEVO` |
| Desde 120 días completos de calendario desde la última compra | `INACTIVO` |
| Desde 60 días desde la última compra | `EN_RIESGO` |
| Al menos 8 compras **y** gasto de 500 en la moneda del negocio dentro de la ventana | `VIP` |
| Al menos 4 compras dentro de la ventana | `FRECUENTE` |
| Demás clientes activos | `NUEVO` |

Puedes ajustar estos umbrales en la fila del negocio de `REGLA_CRM` desde SQL Developer. Las consultas leen los valores confirmados al iniciar su transacción. El ticket promedio global se calcula sobre los tickets individuales. Una selección vacía devuelve cero en los totales y una lista vacía de periodos.

**Integración Angular.** CORS admite el origen exacto `http://localhost:4200` en `/api/v1/**`, incluidas las cabeceras `Authorization` e `Idempotency-Key`. El navegador puede leer `Location` y `X-Trace-Id`. Las consultas registran el nombre de operación, su duración y el identificador de traza. [Ejemplos HTTP de Fase 4](backend/http/fase-4.http)

## Ejecutar la SPA Angular

Con la API autenticada conectada a Oracle, abre otra terminal en `frontend/`. Usa Node.js 22.12 o posterior de la rama 22, o Node.js 24 LTS. La aplicación usa Angular 21.2.27, Angular CLI 21.2.32, TypeScript estricto y CSS por componente.

```sh
npm ci
npm start
```

Abre `http://localhost:4200`. El servidor de Angular reenvía las peticiones relativas a `/api/v1` al backend en `http://localhost:8080`. Si la API escucha en otro puerto, por ejemplo 8090, inicia la SPA con `CRM_API_TARGET=http://localhost:8090 npm start`.

| Vista | Operaciones |
|---|---|
| Dashboard y reportes | Ingresos, tickets, medios de pago, consumo de productos y reposición. El dashboard ofrece periodos de 7, 14 y 30 días. El filtro «Hasta» incluye el día elegido en pantalla. |
| Clientes | Alta, edición, baja, búsqueda por texto y segmento, alertas de seguimiento y ficha lateral 360° con historial, frecuencia, puntos y preferencias. |
| Catálogo | Categorías, productos con stock opcional, combos con receta editable y modificadores. La API comprueba dependencias y comunica conflictos con un identificador de traza. |
| Punto de venta | Selección de cliente, canal, productos y combos, cantidades, notas, modificadores, descuentos y puntos. El cobro acepta varios medios y muestra el vuelto antes de confirmar. |
| Ventas, mesas y comandas | Detalle de tickets, avance de preparación y entrega, cobro diferido y anulación. Las funciones disponibles dependen de la configuración en Oracle. |
| Caja | Apertura, movimientos justificados, consulta del libro y cierre con efectivo esperado, contado y diferencia. |

Para comprobar una venta mixta en un esquema de prueba, abre caja con 100, registra un producto de 118 con tasa de 18 % y selecciona un cliente. Asigna 80 a tarjeta y 50 recibidos en efectivo. El comprobante debe mostrar base 100, impuesto 18 y vuelto 12. La ficha del cliente y el resumen de ventas deben reflejar 118. El efectivo esperado en caja será 138 antes de otros movimientos.

Ejecuta `npm run build` para generar la distribución en `frontend/dist/crm/browser/`. Al servir ese directorio usa una ruta de respaldo a `index.html` para la navegación de Angular y reenvía `/api/` al backend. La fuente y los iconos se sirven con la aplicación.

## Acceso y permisos

Cada usuario activo tiene un rol en Oracle. Para probar la SPA en un esquema de desarrollo, genera cuatro contraseñas distintas y sus hashes BCrypt de coste 12. Con Apache `htpasswd -nBC 12 demo` introduces cada contraseña en el terminal de forma interactiva. Copia únicamente el hash situado después de `demo:`. En SQL Developer, ejecuta con **F5** la semilla opcional y pega los hashes en el orden solicitado. Una segunda ejecución conserva las cuentas existentes. [Semilla de usuarios demo](database/oracle/03_security_seed.sql)

| Cuenta de prueba | Funciones |
|---|---|
| `demo.admin` · ADMIN | Configuración, catálogo, CRM, caja, ventas, cocina y reportes globales. |
| `demo.cajero` · CAJERO | Gestión de clientes y ficha 360°, apertura y cierre de caja, movimientos, pedidos, cobros y anulaciones. |
| `demo.mesero` · MESERO_VENDEDOR | Consulta del catálogo para tomar pedidos, selección de cliente o mesa, registro de pedidos al entregar y confirmación de entregas. |
| `demo.cocina` · COCINA | Consulta de cantidades, notas y modificadores de comandas. Inicia la preparación y marca el pedido listo. |

Angular redirige a `/login` al abrir una ruta protegida sin sesión. Tras el ingreso abre el panel del rol. El token se conserva en `sessionStorage` de la pestaña. Al recargar, la SPA consulta `GET /api/v1/auth/me`. Al expirar el token o recibir un 401, vuelve al login. Un 403 abre la vista de acceso denegado.

Para usar la API, envía `usuario` y `clave` a `POST /api/v1/auth/login`. La respuesta incluye `accessToken`, `expiraEn` y `cuenta`. Usa el token en Swagger con **Authorize** o envíalo en la cabecera `Authorization: Bearer <token>` sobre HTTPS en producción. La API verifica firma HS256, emisor, expiración, cuenta activa y rol vigente. Un cambio de rol o una baja en Oracle invalida el acceso con el token anterior. La rotación de la clave de firma invalida los tokens emitidos con ella. [Colección de acceso](backend/http/fase-6.http)

Los permisos operativos se aplican antes de ejecutar o recuperar un comando idempotente. Cocina lee `GET /api/v1/cocina/comandas` y actualiza preparación o listo con `PATCH /api/v1/cocina/comandas/{id}/estado`. Salón consulta `GET /api/v1/salon/entregas` y registra `PATCH /api/v1/salon/pedidos/{id}/entrega`. Los DTO de salón exponen el identificador de la caja abierta y los datos de cliente necesarios para un pedido. El arqueo y el historial financiero requieren permisos de caja.

### Comprobar el relevo de un pedido

En un esquema de pruebas, usa cuatro sesiones de navegador independientes o cierra sesión al cambiar de cuenta.

1. Con `demo.admin`, habilita la comanda y registra un producto. Con `demo.cajero`, abre la caja.
2. Con `demo.mesero`, agrega el producto en **Punto de venta**, registra el pedido al entregar y anota su número. Abrir `/caja` con esta cuenta debe llevar a **Acceso denegado**.
3. Con `demo.cocina`, busca ese número en **Comandas**, inicia la preparación y márcalo listo. Verifica que la comanda muestre cantidades y notas, y que abrir `/clientes` lleve a **Acceso denegado**.
4. Con `demo.mesero`, registra la entrega. Con `demo.cajero`, cobra el pedido desde **Ventas**. Para comprobar la reversión, anula el ticket con un motivo antes de cerrar la caja y concilia el efectivo contado.
5. Recarga una vista para comprobar la restauración de sesión. Tras pulsar **Salir**, vuelve a una ruta protegida y verifica que se abra **Iniciar sesión**.

## Pruebas reproducibles

Desde `backend/`, ejecuta `mvn clean verify` para comprobar Swagger, OpenAPI, parámetros inválidos y respuestas de la API con Oracle indisponible.

Para el gate completo, usa un esquema de pruebas, aplica el esquema, las migraciones y la semilla del negocio en el orden anterior y establece `ORACLE_URL`, `ORACLE_USER` y `ORACLE_PASSWORD`. Ejecuta `CRM_TEST_ORACLE=true mvn clean verify`. El perfil `prod` valida los mapeos contra Oracle. `MaestrosOracleTest` usa peticiones independientes para comprobar los cinco CRUD, CLOB, unicidad, referencias, bajas, sustitución y rollback de recetas, y concurrencia. Retira sus propias filas al terminar. `SeguridadOracleTest` crea sus propias cuentas temporales y comprueba autenticación, permisos, caducidad, integridad de la firma y cambios de rol o estado. `PosOracleTest` necesita una caja inicialmente cerrada y un esquema de pruebas dedicado. Verifica el estado persistido tras commit o rollback, las reposiciones, el libro de caja, la fidelización y los reintentos concurrentes. `ConsultasOracleTest` verifica las agregaciones contra comprobantes con fechas controladas, anulaciones posteriores, cobros mixtos y cambios de receta. Sus transacciones de prueba se revierten al terminar.

## Organización

| Ruta | Contenido |
|---|---|
| `database/oracle/` | DDL inicial, semilla y migraciones de catálogo, caja, ventas y reglas de segmentación |
| `backend/` | API REST por capas, perfiles, colección HTTP y pruebas JUnit/MockMvc |
| `frontend/` | SPA Angular. `core/` contiene los contratos y servicios, `shared/` los controles comunes, `layout/` la navegación y `features/` las pantallas, bajo `src/app/`. |

## Autor

<table>
  <tr>
    <td align="center" valign="middle" width="120">
      <a href="https://github.com/James20i789"><img src="https://avatars.githubusercontent.com/u/197356014?v=4" width="92" height="92" alt="Avatar de James Rios"></a>
    </td>
    <td valign="middle">
      <strong><code>@author JamesRios</code></strong><br>
      Programador en formación | Autor de este proyecto | <strong>CRM - Full Stack</strong>.
      <br><br>
      <a href="https://github.com/James20i789">@James20i789</a> · <a href="https://www.instagram.com/jamechouu.rs__/">Instagram</a> · <a href="https://web.facebook.com/james.alfredo.3979489/">Facebook</a>
    </td>
  </tr>
</table>

<sub>© 2026 James Rios</sub>

---

<div align="center">

⭐ Si este proyecto te resulta útil, no olvides dejar una estrella en el repositorio.

</div>
