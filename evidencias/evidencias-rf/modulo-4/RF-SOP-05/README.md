# RF-SOP-05 — Notificaciones por correo de eventos del ticket

Esta carpeta organiza la evidencia visual y automatizada para los cinco criterios del RF-SOP-05. La ficha del requisito se adjunta como referencia. No constituye evidencia funcional.

## Evidencia por criterio

| Criterio | Evidencia | Alcance y observaciones |
|---|---|---|
| **C1. Avisos al asignar o reasignar** | La [confirmación de asignación](captura-01-confirmacion-asignacion-nombre-ficticio.png) muestra el modo Normal y explica que se notificará a Soporte, al técnico asignado y al solicitante. Las pruebas frontend de [confirmación de asignación](../../../../frontend/src/app/features/soporte/pages/support-tickets-page.component.spec.ts#L68) y backend de [asignación normal](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketManagementServiceTest.java#L50), [asignación interna](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketManagementServiceTest.java#L58), [reasignación normal](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketManagementServiceTest.java#L75) y [reasignación interna](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketManagementServiceTest.java#L85) comprueban los destinatarios según el modo. | La captura prueba la explicación previa para una asignación en modo Normal. Las pruebas de servicio cubren Normal e Interno, tanto en asignación como en reasignación. |
| **C2. Confirmación de resolución en modo Normal** | El [detalle del ticket](captura-02-detalle-resolucion-comentario-realista.png) muestra el campo de solución y el control de confirmación. La [confirmación de resolución](captura-04-confirmacion-resolucion-eventos-previos.png) presenta el texto que se enviará y la acción para resolver y notificar. Las pruebas frontend de [apertura del formulario](../../../../frontend/src/app/features/soporte/pages/support-ticket-detail-page.component.spec.ts#L28) y [resolución desde la tabla](../../../../frontend/src/app/features/soporte/pages/support-tickets-page.component.spec.ts#L76), además de las pruebas backend de [resolución Normal con destinatarios y solución](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketManagementServiceTest.java#L282) y [solución obligatoria](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketManagementServiceTest.java#L301), cubren el flujo. | Las capturas muestran el formulario vacío y la confirmación previa. La prueba de servicio verifica el envío de la solución al solicitante, al técnico actual y a Soporte. |
| **C3. Reapertura en modo Normal** | La [confirmación de reapertura](captura-03-confirmacion-reapertura-correo-anonimizado.png) muestra el comentario obligatorio vacío y el botón deshabilitado hasta ingresarlo. Las pruebas backend de [reapertura Normal](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketManagementServiceTest.java#L307) y [reapertura Interna](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketManagementServiceTest.java#L314) verifican las notificaciones según el modo. | Se evidencia visualmente la confirmación antes de enviar. La prueba backend comprueba destinatarios y contenido de la notificación. |
| **C4. Selección de acontecimientos anteriores** | La [confirmación de resolución](captura-04-confirmacion-resolucion-eventos-previos.png) presenta el acontecimiento anterior con una casilla de selección. La prueba frontend [selecciona y confirma acontecimientos](../../../../frontend/src/app/features/soporte/pages/support-ticket-detail-page.component.spec.ts#L95) y la prueba de [decisión cronológica](../../../../frontend/src/app/features/soporte/pages/support-ticket-detail-page.component.spec.ts#L105) ejercitan la selección. Las pruebas backend cubren [solicitar decisión](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketManagementServiceTest.java#L145), [incluir eventos en orden](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketManagementServiceTest.java#L155), [continuar sin incluir los anteriores](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketManagementServiceTest.java#L166) y [resolver junto con la selección](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketManagementServiceTest.java#L175). | La casilla aparece desmarcada en la captura. La acción de marcarla y confirmar está comprobada por las pruebas automatizadas. |
| **C5. Historial y estado de notificaciones** | El [historial de auditoría y notificaciones](captura-05-historial-notificaciones-correos-ficticios.png) muestra eventos, destinatarios, estados, fechas y cantidad de intentos. La prueba frontend de [reintento sin duplicar notificación](../../../../frontend/src/app/features/soporte/pages/support-ticket-detail-page.component.spec.ts#L137), las pruebas backend de [reintento de una fila fallida](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketManagementServiceTest.java#L269), [recuperación del mensaje aceptado por Gmail](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketNotificationDispatcherTest.java#L28), [evitar reenvío cuando el resultado es incierto](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketNotificationDispatcherTest.java#L37) y [reintento de la misma fila de salida](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketChannelRecoveryServiceTest.java#L37) cubren recuperación y conciliación. | La captura muestra ejemplos pendientes y enviados. No muestra una notificación fallida con el botón de reintento. Esa acción se acredita mediante pruebas automatizadas. |

## Pruebas ejecutadas

El 18-12-2026 pasaron **47 pruebas frontend** distribuidas en tres archivos de especificación y **113 pruebas backend** en cinco clases. No se ejecutó una prueba de navegador de extremo a extremo.

El registro de [pruebas frontend](resultado-pruebas-frontend.txt) contiene el resultado completo. El [registro de pruebas backend](resultado-pruebas-backend.txt) conserva la salida de Maven. Los reportes Surefire individuales están en XML y texto para [servicio de gestión](reporte-surefire-servicio-gestion.xml), [despachador de notificaciones](reporte-surefire-despachador-notificaciones.xml), [recuperación del canal](reporte-surefire-recuperacion-canal.xml), [integración PostgreSQL](reporte-surefire-integracion-postgresql.xml) y [seguridad](reporte-surefire-seguridad.xml).

Los comandos utilizados fueron los siguientes.

```powershell
npm test -- --watch=false --include src/app/features/soporte/pages/support-ticket-detail-page.component.spec.ts --include src/app/features/soporte/pages/support-tickets-page.component.spec.ts --include src/app/features/soporte/services/support-ticket-api.service.spec.ts
mvn -f backend/pom.xml '-Dtest=SupportTicketManagementServiceTest,SupportTicketNotificationDispatcherTest,SupportTicketChannelRecoveryServiceTest,SupportTicketPostgresIntegrationTest,SupportTicketSecurityTest' test
```

## Privacidad y edición de las capturas

En las capturas editadas, Claudia fue sustituida por el nombre ficticio **Camila Fuentes Rojas** y los correos visibles se cambiaron por direcciones bajo `example.invalid`. Los comentarios de prueba sin sentido se reemplazaron por notas de seguimiento comprensibles. No se modificó el sistema ni sus datos.

Las capturas editadas se regeneraron para cambiar estos textos y pueden presentar ligeras diferencias de escala, espaciado o suavizado respecto de las originales. Se mantuvieron los estados visibles de los controles. Los campos obligatorios vacíos de asignación, del formulario de resolución y de reapertura conservan sus acciones deshabilitadas. La confirmación de resolución mantiene la solución escrita y el botón habilitado. La casilla de acontecimientos anteriores sigue desmarcada en esa captura.

La captura de la ficha del requisito se conserva sin editar como referencia. Las capturas originales de la interfaz no se incluyen en esta carpeta.

## Capturas

### C1. Confirmación de asignación

![Confirmación de asignación con técnico ficticio](captura-01-confirmacion-asignacion-nombre-ficticio.png)

### C2. Detalle de resolución

![Formulario de solución y comentario interno de seguimiento](captura-02-detalle-resolucion-comentario-realista.png)

### C3. Confirmación de reapertura

![Modal de reapertura con correo anonimizado y comentario obligatorio](captura-03-confirmacion-reapertura-correo-anonimizado.png)

### C2 y C4. Confirmación de resolución y evento anterior

![Confirmación de resolución con acontecimiento anterior seleccionable](captura-04-confirmacion-resolucion-eventos-previos.png)

### C5. Historial y notificaciones

![Auditoría e historial de correos con direcciones ficticias](captura-05-historial-notificaciones-correos-ficticios.png)

