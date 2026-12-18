# C1 — Clave primaria única

La prueba [`rejectsDuplicatePrimaryKey`](../../../../../backend/src/test/java/cl/gorearaucania/dti/modules/integridad/IntegridadDatosPostgresIntegrationTest.java) inserta una unidad organizacional con un identificador y luego intenta insertar otra con el mismo identificador. Se verifica que PostgreSQL rechaza la segunda operación por la restricción de clave primaria.

Ejecutar desde la raíz del repositorio con Docker disponible:

```powershell
mvn -f backend/pom.xml "-Dtest=IntegridadDatosPostgresIntegrationTest#rejectsDuplicatePrimaryKey" test
```

El reporte de la ejecución completa de la clase está en esta carpeta.

