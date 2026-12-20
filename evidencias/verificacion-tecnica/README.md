# Evidencias de verificación técnica automatizada

Esta carpeta conserva los reportes de ejecución de las pruebas automatizadas del prototipo en la rama `prototipo7`. Los XML de Surefire y JUnit contienen el detalle por suite. Los archivos CSV facilitan la consulta de los totales.

## Resultados

| Componente | Suites / archivos | Casos definidos | Ejecutados | Omitidos | Resultado |
| --- | ---: | ---: | ---: | ---: | --- |
| [Lógica de negocio del backend](logica-negocio/README.md) | 61 | 515 | 515 | 0 | 515 aprobados |
| [Controladores y seguridad](controladores-seguridad/README.md) | 29 | 109 | 109 | 0 | 109 aprobados |
| [Integración y migraciones](integracion-migraciones/README.md) | 19 | 159 | 139 | 20 | 139 aprobados, 20 omitidos |
| [Frontend](frontend/README.md) | 50 archivos de prueba | 358 | 358 | 0 | 357 aprobados, 1 fallido |

En el backend se definieron 783 casos. Se ejecutaron 763, de los cuales 763 aprobaron; se omitieron 20. No hubo fallos ni errores y la compilación finalizó correctamente. En el frontend se ejecutaron 358 casos: 357 aprobaron y uno falló porque esperaba una fecha fija distinta de la fecha del entorno. La advertencia de `HTMLCanvasElement.getContext()` no detuvo la ejecución.

## Archivos de ejecución

- [Salida de Maven para backend](ejecucion-backend.log), generada con `mvn -f backend/pom.xml test`.
- [Salida de pruebas del frontend](frontend/ejecucion-frontend.log).
- [Reporte JUnit del frontend](frontend/pruebas-frontend.xml).
- Reportes detallados de backend por [lógica de negocio](logica-negocio/reportes/), [controladores y seguridad](controladores-seguridad/reportes/) e [integración y migraciones](integracion-migraciones/reportes/).

Los comandos para repetir las pruebas son `mvn -f backend/pom.xml test` desde la raíz del repositorio y `npm test -- --watch=false` desde `frontend`. Para regenerar el JUnit del frontend se puede usar `npx ng test --watch=false --reporters=junit --output-file=../evidencias/verificacion-tecnica/frontend/pruebas-frontend.xml` desde esa carpeta.

La clasificación de suites de backend conserva la organización de esta carpeta. Las suites de integración y migración se identifican por la clasificación previa y por nombres relacionados con integración, PostgreSQL o migraciones. Los reportes individuales son la fuente para revisar cada suite.

La ejecución local se realizó el 20 de diciembre de 2026 sobre la rama `prototipo7`, basada en el commit `c58d3c57b0a09f30ca77d9b76588a5b47ae66f5d`. El árbol de trabajo tenía una modificación local en `frontend/src/app/features/contratos/pages/google-drive-page.component.html` para ocultar temporalmente un botón durante la captura de pantalla. Esa modificación se dejó intacta y no forma parte de los archivos de evidencia.
