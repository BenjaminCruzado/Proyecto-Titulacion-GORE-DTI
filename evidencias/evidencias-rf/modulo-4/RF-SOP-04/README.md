# RF-SOP-04 — Consulta del historial e interacciones de tickets

Esta carpeta reúne capturas, referencias al código y resultados de pruebas organizados por criterio. La imagen de la ficha del requisito se usó para identificar los criterios y no se adjunta como evidencia funcional.

## Evidencia por criterio

| Criterio | Evidencia y referencias | Alcance comprobado |
|---|---|---|
| **C1. Datos principales del ticket** | La [captura del detalle](captura-01-detalle-ticket-correo-anonimizado.png) muestra código, asunto, solicitante, fecha de envío, estado, prioridad, modo, técnico y categoría. La prueba frontend [`muestra los datos principales del ticket y carga sus registros de gestión`](../../../../frontend/src/app/features/soporte/pages/support-ticket-detail-page.component.spec.ts#L22) comprueba los datos principales y las solicitudes de carga. La ficha está implementada en [`support-ticket-detail-page.component.html`](../../../../frontend/src/app/features/soporte/pages/support-ticket-detail-page.component.html#L6). | Se muestra la información principal y se consultan los registros de gestión del ticket. |
| **C2. Historial de cambios** | La [captura de bitácora y notificaciones](captura-02-bitacora-correos-y-observaciones-ficticios.png) muestra eventos, fechas, responsable, cambios y notificaciones. La prueba [`presenta el historial de cambios ordenado de más reciente a más antiguo`](../../../../frontend/src/app/features/soporte/pages/support-ticket-detail-page.component.spec.ts#L164) comprueba el orden. El componente carga la bitácora y prepara el historial en [`support-ticket-detail-page.component.ts`](../../../../frontend/src/app/features/soporte/pages/support-ticket-detail-page.component.ts#L27). | La bitácora se consulta y presenta en orden cronológico inverso. La captura aporta evidencia visual de los valores y responsables. |
| **C3. Consulta de comentarios internos** | La [captura del historial de comentarios](captura-03-comentarios-internos-historial.png) muestra autor, fecha y comentario. La ficha presenta el comentario reciente en [`support-ticket-detail-page.component.html`](../../../../frontend/src/app/features/soporte/pages/support-ticket-detail-page.component.html#L47) y permite consultar la lista completa en la [modal de comentarios](../../../../frontend/src/app/features/soporte/pages/support-ticket-detail-page.component.html#L78). El componente filtra los eventos `Nota_Interna` para construir la lista visible en [`support-ticket-detail-page.component.ts`](../../../../frontend/src/app/features/soporte/pages/support-ticket-detail-page.component.ts#L30). El servicio registra las notas en la bitácora en [`SupportTicketManagementService.java`](../../../../backend/src/main/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketManagementService.java#L232). | La vista muestra el contenido interno junto con el autor y la fecha que entrega el registro de auditoría. |
| **C4. Agregar un comentario interno** | La [captura del formulario](captura-04-agregar-comentario-interno.png) muestra el ingreso del comentario. El formulario y el botón para guardar están en [`support-ticket-detail-page.component.html`](../../../../frontend/src/app/features/soporte/pages/support-ticket-detail-page.component.html#L51), y el envío se realiza en [`addComment`](../../../../frontend/src/app/features/soporte/pages/support-ticket-detail-page.component.ts#L266). La ruta backend restringe esta operación a PersonalDTI y JefeDTI en [`SupportTicketManagementController.java`](../../../../backend/src/main/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketManagementController.java#L46). La prueba de servicio [`categoriaPrioridadYComentarioInternoNoEncolanNotificaciones`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketManagementServiceTest.java#L330) invoca el registro de una nota interna y comprueba que no se encole una notificación. | El formulario permite ingresar y enviar la nota. La prueba backend cubre el flujo de servicio y que el comentario interno no genere correo. No hay una prueba frontend dedicada que envíe el formulario ni una prueba E2E de navegador en esta ejecución. |

## Pruebas ejecutadas

El 18-12-2026 se aprobaron **19 pruebas frontend** del componente de detalle y **101 pruebas backend** de gestión, controlador e integración PostgreSQL. No se realizó una prueba de navegador de extremo a extremo.

Los comandos y resultados completos están en [resultado frontend](resultado-pruebas-frontend.txt) y [resultado backend](resultado-pruebas-backend.txt). Los reportes Surefire se adjuntan en formato [texto del controlador](reporte-surefire-controlador.txt) y [XML del controlador](reporte-surefire-controlador.xml), [texto del servicio](reporte-surefire-servicio-gestion.txt) y [XML del servicio](reporte-surefire-servicio-gestion.xml), y [texto de integración PostgreSQL](reporte-surefire-integracion-postgresql.txt) y [XML de integración PostgreSQL](reporte-surefire-integracion-postgresql.xml).

## Privacidad y edición de las capturas

Los correos visibles se reemplazaron por direcciones de ejemplo bajo `example.invalid`. El comentario de prueba `easdadadas`, que aparecía en las capturas del detalle y de la modal, se sustituyó por «Se revisará la solicitud y se mantendrá informado al solicitante sobre los avances». En la captura de bitácora también se sustituyeron las observaciones de prueba `adasdad` y `asdad` por comentarios de seguimiento más realistas. La captura del formulario de ingreso se conservó sin cambios porque no contiene correos y ya mostraba un comentario comprensible.

Las tres capturas editadas se re-renderizaron, por lo que pueden presentar ligeras diferencias de tamaño, espaciado o suavizado respecto de las originales. Se conservaron los nombres y otros datos visibles que no se solicitaron anonimizar. Las capturas originales no se incluyen.


## Capturas

### C1. Detalle del ticket

![Detalle del ticket con datos principales, correo anonimizado y comentario interno ficticio](captura-01-detalle-ticket-correo-anonimizado.png)

### C2. Historial y notificaciones

![Bitácora del ticket y correos anonimizados con observaciones de seguimiento](captura-02-bitacora-correos-y-observaciones-ficticios.png)

### C3. Consulta de comentarios internos

![Modal de comentarios internos con autor, fecha y comentario de ejemplo](captura-03-comentarios-internos-historial.png)

### C4. Formulario de comentario interno

![Formulario para agregar un comentario interno al ticket](captura-04-agregar-comentario-interno.png)
