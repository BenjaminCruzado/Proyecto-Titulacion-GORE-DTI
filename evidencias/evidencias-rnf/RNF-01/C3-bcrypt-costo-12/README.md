# C3 — BCrypt con factor de costo 12

`PasswordStorageCostTest` comprueba que `AutenticacionService` guarda una contraseña de prueba mediante el `PasswordEncoder` declarado en `SecurityConfiguration`, que usa BCrypt con factor de costo 12.

Ejecutar desde la raíz del repositorio con:

```powershell
mvn -f backend/pom.xml "-Dtest=PasswordStorageCostTest" test
```

La prueba pasó el 20-12-2026. Su reporte JUnit (`.txt` y `.xml`) está guardado en esta carpeta. La ejecución completa del conjunto de RNF-01 terminó con 26 pruebas, sin fallas, errores ni omisiones, en OpenJDK 21.0.13.0.2, rama `prototipo7`, commit `8bf08a9511b1b6ba480bde23427d18f96b7a5d20`. La prueba usa una cuenta y una contraseña ficticias, nunca credenciales reales.
