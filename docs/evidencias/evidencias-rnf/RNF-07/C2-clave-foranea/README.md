# C2 — Integridad de clave foránea

La prueba [`rejectsForeignKeyToMissingOrganizationalUnit`](../../../../../backend/src/test/java/cl/gorearaucania/dti/modules/integridad/IntegridadDatosPostgresIntegrationTest.java) intenta insertar un funcionario cuya referencia `id_unidad_org` apunta a una unidad inexistente. Se verifica que PostgreSQL rechaza la operación por la clave foránea definida en el esquema.

Ejecutar desde la raíz del repositorio con Docker disponible:

```powershell
mvn -f backend/pom.xml "-Dtest=IntegridadDatosPostgresIntegrationTest#rejectsForeignKeyToMissingOrganizationalUnit" test
```

El reporte de la ejecución completa de la clase está en esta carpeta.

