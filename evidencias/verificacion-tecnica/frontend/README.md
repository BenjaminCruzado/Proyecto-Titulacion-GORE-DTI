# Pruebas automatizadas del frontend

La suite de Angular se ejecutó en modo no interactivo y generó un reporte JUnit.

- Archivos de prueba: 50.
- Casos ejecutados y aprobados: 358.
- Fallos y errores: 0.
- [Reporte JUnit](pruebas-frontend.xml).
- [Salida de la ejecución](ejecucion-frontend.log).

La prueba que muestra la fecha de registro fija el reloj del entorno durante el caso y lo restaura al terminar, de modo que el resultado no depende de la fecha en que se ejecuten las pruebas.

El log registra una advertencia del entorno sobre `HTMLCanvasElement.getContext()`. No impidió la ejecución ni afectó el resultado aprobado de la suite.
