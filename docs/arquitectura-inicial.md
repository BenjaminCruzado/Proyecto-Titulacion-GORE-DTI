# Arquitectura inicial

## Backend

Paquete raíz: `cl.gorearaucania.dti`. `config/` aloja configuración transversal; `common/` queda para componentes compartidos cuando sean necesarios; `security/` se reserva para autenticación y autorización. `modules/` contiene funcionario, activo, contrato, solicitud e inducción, cada uno con controller, DTO, entity, repository y service.

La autenticación definitiva dependerá de los mecanismos institucionales que se definan. No se presume JWT ni proveedor de identidad.

## Frontend

Se conserva el estilo standalone predeterminado por Angular CLI. `core/` reserva guards, interceptors y servicios transversales; `shared/` componentes y modelos comunes; `layout/` composición visual; `features/` dominios funcionales. No se agregan pantallas ni servicios simulados.

## Base de datos y secretos

`database/.env.example` documenta las variables locales; copia la plantilla a `database/.env` y reemplaza ambos marcadores por contraseñas distintas. `database/.env` está excluido de Git. Compose carga ese archivo y asigna `POSTGRES_SUPERUSER_PASSWORD` a `POSTGRES_PASSWORD`, requerido por la imagen oficial. El script de inicialización usa `GORE_DTI_APP_PASSWORD`, `DB_USER` y `DB_NAME` para crear el usuario y la base de la aplicación.

Spring Boot obtiene `GORE_DTI_APP_PASSWORD`, `DB_HOST`, `DB_PORT`, `DB_NAME` y `DB_USER` del entorno del proceso. Hibernate usa `ddl-auto: none`. No se incorporan Flyway ni Liquibase porque aún no hay un modelo acordado. Los scripts de inicialización de PostgreSQL solo se ejecutan con un directorio de datos vacío; cambiar `.env` no modifica una base existente.

## Preparación en Windows y PowerShell

Requisitos: Java 21, Maven 3.6.3 o superior, Docker Desktop con Docker Compose 2.24 o superior, y Node.js compatible con Angular 22 (Node 22.22.3 o superior de la serie 22, o Node 24.15 o superior de la serie 24) con npm 8 o superior.

Desde PowerShell:

```powershell
git clone <URL-del-repositorio> Proyecto-Titulacion-GORE-DTI
Set-Location Proyecto-Titulacion-GORE-DTI
if (-not (Test-Path database/.env)) {
    Copy-Item database/.env.example database/.env
}
notepad database/.env
docker compose --env-file database/.env -f database/compose.yaml up -d
```

Sustituye `<URL-del-repositorio>` y cambia los dos marcadores del `.env` por credenciales locales únicas. El volumen se llama `gore_dti_postgres_data`; no uses `docker compose down -v`.

Para Spring Boot, carga las variables de aplicación en la sesión PowerShell actual y arranca Maven:

```powershell
Get-Content database/.env | ForEach-Object {
    if ($_ -match '^\s*(DB_HOST|DB_PORT|DB_NAME|DB_USER|GORE_DTI_APP_PASSWORD)=(.*)$') {
        [Environment]::SetEnvironmentVariable($matches[1], $matches[2], 'Process')
    }
}
mvn -f backend/pom.xml spring-boot:run
```

Como alternativa, configura el archivo `database/.env` como archivo de variables en la ejecución `GoreDtiApplication` de IntelliJ. `Current File` no carga automáticamente ese archivo.

En otra terminal:

```powershell
Set-Location frontend
npm ci
npm start
```

## Pendiente

Definir requisitos y permisos institucionales, contratos y validaciones API, modelo relacional, autenticación, funcionalidades, migraciones, pruebas y despliegue.
