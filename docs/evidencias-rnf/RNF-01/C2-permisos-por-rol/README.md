# C2 — Permisos por rol

Las pruebas existentes en `SupportTicketSecurityTest`, `BodegaSecurityTest` e `InduccionControllerSecurityTest` cubren operaciones de consulta y modificación para los roles de practicante, Personal DTI y Jefe DTI.

Ejecutar las clases desde la raíz del repositorio con:

```powershell
mvn -f backend/pom.xml "-Dtest=SupportTicketSecurityTest,BodegaSecurityTest,InduccionControllerSecurityTest" test
```

La ejecución del 16-12-2026 pasó. Los reportes JUnit (`.txt` y `.xml`) de las tres clases están guardados en esta carpeta. En conjunto se ejecutaron 21 pruebas de estas clases, sin fallas ni errores, en OpenJDK 21.0.13, rama `prototipo6`, commit `e9900cc`.
