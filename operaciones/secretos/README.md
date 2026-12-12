# Credenciales privadas del CRM

En un repositorio público, cualquier persona puede leer los archivos publicados. La bóveda vive en **`.privado/credenciales.kdbx` dentro de tu copia local**. Git ignora esa carpeta. Para ver los valores, abre el archivo con [KeePassXC](https://keepassxc.org/) y tu frase maestra. El CRM y GitHub carecen de una copia de esa frase.

## Preparar el equipo

Usa Python 3.12, KeePassXC y un disco local con enlaces físicos, por ejemplo NTFS o ext4. En Windows restringe el acceso a tu usuario desde las propiedades de seguridad de la carpeta. En sistemas POSIX, la herramienta exige propietario actual, directorio con permisos 700 y archivo con 600. Si un editor modifica esos permisos, corrígelos con `chmod 700 .privado` y `chmod 600 .privado/credenciales.kdbx`.

Desde la raíz del repositorio, crea y activa un entorno virtual.

```sh
python -m venv .venv
# Linux o macOS
. .venv/bin/activate
# En PowerShell usa .\.venv\Scripts\Activate.ps1
python -m pip install -r operaciones/secretos/requirements.txt
```

## Crear y consultar las claves

Elige **un solo comando** según el entorno. El programa pide dos veces una frase maestra única de al menos 16 caracteres, con entrada oculta en la terminal. Conserva la frase separada de la bóveda. La herramienta rechaza la entrada redirigida y nunca reemplaza una bóveda existente.

| Situación | Comando desde la raíz |
|---|---|
| Instalación existente, conservar la clave de firma vigente | `python operaciones/secretos/boveda.py crear` |
| Instalación nueva sin usuarios de demostración | `python operaciones/secretos/boveda.py crear --generar-jwt` |
| Esquema nuevo y exclusivo de pruebas | `python operaciones/secretos/boveda.py crear --generar-jwt --demo` |

1. En KeePassXC abre `.privado/credenciales.kdbx`. En Linux puedes mostrar archivos ocultos con **Ctrl+H**. El archivo se crea en formato KDBX 4 con AES-256 y Argon2.
2. Dentro de **Backend**, edita el campo **Contraseña** de cada entrada, incluso para la URL y el usuario. Completa `ORACLE_URL` con `jdbc:oracle:thin:@//HOST:PUERTO/SERVICIO_PDB`, `ORACLE_USER` y `ORACLE_PASSWORD`. La URL debe ir sin credenciales. Conserva los títulos de las entradas.
3. Si elegiste `crear` sin generación, guarda en `JWT_SECRET_BASE64` la misma clave de las demás instancias. La generación opcional usa 32 bytes aleatorios. Base64 es una codificación. El cifrado lo aporta la bóveda. Cambiar la firma invalida los tokens anteriores.
4. Para Redis, completa los valores que correspondan de `REDIS_HOST`, `REDIS_PORT`, `REDIS_TLS`, `REDIS_USER` y `REDIS_PASSWORD`. Indica el host si usas contraseña. Al dejar todas las entradas vacías, Spring usa Redis local en el puerto 6379. En producción, configura un servicio privado con autenticación y TLS.
5. Guarda y bloquea la bóveda. Compila el backend siguiendo el [README principal](../../README.md). Verifica los campos y, después, inicia el JAR desde la raíz.

```sh
python operaciones/secretos/boveda.py verificar
python operaciones/secretos/boveda.py backend
```

`verificar` comprueba que puede descifrar el archivo y valida los campos sin conectarse. `backend` necesita Java 21 en PATH. La herramienta solo lee para el lanzamiento las entradas autorizadas de **Backend**. Sustituye las variables de Oracle, Redis y firma de la sesión por los valores de la bóveda. Se conservan ajustes como `SPRING_PROFILES_ACTIVE` y `SERVER_PORT`. Para usar el perfil de producción define `SPRING_PROFILES_ACTIVE` como `prod` antes del arranque.

El proceso Java recibe las credenciales en su entorno. Ejecuta únicamente un JAR de confianza bajo tu usuario. Evita volcados de procesos, registros de depuración de credenciales y capturas de pantalla con la bóveda abierta. Para un servicio desatendido usa el gestor de secretos del servidor y el arranque directo del JAR.

### Cuentas de prueba en SQL Developer

Con `--demo`, el grupo **Solo pruebas** contiene cuatro contraseñas independientes y un atributo protegido `BCrypt` de coste 12 por entrada. La generación local no modifica Oracle.

1. Ejecuta [03_security_seed.sql](../../database/oracle/03_security_seed.sql) con **F5** después de instalar el esquema de seguridad. En cada aviso introduce únicamente el atributo **BCrypt** de la cuenta solicitada.
2. Para iniciar sesión en Angular usa el nombre de la cuenta y su campo **Contraseña**. El backend recibe únicamente los datos del inicio de sesión. Los valores del grupo de pruebas no se exportan al arrancar Java.
3. La semilla conserva las cuentas existentes. Una bóveda nueva no recupera ni cambia contraseñas anteriores. Los hashes BCrypt de Oracle permiten verificar contraseñas, sin posibilidad de descifrarlas.

## Evitar publicaciones accidentales

Instala [Gitleaks](https://github.com/gitleaks/gitleaks/releases) en PATH. La verificación se probó con la versión 8.30.1. Usa Git 2.36 o superior. Activa el control en cada clon de confianza. Si ya usas otros hooks, integra el script en tu configuración actual.

```sh
git config --local core.hooksPath .githooks
git check-ignore -v .privado/credenciales.kdbx
git ls-files -- .privado/
python -m unittest discover -s operaciones/secretos -v
gitleaks git --log-opts=--all --redact=100 --no-banner .
```

`git ls-files` debe quedar vacío para esa carpeta. Antes de cada commit, el hook bloquea rutas privadas incluso si se prepararon a la fuerza y revisa el contenido del índice con Gitleaks. Si falta el ejecutable, el commit se detiene. Las pruebas usan una bóveda temporal y un repositorio independiente.

Estos controles son locales. Se pueden omitir y un detector automático puede pasar por alto secretos. Evita subir archivos desde la web, enviar ZIP de la copia de trabajo, sincronizar la carpeta con terceros o incluirla en herramientas que recopilan código. Para entregar código usa `git archive` sobre una revisión verificada.

Guarda una copia cifrada del KDBX en un medio privado separado. Si pierdes la frase maestra necesitarás restablecer las credenciales en sus servicios. Si un secreto llega a publicarse, revócalo o rótalo de inmediato, actualiza los servicios y revisa el historial y los artefactos compartidos. Borrar el archivo del último commit deja copias anteriores.
