# RNF-07 — Integridad de datos

Las pruebas de los tres criterios se implementan en [`IntegridadDatosPostgresIntegrationTest`](../../../backend/src/test/java/cl/gorearaucania/dti/modules/integridad/IntegridadDatosPostgresIntegrationTest.java) y se ejecutan contra PostgreSQL 16 iniciado con Testcontainers.

| Criterio | Evidencia |
|---|---|
| C1. Rechazo de clave primaria duplicada | [`C1-clave-primaria/`](C1-clave-primaria/README.md) |
| C2. Rechazo de referencia foránea inexistente | [`C2-clave-foranea/`](C2-clave-foranea/README.md) |
| C3. Recuperación de datos persistidos | [`C3-persistencia/`](C3-persistencia/README.md) |

## Ejecución reproducible

Desde la raíz del repositorio, con Docker disponible:

```powershell
mvn -f backend/pom.xml "-Dtest=IntegridadDatosPostgresIntegrationTest" test
```

Las pruebas usan las tablas `unidad_organizacional` y `funcionario` y verifican las restricciones y la persistencia implementadas por el esquema. Los reportes JUnit se guardan dentro de cada carpeta de criterio. La salida completa de Maven se conserva en `C3-persistencia/ejecucion-rnf07.txt`.

La ejecución adjunta terminó el 16-12-2026 en la rama `prototipo6`, sobre el commit base `4ac5ecd3e49bc749754047e2c95b48358c686013`, usando OpenJDK 21.0.13.0.2 y PostgreSQL 16.16 en Testcontainers. Resultado: **3 pruebas ejecutadas, 0 fallidas, 0 errores y 0 omitidas**. La nueva clase de prueba y los archivos de evidencia están en el árbol de trabajo y todavía deben incluirse en un commit para compartirlos en GitHub.

Esta evidencia corresponde a las tablas y relaciones probadas. No afirma que se hayan ejercitado individualmente todas las tablas de la base de datos.


