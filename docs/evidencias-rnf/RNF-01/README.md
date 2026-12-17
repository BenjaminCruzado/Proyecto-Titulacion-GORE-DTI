# RNF-01 — Control de acceso y sesiones

Este directorio organiza la evidencia del RNF-01 por criterio de aceptación. El código fuente de las pruebas automatizadas se mantiene en `backend/src/test/java/`. Aquí se conservarán el índice, los reportes de ejecución y las capturas complementarias.

## Cómo ejecutar las pruebas automatizadas

Desde la raíz del repositorio, ejecutar:

```powershell
mvn -f backend/pom.xml "-Dtest=SupportTicketSecurityTest,BodegaSecurityTest,InduccionControllerSecurityTest,PasswordStorageCostTest,SessionInactivityTimeoutIntegrationTest" test
```

La ejecución registrada el 16-12-2026 se realizó con OpenJDK 21.0.13, en la rama `prototipo6`, commit `e9900cc`. El resumen y los reportes JUnit se guardan en las carpetas de cada criterio. La ejecución completa terminó con 23 pruebas, 0 fallas y 0 errores.

## Evidencia por criterio

| Criterio | Pruebas o configuración | Estado |
|---|---|---|
| C1. Rechazo de acceso sin sesión | `SupportTicketSecurityTest`, prueba `ticketReadsAllowPractitionerButMutationEndpointsRejectThem`, que comprueba el rechazo sin autenticación. | Ejecutada sin fallas. Reporte en `C1-acceso-sin-sesion/`. |
| C2. Permisos según rol | `SupportTicketSecurityTest`, `BodegaSecurityTest` e `InduccionControllerSecurityTest`. Comprueban lectura y escritura de acuerdo con los roles usados en cada módulo. | Ejecutadas sin fallas. Reportes en `C2-permisos-por-rol/`. |
| C3. BCrypt con costo 12 | `PasswordStorageCostTest`, que llama al servicio de alta de contraseña con el encoder declarado en `SecurityConfiguration` y comprueba el hash guardado. | Ejecutada sin fallas. Reporte en `C3-bcrypt-costo-12/`. |
| C4. Vencimiento por inactividad y renovación al recibir una solicitud | `SessionInactivityTimeoutIntegrationTest` levanta un servidor Tomcat de prueba, establece una sesión autenticada con vencimiento corto y comprueba la renovación por actividad y el rechazo tras inactividad. | Prueba de integración ejecutada sin fallas. Reporte en `C4-vencimiento-sesion/`. |

## Precaución para C4

La prueba de integración usa un límite de 5 segundos para comprobar el comportamiento sin esperar 30 minutos. También comprueba que la configuración predeterminada de la aplicación se resuelve a 30 minutos. En el sistema, `application.yml` permite reemplazar ese valor mediante `SESSION_TIMEOUT`. Antes de presentar el criterio, confirma que el entorno evaluado no sobrescriba esa variable y describe que la prueba emplea un intervalo reducido.

## Protección de datos

Usar únicamente cuentas y datos de prueba. Antes de incorporar capturas o reportes, revisar que no incluyan contraseñas, cookies de sesión, identificadores personales, correos institucionales reales ni valores de configuración sensibles.
