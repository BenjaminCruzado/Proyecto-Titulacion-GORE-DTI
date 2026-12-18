# RF-IND-01 — Administración de fichas de inducción

La carpeta reúne las capturas y resultados de prueba para los cuatro criterios de aceptación. La ficha del requisito se conserva como referencia documental.

## Evidencia por criterio

| Criterio | Evidencia y verificación |
|---|---|
| **C1. Crear fichas** | [El formulario de creación](captura-01-modal-agregar-ficha.png) muestra título, descripción breve, categorías opcionales, enlace externo y estado. La prueba de interfaz [permite guardar sin categoría](../../../../frontend/src/app/features/induccion/pages/induccion-page.component.spec.ts#L106). La integración cubre [creación y reutilización de categorías](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/induccion/InduccionPostgresIntegrationTest.java#L90) y [fichas con una o varias categorías, incluso sin categoría](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/induccion/InduccionPostgresIntegrationTest.java#L101). |
| **C2. Editar fichas** | [El formulario de edición](captura-02-modal-editar-ficha.png) muestra los datos existentes, las categorías asociadas y el enlace externo. La prueba de integración [edita un borrador y lo publica, manteniendo la relación con su categoría](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/induccion/InduccionPostgresIntegrationTest.java#L126). |
| **C3. Publicar, volver a borrador o eliminar** | La prueba de integración de edición cubre el cambio de borrador a publicado. [La confirmación de eliminación](captura-04-confirmacion-eliminar-ficha.png) muestra el nombre de la ficha y las opciones para confirmar o cancelar. Las pruebas de interfaz comprueban que [el borrado espera confirmación](../../../../frontend/src/app/features/induccion/pages/induccion-page.component.spec.ts#L117) y que [cancelar no elimina](../../../../frontend/src/app/features/induccion/pages/induccion-page.component.spec.ts#L139). En esta ejecución no se probó el endpoint de eliminación contra PostgreSQL ni la transición de publicada a borrador. |
| **C4. Validar datos obligatorios y enlace** | [La captura de validación](captura-03-validacion-campos-y-url.png) muestra errores para título y descripción vacíos y para una URL sin formato HTTP o HTTPS. Los controles tienen validadores en [el formulario de la página](../../../../frontend/src/app/features/induccion/pages/induccion-page.component.ts#L43). La integración de backend comprueba que [una URL externa inválida se rechaza antes de persistir](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/induccion/InduccionPostgresIntegrationTest.java#L205). La prueba frontend de esta corrida no contiene una aserción específica para los campos vacíos. |

La prueba de seguridad comprueba que el rol Practicante puede consultar fichas, pero no crear fichas ni categorías, y que PersonalDTI y JefeDTI pueden crear categorías en [InduccionControllerSecurityTest](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/induccion/InduccionControllerSecurityTest.java#L39).

## Resultados de prueba

El 18-12-2026 pasaron **10 pruebas frontend** en dos archivos y **19 pruebas backend** en cuatro clases. Total **29 aprobadas**, sin fallos, errores ni omisiones. Las pruebas PostgreSQL se ejecutaron con Testcontainers y Docker. No se ejecutó una prueba de navegador de extremo a extremo.

Consulta el [resumen de pruebas](resumen-pruebas.txt), las salidas completas de [frontend](resultado-pruebas-frontend.txt) y [backend](resultado-pruebas-backend.txt), y los reportes Surefire de [seguridad](reporte-surefire-seguridad.txt), [integración PostgreSQL](reporte-surefire-integracion-postgresql.txt), [validación de categorías](reporte-surefire-categorias.txt) y [migración](reporte-surefire-migracion-categorias.txt). Los reportes XML también están incluidos.

```powershell
npm test -- --watch=false --include src/app/features/induccion/pages/induccion-page.component.spec.ts --include src/app/features/induccion/services/induccion-api.service.spec.ts
mvn -f backend/pom.xml '-Dtest=InduccionControllerSecurityTest,InduccionPostgresIntegrationTest,InduccionServiceMissingCategoryTest,FichaInduccionV59MigrationTest' test
```

## Capturas

La ficha del requisito es documental, no evidencia funcional.

### Ficha del requisito

![Ficha RF-IND-01](captura-00-ficha-requisito-rf-ind-01.png)

### Crear ficha

![Formulario para agregar una ficha](captura-01-modal-agregar-ficha.png)

### Editar ficha

![Formulario con los datos de una ficha existente](captura-02-modal-editar-ficha.png)

### Validación de campos y enlace

![Errores de validación para campos vacíos y enlace sin formato HTTP](captura-03-validacion-campos-y-url.png)

### Confirmar eliminación

![Confirmación antes de eliminar una ficha](captura-04-confirmacion-eliminar-ficha.png)

## Privacidad y alcance

Las capturas proporcionadas no muestran direcciones de correo. Se conservaron sin edición. Esta preparación no modificó el código fuente ni los datos de la aplicación.
