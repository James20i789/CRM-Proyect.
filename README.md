# CRM + Gestión de Ventas

Sistema modular para cafeterías, pollerías, restaurantes y pequeños comercios. Una configuración en Oracle define el rubro, la moneda, el impuesto, el prefijo del ticket y las funciones disponibles. El proyecto avanza por fases verificables.

| Etapa | Alcance | Estado del código |
|---|---|---|
| F1 · U1.S1 | Conexión a Oracle, salud, configuración del negocio, DTOs y OpenAPI | Disponible |
| F2–F4 · U1 | Catálogo, CRM, caja, POS transaccional, pagos mixtos, stock, puntos, perfil 360° y reportes | Planificado |
| F5–F6 · U2 | SPA Angular 21 LTS con CSS por componente, JWT, BCrypt y permisos por rol | Planificado |
| F7 · U3 | Paginación Oracle, Redis, auditoría, pruebas E2E y despliegue | Planificado |

El diseño del POS admite cobro inmediato o al entregar, con precios que incluyen impuesto. Una anulación requerirá la caja original abierta. La reversión íntegra de los puntos podrá dejar saldo negativo y el próximo canje exigirá saldo suficiente.

## Ejecutar la Fase 1

Se requiere JDK 21, Maven 3.9 y una instancia Oracle 19c, 21c XE o 23ai Free. El esquema de aplicación requiere `CREATE SESSION`, `CREATE TABLE`, `CREATE SEQUENCE` para las columnas de identidad y cuota en su tablespace. El backend usa Spring Boot 3.5.16, Spring Web MVC, Hibernate/JPA, Bean Validation, Oracle JDBC 21.24.0.0 y SpringDoc 2.10.1. La rama Spring Boot 3.5 terminó su soporte abierto con la versión seleccionada. [Anuncio de Spring](https://spring.io/blog/2026/06/25/spring-boot-3-5-16-available-now/)

1. En Oracle SQL Developer, conecta al **esquema de la aplicación en la PDB** y ejecuta con **F5** `database/oracle/01_schema.sql` una vez en un esquema nuevo. Oracle confirma cada DDL. Si falla una sentencia, revisa el error y el estado de los objetos antes de continuar.
2. Ejecuta con **F5** `database/oracle/02_seed.sql`. La semilla de ejemplo crea un comercio con moneda PEN, tasa cero, zona America/Lima y funciones desactivadas. Reejecutarla conserva la configuración vigente.
3. Proporciona las variables del siguiente cuadro al proceso del backend. La contraseña puede inyectarse desde el gestor de secretos del entorno.
4. Desde `backend/`, ejecuta `mvn clean verify` y luego `java -jar target/crm-0.1.0.jar`. El puerto predeterminado es 8080.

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

La colección `backend/http/fase-1.http` contiene un ejemplo de cada operación. Los errores de la API incluyen `codigo`, `mensaje`, `campos`, `ruta`, `fecha` y `traceId`. El mismo identificador aparece en `X-Trace-Id` y en el log de la petición fallida. La Fase 1 está destinada a un entorno interno de desarrollo. La autenticación se incorpora en F6.

## Pruebas reproducibles

Desde `backend/`, `mvn clean verify` comprueba la validación HTTP, Swagger, OpenAPI y las respuestas ante una conexión Oracle inaccesible. La clase `ConfiguracionOracleTest` solo se activa cuando se indica expresamente un esquema de pruebas.

Para validar el flujo conectado, configura las tres variables Oracle, aplica ambos scripts al esquema de pruebas y ejecuta `CRM_TEST_ORACLE=true mvn clean verify`. Esta suite usa el perfil `prod`, valida los mapeos JPA contra el esquema real, comprueba la sonda y prueba lectura y escritura. La actualización de la prueba se revierte al terminar.

## Organización

| Ruta | Contenido |
|---|---|
| `database/oracle/` | DDL y semilla de configuración |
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
