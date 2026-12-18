# RF-IND-03 — Acceso a recursos externos de inducción

Esta carpeta reúne la ficha del requisito como referencia y las capturas funcionales para sus dos criterios de aceptación.

## Evidencia por criterio

| Criterio | Evidencia y verificación |
|---|---|
| **C1. Agregar o modificar un enlace externo** | [La ficha en edición](captura-01-edicion-enlace-externo.png) muestra el campo opcional con una URL HTTPS válida y el botón para guardar. La integración [envía una URL HTTPS al editar y publicar una ficha](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/induccion/InduccionPostgresIntegrationTest.java#L126). Esa prueba no comprueba directamente que el valor devuelto coincida con la URL enviada. La [validación de URLs no HTTP(S)](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/induccion/InduccionPostgresIntegrationTest.java#L205) rechaza un enlace `javascript:` antes de guardar la ficha. |
| **C2. Mostrar y abrir el recurso externo** | [El navegador muestra el sitio enlazado](captura-02-recurso-externo-abierto.png). La tarjeta ofrece “Ver recurso externo” y el enlace está configurado con `target="_blank"` y `rel="noopener noreferrer"` en [la plantilla del catálogo](../../../../frontend/src/app/features/induccion/pages/induccion-page.component.html#L66). No se ejecutó una prueba automatizada de navegador que compruebe el clic y la apertura de una pestaña nueva. |

## Resultados de prueba

El 18-12-2026 pasaron **10 pruebas frontend** en dos archivos y **9 pruebas backend** de integración PostgreSQL. Total **19 aprobadas**, sin fallos, errores ni omisiones. Las pruebas de integración se ejecutaron mediante Testcontainers y Docker.

Consulta el [resumen de pruebas](resumen-pruebas.txt), las salidas completas de [frontend](resultado-pruebas-frontend.txt) y [backend](resultado-pruebas-backend.txt), y el reporte Surefire de [integración PostgreSQL](reporte-surefire-integracion-postgresql.txt), incluido también en XML.

```powershell
npm test -- --watch=false --include src/app/features/induccion/pages/induccion-page.component.spec.ts --include src/app/features/induccion/services/induccion-api.service.spec.ts
mvn -f backend/pom.xml '-Dtest=InduccionPostgresIntegrationTest' test
```

No se ejecutó una prueba de navegador de extremo a extremo. Las pruebas frontend seleccionadas no contienen una aserción del enlace externo ni de la apertura en pestaña nueva.

## Capturas

La ficha del requisito se conserva como referencia documental.

### Ficha del requisito

![Ficha RF-IND-03](captura-00-ficha-requisito-rf-ind-03.png)

### Enlace HTTPS en una ficha editable

![Edición de ficha con el enlace externo](captura-01-edicion-enlace-externo.png)

### Recurso externo abierto

![Sitio GORE Araucanía abierto desde el recurso externo](captura-02-recurso-externo-abierto.png)

## Privacidad y alcance

Las capturas no muestran direcciones de correo y se conservaron sin edición. La preparación no modificó el código fuente ni los datos de la aplicación.
