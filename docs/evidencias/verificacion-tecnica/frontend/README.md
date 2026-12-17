# Pruebas automatizadas del frontend

La suite de Angular se ejecutó en modo no interactivo y generó un reporte JUnit.

- Archivos de prueba: 48.
- Casos ejecutados y aprobados: 312.
- Fallos y errores: 0.
- [Reporte JUnit](pruebas-frontend.xml).
- [Salida de la ejecución](ejecucion-frontend.log).

Para repetir la ejecución con el formato de salida habitual, desde `frontend` se puede usar `npm ci` y luego `npm test -- --watch=false`. Para regenerar el reporte JUnit incluido aquí, usar `npx ng test --watch=false --reporters=junit --output-file=../docs/evidencias/verificacion-tecnica/frontend/pruebas-frontend.xml`.

El log registra una advertencia de entorno sobre `HTMLCanvasElement.getContext()`. No impidió la ejecución ni afectó el resultado aprobado de la suite.

