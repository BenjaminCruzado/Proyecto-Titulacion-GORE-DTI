# Pruebas automatizadas del frontend

La suite de Angular se ejecutó en modo no interactivo y generó un reporte JUnit.

- Archivos de prueba: 50.
- Casos ejecutados: 358.
- Casos aprobados: 357.
- Casos fallidos: 1.
- Errores: 0.
- [Reporte JUnit](pruebas-frontend.xml).
- [Salida de la ejecución](ejecucion-frontend.log).

La prueba `OperacionBodegaDialogComponent > muestra la fecha de registro de la baja antes de confirmar` falló porque esperaba la fecha fija `18-12-2026`, mientras que el componente mostró `20-12-2026`, correspondiente a la fecha del entorno. No se modificó la prueba ni la aplicación para cambiar este resultado.

El log también registra una advertencia del entorno sobre `HTMLCanvasElement.getContext()`. No impidió la ejecución de los casos.
