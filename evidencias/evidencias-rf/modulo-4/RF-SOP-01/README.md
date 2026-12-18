# RF-SOP-01 — Creación automatizada de tickets desde correos electrónicos

Esta carpeta reúne capturas, referencias al código y resultados de pruebas organizados por criterio de aceptación. La ficha del requisito se usó para orientar la evidencia y no se adjunta como evidencia funcional.

## Evidencia por criterio

| Criterio | Evidencia, código y pruebas | Alcance comprobado |
|---|---|---|
| **C1. Tickets procesados en el listado** | La [captura del listado](captura-01-listado-tickets-asunto-remitente-ficticios.png) muestra código, asunto, remitente, fecha de envío y estado. Las pruebas frontend [`presenta tickets y navega al detalle desde la fila`](../../../../frontend/src/app/features/soporte/pages/support-tickets-page.component.spec.ts#L39) y [`muestra el correo original sin un texto sustituto cuando el solicitante no está asociado`](../../../../frontend/src/app/features/soporte/pages/support-tickets-page.component.spec.ts#L43) cubren los datos de la tabla. La prueba PostgreSQL [`pendingUnassociatedMessagesCreateTicketsInsteadOfRemainingInManualReview`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketPostgresIntegrationTest.java#L546) comprueba el procesamiento de mensajes no asociados que terminan como tickets. | El listado presenta tickets disponibles junto con los campos solicitados. El procesamiento de correo se prueba con integración a PostgreSQL. |
| **C2. Consulta de correos por revisar** | La [captura de la bandeja](captura-02-correo-pendiente-asunto-remitente-ficticios.png) muestra remitente, asunto, fecha de recepción y el acceso «Revisar contenido». La prueba [`muestra el contenido de revisión como texto y permite reintentar un mensaje fallido`](../../../../frontend/src/app/features/soporte/pages/support-tickets-page.component.spec.ts#L100) abre el contenido y verifica que se presenta como texto. La ficha del contenido está en [`support-tickets-page.component.html`](../../../../frontend/src/app/features/soporte/pages/support-tickets-page.component.html#L39). | La prueba frontend cubre la apertura y lectura del cuerpo del correo. No se incluye una captura separada con el cuerpo desplegado. |
| **C3. Asociar el correo o crear un ticket** | La [captura de revisión](captura-02-correo-pendiente-asunto-remitente-ficticios.png) muestra la acción de asociar y crear. La [captura del formulario](captura-03-creacion-ticket-desde-correo-ficticio.png) muestra el correo del solicitante y el asunto que se usarían para la creación. La prueba frontend [`prefills and submits manual ticket creation while preserving the original email`](../../../../frontend/src/app/features/soporte/pages/support-tickets-page.component.spec.ts#L131) comprueba el envío. Las pruebas backend [`associationStoresActorAndRoutesMessageThroughExistingProcessor`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketIngestionReviewServiceTest.java#L19), [`manualCreationPreservesOriginalMessageAndRejectsDuplicateCreation`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketPostgresIntegrationTest.java#L385) y [`aUniqueExistingTicketCodeAssociatesTheMessageInsteadOfCreatingAnotherTicket`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketPostgresIntegrationTest.java#L486) cubren ambas decisiones. | Se comprueba la asociación a un ticket y la creación manual sin duplicar el correo, preservando el mensaje original. |
| **C4. Descartar un correo por revisar** | La [captura de la bandeja](captura-02-correo-pendiente-asunto-remitente-ficticios.png) muestra el motivo obligatorio y la acción para descartar. La prueba frontend [`exige motivo para ignorar incluso en la interfaz`](../../../../frontend/src/app/features/soporte/pages/support-tickets-page.component.spec.ts#L126) valida el requisito del motivo. La prueba PostgreSQL [`discardRecordsActorReasonAndQueuesTheDiscardedGmailLabel`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketPostgresIntegrationTest.java#L407) comprueba el registro de actor y motivo, además de la etiqueta de descarte. | El descarte requiere motivo, registra quién tomó la decisión y deja la etiqueta de Gmail en cola para sincronizar. |

La bandeja se habilita para PersonalDTI y JefeDTI en [`SupportTicketIngestionReviewController`](../../../../backend/src/main/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketIngestionReviewController.java#L23). La prueba de seguridad [`manualIngestionReviewIsRestrictedAndDecisionRequiresCsrf`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketSecurityTest.java#L60) cubre el acceso y las decisiones. La interfaz también oculta la revisión al rol Practicante en la prueba [`oculta revisión y reinicio y no consulta sus endpoints para Practicante`](../../../../frontend/src/app/features/soporte/pages/support-tickets-page.component.spec.ts#L17).

## Pruebas ejecutadas

El 18-12-2026 se aprobaron **28 pruebas frontend** en dos archivos y **79 pruebas backend** de revisión manual, integración PostgreSQL y seguridad. No se ejecutó una prueba E2E en navegador.

Los comandos y resultados completos están en [resultado frontend](resultado-pruebas-frontend.txt) y [resultado backend](resultado-pruebas-backend.txt). Se adjuntan los reportes Surefire en formato [texto de revisión manual](reporte-surefire-revision-manual.txt) y [XML](reporte-surefire-revision-manual.xml), [texto de integración PostgreSQL](reporte-surefire-integracion-postgresql.txt) y [XML](reporte-surefire-integracion-postgresql.xml), y [texto de seguridad](reporte-surefire-seguridad.txt) y [XML](reporte-surefire-seguridad.xml).

## Capturas

### C1. Listado de tickets procesados

![Listado de tickets con asuntos y remitentes ficticios](captura-01-listado-tickets-asunto-remitente-ficticios.png)

### C2. Bandeja de revisión manual

![Correo por revisar con asunto y remitente ficticios](captura-02-correo-pendiente-asunto-remitente-ficticios.png)

### C3. Crear un ticket desde el correo

![Formulario de creación con correo y asunto ficticios](captura-03-creacion-ticket-desde-correo-ficticio.png)

## Privacidad y edición

Los asuntos y remitentes visibles se reemplazaron por datos ficticios. Todas las direcciones de correo visibles, incluso las que aparecían detrás de los modales, usan el dominio reservado `example.invalid`. Se conservaron códigos de ticket, fechas y elementos de interfaz necesarios para contextualizar las capturas. Las tres imágenes editadas se re-renderizaron, por lo que puede haber leves diferencias de tamaño, espaciado o suavizado respecto de los originales. No se incluyen las imágenes originales.
