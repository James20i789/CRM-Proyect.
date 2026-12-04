# CRM + Gestión de Ventas

Sistema modular para cafeterías, pollerías, restaurantes y pequeños comercios. Una configuración en Oracle define el rubro, la moneda, el impuesto, el prefijo del ticket y las funciones disponibles. El proyecto avanza por fases verificables.

| Etapa | Alcance | Estado del código |
|---|---|---|
| F1 · U1.S1 | Conexión a Oracle, salud, configuración del negocio, DTOs y OpenAPI | Disponible |
| F2 · U1.S2–S3 | CRUD de categorías, clientes, productos, combos con receta y modificadores | Disponible |
| F3 · U1.S4 | Caja, POS, cocina, reservas, cobros mixtos, puntos, métricas CRM y anulación atómica | Disponible |
| F4 · U1.S5–S6 | Perfil 360°, segmentación, reportes y CORS | Planificado |
| F5–F6 · U2 | SPA Angular 21 LTS con CSS por componente, JWT, BCrypt y permisos por rol | Planificado |
| F7 · U3 | Paginación Oracle, Redis, auditoría, pruebas E2E y despliegue | Planificado |

El POS admite cobro inmediato o al entregar, con precios que incluyen impuesto. Una anulación requiere la caja original abierta. La reversión íntegra de los puntos puede dejar saldo negativo y el próximo canje exige saldo suficiente.

## Ejecutar el backend

Se requiere JDK 21, Maven 3.9 y una instancia Oracle 19c, 21c XE o 23ai Free. El esquema de aplicación requiere `CREATE SESSION`, `CREATE TABLE`, `CREATE SEQUENCE` para las columnas de identidad y cuota en su tablespace. El backend usa Spring Boot 3.5.16, Spring Web MVC, Hibernate/JPA, Bean Validation, Oracle JDBC 21.24.0.0 y SpringDoc 2.10.1. La rama Spring Boot 3.5 terminó su soporte abierto con la versión seleccionada. [Anuncio de Spring](https://spring.io/blog/2026/06/25/spring-boot-3-5-16-available-now/)

1. En Oracle SQL Developer, conecta al **esquema de la aplicación en la PDB** y ejecuta con **F5** `database/oracle/01_schema.sql` una vez en un esquema nuevo. Oracle confirma cada DDL. Si falla una sentencia, revisa el error y el estado de los objetos antes de continuar.
2. Ejecuta con **F5** `database/oracle/02_seed.sql`. La semilla de ejemplo crea un comercio con moneda PEN, tasa cero, zona America/Lima y funciones desactivadas. Reejecutarla conserva la configuración vigente.
3. Ejecuta con **F5** `database/oracle/fase-2/01_catalogo_crm.sql` una vez. Omite este paso si ya aplicaste la Fase 2.
4. Ejecuta con **F5** `database/oracle/fase-3/01_caja_ventas.sql` una vez. Para actualizar una instalación de Fase 2 basta con este script.
5. Proporciona las variables del siguiente cuadro al proceso del backend. La contraseña puede inyectarse desde el gestor de secretos del entorno.
6. Desde `backend/`, ejecuta `mvn clean verify` y luego `java -jar target/crm-0.1.0.jar`. El puerto predeterminado es 8080.

| Variable | Uso |
|---|---|
| `ORACLE_URL` | URL JDBC Thin de tu servicio con formato `jdbc:oracle:thin:@//HOST:PUERTO/SERVICIO_PDB` |
| `ORACLE_USER` | Usuario propietario del esquema preparado |
| `ORACLE_PASSWORD` | Contraseña del usuario, inyectada en ejecución |
| `SPRING_PROFILES_ACTIVE` | `dev` por defecto. Permite iniciar la API con la instancia apagada y consultar su disponibilidad. `prod` exige la conexión y valida el esquema al arrancar. |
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

Las colecciones de ejemplos están en [fase-1.http](backend/http/fase-1.http) y [fase-2.http](backend/http/fase-2.http). Cada petición recibe un `X-Trace-Id`. El JSON de error incluye `codigo`, `mensaje`, `campos`, `ruta`, `fecha` y el mismo `traceId`. La consola emite logs JSON ECS. En `dev`, las entradas de servicio y repositorio permiten seguir la operación con ese identificador. Las trazas de capa registran el método y omiten los valores del DTO. La autenticación corresponde a F6.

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

## Pruebas reproducibles

Desde `backend/`, ejecuta `mvn clean verify` para comprobar Swagger, OpenAPI, parámetros inválidos y respuestas de la API con Oracle indisponible.

Para el gate completo, usa un esquema de pruebas, aplica los cuatro scripts en el orden anterior y establece `ORACLE_URL`, `ORACLE_USER` y `ORACLE_PASSWORD`. Ejecuta `CRM_TEST_ORACLE=true mvn clean verify`. El perfil `prod` valida los mapeos contra Oracle. `MaestrosOracleTest` usa peticiones independientes para comprobar los cinco CRUD, CLOB, unicidad, referencias, bajas, sustitución y rollback de recetas, y concurrencia. Retira sus propias filas al terminar. `PosOracleTest` necesita una caja inicialmente cerrada y un esquema de pruebas dedicado. Verifica el estado persistido tras commit o rollback, las reposiciones, el libro de caja, la fidelización y los reintentos concurrentes.

## Organización

| Ruta | Contenido |
|---|---|
| `database/oracle/` | DDL inicial, semilla y migraciones incrementales de catálogo, caja y ventas |
| `backend/` | API REST por capas, perfiles, colección HTTP y pruebas JUnit/MockMvc |
| `frontend/` | Directorio reservado para la SPA de U2 |

## Autor

<table>
  <tr>
    <td align="center" valign="middle" width="120">
      <a href="https://github.com/James20i789"><img src="https://avatars.githubusercontent.com/u/197356014?v=4" width="92" height="92" alt="Avatar de James Rios"></a>
    </td>
    <td valign="middle">
      <strong><code>@author JamesRios</code></strong><br>
      Programador en desarrollo y autor de este proyecto <strong>CRM - Full Stack</strong>.
      <br><br>
      <a href="https://github.com/James20i789">@James20i789</a> · <a href="https://www.instagram.com/jamechouu.rs__/">Instagram</a> · <a href="https://web.facebook.com/james.alfredo.3979489/">Facebook</a>
    </td>
  </tr>
</table>

<sub>© 2026 James Rios</sub>
