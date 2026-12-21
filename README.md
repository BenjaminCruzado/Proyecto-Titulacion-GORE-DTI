# Proyecto de Titulación GORE DTI

Prototipo funcional de un sistema web para la gestión centralizada de información y solicitudes del Departamento de Tecnologías de la Información del Gobierno Regional de La Araucanía.

Esta guía explica cómo preparar las variables locales, levantar la aplicación con Docker, crear datos ficticios para probar funcionarios e iniciar, cuando corresponda, las integraciones de Google Drive, Groq, Gmail y Google Apps Script. Las claves y credenciales son propias de cada instalación y nunca deben copiarse al repositorio.

## Contenido

- [Requisitos](#requisitos)
- [Preparación inicial](#preparación-inicial)
- [Configurar credenciales e integraciones](#configurar-credenciales-e-integraciones)
- [Levantar la aplicación](#levantar-la-aplicación)
- [Crear datos ficticios de funcionarios](#crear-datos-ficticios-de-funcionarios)
- [Probar las integraciones](#probar-las-integraciones)
- [Desarrollo local sin Docker](#desarrollo-local-sin-docker)
- [Pruebas y evidencias](#pruebas-y-evidencias)
- [Detener, reiniciar y restablecer](#detener-reiniciar-y-restablecer)
- [Solución de problemas](#solución-de-problemas)
- [Estructura y alcance](#estructura-y-alcance)

## Requisitos

- Git.
- Docker Desktop con Docker Compose 2.24 o superior.
- Java 21 y Maven 3.6.3 o superior si se ejecutará el backend directamente en el equipo.
- Node.js compatible con Angular 22 (Node 22.22.3 o superior de la serie 22, o Node 24.15 o superior de la serie 24) y npm 8 o superior si se ejecutará el frontend directamente en el equipo.
- Una clave API de Groq y credenciales OAuth de Google solo para probar esas integraciones. La aplicación puede levantarse sin ellas, pero las funciones externas correspondientes no estarán disponibles.

## Preparación inicial

Clona la rama del prototipo 7 y entra en la carpeta del proyecto. Sustituye la URL por la página del repositorio si usas otro origen:

```powershell
git clone --branch prototipo7 --single-branch https://github.com/BenjaminCruzado/Proyecto-Titulacion-GORE-DTI.git
Set-Location Proyecto-Titulacion-GORE-DTI
```

Crea los archivos locales de configuración a partir de las plantillas:

```powershell
Copy-Item database/.env.example database/.env
Copy-Item database/env-integraciones.example database/.env.google-drive
```

Los archivos `database/.env` y `database/.env.google-drive` contienen datos locales y están excluidos de Git. No los subas ni compartas capturas que muestren sus valores.

### Crear las contraseñas y el secreto local

Abre PowerShell y genera tres valores aleatorios diferentes. Pega cada valor en la variable indicada dentro de `database/.env`:

```powershell
$postgresPassword = [Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
$appPassword = [Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
$janisSecret = [Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
"POSTGRES_SUPERUSER_PASSWORD=$postgresPassword"
"GORE_DTI_APP_PASSWORD=$appPassword"
"JANIS_SHARED_SECRET=$janisSecret"
```

Guarda los tres valores en `database/.env` y conserva una copia segura. El primero protege el usuario administrador de PostgreSQL. El segundo es la contraseña que usa la aplicación para conectarse a la base de datos. El tercero autentica las solicitudes que llegan desde el Google Apps Script existente. No reutilices contraseñas personales ni publiques estos valores.

La plantilla también define `DB_HOST`, `DB_PORT`, `DB_NAME` y `DB_USER`. Para Docker Compose déjalos con los valores de la plantilla. El contenedor del backend usa `postgres` como host internamente, mientras que las herramientas instaladas en el equipo usan `127.0.0.1`.

## Configurar credenciales e integraciones

Edita `database/.env.google-drive` con un editor de texto. La plantilla contiene los nombres de variables, los valores no secretos recomendados y los campos que debes completar con credenciales propias. No compartas ni guardes este archivo en Git.

### Análisis de documentos con Groq

Para habilitar el análisis asistido por IA, crea una clave API en la cuenta de Groq que usarás para las pruebas y define `GROQ_API_KEY` en `database/.env.google-drive`. No escribas la clave en el código fuente ni en el README. El modelo configurado por defecto en este prototipo es `qwen/qwen3.8-27b` y la URL base es `https://api.groq.com/openai/v1`. Puedes conservar esos valores para reproducir la configuración del proyecto. Sin una clave válida, el resto de la aplicación puede iniciar, pero el análisis con IA no funcionará.

### Google Drive

Para probar la integración de Drive, completa `GOOGLE_DRIVE_CLIENT_ID` y `GOOGLE_DRIVE_CLIENT_SECRET` con las credenciales OAuth web autorizadas para la instancia de prueba. En Google Cloud, registra el URI de redirección que utilizarás. Con Docker Compose completo es `http://localhost:8081/api/integraciones/google-drive/callback`. Conserva el valor `GOOGLE_DRIVE_ROOT_FOLDER_ID` de la plantilla si vas a usar la carpeta prevista para el prototipo; para otra carpeta, utiliza un ID accesible por la cuenta OAuth.

Genera una clave de cifrado independiente para los tokens de Drive. Con Java 21 abre JShell:

```powershell
jshell
```

En JShell genera una clave Base64 de 32 bytes y sal:

```java
System.out.println(java.util.Base64.getEncoder().encodeToString(java.security.SecureRandom.getInstanceStrong().generateSeed(32)));
/exit
```

Guarda el resultado como `GOOGLE_DRIVE_TOKEN_ENCRYPTION_KEY` en `database/.env.google-drive`. No regeneres esta clave mientras existan tokens cifrados en la base de datos, ya que dejarían de poder leerse. La guía específica de la integración y del OCR está en [`docs/GOOGLE_DRIVE_LOCAL_SETUP.md`](docs/GOOGLE_DRIVE_LOCAL_SETUP.md).

La configuración de Compose conserva los límites de procesamiento definidos para el prototipo: máximo de 25 MiB por archivo, 100 documentos y 45 segundos por análisis; OCR en español a 250 DPI; hasta 10 documentos por lote; y una tarea de análisis simultánea. Los valores se pueden ajustar en `database/.env` si la implementación los necesita.

### Gmail para Mesa de Soporte

La conexión OAuth de Gmail es independiente de Google Drive. La configuración del prototipo deja `SUPPORT_GMAIL_ENABLED=true`, mientras mantiene apagadas la ingesta automática, las notificaciones y la sincronización de etiquetas. Para probar la autorización, completa `SUPPORT_GMAIL_CLIENT_ID`, `SUPPORT_GMAIL_CLIENT_SECRET`, `SUPPORT_GMAIL_REDIRECT_URI` y `SUPPORT_GMAIL_MAILBOX` en el archivo local. Para esta configuración Docker, el callback es `http://localhost:8080/api/support/gmail/callback`. Registra ese URI en el cliente OAuth correspondiente de Google Cloud y autoriza la misma cuenta indicada en `SUPPORT_GMAIL_MAILBOX`.

Genera otra clave Base64 de 32 bytes con el procedimiento de JShell anterior y guárdala como `SUPPORT_GMAIL_TOKEN_ENCRYPTION_KEY`. Debe ser distinta de la clave de Google Drive. La ingesta automática, las notificaciones y la sincronización de etiquetas permanecen deshabilitadas. Habilita una de ellas solo si preparaste las condiciones descritas en [`docs/GMAIL_SOPORTE_LOCAL_SETUP.md`](docs/GMAIL_SOPORTE_LOCAL_SETUP.md).

El modo Compose activa el perfil local de la aplicación. En ese perfil están habilitadas la creación local de contraseña inicial y la herramienta de reinicio de datos de prueba del Módulo 3; la verificación por correo y el inicio de sesión con Google están desactivados. Son ajustes para pruebas locales, no para publicar el sistema en producción.

## Levantar la aplicación

Desde la raíz del repositorio, construye e inicia PostgreSQL, el backend y el frontend:

```powershell
docker compose --env-file database/.env -f database/compose.yaml up --build -d
```

Espera a que los servicios estén saludables y abre [http://localhost:8081/](http://localhost:8081/). El frontend usa `/api` y Nginx reenvía las solicitudes al backend, que escucha en el puerto 8080. PostgreSQL está disponible desde el equipo en `127.0.0.1:5432`.

Consulta el estado y los registros con:

```powershell
docker compose --env-file database/.env -f database/compose.yaml ps
docker compose --env-file database/.env -f database/compose.yaml logs -f postgres backend frontend
```

### Crear una contraseña de acceso a la aplicación

El sistema no incluye una contraseña de demostración compartida. Después de insertar un funcionario ficticio elegible (ver la siguiente sección), abre la aplicación y selecciona **¿Primer acceso institucional?**. Ingresa el correo institucional ficticio del registro y define una contraseña. Esta opción funciona porque Compose usa el perfil local, que permite crear la primera contraseña sin enviar un correo de verificación.

La cuenta debe pertenecer directamente a la unidad organizacional del DTI, estar activa y no tener contraseña previa. La contraseña se guarda como hash, nunca como texto legible. Para iniciar sesión, usa el correo y la contraseña recién creada.

### Recorrido breve por los módulos

La aplicación contiene cinco módulos: Ficha Unificada del Funcionario, Gestión de Activos TI, Gestión de Contratos y Licitaciones, Solicitudes y Tickets de Soporte, y Onboarding e Inducción DTI. Los registros de funcionarios del script anterior sirven para probar el primer módulo, la autenticación y los permisos de los tres roles. Las demás pantallas dependen de los datos que se creen en sus módulos y de las credenciales externas correspondientes. Usa datos ficticios y evita probar correos reales o documentos institucionales.

## Crear datos ficticios de funcionarios

El script [`database/test-data/01-funcionarios-demo.sql`](database/test-data/01-funcionarios-demo.sql) crea una unidad DTI de prueba con el ID 10 y tres funcionarios completamente ficticios con roles de Jefe DTI, Personal DTI y Practicante. El ID 10 es necesario porque algunas consultas del prototipo identifican con ese ID a la unidad DTI. Los correos usan el dominio reservado `.invalid` y no son direcciones reales.

Ejecuta el script después de que PostgreSQL y las migraciones del backend estén listos. Los comandos siguientes copian el archivo SQL al contenedor y lo ejecutan allí:

```powershell
docker compose --env-file database/.env -f database/compose.yaml cp database/test-data/01-funcionarios-demo.sql postgres:/tmp/01-funcionarios-demo.sql
docker compose --env-file database/.env -f database/compose.yaml exec -T postgres psql -U postgres -d gore_dti -v ON_ERROR_STOP=1 -f /tmp/01-funcionarios-demo.sql
```

El script puede ejecutarse más de una vez. Inserta o actualiza únicamente estos datos de prueba por su correo institucional. No carga registros personales ni fija contraseñas. Para crear las credenciales de acceso, usa la opción de primer acceso descrita arriba.

La base incluye otras tablas y módulos, pero no es necesario poblarlos todos para iniciar y revisar la interfaz. Añade datos ficticios adicionales desde las pantallas del prototipo o mediante scripts de prueba controlados. Evita cargar datos reales de funcionarios o solicitudes.

## Probar las integraciones

Las integraciones externas son opcionales. Completa sus credenciales en el archivo local de variables y reinicia el backend para que tome la configuración.

### Recibir solicitudes desde Google Apps Script

El endpoint receptor está disponible en `POST /api/solicitudes-ficha` y valida el encabezado `X-Janis-Secret` contra `JANIS_SHARED_SECRET` de `database/.env`. Para que un Apps Script externo pueda llamar al backend local, inicia primero la aplicación con Compose y crea un túnel HTTPS temporal hacia el backend:

```powershell
cloudflared tunnel --url http://localhost:8080
```

En la salida aparecerá una dirección `https://…trycloudflare.com`. Mientras el túnel siga abierto, actualiza en la configuración del Apps Script la URL base del backend existente para que apunte a esa dirección, conservando la ruta `/api/solicitudes-ficha`. Configura también el encabezado `X-Janis-Secret` con el mismo valor local de `JANIS_SHARED_SECRET`. No guardes el secreto en el repositorio ni lo pegues en una URL.

La dirección del túnel cambia al crear otro túnel, así que debes actualizar Apps Script cada vez que cambie. Detener el proceso de `cloudflared` deja inaccesible el backend desde Google. Un túnel rápido es temporal y sirve para desarrollo; cualquier persona que conozca la URL podría alcanzar el servicio publicado mientras esté activo. No lo uses para datos reales o un despliegue institucional. Consulta la [guía de Quick Tunnels de Cloudflare](https://developers.cloudflare.com/tunnel/get-started/quick-tunnels/).

### Pruebas automatizadas

Las pruebas de Playwright, Surefire y verificaciones técnicas que forman parte de las evidencias se describen en [`evidencias/verificacion-tecnica/README.md`](evidencias/verificacion-tecnica/README.md). Revisa las instrucciones de cada paquete antes de ejecutarlas, porque algunas pruebas requieren servicios o variables adicionales.

## Desarrollo local sin Docker

Puedes ejecutar Angular y Spring Boot directamente en el equipo, manteniendo PostgreSQL en Docker. Inicia primero solo la base de datos:

```powershell
docker compose --env-file database/.env -f database/compose.yaml up -d postgres
```

El backend debe usar `DB_HOST=127.0.0.1`, `DB_PORT=5432`, `DB_NAME=gore_dti`, `DB_USER=gore_dti_app` y `GORE_DTI_APP_PASSWORD` de `database/.env`. También necesita las variables de integración de `database/.env.google-drive` si se probarán Drive, Groq o Gmail. El perfil `local` permite el primer acceso sin verificación de correo.

Desde PowerShell, carga las variables de conexión a PostgreSQL a partir de Compose, sin imprimir la contraseña, y ejecuta Spring Boot:

```powershell
$composeOutput = docker compose --env-file database/.env -f database/compose.yaml config --format json | Out-String
if ($LASTEXITCODE -ne 0) { throw 'Docker Compose no pudo leer database/.env.' }
$composeConfig = ConvertFrom-Json -InputObject $composeOutput -ErrorAction Stop
$databaseEnvironment = $composeConfig.services.postgres.environment
foreach ($name in @('DB_HOST', 'DB_PORT', 'DB_NAME', 'DB_USER', 'GORE_DTI_APP_PASSWORD')) {
    $variable = $databaseEnvironment.PSObject.Properties[$name]
    if ($null -eq $variable) { throw "Falta la variable requerida: $name" }
    [Environment]::SetEnvironmentVariable($name, [string]$variable.Value, 'Process')
}
$composeConfig = $null
$databaseEnvironment = $null
$variable = $null
mvn -f backend/pom.xml spring-boot:run
```

Configura las variables de Drive, Groq o Gmail en el entorno del proceso de Spring antes de iniciarlo si usarás esas funciones. Para el callback de Drive en desarrollo local el URI es `http://localhost:4200/api/integraciones/google-drive/callback`; para Gmail sigue la configuración local indicada en su guía.

En otra terminal ejecuta Angular:

```powershell
Set-Location frontend
npm ci
npm start
```

Abre [http://localhost:4200/](http://localhost:4200/). El proxy local reenvía `/api` a `http://127.0.0.1:8080`.

## Pruebas y evidencias

- El código fuente está organizado en las carpetas `backend/`, `frontend/` y `database/`.
- Los informes y pasos de verificación están en `evidencias/verificacion-tecnica/`.
- Las evidencias funcionales se organizan en `evidencias/evidencias-rf/` y `evidencias/evidencias-rnf/`.
- La evolución visual de los prototipos se documenta en [`evolucion-prototipos/README.md`](evolucion-prototipos/README.md).

## Detener, reiniciar y restablecer

Para detener y retirar los contenedores sin borrar la base persistente:

```powershell
docker compose --env-file database/.env -f database/compose.yaml down
```

Para iniciar de nuevo sin reconstruir:

```powershell
docker compose --env-file database/.env -f database/compose.yaml up -d
```

No agregues `-v` si deseas conservar datos. El volumen de PostgreSQL se llama `gore_dti_postgres_data`. Los scripts de `database/init/` se ejecutan únicamente al crear un volumen vacío. Cambiar una contraseña en `.env` no modifica automáticamente los roles de una base ya inicializada.

Si necesitas empezar desde cero, ten presente que borrar el volumen elimina toda la información local. Confirma que no necesitas sus datos antes de hacerlo:

```powershell
docker compose --env-file database/.env -f database/compose.yaml down -v
```

Después de borrar el volumen, vuelve a ejecutar el comando de arranque con `--build -d` y carga de nuevo los datos de prueba.

## Solución de problemas

- **Compose informa que falta `JANIS_SHARED_SECRET`:** completa esa variable en `database/.env`.
- **Compose indica que no encuentra `.env.google-drive`:** créalo copiando `database/env-integraciones.example` a `database/.env.google-drive`.
- **El backend no conecta con PostgreSQL:** confirma que los dos contenedores están activos, que la base está saludable y que `GORE_DTI_APP_PASSWORD` coincide con la contraseña creada al inicializar el volumen.
- **La opción de primer acceso no encuentra al funcionario:** verifica que el correo coincida, que el registro esté activo, tenga `id_unidad_org=10` y `password_hash` sea `NULL`.
- **Drive, Gmail o Groq no funcionan:** comprueba las credenciales y los URI de retorno, y revisa los registros del backend. Esas integraciones requieren credenciales propias.
- **Apps Script no puede enviar la solicitud:** confirma que `cloudflared` sigue ejecutándose, que Apps Script contiene la URL temporal actual, que conserva `/api/solicitudes-ficha` y que el encabezado `X-Janis-Secret` coincide con `JANIS_SHARED_SECRET`.

## Estructura y alcance

- `backend/`: API Spring Boot organizada por módulos y capas.
- `frontend/`: aplicación Angular organizada por funcionalidades.
- `database/`: Docker Compose, plantillas locales, inicialización de PostgreSQL y datos ficticios de prueba.
- `docs/`: guías de configuración y documentación técnica.
- `evidencias/`: respaldos de las pruebas funcionales y técnicas.

El prototipo se ejecuta en un entorno local de pruebas. No está preparado para exponerlo a Internet como servicio institucional ni para procesar datos personales reales.
