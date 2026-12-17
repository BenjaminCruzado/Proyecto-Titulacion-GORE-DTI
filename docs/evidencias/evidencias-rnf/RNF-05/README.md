# RNF-05 — Arquitectura de software modular

La evidencia se organiza en una carpeta para cada criterio de aceptación:

| Criterio | Evidencia |
|---|---|
| C1. Proyectos Angular y Spring Boot separados, comunicados mediante HTTP | [`C1-proyectos-separados/`](C1-proyectos-separados/README.md) enlaza los proyectos, el servicio Angular y el controlador Spring. |
| C2. Código agrupado por módulos funcionales | [`C2-organizacion-modular/`](C2-organizacion-modular/README.md) enlaza las estructuras de módulos del frontend y backend. |
| C3. Cambios de esquema gestionados con migraciones versionadas de Flyway | [`C3-migraciones-flyway/`](C3-migraciones-flyway/README.md) incluye configuración, rutas de migración, prueba y reportes de ejecución. |

C1 y C2 se verifican inspeccionando el código fuente. C3 se respalda además con una prueba de integración ejecutada sobre PostgreSQL mediante Testcontainers. No se requieren capturas de pantalla para estos criterios.
