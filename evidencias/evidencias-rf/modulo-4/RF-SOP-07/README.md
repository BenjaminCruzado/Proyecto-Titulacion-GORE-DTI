# RF-SOP-07 — Seguimiento visual de SLA

Esta carpeta organiza capturas y pruebas para los cuatro criterios del RF-SOP-07. La ficha del requisito se adjunta como referencia y no se considera evidencia funcional.

## Evidencia por criterio

| Criterio | Evidencia | Alcance y observaciones |
|---|---|---|
| **C1. Grupos de alertas** | Las capturas de [alertas en tickets](captura-01-grupos-alerta-y-filtro-tecnico.png) y [Resolución incumplida](captura-02-filtro-resolucion-incumplida-correo-anonimizado.png) muestran los grupos de asignación y resolución preventivos e incumplidos con sus contadores. La prueba frontend [presenta los tipos de alerta, sus cantidades y enlaces](../../../../frontend/src/app/features/soporte/components/support-alerts-panel.component.spec.ts#L15). Las pruebas backend cubren los [umbrales de asignación](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportSlaServiceTest.java#L23) y el [reloj de resolución preventiva e incumplida](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportSlaServiceTest.java#L52). | Las imágenes muestran las cantidades observadas en la interfaz durante la captura. |
| **C2. Lista filtrada por alerta** | La tercera captura proporcionada, guardada como [resultado del filtro Resolución incumplida](captura-02-filtro-resolucion-incumplida-correo-anonimizado.png), conserva `Resolución incumplida` seleccionada y la fila resultante. La prueba frontend [enlaza cada grupo con el filtro correspondiente](../../../../frontend/src/app/features/soporte/components/support-alerts-panel.component.spec.ts#L15) y [reconoce el filtro de resolución incumplida en la tabla](../../../../frontend/src/app/features/soporte/pages/support-tickets-page.component.spec.ts#L26). El servicio backend [devuelve solo los tickets que coinciden con el tipo de alerta](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportSlaServiceTest.java#L65). | La captura editada conserva el grupo seleccionado y el ticket visible. El correo del solicitante y el nombre de Claudia se sustituyeron por datos ficticios. |
| **C3. Consulta y modificación de parámetros SLA** | La [configuración de solo lectura](captura-03-configuracion-sla-lectura.png) muestra el plazo inicial, el umbral preventivo y los plazos de resolución por prioridad. La [vista de edición](captura-05-edicion-parametros-sla.png) muestra los controles para modificar esos valores. La prueba frontend [edita y guarda la configuración](../../../../frontend/src/app/features/soporte/pages/support-sla-configuration-page.component.spec.ts#L19) y la prueba de [actualización por API](../../../../frontend/src/app/features/soporte/services/support-sla-api.service.spec.ts#L10) cubren el envío de cambios. La prueba de seguridad verifica acceso de consulta para JefeDTI y restringe el acceso de Practicante en [SupportTicketSecurityTest](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketSecurityTest.java#L109). | Las capturas muestran los valores actuales y los campos editables. No se guardó ningún cambio desde las capturas. |
| **C4. Historial de modificaciones** | La [auditoría de cambios SLA](captura-04-historial-cambios-sla.png) muestra responsable, fecha y hora, parámetro modificado y valores anterior y nuevo. Las pruebas frontend comprueban que [guardar actualiza y refresca el historial](../../../../frontend/src/app/features/soporte/pages/support-sla-configuration-page.component.spec.ts#L26) y que [la auditoría se consulta al abrirla](../../../../frontend/src/app/features/soporte/pages/support-sla-configuration-page.component.spec.ts#L36). Las pruebas backend cubren la [auditoría con valores anterior y nuevo](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportSlaServiceTest.java#L72) y la [persistencia atómica de configuración e historial](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketPostgresIntegrationTest.java#L893). | La tabla evidencia responsable, fecha, parámetro y ambos valores. |

## Pruebas ejecutadas

El 18-12-2026 pasaron **31 pruebas frontend** en cinco archivos y **10 pruebas backend** seleccionadas en tres clases. No se ejecutó una prueba de navegador de extremo a extremo.

El [resumen de verificación](resumen-pruebas.txt) consolida los resultados. Los registros completos están en [resultado frontend](resultado-pruebas-frontend.txt) y [resultado backend](resultado-pruebas-backend.txt). Los reportes Surefire de [servicio SLA](reporte-surefire-servicio-sla.txt), [integración PostgreSQL](reporte-surefire-integracion-postgresql.txt) y [seguridad](reporte-surefire-seguridad.txt) también están incluidos en XML y texto.

```powershell
npm test -- --watch=false --include src/app/features/soporte/components/support-alerts-panel.component.spec.ts --include src/app/features/soporte/pages/support-tickets-page.component.spec.ts --include src/app/features/soporte/pages/support-sla-configuration-page.component.spec.ts --include src/app/features/soporte/services/support-sla-api.service.spec.ts --include src/app/features/soporte/pages/support-dashboard-navigation.spec.ts
mvn -f backend/pom.xml '-Dtest=SupportSlaServiceTest,SupportTicketPostgresIntegrationTest#slaSettingsAndAuditCommitTogetherAndRollbackTogether+v58CreatesOnlyMissingSlaDefaultsAndAUniqueGlobalAlertConfiguration,SupportTicketSecurityTest#slaConfigurationIsDtiOnlyAndAlertSummaryIsReadOnlyForPractitioner' test
```

## Privacidad y edición de capturas

En la tercera captura, el correo visible se reemplazó por `solicitante@example.invalid` y el nombre “Claudia Cruzado” por “Camila Fuentes”. Las demás capturas no contienen correos que requieran anonimización. La imagen editada se regeneró y puede presentar ligeras diferencias de escala, espaciado o suavizado. Se conservaron el grupo de alerta seleccionado y la fila resultante. No se modificaron el sistema ni sus datos.

La ficha del requisito se conserva como referencia. Las capturas originales de la interfaz no se incluyen en esta carpeta.

## Capturas

### C1. Grupos de alertas y filtro de técnico

![Grupos de alertas SLA y filtro por técnico](captura-01-grupos-alerta-y-filtro-tecnico.png)

### C1 y C2. Resolución incumplida seleccionada

![Lista filtrada por Resolución incumplida con correo y técnico anonimizados](captura-02-filtro-resolucion-incumplida-correo-anonimizado.png)

### C3. Consulta de parámetros SLA

![Configuración SLA en modo de consulta](captura-03-configuracion-sla-lectura.png)

### C4. Historial de cambios

![Auditoría de cambios con responsable, fecha, valor anterior y valor nuevo](captura-04-historial-cambios-sla.png)

### C3. Edición de parámetros

![Campos para editar los parámetros SLA](captura-05-edicion-parametros-sla.png)

