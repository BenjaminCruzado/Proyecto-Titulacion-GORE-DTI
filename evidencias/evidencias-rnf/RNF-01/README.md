# RNF-01 — Control de acceso y sesiones

Este directorio organiza la evidencia del RNF-01 por criterio de aceptación. El [código fuente de las pruebas automatizadas](../../../backend/src/test/java/) se mantiene en el proyecto backend. Aquí se conservan el índice, los reportes de ejecución y las capturas complementarias.

## Cómo ejecutar las pruebas automatizadas

Desde la raíz del repositorio, ejecutar:

```powershell
mvn -f backend/pom.xml "-Dtest=SupportTicketSecurityTest,BodegaSecurityTest,InduccionControllerSecurityTest,PasswordStorageCostTest,SessionInactivityTimeoutIntegrationTest" test
```

La ejecución registrada el 20-12-2026 se realizó con OpenJDK 21.0.13.0.2, en la rama `prototipo7`, commit `8bf08a9511b1b6ba480bde23427d18f96b7a5d20`. El resumen y los reportes JUnit se guardan en las carpetas de cada criterio. La ejecución completa terminó con 26 pruebas, 0 fallas, 0 errores y 0 omitidas.

## Evidencia por criterio

| Criterio | Pruebas o configuración | Estado |
|---|---|---|
| C1. Rechazo de acceso sin sesión | [`SupportTicketSecurityTest`](../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketSecurityTest.java), prueba `ticketReadsAllowPractitionerButMutationEndpointsRejectThem`, que comprueba el rechazo sin autenticación. | Ejecutada sin fallas. Reporte en [`C1-acceso-sin-sesion/`](C1-acceso-sin-sesion/). |
| C2. Permisos según rol | [`SupportTicketSecurityTest`](../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketSecurityTest.java), [`BodegaSecurityTest`](../../../backend/src/test/java/cl/gorearaucania/dti/security/BodegaSecurityTest.java) e [`InduccionControllerSecurityTest`](../../../backend/src/test/java/cl/gorearaucania/dti/modules/induccion/InduccionControllerSecurityTest.java). Comprueban lectura y escritura de acuerdo con los roles usados en cada módulo. | Ejecutadas sin fallas. Reportes en [`C2-permisos-por-rol/`](C2-permisos-por-rol/). |
| C3. BCrypt con costo 12 | [`PasswordStorageCostTest`](../../../backend/src/test/java/cl/gorearaucania/dti/security/PasswordStorageCostTest.java), que llama al servicio de alta de contraseña con el encoder declarado en `SecurityConfiguration` y comprueba el hash guardado. | Ejecutada sin fallas. Reporte en [`C3-bcrypt-costo-12/`](C3-bcrypt-costo-12/). |
| C4. Vencimiento por inactividad y renovación al recibir una solicitud | [`SessionInactivityTimeoutIntegrationTest`](../../../backend/src/test/java/cl/gorearaucania/dti/security/SessionInactivityTimeoutIntegrationTest.java) levanta un servidor Tomcat de prueba, establece una sesión autenticada con vencimiento corto y comprueba la renovación por actividad y el rechazo tras inactividad. | Prueba de integración ejecutada sin fallas. Reporte en [`C4-vencimiento-sesion/`](C4-vencimiento-sesion/). |

## Precaución para C4

La prueba de integración usa un límite de 5 segundos para comprobar el comportamiento sin esperar 30 minutos. También comprueba que la configuración predeterminada de la aplicación se resuelve a 30 minutos. En el sistema, [`application.yml`](../../../backend/src/main/resources/application.yml) permite reemplazar ese valor mediante `SESSION_TIMEOUT`. Antes de presentar el criterio, confirma que el entorno evaluado no sobrescriba esa variable y describe que la prueba emplea un intervalo reducido.

## Protección de datos

Usar únicamente cuentas y datos de prueba. Antes de incorporar capturas o reportes, revisar que no incluyan contraseñas, cookies de sesión, identificadores personales, correos institucionales reales ni valores de configuración sensibles.
