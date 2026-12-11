# Proyecto de Titulación GORE DTI

Prototipo funcional de un sistema web para la gestión centralizada de información y solicitudes del Departamento de Tecnologías de la Información del Gobierno Regional de La Araucanía.

## Tecnologías y requisitos

- Java 21 y Maven 3.6.3 o superior para el backend local.
- Docker Desktop con Docker Compose 2.24 o superior.
- Node.js compatible con Angular 22 (Node 22.22.3 o superior de la serie 22, o Node 24.15 o superior de la serie 24) y npm 8 o superior para el frontend local.
- Git.

## Clonar y preparar las variables locales

Desde PowerShell, reemplaza `<URL-del-repositorio>` por la URL del repositorio:

```powershell
git clone <URL-del-repositorio> Proyecto-Titulacion-GORE-DTI
Set-Location Proyecto-Titulacion-GORE-DTI
if (-not (Test-Path database/.env)) {
    Copy-Item database/.env.example database/.env
}
notepad database/.env
```

En `database/.env`, reemplaza ambos marcadores de contraseña por valores locales distintos y únicos. No compartas ese archivo ni lo agregues a Git; está excluido por `.gitignore`.

## Ejecutar los tres servicios con Docker Compose

Desde la raíz del repositorio, construye e inicia la base de datos, el backend y el frontend:

```powershell
docker compose --env-file database/.env -f database/compose.yaml up --build -d
```

Abre `http://localhost:8081/`. El frontend usa `/api` como URL del backend; Nginx reenvía esas solicitudes al servicio `backend` en el puerto interno 8080.

### Módulo 5: Inducción y Onboarding

El módulo permite consultar fichas de inducción publicadas, buscar y filtrar por una categoría o por fichas sin categoría. PersonalDTI y JefeDTI pueden crear, editar, publicar o dejar en borrador fichas, y administrar categorías. PracticanteDTI (rol de aplicación `Practicante`) puede consultar fichas publicadas; el backend aplica estos permisos además de ocultar los controles administrativos en la interfaz. Las fichas admiten cero o varias categorías.

La pantalla está disponible en `/induccion`. La API del módulo usa `/api/induccion/fichas` y `/api/induccion/categorias`, con operaciones adicionales para administrar fichas, categorías y revisar las fichas afectadas antes de eliminar una categoría.

La migración Flyway V59 crea `ficha_induccion_categoria`, copia las asociaciones existentes y verifica su integridad antes de retirar la columna de categoría única de `ficha_induccion`. Flyway la aplica automáticamente al iniciar el backend.

La base persiste en el volumen `gore_dti_postgres_data`. PostgreSQL se declara saludable cuando responde en `5432`; el backend espera a PostgreSQL, expone un healthcheck de Actuator y el frontend espera a que el backend esté saludable.

Para revisar los registros:

```powershell
docker compose --env-file database/.env -f database/compose.yaml logs -f postgres backend frontend
```

Para detener y retirar los contenedores de este stack sin borrar los datos:

```powershell
docker compose --env-file database/.env -f database/compose.yaml down
```

No añadas `-v`: el volumen guarda los datos. La imagen de PostgreSQL ejecuta los scripts de `database/init` solo al inicializar un volumen vacío; cambiar `.env` no cambia credenciales de una base ya inicializada.

## Desarrollo local sin dockerizar la aplicación

La configuración para IntelliJ (`GoreDtiApplication`) y el servidor de desarrollo Angular se mantienen disponibles. Ejecuta PostgreSQL con Compose si aún no está iniciado:

```powershell
docker compose --env-file database/.env -f database/compose.yaml up -d postgres
```

En una terminal PowerShell desde la raíz, carga las variables desde la interpretación de Compose, sin mostrarlas, y ejecuta Spring Boot. El valor local de `DB_HOST` debe ser `127.0.0.1` y `DB_PORT` `5432`:

```powershell
$composeOutput = docker compose --env-file database/.env -f database/compose.yaml config --format json | Out-String
if ($LASTEXITCODE -ne 0) {
    throw 'Docker Compose no pudo leer database/.env.'
}
try {
    $composeConfig = ConvertFrom-Json -InputObject $composeOutput -ErrorAction Stop
} catch {
    throw 'No se pudo interpretar la configuración de Docker Compose.'
}
$databaseEnvironment = $composeConfig.services.postgres.environment
foreach ($name in @('DB_HOST', 'DB_PORT', 'DB_NAME', 'DB_USER', 'GORE_DTI_APP_PASSWORD')) {
    $variable = $databaseEnvironment.PSObject.Properties[$name]
    if ($null -eq $variable) {
        throw "Falta la variable requerida: $name"
    }
    [Environment]::SetEnvironmentVariable($name, [string]$variable.Value, 'Process')
}
$composeOutput = $null
$composeConfig = $null
$databaseEnvironment = $null
$variable = $null
mvn -f backend/pom.xml spring-boot:run
```

También puedes mantener `database/.env` configurado como archivo de variables en `GoreDtiApplication` de IntelliJ. Para el contenedor, Compose sustituye `DB_HOST` por el nombre de servicio `postgres`; esta sustitución no cambia los valores locales usados por IntelliJ.

En otra terminal PowerShell ejecuta Angular localmente:

```powershell
Set-Location frontend
npm ci
npm start
```

El proxy de Angular reenvía `/api` a `http://127.0.0.1:8080`. El frontend local escucha en 4200 y el dockerizado en 8081; el proxy local requiere que el backend local esté ejecutándose en 8080 y no se conecta al servicio `backend` de Compose.

## Estructura y alcance

- `backend/`: API Spring Boot organizada por módulos y capas.
- `frontend/`: aplicación Angular standalone organizada por funcionalidades.
- `database/`: Docker Compose, plantilla de entorno e inicialización de PostgreSQL.
- `docs/`: arquitectura inicial.

La aplicación Angular y la API están organizadas por módulos. Cada módulo documenta sus pantallas, rutas y contratos en su código y en `docs/`; las migraciones de base de datos están en `backend/src/main/resources/db/migration/`.
