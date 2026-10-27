# Proyecto de Titulación GORE DTI

Prototipo funcional de un sistema web para la gestión centralizada de información y solicitudes del Departamento de Tecnologías de la Información del Gobierno Regional de La Araucanía.

## Tecnologías y requisitos

- Java 21 y Maven 3.6.3 o superior para el backend.
- Docker Desktop con Docker Compose 2.24 o superior para PostgreSQL.
- Node.js compatible con Angular 22 (Node 22.22.3 o superior de la serie 22, o Node 24.15 o superior de la serie 24) y npm 8 o superior.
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

En `database/.env`, reemplaza ambos marcadores de contraseña por valores locales distintos y únicos. No compartas ese archivo ni lo agregues a Git; está excluido por `.gitignore`. La plantilla solo contiene marcadores, no credenciales funcionales.

## Iniciar la base de datos

Desde la raíz del repositorio:

```powershell
docker compose --env-file database/.env -f database/compose.yaml up -d
```

Compose pasa `POSTGRES_SUPERUSER_PASSWORD` a la variable que requiere la imagen oficial de PostgreSQL. En una base inicializada por primera vez, el script crea el usuario `DB_USER` y la base `DB_NAME`, con valores predeterminados `gore_dti_app` y `gore_dti`. PostgreSQL ejecuta los scripts de inicialización solo cuando el directorio de datos está vacío; cambiar `.env` no cambia credenciales de una base ya inicializada.

El volumen persistente se llama `gore_dti_postgres_data`. No uses `docker compose down -v` para detener el entorno.

## Ejecutar el backend

En una terminal PowerShell desde la raíz, carga solo las variables que necesita Spring desde el archivo local en el entorno de esa sesión:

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

También puedes configurar esas variables en la configuración de ejecución `GoreDtiApplication` de IntelliJ. `Current File` no recibe automáticamente el archivo `.env`.

## Ejecutar el frontend

En otra terminal PowerShell:

```powershell
Set-Location frontend
npm ci
npm start
```

Angular queda disponible en `http://localhost:4200/`.

## Estructura y alcance

- `backend/`: API Spring Boot organizada por módulos y capas.
- `frontend/`: aplicación Angular standalone organizada por funcionalidades.
- `database/`: Docker Compose, plantilla de entorno e inicialización de PostgreSQL.
- `docs/`: arquitectura inicial y guía de desarrollo.

La aplicación Angular es un esqueleto mínimo, sin pantallas ni servicios simulados. Aún están pendientes los requisitos detallados, autenticación institucional, contratos API, modelo de datos y funcionalidades. No se han incorporado entidades de negocio, migraciones ni registros de negocio.
