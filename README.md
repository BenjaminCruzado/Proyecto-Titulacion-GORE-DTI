# Proyecto de Titulación GORE DTI

Prototipo funcional de un sistema web para la gestión centralizada de información y solicitudes del Departamento de Tecnologías de la Información del Gobierno Regional de La Araucanía.

## Tecnologías
- Java 21, Spring Boot y Maven para la API.
- Angular, TypeScript, Node.js y npm para la interfaz.
- PostgreSQL 18.6 mediante Docker Compose.
- Git para control de versiones.

## Estructura
- backend/: aplicación Spring Boot organizada por módulos y capas.
- frontend/: aplicación Angular standalone organizada por funcionalidades.
- database/: configuración existente de PostgreSQL; se conserva su volumen persistente.
- docs/: arquitectura y guía del entorno.

## Inicio
Base de datos, cuando Docker esté disponible, desde la raíz:

    docker compose -f database/compose.yaml up -d

Compose usa GORE_DTI_APP_PASSWORD desde un archivo local fuera del repositorio. No copies credenciales al repositorio ni ejecutes docker compose down -v; el volumen gore_dti_postgres_data conserva los datos.

Para Spring, define GORE_DTI_APP_PASSWORD en la sesión de PowerShell y ejecuta:

    $env:GORE_DTI_APP_PASSWORD = '<valor configurado localmente>'
    mvn -f backend/pom.xml spring-boot:run

El marcador es ilustrativo, no una contraseña real. Para Angular, dentro de frontend/:

    npm install
    npm start

La aplicación Angular es un esqueleto mínimo, sin pantallas ni servicios simulados.

## Pendiente
Requisitos detallados, autenticación institucional, contratos API, modelo de datos, funcionalidades de módulos e integración. No se crearon entidades, tablas, CRUD, migraciones ni registros de negocio.
