# C3 — Migraciones versionadas de base de datos con Flyway

La configuración de [`application.yml`](../../../../backend/src/main/resources/application.yml) habilita Flyway, usa `classpath:db/migration` y establece `spring.jpa.hibernate.ddl-auto: none`. Las migraciones SQL versionadas se conservan en [`backend/src/main/resources/db/migration/`](../../../../backend/src/main/resources/db/migration/), desde V1 hasta V61.

La prueba [`LicenciaPostgresIntegrationTest`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/licencia/LicenciaPostgresIntegrationTest.java) contiene el método `flywayHasCreatedTheCurrentSchemaWithoutHibernateDdl()`. Este comprueba que se aplicó la versión 61 y que se crearon tablas del esquema.

## Ejecución reproducible

Desde la raíz del repositorio, con Docker disponible:

```powershell
mvn -f backend/pom.xml "-Dtest=LicenciaPostgresIntegrationTest#flywayHasCreatedTheCurrentSchemaWithoutHibernateDdl" test
```

La ejecución conservada se realizó el 20-12-2026 en la rama `prototipo7`, sobre el commit `8bf08a9511b1b6ba480bde23427d18f96b7a5d20`. Testcontainers inició PostgreSQL 16.16. Resultado: **1 prueba ejecutada, 0 fallidas, 0 errores y 0 omitidas**. La prueba confirmó la versión Flyway 61. Maven presentó una advertencia HTTP 401 al consultar metadatos de Flyway, pero la compilación y la prueba finalizaron correctamente.

- `reporte-junit.txt` y `reporte-junit.xml` contienen el informe de Maven Surefire.
- `ejecucion-flyway.txt` conserva la salida de la ejecución y el registro de Flyway, incluidas las 61 migraciones aplicadas.

Para reproducir exactamente el resultado, hay que mantener identificable el estado del repositorio probado y disponer de Docker.
