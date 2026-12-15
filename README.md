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
| F7 · U3 | Paginación Oracle, Redis, auditoría, pruebas E2E y despliegue | Disponible |
| F8 · Operación | Respaldo lógico, restauración en otro esquema y conciliación del CRM | Disponible |
| F9 · Credenciales | Bóveda local cifrada, claves de prueba individuales y revisión previa al commit | Disponible |
| F10 · Validación | Precisión decimal en formularios, lectura estricta de JSON y pruebas de cobro | Disponible |
| F11 · Recuperación de ventas | Consulta en Oracle tras un corte, reintento con la clave original y protección por cuenta | Disponible |
| F12 · Integridad de caja | Recuperación de ingresos y egresos, revisión del libro y control de cierres concurrentes | Disponible |
| F13 · Inventario | Entradas y salidas justificadas, reservas protegidas e historial paginado por producto | Disponible |
| F14 · Disponibilidad en el POS | Stock disponible por producto, cálculo de combos y revisión del consumo conjunto del ticket | Disponible |
| F15 · Confirmación del ticket | Verificación de precios, recetas, impuestos y puntos dentro de la transacción de venta | Disponible |
| F16 · Indicaciones del pedido | Detección de modificadores renombrados o dados de baja, corrección por línea y conservación de las indicaciones en el ticket | Disponible |
| F17 · Cobro al entregar | Recuperación por cuenta del comprobante original y reintento manual del mismo cobro tras un corte de red | Disponible |
| F18 · Reserva de puntos | Protección de canjes simultáneos y consulta de saldos en el POS y la ficha del cliente | Disponible |
| F19 · Egresos de caja | Validación del efectivo disponible con la caja bloqueada y aviso preventivo en Angular | Disponible |
| F20 · Anulaciones | Comprobación del estado de cobro y servicio en Oracle y nueva confirmación si el pedido cambió | Disponible |
| F21 · Cierre de caja | Bloqueo del cierre con efectivo esperado negativo y nuevo arqueo tras conciliar el libro | Disponible |

El POS admite cobro inmediato o al entregar, con precios que incluyen impuesto. Una anulación requiere la caja original abierta. La reversión íntegra de los puntos puede dejar saldo negativo y el próximo canje exige saldo suficiente.

## Ejecutar el backend

Se requiere JDK 21, Maven 3.9 y una instancia Oracle 19c, 21c XE o 23ai Free. El esquema de aplicación requiere `CREATE SESSION`, `CREATE TABLE`, `CREATE SEQUENCE` para las columnas de identidad, `CREATE TRIGGER` para la auditoría y cuota en su tablespace. El backend usa Spring Boot 3.5.16, Spring Web MVC, Hibernate/JPA, Bean Validation, Oracle JDBC 21.24.0.0 y SpringDoc 2.10.1. La rama Spring Boot 3.5 terminó su soporte abierto con la versión seleccionada. [Anuncio de Spring](https://spring.io/blog/2026/06/25/spring-boot-3-5-16-available-now/)

1. En Oracle SQL Developer, conecta al **esquema de la aplicación en la PDB** y ejecuta con **F5** `database/oracle/01_schema.sql` una vez en un esquema nuevo. Oracle confirma cada DDL. Si falla una sentencia, revisa el error y el estado de los objetos antes de continuar.
2. Ejecuta con **F5** `database/oracle/02_seed.sql`. La semilla de ejemplo crea un comercio con moneda PEN, tasa cero, zona America/Lima y funciones desactivadas. Reejecutarla conserva la configuración vigente.
3. Ejecuta con **F5** `database/oracle/fase-2/01_catalogo_crm.sql` una vez. Omite este paso si ya aplicaste la Fase 2.
4. Ejecuta con **F5** `database/oracle/fase-3/01_caja_ventas.sql` una vez. Omite este paso si ya aplicaste la Fase 3.
5. Ejecuta con **F5** `database/oracle/fase-4/01_consultas.sql` una vez para añadir los umbrales RFM y el índice de fecha de cobro a la instalación de Fase 3.
6. Ejecuta con **F5** `database/oracle/fase-6/01_seguridad.sql` una vez. Este script crea las tablas de identidad y los cuatro roles. Para habilitar cuentas de prueba, sigue las instrucciones de acceso de esta página.
7. Ejecuta con **F5** `database/oracle/fase-7/01_auditoria_cache.sql` una vez. Detén las escrituras durante la migración. En una base existente, realiza una copia de seguridad antes del DDL y verifica que todos los triggers queden válidos.
8. Ejecuta con **F5** [01_ajustes_stock.sql](database/oracle/fase-13/01_ajustes_stock.sql) una vez para añadir el historial de ajustes. Si vienes de Fase 12, realiza antes un respaldo con la herramienta de esa versión y aplica únicamente este script. Conserva las existencias actuales y empieza con el historial de ajustes vacío.
9. Elige entre la [bóveda local de KeePassXC](operaciones/secretos/README.md) y el gestor de secretos de tu entorno. Ambos usan las mismas variables de Spring.
10. Desde `backend/`, ejecuta `mvn clean verify`. Para iniciar con una bóveda preparada, vuelve a la raíz y ejecuta `python operaciones/secretos/boveda.py backend`. Si el entorno ya proporciona los secretos, ejecuta `java -jar target/crm-0.1.0.jar` desde `backend/`. El puerto predeterminado es 8080.

| Variable | Uso |
|---|---|
| `ORACLE_URL` | URL JDBC Thin de tu servicio con formato `jdbc:oracle:thin:@//HOST:PUERTO/SERVICIO_PDB` |
| `ORACLE_USER` | Usuario propietario del esquema preparado |
| `ORACLE_PASSWORD` | Contraseña del usuario, inyectada en ejecución |
| `SPRING_PROFILES_ACTIVE` | `dev` por defecto. Permite iniciar la API con la instancia apagada. `prod` exige la conexión y valida el esquema al arrancar. |
| `JWT_SECRET_BASE64` | Clave aleatoria de al menos 32 bytes codificada en Base64 y compartida por las instancias de la API. La opción `crear --generar-jwt` la guarda dentro de una bóveda nueva. |
| `JWT_TTL_MINUTES` | Duración del token en minutos. Predeterminado 30, rango 1–1440. |
| `REDIS_HOST`, `REDIS_PORT` | Dirección de Redis accesible desde el backend. Valores locales por defecto: `localhost` y `6379`. |
| `REDIS_USER`, `REDIS_PASSWORD`, `REDIS_TLS` | Usuario ACL, secreto y TLS según el servicio. El entorno local permite Redis sin autenticación en loopback. |
| `CRM_TEST_REDIS` | Con `true` y `CRM_TEST_ORACLE=true`, verifica los aciertos, la invalidación al confirmar y la conservación de la caché al revertir. |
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

Todas las colecciones admiten `GET` y `POST`. Cada registro admite `GET`, `PUT` y `DELETE` por ID. El alta devuelve `201` con `Location`. Categorías, combos y modificadores devuelven `items` por ID ascendente. Clientes y productos usan el contrato paginado descrito más abajo.

| Colección | Datos y reglas |
|---|---|
| `/api/v1/categorias` | Nombre único, independientemente de mayúsculas y espacios exteriores. Una categoría con productos activos devuelve `409` al intentar darla de baja. |
| `/api/v1/clientes` | Nombre, teléfono opcional único, documento, cumpleaños, dirección y preferencias. El móvil peruano local de nueve dígitos empieza por 9 y se guarda con `+51`. Los internacionales deben incluir `+` y código de país. Se aceptan espacios, guiones y paréntesis de formato. |
| `/api/v1/productos` | Requiere categoría activa, precio final, bandera de control y stock mínimo. El alta también exige `stockActual`. La respuesta incluye ID y nombre de categoría. `stockBajo` se activa cuando se controla stock y la existencia es menor o igual al mínimo. |
| `/api/v1/combos` | Precio propio y al menos una línea con `productoId` y `cantidad` positiva. El PUT reemplaza la receta en una transacción. Un producto repetido devuelve `409`. Un producto inexistente o inactivo devuelve `404`. |
| `/api/v1/modificadores` | Nombre único normalizado para indicaciones como «sin cremas». |

La baja lógica devuelve `204`. El registro queda fuera de listados, consultas y ediciones. Oracle conserva la fila y reserva los teléfonos y nombres sujetos a unicidad. Para dar de baja un producto de un combo activo, primero actualiza o desactiva el combo. Las referencias nuevas requieren maestros activos.

Las colecciones de ejemplos están en [fase-1.http](backend/http/fase-1.http) y [fase-2.http](backend/http/fase-2.http). Cada petición recibe un `X-Trace-Id`. El JSON de error incluye `codigo`, `mensaje`, `campos`, `ruta`, `fecha` y el mismo `traceId`. La consola emite logs JSON ECS. En `dev`, las entradas de servicio y repositorio permiten seguir la operación con ese identificador. Las trazas de capa registran el método y omiten los valores del DTO. Las colecciones HTTP aceptan el token del cliente REST en la variable de entorno local `CRM_TOKEN`.

### Inventario por producto

**Cambio de contrato desde Fase 12.** En `POST /api/v1/productos` indica las existencias iniciales con `stockActual`. En `PUT /api/v1/productos/{id}` envía solo `nombre`, `categoriaId`, `precioFinal`, `controlaStock` y `stockMinimo`. Incluir `stockActual` en la edición produce `400`. Actualiza los clientes REST al desplegar la API y la SPA. Si se vende una unidad mientras editas el precio, el guardado conserva el descuento de inventario.

Con una cuenta **ADMIN**, abre **Productos → Inventario**. El panel muestra las existencias físicas, las unidades reservadas por pedidos pendientes y las disponibles. Selecciona **Entrada** para recibir mercadería o **Salida** para retirar unidades, indica la cantidad y el motivo y pulsa **Registrar ajuste**. La operación requiere un producto activo con control de stock. Se puede registrar con la caja cerrada y no genera movimientos de dinero.

| Método y ruta bajo `/api/v1` | Contrato |
|---|---|
| `GET /productos/{id}/ajustes?pagina=0&tamano=20` | Saldos e historial de ajustes manuales, del más reciente al más antiguo. Admite de 1 a 100 filas y conserva el historial por ID tras la baja. |
| `POST /productos/{id}/ajustes` | Requiere `Idempotency-Key` y un cuerpo como `{"tipo":"SALIDA","cantidad":0.125,"motivo":"Merma por daño"}`. Acepta `ENTRADA` o `SALIDA`, cantidad positiva de hasta tres decimales y motivo de 1 a 250 caracteres. |
| `GET /productos/ajustes/confirmacion` | Consulta la misma cabecera con la cuenta original. Devuelve `registrado` y `ajuste`. Reutilizar otra cuenta, producto o contenido al repetir el registro produce `409`. |

**Reservas.** Con 5 unidades físicas y 3 reservadas, la salida máxima es 2. Al retirar 1,125 quedan 3,875 físicas, 3 reservadas y 0,875 disponibles. El servidor bloquea el producto y valida las existencias vigentes. Una salida excesiva, una entrada que supera la capacidad o un intento de deshabilitar el control con reservas devuelve `409`.

**Historial.** Oracle guarda los saldos anterior y posterior, el motivo, la identidad del administrador y la fecha UTC en `AJUSTE_STOCK`. El cambio de existencias, el asiento y la clave se confirman o revierten juntos. Las ventas y anulaciones se consultan en Ventas. Para corregir un ajuste, registra el movimiento inverso con su propio motivo y clave.

**Interrupciones.** Conserva la pestaña y pulsa **Verificar ajuste** o vuelve a abrir Productos. Si Oracle confirmó la operación, la aplicación recupera el registro. Si aún no figura, puedes reenviar el mismo ajuste con su clave original. El borrador cifrado está separado de los de Caja y Ventas. Al cambiar de sesión o perder los datos locales, revisa el historial antes de iniciar otra operación.

La [colección de Fase 13](backend/http/fase-13.http) comprueba el alta, una entrada, la consulta de confirmación, la edición del precio, una salida y la lectura de los dos ajustes.

### Caja y POS

#### Stock disponible para vender

En **Punto de venta**, la cantidad disponible de cada producto es su stock físico menos las unidades reservadas por pedidos pendientes. Con cinco cafés y tres reservados se pueden vender dos cafés o un combo doble. Si el ticket incluye los dos artículos, necesita tres cafés y falta uno. La pantalla suma el consumo de todas las líneas por producto, incluso si tienen notas diferentes.

Los productos y combos agotados siguen visibles con la indicación **Agotado** y el botón de agregar desactivado. Si la suma del ticket supera las unidades disponibles, el POS indica el producto, la cantidad solicitada y cuánto falta. Se bloquean **Continuar al cobro** y **Registrar pedido** hasta que se reduzca la cantidad, se quite una línea o se actualice el stock después de una reposición.

El POS consulta las existencias al entrar y las vuelve a comprobar antes de abrir el cobro o registrar un pedido para entrega. Si se pierde la conexión durante esta lectura, conserva el ticket sin enviar la venta. Pulsa **Actualizar stock** para revisar el ticket después de una venta, ajuste o anulación en otra terminal. Se conservan las líneas, cantidades y notas. Si Oracle rechaza el registro por falta de existencias, el POS vuelve al ticket y consulta los saldos. Consultarlos no reserva unidades. La reserva o el descuento definitivo ocurre dentro de la transacción de `POST /api/v1/ventas`.

Los productos sin control de stock no limitan la disponibilidad. El componente más escaso determina la cantidad de combos que se puede preparar. Se respetan las tres cifras decimales tanto en la cantidad vendida como en el consumo de cada ingrediente. Por ejemplo, si una receta usa 0.125 unidades, vender 0.008 combos consume exactamente 0.001 unidades. Los pedidos ya registrados conservan su receta original.

`GET /api/v1/catalogo/disponibilidad` está disponible para `ADMIN`, `CAJERO` y `MESERO_VENDEDOR`. Devuelve `productos` con una entrada por producto activo. En `{"productoId":42,"disponible":2}`, el valor 2 ya descuenta las reservas. Un cero indica que no quedan unidades y `null` indica que el producto no controla stock. La consulta lee Oracle directamente, sin reutilizar el saldo de otra petición ni exponer motivos o autores de ajustes.

Para actualizar desde Fase 13, despliega primero la API y después la SPA. Se reutilizan las tablas existentes. La [colección de Fase 14](backend/http/fase-14.http) crea un producto y un combo, reserva tres unidades, comprueba la liberación al anular y cierra la caja con diferencia cero.

**Deuda técnica opcional de inventario (Opción B).** Un pedido registrado sin control de stock conserva una reserva de cero al activar después el control del producto. Antes de activarlo, resuelve los pedidos pendientes que lo incluyan, también como ingrediente de un combo. Queda pendiente evaluar el rechazo de esa transición con `409 PEDIDOS_SIN_RESERVA`. La Fase 21 no implementa ese código.

#### Cambios durante el cobro

Si el cajero abre un cobro de S/ 18 y el precio baja a S/ 15 en otra terminal, el POS vuelve al ticket. El cajero debe quitar la línea señalada, volver a seleccionar el artículo y revisar cantidades, notas y modificadores antes de cobrar. El sistema también detecta una receta modificada aunque se mantenga el precio del combo. Si cambian las condiciones del negocio, muestra el ticket con la configuración actualizada para revisarlo de nuevo.

La SPA envía estos datos de comprobación en `POST /api/v1/ventas`, tanto para el cobro inmediato como para el pedido con pago al entregar. Oracle conserva los bloqueos durante la validación y el registro. El servidor obtiene los precios y las recetas de la base de datos y recalcula los importes.

| Campo de la solicitud | Contenido |
|---|---|
| `cabecera.cajaId` | Caja abierta en la que se preparó el ticket. |
| `condiciones` | Moneda, tasa de impuesto, total mostrado, indicador de puntos y sus equivalencias. Las reglas de puntos se contrastan cuando hay cliente registrado. |
| `detalles[].referencia` | Nombre y precio unitario de la línea. Para un producto se envía `receta: []`. Para un combo se incluye cada `productoId` con la cantidad por combo, sin repetir productos. |
| `detalles[].referencia.modificadores` | Lista de pares `id` y `nombre` que vio el operador al seleccionar las indicaciones. Se envía `[]` si la línea no tiene modificadores. |

Una revisión incompleta devuelve `400`. Un cambio de artículo, condiciones o total devuelve `409` con `ARTICULO_MODIFICADO`, `CONDICIONES_MODIFICADAS` o `TOTAL_MODIFICADO`. La transacción revierte también las reservas de líneas anteriores. Después de un rechazo confirmado, corregir y enviar el ticket constituye un nuevo intento. Si se perdió la respuesta, consulta primero la clave original.

Los pedidos ya registrados mantienen el precio y la receta congelados. Un reintento idéntico ya confirmado recupera su respuesta original aunque haya cambiado el catálogo.

**Actualización desde Fase 14.** Despliega primero la API y después la SPA. No hay cambios de esquema. Para conservar los reintentos previos, la API admite solicitudes que omiten tanto `condiciones` como `referencia`. Esos clientes siguen usando los valores vigentes en Oracle y deben actualizarse para detectar diferencias con el ticket mostrado. La [colección HTTP de Fase 15](backend/http/fase-15.http) reproduce la bajada de precio, comprueba el rechazo y cierra la caja después de un único cobro corregido.

#### Indicaciones que cambian antes de registrar el pedido

Si el cajero elige «Sin azúcar» y otra terminal cambia la indicación a «Con azúcar», el POS conserva el texto elegido. Al actualizar el catálogo o continuar con el ticket, señala la línea afectada incluso con el apartado de notas cerrado. El operador puede quitar esa indicación, revisar la selección con el cliente y elegir otra. Se conservan la cantidad, la nota y los demás modificadores.

- La SPA envía los IDs en `detalles[].modificadores` y los nombres seleccionados en `detalles[].referencia.modificadores`. Cada ID debe aparecer una sola vez en ambas listas. El orden puede variar. Una selección incompleta, repetida o con referencias solo en algunas líneas devuelve `400 VALIDACION`.
- Si el cambio ocurre después de abrir el cobro, el servidor bloquea las filas en Oracle y comprueba el nombre y el estado activo. Una diferencia devuelve `409 MODIFICADOR_MODIFICADO` y revierte la operación completa, incluidas las reservas previas del mismo ticket. Se aplica al cobro inmediato y al pedido con pago al entregar.
- Una vez registrado el pedido, la comanda, el cobro y la recuperación del ticket muestran las indicaciones guardadas. Cualquier cambio posterior en el catálogo afecta a selecciones nuevas.

**Actualización desde Fase 15.** Despliega la API y después la SPA. No se requiere migración de Oracle. Para conservar la huella de los reintentos de Fase 15, la API acepta que se omita `referencia.modificadores` en todo el ticket. Esas solicitudes solo incluyen los IDs y no permiten comparar el nombre seleccionado. Actualiza todos los terminales para activar la comprobación.

La [colección HTTP de Fase 16](backend/http/fase-16.http) reproduce un cambio durante el cobro. Verifica que el intento rechazado no figure en la caja, registra una única venta corregida y cierra con 118 y diferencia cero.

#### Operaciones

Toda escritura en `/api/v1/cajas` o `/api/v1/ventas` requiere una cabecera `Idempotency-Key` de 1 a 64 caracteres. Genera una clave distinta por operación. Oracle confirma la clave y la respuesta en la misma transacción que la venta o el movimiento. Reutilizar la clave con otra ruta o contenido devuelve `409`. Si se corta la conexión al registrar una venta, consulta primero su confirmación.

| Método y ruta bajo `/api/v1` | Uso |
|---|---|
| `POST /cajas`, `GET /cajas`, `GET /cajas/abierta`, `GET /cajas/{id}` | Abrir una única caja por negocio y consultar saldo o cierre. La caja conserva su moneda. |
| `POST /cajas/{id}/movimientos`, `GET /cajas/{id}/movimientos` | Registrar ingresos/egresos manuales de efectivo con motivo y consultar el libro por medio de pago. |
| `GET /cajas/movimientos/confirmacion` | Consultar el resultado de un movimiento manual con su cabecera `Idempotency-Key`. Devuelve `registrado` y `movimiento`. |
| `POST /cajas/{id}/cierre` | Enviar `contado` y `revisionLibro` de la caja original. El cierre requiere una revisión vigente, pedidos resueltos y efectivo esperado mayor o igual a cero. Guarda esperado, contado y diferencia. |
| `POST /ventas`, `GET /ventas`, `GET /ventas/{id}` | Registrar o consultar una operación por su ID de pedido. Para cada línea envía un `productoId` o un `comboId`, cantidad y, opcionalmente, nota e IDs de modificadores. El servidor obtiene los precios del catálogo. |
| `GET /ventas/confirmacion` | Consultar en Oracle el resultado de `POST /ventas` con la misma cabecera `Idempotency-Key`. Devuelve `registrada` y `venta`. Admite tanto el cobro inmediato como el registro de pedidos para cobrar al entregar. |
| `PATCH /ventas/{id}/estado`, `POST /ventas/{id}/cobro` | Avanzar el servicio y cobrar el pedido entregado. Cada pago lleva `metodo` y `recibido`. |
| `GET /ventas/cobros/confirmacion` | Consultar el resultado de `POST /ventas/{id}/cobro` con la clave del cobro. Solo la cuenta que lo registró puede recuperar el comprobante. |
| `POST /ventas/{id}/anulacion` | Enviar el motivo y, para proteger la confirmación, ambos estados observados. Requiere la caja original abierta. |
| `GET /mesas`, `GET /comandas` | Consultar mesas activas habilitadas y comandas de cocina pendientes de entrega. |

**Cobro inmediato.** La modalidad `INMEDIATO` crea y cobra el ticket en una transacción. `AL_ENTREGAR` abre el pedido con `pagos: []`, reserva stock y congela condiciones comerciales, modificadores y composición. Al cobrar, las reservas se convierten en consumo físico. Un fallo conserva el pedido previo y sus reservas. Cancelarlo libera las unidades.

**Servicio y cocina.** Con comanda habilitada, el recorrido es `PENDIENTE → EN_PREPARACION → LISTO → ENTREGADO`. Con la comanda desactivada se permite la entrega directa. `estadoServicio` y `estadoCobro` permiten preparar un pedido ya pagado. La dirección de delivery se congela a partir de la petición o de la ficha del cliente.

**Importes y fidelización.** El servidor redondea cada línea a dos decimales con `HALF_UP`. Del bruto resta el descuento manual y el valor del canje. El subtotal es el total dividido entre `1 + tasa/100`, redondeado a dos decimales. El impuesto es la diferencia. Por cada tramo completo de **subtotal sin impuesto después de descuentos** se gana un punto. Un ticket cubierto al 100 % se cierra con una lista vacía de pagos, conserva el canje y deja el cajón intacto.

#### Anulación con comprobación de estados

En **Ventas → Anular**, revisa el cobro, el servicio y el total. El POS envía siempre los dos estados que muestra el diálogo. Para integrar otro cliente, toma `estadoCobro` y `estadoServicio` de la venta que revisó el operador. Envía esos valores a `POST /api/v1/ventas/{id}/anulacion` junto con la cabecera `Idempotency-Key`.

```json
{
  "motivo": "Pedido duplicado",
  "estadoCobroEsperado": "PENDIENTE",
  "estadoServicioEsperado": "ENTREGADO"
}
```

El cobro y la anulación bloquean el mismo pedido en Oracle. La API comprueba los estados antes de liberar reservas o revertir una venta. Si otra terminal cobra primero, la solicitud anterior devuelve `409 ESTADO_PEDIDO_MODIFICADO`. El cobro, el stock y los puntos quedan como los dejó la terminal que cobró. Si se cancela primero, el cobro posterior devuelve `409 COBRO_NO_PERMITIDO`.

| Situación | Comportamiento |
|---|---|
| Los dos estados coinciden | Se aplican las reglas habituales de caja, anulación y puntos. |
| Cambió el cobro o el servicio | El POS descarta el motivo, actualiza el listado y consulta `GET /api/v1/ventas/{id}`. Para continuar, revisa el comprobante, pulsa **Anular**, escribe el motivo y confirma de nuevo. Esta acción genera otra clave. |
| Falló la recarga | **Volver a consultar** repite la lectura. El POS bloquea la anulación mientras falte la verificación. Una caja cerrada o un pedido ya anulado impiden otra anulación. |
| Falta uno de los estados o algún valor es inválido | La API devuelve `400 VALIDACION`. Usa los valores del contrato OpenAPI y omite ambos campos si empleas el formato anterior. |
| Solo se envía `motivo` | Se mantiene el contrato anterior, sin protección frente a cambios de estado. Los reintentos históricos conservan su huella. |

Ante una respuesta perdida, conserva la cuenta, la clave y el cuerpo originales para recuperar la respuesta ya confirmada. Una clave confirmada con otros estados devuelve `409 CLAVE_REUTILIZADA`. Despliega primero la API y después la SPA para que el servidor reconozca los campos nuevos. El esquema Oracle se mantiene intacto.

#### Reserva de puntos

Con el programa activo, el POS y la ficha del cliente muestran el saldo acumulado, el reservado y el disponible. Si hay 10 puntos acumulados y se reservan 8, quedan 2 disponibles. La consulta `GET /api/v1/salon/clientes?clienteId=42` devuelve estos tres valores en `puntos` para el cliente seleccionado.

Oracle bloquea la fila del cliente al validar el canje. El saldo disponible es el acumulado menos los puntos de pedidos `AL_ENTREGAR` sin cobrar ni anular. El cálculo incluye los pedidos pendientes anteriores a la actualización y usa las tablas existentes.

- Un canje nuevo que supera el disponible devuelve `409 PUNTOS_INSUFICIENTES` antes de reservar stock.
- Al cobrar, se descuenta el canje del acumulado y se extingue su reserva en la misma transacción. Si el cobro falla, se conserva la reserva. Cancelar el pedido sin cobrar la libera.
- Si anular la venta que generó los puntos dejaría otra reserva sin respaldo, la API rechaza la anulación con `409 PUNTOS_RESERVADOS`. Si un pedido anterior ya carece de respaldo, el cobro devuelve `409 RESERVA_SIN_SALDO`. Revisa los pedidos pendientes y el saldo antes de reintentar.

#### Egresos manuales y efectivo disponible

En **Caja → Registrar movimiento → Egreso**, el formulario muestra el efectivo disponible según el libro actualizado al abrirlo. Puedes retirar hasta el último centavo. Si el importe supera el saldo, **Guardar movimiento** queda deshabilitado.

El efectivo disponible es el monto inicial más los ingresos manuales y los cobros en efectivo aplicados, menos los egresos manuales y las reversiones en efectivo. Se descuenta el vuelto al calcular el efectivo aplicado. Los pagos y reversos por tarjeta, transferencia o billetera digital quedan fuera del cálculo.

La API vuelve a calcular el saldo con la caja bloqueada en Oracle antes de registrar cada egreso. Si dos terminales intentan retirar 80 cada una de una caja con 100, solo se registra un retiro. La otra recibe `409 EFECTIVO_INSUFICIENTE` y el libro conserva un saldo de 20. Angular actualiza el libro para que el cajero revise el importe. Esta validación se aplica únicamente a egresos manuales. Las anulaciones mantienen su política de reversión íntegra.

#### Cierre con movimientos simultáneos

1. Al pulsar **Cerrar caja**, Angular actualiza el libro y conserva la revisión de la caja abierta. Para una integración REST, consulta `GET /api/v1/cajas/abierta` antes de contar. Guarda el `id` y la `revisionLibro` de esa respuesta.
2. Cuenta el efectivo. Si la revisión era 3 y contaste 106, envía `{"contado":106,"revisionLibro":3}` a `POST /api/v1/cajas/{id}/cierre` con una clave nueva.
3. Si se registró otro asiento durante el conteo, la API responde `409 LIBRO_MODIFICADO`. La caja permanece abierta y la bitácora conserva únicamente cierres confirmados. Angular descarta el conteo anterior y actualiza el libro. Revisa los movimientos, vuelve a contar y confirma con una nueva clave.

Oracle calcula el efectivo y la revisión en una consulta. La revisión cuenta todos los asientos de la caja, incluidos pagos electrónicos y reversos. Por ejemplo, un ingreso de 10 seguido de un egreso de 10 deja el saldo intacto y aumenta la revisión en dos. El servidor comprueba la revisión con la caja bloqueada dentro de la transacción de cierre. Un arqueo vigente puede registrar una diferencia real.

El libro del POS se amplía con cada operación. Las anulaciones añaden contrasientos. La revisión depende de esta regla y no detecta ediciones directas de importes en SQL Developer. En cajas cerradas, `revisionLibro` vale `null` y se muestran los saldos históricos.

#### Fase 21 · Conciliar un efectivo esperado negativo

Si la caja empieza en S/ 0, se cobra una venta en efectivo por S/ 100 y se retiran esos S/ 100, anular la venta deja el efectivo esperado en −S/ 100. El sistema conserva la reversión completa. Contar S/ 0 no resuelve ese saldo.

1. Si otra terminal modificó el libro durante el conteo, la API devuelve primero `409 LIBRO_MODIFICADO`. Descarta el conteo y consulta el saldo actualizado.
2. Con la revisión vigente y los pedidos resueltos, la API comprueba el efectivo esperado con la caja bloqueada en Oracle. Si es negativo, devuelve `409 EFECTIVO_ESPERADO_NEGATIVO`. La caja queda abierta y el intento no registra cierre, evento de cierre ni clave de idempotencia confirmada.
3. En **Caja**, revisa los retiros y las anulaciones. Registra únicamente movimientos reales con su motivo. Por ejemplo, si se devuelve el dinero retirado, registra el ingreso por el importe efectivamente devuelto. Si el origen de la diferencia sigue sin aclararse, solicita la revisión del responsable de caja.
4. Pulsa **Actualizar libro** si otra terminal registró la conciliación. Mientras el saldo siga negativo, **Cerrar caja** permanece bloqueado. Cuando sea cero o positivo, inicia un nuevo arqueo, cuenta el efectivo y confirma. Se admiten diferencias reales entre contado y esperado, incluidos faltantes.

**Despliegue desde Fase 20.** Actualiza primero la API y después Angular. Se conservan las rutas, los campos de solicitud y respuesta y el esquema Oracle. Los cierres históricos se mantienen intactos.

#### Si se corta la conexión al registrar un ingreso o egreso

Conserva la pestaña. Pulsa **Verificar movimiento** o recarga Caja. La consulta usa la clave original y lee la respuesta guardada en Oracle.

| Resultado | Acción del cajero |
|---|---|
| `registrado: true` | Comprueba el número de asiento y la caja que muestra **Movimiento recuperado**. El registro sigue disponible después del cierre. |
| `registrado: false` y caja original abierta | Revisa el tipo, importe y motivo. **Reintentar el mismo movimiento** conserva la caja, los datos y la clave originales. El envío requiere confirmación manual. Si el egreso supera el saldo actual, revisa el libro y vuelve a consultar antes de reenviar. |
| Sin respuesta o `503` | Vuelve a consultar cuando regrese la conexión. El reenvío permanece bloqueado. |
| Caja original cerrada, borrador ilegible o clave en conflicto | Revisa el libro original antes de descartar el intento local. El sistema impide trasladarlo a otra caja. |

Las cuentas con rol `ADMIN` o `CAJERO` conservan sus permisos de lectura del libro. La recuperación por clave corresponde exclusivamente a la cuenta del registro. Otra cuenta autorizada para Caja recibe `409` sin los datos de la operación. Los reintentos de apertura y cierre también están vinculados a su autor. La recuperación en el navegador cubre ingresos y egresos manuales. Caja y Ventas guardan borradores separados por cuenta y pestaña, con el mismo mecanismo de cifrado descrito a continuación.

**Actualización desde Fase 11.** Despliega la SPA y la API juntas. Actualiza las integraciones que envían cierres. Una revisión ausente, negativa o fraccionaria produce `400`. Resuelve los intentos de caja pendientes antes del despliegue. Las claves de caja anteriores carecen de una vinculación verificable con la cuenta y su reutilización devuelve `409`. El historial sigue disponible. Se reutilizan `MOV_CAJA` y `SOLICITUD_POS` sin migraciones.

#### Si se corta la conexión al registrar una venta

Conserva la pestaña y evita volver a cobrar al cliente. Pulsa **Verificar venta** o recarga el POS. Angular consulta la clave en Oracle antes de ofrecer cualquier reenvío.

| Resultado de la consulta | Qué hacer |
|---|---|
| `200` con `registrada: true` | **Registro recuperado** muestra el ticket o pedido original. Pulsa **Finalizar**. Consulta el estado actual en Ventas si hubo cambios posteriores. |
| `200` con `registrada: false` y `venta: null` | Aún no hay un registro confirmado. Revisa el importe y pulsa **Reintentar la misma venta**. El POS envía el mismo cuerpo con la misma clave. Si el primer intento se confirma mientras tanto, Oracle conserva un único registro. |
| Sin conexión o `503` | El resultado sigue pendiente. Restablece la conexión y vuelve a consultar. El POS mantiene bloqueado el reenvío. |
| `409 CLAVE_REUTILIZADA` o borrador ilegible | Pide al responsable que compruebe las ventas y los movimientos de la caja. Pulsa **Ya revisé la caja** después de la comprobación. Esto descarta el intento local y conserva el historial de Oracle. |

**Acceso.** Solo la cuenta que registró la operación puede recuperar su respuesta por clave. Otra cuenta con permiso para esa operación recibe `409` sin el comprobante, aunque comparta el rol. La misma protección se aplica a los reintentos de cobro, cambio de estado y anulación de `/ventas/{id}`. Los permisos para consultar Ventas por ID siguen vigentes. Cocina carece de acceso a la confirmación y el mesero solo puede recuperar pedidos propios de cobro al entregar.

**Pestaña y sesión.** Usa HTTPS o `localhost`. El POS conserva un intento por cuenta y pestaña en `sessionStorage`. Guarda la clave de reintento y cifra el borrador con AES-GCM mediante Web Crypto. La llave se deriva del token de la sesión. Al volver a iniciar sesión con la misma cuenta se puede recuperar un registro ya confirmado. Si el intento nunca llegó al servidor, la sesión nueva no puede descifrarlo y se requiere revisión de caja. Cerrar la pestaña o borrar sus datos puede eliminar la clave local. En ese caso, revisa Ventas antes de registrar otro ticket. El cifrado local tampoco protege frente a scripts maliciosos que controlen la sesión.

**Actualización desde Fase 10.** Se reutiliza `SOLICITUD_POS` sin cambios de esquema. Resuelve los intentos pendientes antes de actualizar la API y la SPA. Las claves de ventas antiguas carecen de una vinculación verificable con el ID de cuenta y devuelven `409` al intentar recuperarlas. Los pedidos y tickets anteriores siguen disponibles en Ventas.

#### Si se corta la conexión al cobrar un pedido entregado

El alta del pedido y el cobro al entregar tienen **claves distintas**. El pedido puede figurar como entregado mientras su cobro sigue pendiente. Conserva la pestaña y pulsa **Verificar cobro** o recarga **Ventas**. Evita solicitar otro pago al cliente.

| Resultado en Oracle | Acción en Ventas |
|---|---|
| Cobro registrado | Se muestra el comprobante original con los importes recibidos y aplicados, las indicaciones y el vuelto. Pulsa **Finalizar** y revisa el estado actual en Ventas si hubo una anulación posterior. |
| Cobro ausente y pedido aún pendiente de pago | Comprueba el número de pedido, la caja y los importes. **Reintentar el mismo cobro** vuelve a consultar el estado y, si procede, reenvía los mismos pagos al mismo pedido con la clave original. |
| Sin conexión o consulta fallida | Conserva el intento. Vuelve a verificar cuando se recupere la conexión. |
| Otra terminal ya cobró o anuló el pedido, cambió la caja o se perdió la sesión original antes de enviar el pago | El reenvío queda bloqueado. Comprueba los movimientos y el pedido con el responsable antes de pulsar **Ya revisé la caja**. |

El navegador conserva un borrador cifrado por cuenta y pestaña, separado del registro inicial del POS. Antes de reenviarlo exige la misma caja abierta, el pedido entregado y pendiente de cobro, la misma moneda y el mismo total. Un ticket de total cero conserva la lista vacía de pagos. No hay reenvíos automáticos.

La consulta `GET /api/v1/ventas/cobros/confirmacion` requiere `Idempotency-Key` y rol `ADMIN` o `CAJERO`. Devuelve `registrada` y `venta`. Una clave de otra cuenta u operación devuelve `409 CLAVE_REUTILIZADA` sin datos del ticket. Una consulta sin registro confirmado devuelve `registrada: false` y `venta: null`. La respuesta original queda disponible aunque la caja ya se haya cerrado.

**Actualización desde Fase 16.** Despliega primero la API y después la SPA. Se conserva el esquema de Oracle. Los cobros anteriores guardaban la cuenta dentro de la huella de la solicitud. Se sigue aceptando un reenvío idéntico del mismo operador con el mismo pedido y clave. Para esos cobros, la consulta nueva por clave devuelve `409` porque sin el cuerpo original no puede comprobar la cuenta. Usa Ventas para consultar el pedido.

La [colección HTTP de Fase 17](backend/http/fase-17.http) registra un pedido de 18, aplica 10 a tarjeta y 8 a efectivo, comprueba el vuelto de 4 y verifica que un reenvío idéntico conserve el ticket. El cierre esperado es 108 con diferencia cero.

#### Cómo se valida un cobro

| Dato | Valor válido | Valor rechazado |
|---|---|---|
| Importes, descuentos y tasas, hasta 2 decimales | `12.34` | `12.345` |
| Cantidades, recetas y stock, hasta 3 decimales | `0.125` | `0.1251` |
| Identificadores y puntos, números enteros en JSON | `3` | `3.5` |

La [directiva de Angular](frontend/src/app/shared/decimales.ts) bloquea el envío y muestra qué campo corregir. La API revisa cada petición antes de abrir la transacción. Un campo duplicado, dos objetos JSON consecutivos o un decimal en un campo entero producen `400 JSON_INVALIDO`. Un importe con demasiados decimales produce `400 VALIDACION`.

La [prueba de venta en Oracle](backend/src/test/java/com/jamesrios/crm/PosOracleTest.java) comprueba la diferencia entre validar y redondear. Se venden `0.125` unidades a `11.00` cada una. El resultado `1.375` se redondea a `1.38`. Si se reciben `1.40`, el vuelto es `0.02`. Repetir la solicitud con la misma clave devuelve el mismo ticket y conserva un único descuento de stock.

Al desactivar el programa de puntos en la pantalla de configuración, se conservan las equivalencias guardadas. Los cambios pendientes en los campos ocultos se descartan al guardar.

**Arqueo y anulación.** Un ticket de 118 con tasa del 18 % tiene base 100 e impuesto 18. Si se aplican 80 a tarjeta y se reciben 50 en efectivo, el cajón aumenta 38 y el vuelto es 12. La anulación de esa venta revierte 80 en tarjeta y 38 en efectivo. La reposición usa las cantidades efectivamente descontadas. La reversión también corrige puntos, número de compras, gasto y última compra vigente. Si el cliente ya gastó los puntos, puede quedar con saldo negativo.

**Oracle.** Los comandos usan la transacción de Spring Data JPA. Las consultas SQL y las copias de cabecera/detalle usan la misma conexión transaccional. Se bloquea la fila del negocio para ordenar escrituras de su caja y sus reintentos. Las recetas y los productos se bloquean en orden de ID. La tabla `MESA` empieza vacía. Registra cada mesa real en SQL Developer con su `NOMBRE` y `ACTIVO=1`, y confirma los cambios antes de habilitarla en el POS.

El ejemplo HTTP recorre apertura, movimiento manual, venta mixta, pedido diferido, devolución y cierre en un esquema de pruebas. [Colección de Fase 3](backend/http/fase-3.http)

### Consultas empresariales

Las fechas usan el calendario de la zona del negocio. En ventas y reportes, `desde` incluye el día indicado y `hasta` lo excluye. Para consultar junio completo usa `desde=2026-06-01&hasta=2026-07-01`. El filtro toma la fecha de cobro, o la apertura del pedido si sigue sin comprobante. Los reportes agregan la selección completa. El listado de ventas se entrega por páginas.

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

Para una instalación de pruebas nueva, la opción [`crear --demo`](operaciones/secretos/README.md) guarda las cuatro contraseñas aleatorias y sus hashes BCrypt en `.privado/credenciales.kdbx`. Abre ese archivo local con KeePassXC. En SQL Developer introduce solo cada campo `BCrypt`. GitHub recibe el código de la herramienta y las instrucciones. La bóveda se queda en tu equipo.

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

## Producción y operación

1. Prepara Oracle en la PDB indicada y aplica los scripts anteriores. Desde SQL Developer, comprueba que los 25 triggers de auditoría estén válidos con `SELECT STATUS, COUNT(*) FROM USER_OBJECTS WHERE OBJECT_TYPE='TRIGGER' AND SUBSTR(OBJECT_NAME,1,3)='AU_' GROUP BY STATUS`.
2. Inicia Redis. Para desarrollo en la misma máquina puedes ejecutar `redis-server --bind 127.0.0.1 --port 6379` y verificar `redis-cli ping` (`PONG`). En producción usa un servicio Redis privado y entrega al backend la dirección y las credenciales de ese servicio.
3. Desde `backend/`, construye el JAR con `mvn clean verify`. Con las variables de Oracle, Redis y JWT disponibles, ejecuta `SPRING_PROFILES_ACTIVE=prod java -jar target/crm-0.1.0.jar`.
4. Desde `frontend/`, ejecuta `npm ci` y `npm run build -- --configuration production`. Publica el contenido de `dist/crm/browser/` detrás de HTTPS. Sirve los archivos existentes directamente, reenvía `/api/` al backend y entrega `index.html` para rutas de navegación como `/clientes`. Los archivos con hash admiten caché larga. El navegador debe revalidar `index.html` en cada despliegue.
5. Inicia sesión como administrador y comprueba `GET /api/v1/health` con el token. Abre un reporte desde la SPA. Un administrador puede consultar `GET /actuator/metrics/http.server.requests` y `GET /actuator/metrics/crm.cache.consultas` directamente en el backend con su token JWT. La segunda métrica aparece tras la primera consulta cacheable.

### Paginación y caché

`GET /api/v1/ventas`, `/api/v1/clientes` y `/api/v1/productos` aceptan `pagina` desde 0 y `tamano` de 1 a 100 (20 por defecto). Devuelven `items`, `pagina`, `tamano`, `total` y `paginas`. Una página más allá del último registro conserva los totales y devuelve una colección vacía. Oracle aplica los filtros antes de paginar. Cada venta incluye todos sus detalles y medios de pago. Clientes admite `texto`, `segmento`, `corte` y `alerta`. En productos se combinan `texto` y `soloBajo=true`. [Colección HTTP de Fase 7](backend/http/fase-7.http)

Las rutas Angular descargan cada pantalla al navegar. La SPA reutiliza las lecturas de configuración y del catálogo activo por hasta 30 segundos. Las escrituras invalidan ambas lecturas y avisan a las otras pestañas del mismo origen. Los permisos se verifican en el backend.

Redis conserva la configuración, el catálogo operativo y el resumen comercial por filtro durante 60 segundos. Cada lectura usa una revisión confirmada en Oracle. Las escrituras en las tablas de negocio cambian esa revisión en la misma transacción, incluidas las de SQL Developer. Un rollback conserva la revisión anterior. Si Redis no responde, la consulta lee Oracle y registra la degradación en el log y en la métrica de caché.

### Auditoría y conciliación

Las tablas de negocio conservan `CREADO_POR`, `FECHA_CREACION`, `ACTUALIZADO_POR` y `FECHA_ACTUALIZACION`, con horas UTC. Las operaciones de la API toman el usuario autenticado. Las escrituras directas usan el usuario de Oracle. La migración recupera las fechas documentadas de apertura, cobro, movimiento, cierre y anulación cuando corresponden. Los datos históricos sin evidencia conservan `NULL`.

`BITACORA_EVENTO` conserva el motivo de cada anulación y los tres importes de cada cierre posterior a la migración. Los eventos se confirman junto con la operación. Para cotejarlos con la respuesta HTTP, busca su `TRAZA` en los logs de la API.

```sql
SELECT EVENTO, REGISTRO_ID, ACTOR, FECHA, TRAZA, MOTIVO, ESPERADO, CONTADO, DIFERENCIA
FROM BITACORA_EVENTO
ORDER BY FECHA DESC, ID DESC;
```

### Prueba E2E del despliegue

Usa una instalación de pruebas dedicada con caja cerrada, moneda PEN y una cuenta ADMIN. El recorrido crea una categoría, un producto, un cliente y un ticket que quedan como evidencia. Ejecuta la suite backend antes del E2E. Sus esquemas y cuentas deben ser exclusivos de pruebas.

```sh
# Desde backend/, con Oracle y Redis accesibles
CRM_TEST_ORACLE=true CRM_TEST_REDIS=true mvn clean verify
# Desde frontend/, en un entorno virtual de Python
python -m pip install -r e2e/requirements.txt
python -m playwright install chromium
python -m unittest discover -s e2e -v
```

Para el E2E, proporciona `CRM_E2E_URL` (origen de la SPA), `CRM_E2E_USUARIO` y `CRM_E2E_CLAVE`. Si Chromium ya está instalado, `CRM_E2E_CHROMIUM` acepta la ruta de su ejecutable. El test de directorio filtra 21 clientes de prueba, cambia de página y da de baja sus registros al terminar. El test de ventas inicia sesión, abre con 100, registra al cliente y verifica que el POS reutilice el catálogo y lo actualice al editar un producto. Cobra 118 con tarjeta y efectivo, comprueba el vuelto de 12, consulta el perfil 360° y los reportes y cierra con 138 y diferencia cero.

Las [pruebas de recuperación del POS](frontend/e2e/test_recuperacion_venta.py) usan una caja y un producto independientes por caso. Chromium corta la red antes de enviar la venta o después de recibir la confirmación del servidor. En ambos recorridos se verifica un único movimiento de 18, efectivo esperado de 118 y stock de 4 sobre 5 unidades iniciales. Un tercer caso cambia de sesión antes del reintento y verifica que la caja siga en 100 y el stock en 5. Cada prueba cierra su caja al terminar.

Las [pruebas de cobro al entregar](frontend/e2e/test_cobro_pedido.py) incluyen el cobro mixto con pérdida de respuesta, el reintento manual tras un corte antes del envío, el cobro desde otra terminal, el ticket de total cero y el cambio de sesión. Verifican las claves enviadas, los movimientos de caja, las reservas y el stock final.

Las [pruebas de Caja](frontend/e2e/test_caja.py) cortan la comunicación antes y después del registro, verifican el cambio de turno y simulan cierres antes del reintento. También comprueban que los asientos anteriores al conteo se incorporen al saldo inicial del arqueo y que un nuevo asiento durante el conteo obligue a repetirlo.

Las [pruebas de inventario](frontend/e2e/test_inventario.py) mantienen abierta una ficha durante una venta, validan la cantidad disponible con pedidos reservados y simulan la pérdida de conexión antes y después de guardar un ajuste.

En el POS se verifican el bloqueo de agotados, la reposición, el consumo compartido entre productos y combos y las fracciones de receta. Ante una salida externa se comprueba que el navegador detiene ambas modalidades antes de enviar la venta y acepta el ticket corregido una sola vez. También se simulan un corte al consultar existencias y un conflicto durante el cobro. El catálogo y el ticket se comprueban en pantallas de 320 a 1440 píxeles.

La clase `CambiosDuranteCobro` de las pruebas de inventario modifica el precio, la receta, la tasa de impuesto o una indicación desde otra sesión mientras el cajero tiene abierto el cobro. Comprueba el rechazo, el saldo de caja, las existencias y el registro posterior del ticket revisado. También da de baja un modificador de un combo antes de registrar el pedido. La prueba de [recuperación de venta](frontend/e2e/test_recuperacion_venta.py) verifica que, tras perder la respuesta y cambiar el catálogo, se recuperen la nota y la indicación originales sin repetir el cobro.

## Respaldo y recuperación de Oracle

La Fase 8 permite restaurar el CRM en un esquema limpio y contrastar tickets, caja, stock, puntos y auditoría con el respaldo. [Procedimiento de recuperación](operaciones/recuperacion/README.md)

## Organización

| Ruta | Contenido |
|---|---|
| `database/oracle/` | DDL inicial, semilla y migraciones de catálogo, caja, ventas y reglas de segmentación |
| `backend/` | API REST por capas, perfiles, colección HTTP y pruebas JUnit/MockMvc |
| `frontend/` | SPA Angular. `core/` contiene los contratos y servicios, `shared/` los controles comunes, `layout/` la navegación y `features/` las pantallas, bajo `src/app/`. |
| `operaciones/recuperacion/` | Respaldo de Oracle, restauración y conciliación de consultas REST |
| `operaciones/secretos/` | Creación y verificación de la bóveda local, arranque del backend y pruebas de protección de Git |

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
