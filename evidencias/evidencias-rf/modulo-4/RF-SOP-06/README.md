# RF-SOP-06 — Visualización de métricas de atención

Esta carpeta reúne evidencia visual y automatizada para los cinco criterios del RF-SOP-06. La ficha del requisito se adjunta como referencia. No se considera evidencia funcional.

## Evidencia por criterio

| Criterio | Evidencia | Alcance y observaciones |
|---|---|---|
| **C1. Indicadores del período** | La [captura de indicadores](captura-01-indicadores-y-periodo-consultado.png) muestra el rango consultado y los totales de tickets, nuevos, en progreso, resueltos, descartados, correos descartados y tiempo medio. La prueba PostgreSQL [agrega las cohortes históricas y la carga actual](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketPostgresIntegrationTest.java#L60) y la prueba [cuenta decisiones explícitas de descarte de correos](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketPostgresIntegrationTest.java#L97). | La prueba de integración comprueba los conteos, el promedio de resolución y la separación entre tickets descartados y correos descartados. |
| **C2. Gráficos por categoría y prioridad** | Las [capturas de indicadores y distribuciones](captura-01-indicadores-y-periodo-consultado.png) y de [tendencia y distribuciones](captura-02-tendencia-y-distribuciones.png) muestran los gráficos y sus leyendas. La prueba frontend [construye datos para las gráficas](../../../../frontend/src/app/features/soporte/pages/support-dashboard-page.component.spec.ts#L41) y la integración verifica [categorías y prioridades agregadas](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketPostgresIntegrationTest.java#L82). | Las dos capturas están tomadas en posiciones de desplazamiento distintas y complementan la vista de los gráficos. |
| **C3. Evolución temporal** | La [captura de tendencia](captura-02-tendencia-y-distribuciones.png) presenta tickets creados, resueltos y correos descartados durante el período. La prueba frontend comprueba las [tres series temporales](../../../../frontend/src/app/features/soporte/pages/support-dashboard-page.component.spec.ts#L41) y la integración comprueba puntos de [creación y resolución](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketPostgresIntegrationTest.java#L93) y el [descarte explícito de correos](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketPostgresIntegrationTest.java#L119). | El gráfico incluye un tooltip visible sobre un punto sin actividad. Se conserva tal como aparece en la captura. |
| **C4. Carga y tiempos por técnico** | La [captura de gráficos por técnico](captura-03-carga-y-tiempos-por-tecnico-datos-ficticios.png) muestra la carga actual y el tiempo de resolución por responsable, además de los promedios por categoría y prioridad. La prueba frontend comprueba los [datos de carga y responsables](../../../../frontend/src/app/features/soporte/pages/support-dashboard-page.component.spec.ts#L45). Las pruebas PostgreSQL verifican el [responsable asignado y su última asignación](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketPostgresIntegrationTest.java#L140) y los [casos sin fecha de asignación confiable](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketPostgresIntegrationTest.java#L177). | El nombre “Claudia Cruzado” se reemplazó en la captura por “Camila Fuentes”. Las barras y valores se conservaron. |
| **C5. Períodos consultables** | La [captura de indicadores](captura-01-indicadores-y-periodo-consultado.png) muestra el período actual y las opciones por mes, último trimestre, año en curso y rango personalizado. Las pruebas frontend comprueban [mes actual](../../../../frontend/src/app/features/soporte/pages/support-dashboard-page.component.spec.ts#L12), [mes seleccionado](../../../../frontend/src/app/features/soporte/pages/support-dashboard-page.component.spec.ts#L19), [trimestre](../../../../frontend/src/app/features/soporte/pages/support-dashboard-page.component.spec.ts#L24), [año y rango personalizado](../../../../frontend/src/app/features/soporte/pages/support-dashboard-page.component.spec.ts#L29) y [validación de rangos](../../../../frontend/src/app/features/soporte/pages/support-dashboard-page.component.spec.ts#L36). El servicio API prueba el envío de [fechas inclusivas](../../../../frontend/src/app/features/soporte/services/support-dashboard-api.service.spec.ts#L12). | La captura muestra el mes actual. Los demás períodos están cubiertos por pruebas automatizadas. |

## Pruebas ejecutadas

El 18-12-2026 pasaron **8 pruebas frontend** en dos archivos y **8 pruebas backend** seleccionadas en tres clases. También pasó la prueba de seguridad que permite consultar el dashboard a un usuario con rol habilitado en [SupportTicketSecurityTest](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketSecurityTest.java#L42). El entorno frontend mostró el aviso de que `HTMLCanvasElement.getContext()` no está implementado. Las pruebas comprobaron los datos de las gráficas, no su renderizado real en un navegador. No se ejecutó una prueba de navegador de extremo a extremo.

Los registros completos están en [resultado frontend](resultado-pruebas-frontend.txt) y [resultado backend](resultado-pruebas-backend.txt). Los reportes Surefire de servicio, integración PostgreSQL y seguridad se adjuntan en XML y texto.

```powershell
npm test -- --watch=false --include src/app/features/soporte/pages/support-dashboard-page.component.spec.ts --include src/app/features/soporte/services/support-dashboard-api.service.spec.ts
mvn -f backend/pom.xml '-Dtest=SupportTicketDashboardServiceTest,SupportTicketPostgresIntegrationTest#dashboardAggregatesHistoricalCohortsAndCurrentWorkloadWithoutCountingDiscardedOrReopenedAsResolved+dashboardCountsOnlyExplicitEmailDiscardDecisionsAndKeepsTheirDecisionDateSeparateFromTicketDiscard+technicianResolutionAverageUsesAssignedOwnerAndLastAssignmentInsteadOfExecutorOrCreationDate+ownerAverageExcludesResolutionWithoutTrustworthyAssignmentDateAndReportsItsCount,SupportTicketSecurityTest#dashboardAllowsPractitionerReadOnly' test
```

## Privacidad y edición

La captura de gráficos por técnico se regeneró para sustituir el nombre señalado por uno ficticio. Este cambio puede producir ligeras diferencias de escala, espaciado o suavizado respecto de la captura original. No se alteraron los valores ni las barras del gráfico. No había correos visibles en las capturas.

La ficha del requisito se conserva sin editar como referencia. Las capturas originales de la interfaz no se incluyen en esta carpeta.

## Capturas

### C1 y C5. Indicadores y período consultado

![Totales del dashboard, rango actual y gráficos por categoría y prioridad](captura-01-indicadores-y-periodo-consultado.png)

### C2 y C3. Distribuciones y tendencia temporal

![Leyendas de las distribuciones y evolución de tickets creados, resueltos y correos descartados](captura-02-tendencia-y-distribuciones.png)

### C4. Carga actual y tiempo de resolución por técnico

![Carga actual y promedios por técnico, categoría y prioridad con nombre ficticio](captura-03-carga-y-tiempos-por-tecnico-datos-ficticios.png)

