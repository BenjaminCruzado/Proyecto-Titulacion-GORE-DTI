# Evidencias de verificación técnica automatizada

Esta carpeta conserva los reportes de ejecución de las pruebas automatizadas del prototipo y organiza los resultados por componente. Los archivos XML de Surefire y JUnit contienen el detalle por suite. Los archivos CSV facilitan la consulta de los totales.

## Resultados

| Componente | Suites | Casos definidos | Ejecutados | Omitidos | Resultado |
| --- | ---: | ---: | ---: | ---: | --- |
| [Lógica de negocio del backend](logica-negocio/README.md) | 60 | 498 | 498 | 0 | 498 aprobados |
| [Controladores y seguridad](controladores-seguridad/README.md) | 29 | 104 | 104 | 0 | 104 aprobados |
| [Integración y migraciones](integracion-migraciones/README.md) | 19 | 151 | 131 | 20 | 131 aprobados, 20 omitidos |
| [Frontend](frontend/README.md) | 48 archivos de prueba | 312 | 312 | 0 | 312 aprobados |

La ejecución del backend registró 753 casos, 0 fallos, 0 errores y 20 casos omitidos, con compilación final exitosa. Los reportes clasifican 20 casos como omitidos, por lo que no se contabilizan como aprobados. En total, 733 casos de backend se ejecutaron y aprobaron. El frontend registró 312 casos aprobados.

## Archivos de ejecución

- [Salida completa de Maven para backend](ejecucion-backend.log), generada con `mvn -f backend/pom.xml test`.
- [Salida del ejecutor de pruebas del frontend](frontend/ejecucion-frontend.log).
- [Reporte JUnit del frontend](frontend/pruebas-frontend.xml).
- [Reportes detallados del backend por categoría](logica-negocio/reportes/), [controladores y seguridad](controladores-seguridad/reportes/) e [integración y migraciones](integracion-migraciones/reportes/).

Los comandos para repetir las pruebas son `mvn -f backend/pom.xml test` desde la raíz del repositorio y `npm ci` seguido de `npm test -- --watch=false` desde `frontend`. El reporte JUnit del frontend se puede volver a generar con `npx ng test --watch=false --reporters=junit --output-file=../docs/evidencias/verificacion-tecnica/frontend/pruebas-frontend.xml` desde esa carpeta.

Los informes de backend se agrupan según el nombre de la clase de prueba. La categoría de integración y migraciones incluye las suites identificadas como pruebas de integración, PostgreSQL o migraciones. Las demás suites se distribuyen entre controladores/seguridad y lógica de negocio. Esta clasificación sirve para navegar la evidencia. Los reportes individuales son la fuente para revisar cada suite.

La salida de Maven conserva el resultado del proceso. Para compartirla públicamente, se reemplazaron las rutas locales del perfil de Windows por `%USERPROFILE%` y se redactó la contraseña aleatoria que Spring genera durante el arranque de pruebas.

La evidencia corresponde a la ejecución local sobre el estado de trabajo del repositorio en la rama `prototipo6`, basada en el commit `29b7702`. Al momento de generar estos archivos había modificaciones locales en archivos de pruebas del frontend. No se modificaron componentes de la aplicación durante esta ejecución.

