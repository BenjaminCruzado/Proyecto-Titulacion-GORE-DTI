# C3 — Persistencia y consulta posterior

La prueba [`retrievesRecordWithPersistedValuesAfterCommit`](../../../../../backend/src/test/java/cl/gorearaucania/dti/modules/integridad/IntegridadDatosPostgresIntegrationTest.java) guarda una unidad organizacional y confirma la transacción. Después abre una transacción de lectura independiente y verifica que el registro se recupera con el nombre y el tipo persistidos.

Ejecutar desde la raíz del repositorio con Docker disponible:

```powershell
mvn -f backend/pom.xml "-Dtest=IntegridadDatosPostgresIntegrationTest#retrievesRecordWithPersistedValuesAfterCommit" test
```

El reporte de la ejecución completa de la clase y la salida de Maven/Flyway están en esta carpeta.

