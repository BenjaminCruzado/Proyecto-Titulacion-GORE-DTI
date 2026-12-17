# C2 — Fecha, hora y responsable

La prueba de integración `ActivoJpaPostgresIntegrationTest.rnf02AssignmentAuditStoresOperationAffectedAssetTimestampAndResponsible` comprueba que la fecha y hora se asignan automáticamente y que se almacena el identificador del responsable autenticado que ejecutó la asignación.

Ejecutar desde la raíz del repositorio con:

```powershell
mvn -f backend/pom.xml "-Dtest=ActivoJpaPostgresIntegrationTest#rnf02AssignmentAuditStoresOperationAffectedAssetTimestampAndResponsible" test
```

El reporte de la ejecución general de la clase de integración está guardado aquí. La prueba requiere Docker para iniciar PostgreSQL mediante Testcontainers.
