# RF-SOP-02 — Asignación de técnico responsable, categorización y gestión de estados

Esta carpeta reúne evidencia por criterio de aceptación. Incluye capturas funcionales, referencias al código y pruebas automatizadas, además de los reportes de ejecución. La imagen de la ficha del requisito se usó para transcribir los criterios y no se adjunta como evidencia funcional.

## Ejecución de pruebas

Desde `frontend`:

```powershell
npm test -- --watch=false --include src/app/features/soporte/pages/support-tickets-page.component.spec.ts --include src/app/features/soporte/pages/support-ticket-detail-page.component.spec.ts
```

Desde la raíz del repositorio:

```powershell
mvn -f backend/pom.xml "-Dtest=SupportTicketManagementServiceTest,SupportTicketPostgresIntegrationTest,SupportTicketManagementControllerTest" test
```

La ejecución registrada el 18-12-2026 en `prototipo7` aprobó 38 pruebas frontend en 2 archivos y 101 pruebas backend, sin fallas, errores ni omisiones. Las pruebas frontend usan servicios simulados. La integración backend ejecuta 63 pruebas con PostgreSQL mediante Testcontainers. No se realizó una prueba de navegador de extremo a extremo.

## Evidencia por criterio

<table width="100%">
  <thead>
    <tr><th width="168">Criterio</th><th width="822">Pruebas, código y evidencia</th><th width="275">Resultado y alcance comprobado</th></tr>
  </thead>
  <tbody>
    <tr>
      <td width="168"><strong>C1. Consulta y cambio de categoría</strong></td>
      <td width="822">La <a href="captura-02-detalle-categoria-comentario-datos-ficticios.png">captura del detalle</a> muestra la categoría y su selector. El guardado desde la ficha está en <a href="../../../../frontend/src/app/features/soporte/pages/support-ticket-detail-page.component.ts#L133"><code>saveCategory</code></a>. La prueba backend <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketManagementServiceTest.java#L330"><code>categoriaPrioridadYComentarioInternoNoEncolanNotificaciones</code></a> ejercita el cambio de categoría y la bitácora asociada.</td>
      <td width="275">PersonalDTI o JefeDTI puede consultar y cambiar la categoría desde la ficha. El servicio registra el cambio en la bitácora.</td>
    </tr>
    <tr>
      <td width="168"><strong>C2. Consulta y cambio de prioridad</strong></td>
      <td width="822">La <a href="captura-01-listado-prioridad-datos-ficticios.png">captura de la tabla</a> muestra el menú de prioridad abierto. La prueba frontend <a href="../../../../frontend/src/app/features/soporte/pages/support-tickets-page.component.spec.ts#L59"><code>guarda categoría y prioridad al cambiar el selector de la tabla sin pedir confirmación</code></a> verifica el envío del cambio. La prueba backend <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketManagementServiceTest.java#L330"><code>categoriaPrioridadYComentarioInternoNoEncolanNotificaciones</code></a> cubre el cambio de prioridad.</td>
      <td width="275">La tabla permite seleccionar y guardar una prioridad para el ticket. El cambio queda disponible para consulta en la bitácora.</td>
    </tr>
    <tr>
      <td width="168"><strong>C3. Asignación y reasignación de técnico</strong></td>
      <td width="822">Las capturas muestran el <a href="captura-03-confirmacion-asignacion.png">diálogo de confirmación</a> y la <a href="captura-04-seleccion-tecnico.png">selección de técnico</a>. La prueba frontend <a href="../../../../frontend/src/app/features/soporte/pages/support-tickets-page.component.spec.ts#L68"><code>exige categoría y prioridad antes de seleccionar técnico y confirma la asignación antes de enviar</code></a> verifica el flujo de la tabla. En backend, <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketManagementServiceTest.java#L95"><code>asignacionInicialExigePrioridadYComentario</code></a>, <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketManagementServiceTest.java#L102"><code>asignacionCompletaLaCategoriaAntesDeAsignarTecnico</code></a> y <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketManagementServiceTest.java#L75"><code>reasignacionNormalNotificaSolicitanteNuevoTecnicoYSoporteSinExponerComentario</code></a> cubren las reglas de asignación y reasignación.</td>
      <td width="275">La asignación solicita categoría, prioridad y comentario antes de confirmar. El servicio completa la categoría cuando corresponde y valida los requisitos antes de guardar el técnico.</td>
    </tr>
    <tr>
      <td width="168"><strong>C4. Transiciones de estado</strong></td>
      <td width="822">La <a href="captura-05-detalle-acciones-comentario-datos-ficticios.png">captura del detalle</a> muestra la acción de resolver en un ticket en progreso. La ficha presenta además las acciones según el estado en <a href="../../../../frontend/src/app/features/soporte/pages/support-ticket-detail-page.component.html#L34"><code>support-ticket-detail-page.component.html</code></a>, y la regla de transiciones está en <a href="../../../../frontend/src/app/features/soporte/pages/support-ticket-detail-page.component.ts#L267"><code>canTransition</code></a>. La prueba frontend <a href="../../../../frontend/src/app/features/soporte/pages/support-ticket-detail-page.component.spec.ts#L28"><code>abre el formulario de resolución al pulsar el botón y ofrece cancelar o confirmar</code></a> y las pruebas backend <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketManagementServiceTest.java#L301"><code>resolucionRequiereSolucion</code></a>, <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketManagementServiceTest.java#L307"><code>reaperturaNormalNotificaSolicitanteTecnicoActualYSoporte</code></a> y <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketManagementServiceTest.java#L342"><code>descartarYRecuperarExigenComentario</code></a> comprueban las acciones y sus validaciones.</td>
      <td width="275">Las acciones disponibles dependen del estado actual. Resolver exige registrar una solución. Descartar, reabrir y recuperar aplican las transiciones previstas y solicitan comentario cuando corresponde.</td>
    </tr>
    <tr>
      <td width="168"><strong>C5. Historial de cambios</strong></td>
      <td width="822">La <a href="captura-06-auditoria-notificaciones-datos-ficticios.png">captura de bitácora y notificaciones</a> muestra eventos, fechas, responsable, valores y destinatarios de ejemplo. La prueba frontend <a href="../../../../frontend/src/app/features/soporte/pages/support-ticket-detail-page.component.spec.ts#L164"><code>presenta el historial de cambios ordenado de más reciente a más antiguo</code></a> verifica el orden visible. La consulta en <a href="../../../../backend/src/main/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketManagementRepository.java#L474"><code>SupportTicketManagementRepository.audit</code></a> recupera evento, responsable, valores, nota y fecha. <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketManagementControllerTest.java#L13"><code>obtainsAuditActorFromAuthenticatedPrincipal</code></a> comprueba el actor autenticado, y la integración <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketPostgresIntegrationTest.java#L928"><code>managementChangeRollsBackWhenAuditInsertFails</code></a> verifica que el cambio y su bitácora se confirmen juntos.</td>
      <td width="275">La ficha presenta los cambios en orden cronológico con actor y valores modificados cuando existen. La prueba de integración comprueba la atomicidad del cambio y su registro de auditoría.</td>
    </tr>
  </tbody>
</table>

## Capturas

La ficha del requisito no se incluye entre las capturas funcionales.

### C1. Categoría en la ficha

![Ficha del ticket con el selector de categoría abierto](captura-02-detalle-categoria-comentario-datos-ficticios.png)

### C2. Prioridad en la tabla

![Tabla de tickets con el menú de prioridad abierto y el correo del solicitante anonimizado](captura-01-listado-prioridad-datos-ficticios.png)

### C3. Asignación

![Diálogo para confirmar la asignación de técnico con categoría y comentario requeridos](captura-03-confirmacion-asignacion.png)

![Lista de técnicos disponibles para asignar al ticket](captura-04-seleccion-tecnico.png)

### C4. Estado y comentario interno

![Detalle del ticket con la acción de resolver y un comentario interno creíble](captura-05-detalle-acciones-comentario-datos-ficticios.png)

### C5. Bitácora y notificaciones

![Historial de cambios y notificaciones con correos de destinatario y copia ficticios](captura-06-auditoria-notificaciones-datos-ficticios.png)

## Datos ficticios en las capturas

En las capturas 01, 02 y 05, el correo del solicitante `b.cruzado01@ufromail.cl` se sustituyó por `solicitante@example.invalid`. En las capturas 02 y 05, el comentario interno «easdadadas» se reemplazó por «Se revisará el tiempo de respuesta y se mantendrá seguimiento del ticket». En la captura 06, los correos visibles en los campos Para y CC se reemplazaron por direcciones bajo `example.invalid`. Las capturas editadas se re-renderizaron para proteger esos datos, así que sus dimensiones y espaciados pueden diferir ligeramente de los originales. No se incluyen las versiones originales de estas capturas. Los nombres visibles en la interfaz se conservaron, ya que el cambio solicitado se limitó a los correos y al comentario indicado.

## Reportes de ejecución

- [Resumen de pruebas frontend](resultado-pruebas-frontend.txt)
- [Resumen de pruebas backend](resultado-pruebas-backend.txt)
- [Controlador](reporte-surefire-controlador.txt) y [reporte XML](reporte-surefire-controlador.xml)
- [Servicio de gestión](reporte-surefire-servicio.txt) y [reporte XML](reporte-surefire-servicio.xml)
- [Integración PostgreSQL](reporte-surefire-integracion-postgresql.txt) y [reporte XML](reporte-surefire-integracion-postgresql.xml)

Las pruebas de frontend validan componentes con servicios simulados. Las pruebas backend validan reglas de negocio y una integración con PostgreSQL temporal. Las capturas documentan las vistas entregadas y complementan los resultados automatizados. No se realizó una prueba de navegador de extremo a extremo.
