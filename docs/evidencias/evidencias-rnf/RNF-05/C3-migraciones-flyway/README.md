# C3 — Migraciones versionadas de base de datos con Flyway

La configuración de [`application.yml`](../../../../../backend/src/main/resources/application.yml) habilita Flyway, usa `classpath:db/migration` y establece `spring.jpa.hibernate.ddl-auto: none`. Las migraciones SQL versionadas se conservan en [`backend/src/main/resources/db/migration/`](../../../../../backend/src/main/resources/db/migration/), desde V1 hasta V60.

La prueba [`LicenciaPostgresIntegrationTest`](../../../../../backend/src/test/java/cl/gorearaucania/dti/modules/licencia/LicenciaPostgresIntegrationTest.java) contiene el método `flywayHasCreatedTheCurrentSchemaWithoutHibernateDdl()`. Este comprueba que se aplicó la versión 60 y que se crearon tablas del esquema.

## Ejecución reproducible

Desde la raíz del repositorio, con Docker disponible:

```powershell
mvn -f backend/pom.xml "-Dtest=LicenciaPostgresIntegrationTest" test
```

La ejecución conservada se realizó el 16-12-2026 en la rama `prototipo6`, sobre el commit base `4ac5ecd3e49bc749754047e2c95b48358c686013`, con cambios locales presentes durante la prueba. Testcontainers inició PostgreSQL 16.16. Resultado: **5 pruebas ejecutadas, 0 fallidas, 0 errores y 0 omitidas**.

- `reporte-junit.txt` y `reporte-junit.xml` contienen el informe de Maven Surefire.
- `ejecucion-flyway.txt` conserva la salida de la ejecución y el registro de Flyway, incluidas las 60 migraciones aplicadas.

Para reproducir exactamente el resultado, hay que mantener identificable el estado del repositorio probado y disponer de Docker.
