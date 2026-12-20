# C4 — Vencimiento y renovación de sesión

La configuración predeterminada en `backend/src/main/resources/application.yml` establece `server.servlet.session.timeout` en `30m`. El valor efectivo puede cambiar si se define `SESSION_TIMEOUT` en el entorno.

`SessionInactivityTimeoutIntegrationTest` levanta un servidor Tomcat real en un puerto de prueba, crea una sesión autenticada y comprueba dos comportamientos: una solicitud recibida antes del vencimiento renueva el período de inactividad, y una solicitud posterior a más de cinco segundos sin actividad recibe HTTP 401. La prueba también comprueba que la configuración predeterminada de la aplicación se resuelve a 30 minutos.

El tiempo efectivo de la sesión de prueba se reduce a cinco segundos para evitar esperar 30 minutos. La configuración de la aplicación conserva el valor predeterminado de `30m`, reemplazable por `SESSION_TIMEOUT`, en `backend/src/main/resources/application.yml`.

Ejecutar desde la raíz del repositorio con:

```powershell
mvn -f backend/pom.xml "-Dtest=SessionInactivityTimeoutIntegrationTest" test
```

El reporte JUnit (`.txt` y `.xml`) de la ejecución del 20-12-2026 se conserva en esta carpeta. La prueba aportó 1 caso aprobado al conjunto RNF-01, ejecutado en OpenJDK 21.0.13.0.2, rama `prototipo7`, commit `8bf08a9511b1b6ba480bde23427d18f96b7a5d20`. Verifica el ciclo de actividad y expiración del contenedor Servlet con una sesión autenticada de prueba. Para describir el tiempo de 30 minutos del sistema, comprobar además el valor efectivo de `SESSION_TIMEOUT` en el entorno evaluado.
