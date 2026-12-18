# RF-IND-02 — Consulta de fichas de inducción publicadas

Esta carpeta reúne las capturas y las pruebas relacionadas con los cuatro criterios de aceptación. La ficha del requisito se conserva como referencia documental.

## Evidencia por criterio

| Criterio | Evidencia y verificación |
|---|---|
| **C1. Catálogo de fichas publicadas** | [La vista del catálogo](captura-01-catalogo-publicado.png) muestra título, descripción breve y categorías asociadas. El backend limita la vista de consulta a fichas publicadas dentro de [la prueba de categorías](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/induccion/InduccionPostgresIntegrationTest.java#L101). La prueba de seguridad [impide que Practicante cree fichas o categorías](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/induccion/InduccionControllerSecurityTest.java#L39). |
| **C2. Búsqueda por texto** | [La búsqueda “segu”](captura-02-busqueda-texto.png) devuelve la ficha “Buenas prácticas de seguridad informática”. La consulta del repositorio compara texto con título y descripción breve en [FichaInduccionJpaRepository](../../../../backend/src/main/java/cl/gorearaucania/dti/modules/induccion/repository/FichaInduccionJpaRepository.java#L41). No hay una prueba automatizada específica de coincidencia por texto en el conjunto ejecutado. |
| **C3. Filtro por categoría y fichas sin categoría** | [El filtro “Carpetas Compartidas”](captura-04-filtro-categoria.png) muestra la ficha asociada. [El filtro “Sin categoría”](captura-03-sin-categoria-sin-resultados.png) muestra el estado vacío observado en la interfaz. La prueba frontend comprueba que la API envía por separado los filtros de categoría y sin categoría en [InduccionApiService](../../../../frontend/src/app/features/induccion/services/induccion-api.service.spec.ts#L18). La integración valida ambos tipos de filtro y evita duplicados cuando una ficha tiene varias categorías en [InduccionPostgresIntegrationTest](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/induccion/InduccionPostgresIntegrationTest.java#L101). |
| **C4. Sin resultados y paginación** | La [captura de estado vacío](captura-03-sin-categoria-sin-resultados.png) muestra el mensaje cuando no hay fichas coincidentes. La vista dibuja controles de página cuando `totalPaginas > 1` en [la plantilla del catálogo](../../../../frontend/src/app/features/induccion/pages/induccion-page.component.html#L80). Las capturas proporcionadas muestran menos fichas que el tamaño de página configurado, por lo que no se ve la paginación. No hay una prueba automatizada del catálogo con más de una página en esta ejecución. |

## Resultados de prueba

El 18-12-2026 pasaron **10 pruebas frontend** en dos archivos y **13 pruebas backend** en dos clases. Total **23 aprobadas**, sin fallos, errores ni omisiones. La integración PostgreSQL se ejecutó mediante Testcontainers y Docker. No se ejecutó una prueba de navegador de extremo a extremo.

Consulta el [resumen de pruebas](resumen-pruebas.txt), las salidas completas de [frontend](resultado-pruebas-frontend.txt) y [backend](resultado-pruebas-backend.txt), y los reportes Surefire de [integración PostgreSQL](reporte-surefire-integracion-postgresql.txt) y [seguridad](reporte-surefire-seguridad.txt). También se incluyen los reportes XML.

```powershell
npm test -- --watch=false --include src/app/features/induccion/pages/induccion-page.component.spec.ts --include src/app/features/induccion/services/induccion-api.service.spec.ts
mvn -f backend/pom.xml '-Dtest=InduccionControllerSecurityTest,InduccionPostgresIntegrationTest' test
```

## Capturas

La ficha del requisito se conserva como referencia y no cuenta como evidencia funcional.

### Ficha del requisito

![Ficha RF-IND-02](captura-00-ficha-requisito-rf-ind-02.png)

### Catálogo publicado

![Catálogo de fichas publicadas con título, descripción y categorías](captura-01-catalogo-publicado.png)

### Búsqueda por texto

![Resultado de búsqueda por título](captura-02-busqueda-texto.png)

### Filtro sin categoría y estado vacío

![Filtro sin categoría con mensaje de resultados vacíos](captura-03-sin-categoria-sin-resultados.png)

### Filtro por categoría

![Filtro de categoría Carpetas Compartidas](captura-04-filtro-categoria.png)

## Privacidad y alcance

Las capturas no muestran direcciones de correo y se conservaron sin editar. La preparación no modificó el código fuente ni los datos de la aplicación.

