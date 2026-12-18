# RF-FUN-02 — Consulta y edición de accesos institucionales

Este directorio reúne en una sola carpeta las capturas, los resultados de pruebas y los reportes automatizados del RF-FUN-02. La matriz vincula cada criterio con los casos ejecutados y las capturas disponibles. Los nombres de pruebas enlazan al código fuente para que se pueda revisar qué comportamiento comprueban.

## Cómo ejecutar las pruebas automatizadas

Desde la carpeta `frontend`:

```powershell
npm test -- --watch=false --include src/app/features/funcionarios/pages/funcionario-detail-page.component.spec.ts --include src/app/features/funcionarios/pages/accesos-historial-page.component.spec.ts --reporters=verbose
```

Desde la raíz del repositorio:

```powershell
mvn -f backend/pom.xml "-Dtest=AccesoServiceTest,SecurityConfigurationCsrfTest" test
```

Para repetir la prueba de persistencia en PostgreSQL con Testcontainers:

```powershell
mvn -f backend/pom.xml "-Dtest=AccesoJpaPostgresIntegrationTest" test
```

Ejecución registrada el 18-12-2026 sobre la rama `prototipo7`, basada en `676dcfb`, con cambios locales de pruebas de backend, Node.js 24.22.1 y OpenJDK 21.0.13. El frontend terminó con **20 pruebas aprobadas, 0 fallas**. Las pruebas de backend del servicio y seguridad terminaron con **40 aprobadas, 0 fallas**, distribuidas en 31 de servicio y 9 de seguridad. La integración con PostgreSQL 18.6 en Docker terminó con **3 aprobadas, 0 fallas**. Los resultados están en [salida frontend](resultado-pruebas-frontend.txt), [salida backend](resultado-pruebas-backend.txt) y [salida PostgreSQL](resultado-pruebas-postgres.txt). Los reportes Surefire XML están incluidos en esta carpeta.

## Evidencia por criterio

| Criterio | Pruebas, código y evidencia | Resultado y alcance comprobado |
|---|---|---|
| **C1. Consulta del estado de accesos** | Captura de [accesos consultados](captura-01-consulta-accesos.png). En frontend, [`conserva todos los grupos, subgrupos, perfiles, permisos y estados recibidos`](../../../../frontend/src/app/features/funcionarios/pages/funcionario-detail-page.component.spec.ts#L11) verifica que la ficha presente los grupos, perfiles y permisos vigentes y no exponga recursos deshabilitados del catálogo. El [código de lectura](../../../../frontend/src/app/features/funcionarios/pages/funcionario-detail-page.component.ts#L145) aplica ese filtro. [Reporte frontend](resultado-pruebas-frontend.txt). | La evidencia representa el comportamiento esperado: se consultan los accesos vigentes. Los deshabilitados se omiten para no mostrar todos los recursos del catálogo. El criterio no requiere una etiqueta textual de estado para cada recurso. |
| **C2. Edición por usuarios autorizados** | Captura de [edición de accesos](captura-02-edicion-accesos.png). El caso frontend [`permite a PersonalDTI y JefeDTI gestionar accesos e historiales`](../../../../frontend/src/app/features/funcionarios/pages/funcionario-detail-page.component.spec.ts#L108) verifica los roles permitidos en la función de autorización. En backend, [`protegeConsultaEdicionEHistorialDeAccesosPorRol`](../../../../backend/src/test/java/cl/gorearaucania/dti/security/SecurityConfigurationCsrfTest.java#L115) solicita los endpoints de consulta, edición e historial como PersonalDTI, JefeDTI y Practicante. [`rechazaCambiosSobreSistemasInactivosSinEscribir`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/acceso/service/AccesoServiceTest.java#L341) cubre una regla de actualización. [Reportes backend](reporte-surefire-seguridad.xml) y [servicio](reporte-surefire-accesos.xml). | Las pruebas backend confirman que las rutas aceptan los roles de gestión y rechazan escritura e historial para Practicante. La prueba frontend comprueba el método de autorización, mientras la captura complementa la apariencia de edición. |
| **C3. Confirmación previa al guardado** | Captura del [resumen de confirmación](captura-03-confirmacion-cambios.png). Los casos [`solicita confirmación si existen cambios válidos`](../../../../frontend/src/app/features/funcionarios/pages/funcionario-detail-page.component.spec.ts#L185), [`no abre confirmación cuando no hay cambios pendientes`](../../../../frontend/src/app/features/funcionarios/pages/funcionario-detail-page.component.spec.ts#L193), [`bloquea la confirmación cuando hay validaciones pendientes`](../../../../frontend/src/app/features/funcionarios/pages/funcionario-detail-page.component.spec.ts#L199) y [`permite cancelar la confirmación antes de guardar`](../../../../frontend/src/app/features/funcionarios/pages/funcionario-detail-page.component.spec.ts#L206) comprueban las reglas de apertura y cancelación. [Reporte frontend](resultado-pruebas-frontend.txt). | La captura muestra el diálogo real. Las pruebas automatizadas comprueban las decisiones del componente, aunque no automatizan el flujo completo del diálogo en DOM ni la interacción con un navegador. |
| **C4. Cambios reflejados al volver a consultar** | Captura del [resultado guardado](captura-04-cambios-guardados.png). En backend, [`alActualizarAccesoExistenteActualizaEstadoYResponsable`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/acceso/service/AccesoServiceTest.java#L323) verifica el cambio de estado y responsable. [`accessChangesAndAuditCommitAtomicallyAndAuditFailureRollsBack`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/acceso/repository/AccesoJpaPostgresIntegrationTest.java#L72) actualiza contra PostgreSQL y comprueba el estado persistido y el rollback ante fallo de auditoría. Reportes [accesos](reporte-surefire-accesos.xml) y [PostgreSQL](reporte-surefire-postgres.xml). | La captura muestra el resultado observado en la aplicación. La prueba de integración verifica que el cambio persiste en la base de prueba y que una falla al registrar auditoría revierte la actualización. |
| **C5. Registro de responsable y fecha** | Captura del [historial de accesos](captura-05-historial-accesos.png). En backend, [`auditoriaUsaAlFuncionarioAutenticadoComoResponsable`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/acceso/service/AccesoServiceTest.java#L372), [`alHabilitarPorPrimeraVezUsaActorAutenticadoEnAccesoYAuditoria`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/acceso/service/AccesoServiceTest.java#L300) y [`historialDeserializaCambiosPorEventoYUsaPaginacion`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/acceso/service/AccesoServiceTest.java#L388) verifican actor y consulta del historial. [`accessChangesAndAuditCommitAtomicallyAndAuditFailureRollsBack`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/acceso/repository/AccesoJpaPostgresIntegrationTest.java#L72) comprueba que la auditoría se persiste con el cambio. El caso frontend [`muestra cambios de estado y perfiles del mismo evento con el sistema`](../../../../frontend/src/app/features/funcionarios/pages/accesos-historial-page.component.spec.ts#L45) verifica la presentación de cambios. Reportes [servicio](reporte-surefire-accesos.xml), [PostgreSQL](reporte-surefire-postgres.xml) y [frontend](resultado-pruebas-frontend.txt). | Las pruebas verifican la atribución al actor autenticado, la persistencia de la auditoría en la base de prueba y la presentación de cambios. La captura permite revisar responsable y fecha. |

## Capturas

### 1. Consulta de accesos

![Ficha con accesos institucionales consultados](captura-01-consulta-accesos.png)

### 2. Edición

![Edición de estados y perfiles de acceso](captura-02-edicion-accesos.png)

### 3. Confirmación

![Resumen de cambios antes de guardarlos](captura-03-confirmacion-cambios.png)

### 4. Resultado guardado

![Resultado que muestra la ficha después de guardar](captura-04-cambios-guardados.png)

### 5. Historial

![Historial con fecha, responsable y cambios](captura-05-historial-accesos.png)

## Reportes de ejecución

- [Salida completa de frontend](resultado-pruebas-frontend.txt)
- [Salida completa de backend](resultado-pruebas-backend.txt)
- [Reporte Surefire del servicio de accesos, XML](reporte-surefire-accesos.xml) y [resumen](reporte-surefire-accesos.txt)
- [Reporte Surefire de seguridad, XML](reporte-surefire-seguridad.xml) y [resumen](reporte-surefire-seguridad.txt)
- [Reporte Surefire de integración PostgreSQL, XML](reporte-surefire-postgres.xml) y [resumen](reporte-surefire-postgres.txt)

Las pruebas frontend ejecutan componentes y reglas con servicios simulados. Las pruebas unitarias del servicio backend también usan dependencias simuladas. La prueba de seguridad aplica la configuración real de Spring Security a endpoints de prueba. La integración usa un contenedor PostgreSQL efímero y verifica persistencia y atomicidad de la actualización y su auditoría. El error forzado que aparece en esa salida es intencional y permite comprobar que la actualización se revierte cuando falla la auditoría. No es una prueba de navegador de extremo a extremo.

## Protección de datos

Las capturas contienen datos identificatorios visibles. Antes de publicar este repositorio, confirma que sean ficticios o que exista autorización para difundirlos.
