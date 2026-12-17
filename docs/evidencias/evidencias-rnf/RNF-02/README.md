# RNF-02 — Registro de auditoría

Esta carpeta reúne evidencia del registro de operaciones auditables del historial de activos. El código de las pruebas se conserva en [`backend/src/test/java/`](../../../../backend/src/test/java/).

## Ejecución

Desde la raíz del repositorio:

```powershell
mvn -f backend/pom.xml "-Dtest=ActivoJpaPostgresIntegrationTest,HistorialActivoRepositoryTest,HistorialActivoControllerTest" test
```

La ejecución del 16-12-2026 terminó con 13 pruebas, 0 fallas y 0 errores. Se realizó con OpenJDK 21.0.13, rama `prototipo6`, sobre el commit base `4ac5ecd` y con los cambios locales de RNF-02 incluidos. La prueba de integración usa PostgreSQL mediante Testcontainers y se ejecutó sin omisiones.

## Evidencia por criterio

| Criterio | Evidencia automatizada | Complemento |
|---|---|---|
| C1. Operación y elemento afectado | [`ActivoJpaPostgresIntegrationTest.rnf02AssignmentAuditStoresOperationAffectedAssetTimestampAndResponsible`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/ActivoJpaPostgresIntegrationTest.java) comprueba que una asignación genera un evento `Asignacion` asociado al activo y funcionario correspondientes. | Reporte JUnit en [`C1-operacion-y-elemento/`](C1-operacion-y-elemento/). |
| C2. Fecha, hora y responsable | La misma prueba comprueba la fecha y hora asignadas por la base de datos y el responsable autenticado que ejecutó la operación. | Reporte JUnit en [`C2-fecha-y-responsable/`](C2-fecha-y-responsable/). |
| C3. Orden cronológico y consulta sin edición/eliminación | [`HistorialActivoRepositoryTest`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/repository/HistorialActivoRepositoryTest.java) comprueba el orden descendente por fecha e identificador. [`HistorialActivoControllerTest`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/controller/HistorialActivoControllerTest.java) comprueba que PUT y DELETE no están disponibles en el endpoint de historial. | Captura anonimizada de la vista en [`C3-orden-y-solo-consulta/`](C3-orden-y-solo-consulta/). |

## Alcance de la evidencia

Las pruebas automatizadas verifican el historial de activos. Los módulos de solicitudes, licencias y tickets también cuentan con sus propias tablas y pruebas de historial, por lo que esta evidencia no debe interpretarse como una única bitácora central que cubra toda operación de todos los módulos.

La captura es evidencia visual complementaria. Para reproducir las pruebas de integración se necesita Docker disponible. Los reportes JUnit se conservan en las carpetas indicadas. Puedes abrir cada carpeta desde los enlaces de la tabla.
