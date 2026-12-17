# C1 — Rechazo de acceso sin sesión

La evidencia automatizada se obtiene de `SupportTicketSecurityTest`, en particular de `ticketReadsAllowPractitionerButMutationEndpointsRejectThem`, que comprueba que una consulta protegida sin usuario autenticado devuelve 401.

Ejecutar la clase desde la raíz del repositorio con:

```powershell
mvn -f backend/pom.xml "-Dtest=SupportTicketSecurityTest" test
```

La ejecución del 16-12-2026 pasó. El reporte JUnit (`.txt` y `.xml`) está guardado en esta carpeta. Se ejecutó junto con las demás pruebas de RNF-01, en OpenJDK 21.0.13, rama `prototipo6`, commit `e9900cc`.
