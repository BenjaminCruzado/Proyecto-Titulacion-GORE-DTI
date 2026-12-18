# C1 — Registro de operación y elemento afectado

La prueba `ActivoJpaPostgresIntegrationTest.rnf02AssignmentAuditStoresOperationAffectedAssetTimestampAndResponsible` ejecuta una asignación en PostgreSQL y comprueba que se registra el tipo de operación, el activo afectado y el funcionario relacionado.

Ejecutar desde la raíz del repositorio con:

```powershell
mvn -f backend/pom.xml "-Dtest=ActivoJpaPostgresIntegrationTest#rnf02AssignmentAuditStoresOperationAffectedAssetTimestampAndResponsible" test
```

El reporte de la ejecución general de la clase de integración está guardado aquí. La prueba requiere Docker para iniciar PostgreSQL mediante Testcontainers.
