# RF-SOP-03 — Búsqueda y filtrado multicriterio de tickets

Esta carpeta reúne capturas, referencias al código y resultados de pruebas organizados por criterio de aceptación. La imagen de la ficha del requisito se usó para identificar los criterios y no se adjunta como evidencia funcional.

## Ejecución de pruebas

Desde `frontend`:

```powershell
npm test -- --watch=false --include src/app/features/soporte/pages/support-tickets-page.component.spec.ts
```

Desde la raíz del repositorio:

```powershell
mvn -f backend/pom.xml "-Dtest=SupportTicketPostgresIntegrationTest,SupportTicketQueryServiceTest" test
```

El 18-12-2026 se aprobaron 20 pruebas frontend en un archivo y 64 pruebas backend. De estas, 63 ejecutaron integración con PostgreSQL mediante Testcontainers y una fue complementaria para el servicio de consulta. La prueba de integración `ticketSearchAndRequesterHistoryAreServerSideMetadataAndUseRequesterRelationOnly` verifica las búsquedas por código, asunto, nombre, RUT y correo, además de una combinación de filtros.

Las pruebas frontend usan servicios simulados. No se realizó una prueba de navegador de extremo a extremo. La navegación de paginación se muestra en una captura y se respalda con el código del componente. No hay una prueba automatizada específica que pulse el botón «Siguiente».

## Evidencia por criterio

<table width="100%">
  <thead>
    <tr><th width="168">Criterio</th><th width="822">Pruebas, código y evidencia</th><th width="275">Resultado y alcance comprobado</th></tr>
  </thead>
  <tbody>
    <tr>
      <td width="168"><strong>C1. Búsqueda por texto</strong></td>
      <td width="822">La <a href="captura-01-busqueda-por-codigo-correo-anonimizado.png">captura con búsqueda por código</a> muestra el resultado localizado. La prueba de integración <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketPostgresIntegrationTest.java#L609"><code>ticketSearchAndRequesterHistoryAreServerSideMetadataAndUseRequesterRelationOnly</code></a> verifica búsquedas por código, asunto, nombre del solicitante, RUT y correo en las líneas 615–619. El campo visible está en <a href="../../../../frontend/src/app/features/soporte/pages/support-tickets-page.component.html#L6"><code>support-tickets-page.component.html</code></a>. La consulta aplica esos campos en <a href="../../../../backend/src/main/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketRepository.java#L301"><code>SupportTicketRepository</code></a>.</td>
      <td width="275">El buscador acepta los cinco datos descritos en el criterio. La búsqueda se procesa en el backend.</td>
    </tr>
    <tr>
      <td width="168"><strong>C2. Filtros y vistas</strong></td>
      <td width="822">La <a href="captura-02-vista-resueltos-correo-anonimizado.png">captura de tickets resueltos</a> muestra el técnico seleccionado. La <a href="captura-03-filtros-combinados-asunto-correo-ficticios.png">captura de filtros combinados</a> muestra un técnico y una prioridad. Los controles de técnico, prioridad y estado están en las líneas <a href="../../../../frontend/src/app/features/soporte/pages/support-tickets-page.component.html#L7">7</a>, <a href="../../../../frontend/src/app/features/soporte/pages/support-tickets-page.component.html#L8">8</a> y <a href="../../../../frontend/src/app/features/soporte/pages/support-tickets-page.component.html#L42">42</a> de la vista. El componente actualiza esos filtros en <a href="../../../../frontend/src/app/features/soporte/pages/support-tickets-page.component.ts#L56"><code>filterState</code></a>, <a href="../../../../frontend/src/app/features/soporte/pages/support-tickets-page.component.ts#L58"><code>filterTechnician</code></a> y <a href="../../../../frontend/src/app/features/soporte/pages/support-tickets-page.component.ts#L59"><code>filterPriority</code></a>.</td>
      <td width="275">Se puede cambiar entre «Pendientes» y «Resueltos», y filtrar por técnico responsable y prioridad.</td>
    </tr>
    <tr>
      <td width="168"><strong>C3. Combinación de filtros</strong></td>
      <td width="822">La <a href="captura-03-filtros-combinados-asunto-correo-ficticios.png">captura de filtros combinados</a> muestra una búsqueda de texto junto con técnico y prioridad. La prueba frontend <a href="../../../../frontend/src/app/features/soporte/pages/support-tickets-page.component.spec.ts#L49"><code>envía búsqueda y filtros combinados al backend y limpia todos reiniciando la página</code></a> comprueba los parámetros enviados. La prueba de integración <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketPostgresIntegrationTest.java#L623">líneas 623–625</a> consulta texto, estado, categoría, técnico, prioridad y fecha conjuntamente.</td>
      <td width="275">La búsqueda de texto puede aplicarse junto con los filtros activos y producir un conjunto de resultados acotado.</td>
    </tr>
    <tr>
      <td width="168"><strong>C4. Paginación y estado vacío</strong></td>
      <td width="822">La <a href="captura-05-paginacion-correos-anonimizados.png">captura de paginación</a> muestra la página 1 de 9. La <a href="captura-04-sin-resultados.png">captura sin resultados</a> muestra el aviso cuando la búsqueda no encuentra tickets. La prueba frontend <a href="../../../../frontend/src/app/features/soporte/pages/support-tickets-page.component.spec.ts#L13"><code>muestra el estado vacío y permite refrescar el listado</code></a> verifica ese mensaje. La vista presenta los controles en <a href="../../../../frontend/src/app/features/soporte/pages/support-tickets-page.component.html#L53">la línea 53</a>, el componente limita la navegación por el número de páginas en <a href="../../../../frontend/src/app/features/soporte/pages/support-tickets-page.component.ts#L66"><code>movePage</code></a>, y el servicio calcula los metadatos de página en <a href="../../../../backend/src/main/java/cl/gorearaucania/dti/modules/soporte/ticket/SupportTicketQueryService.java#L22"><code>SupportTicketQueryService.list</code></a>.</td>
      <td width="275">La vista informa el total de páginas y permite navegar. También comunica cuando no hay tickets que mostrar. No se ejecutó una prueba automatizada dedicada al clic de paginación.</td>
    </tr>
  </tbody>
</table>

## Capturas

### C1. Búsqueda por código

![Tickets recibidos localizados por código con correo ficticio](captura-01-busqueda-por-codigo-correo-anonimizado.png)

### C2. Vistas y filtros

![Vista de tickets resueltos con filtro de técnico y correos ficticios](captura-02-vista-resueltos-correo-anonimizado.png)

### C3. Búsqueda combinada

![Búsqueda de texto combinada con filtros de técnico y prioridad, con asunto y correo ficticios](captura-03-filtros-combinados-asunto-correo-ficticios.png)

### C4. Resultados y paginación

![Estado vacío cuando no hay tickets que mostrar](captura-04-sin-resultados.png)

![Listado con indicador de paginación y correos anonimizados](captura-05-paginacion-correos-anonimizados.png)

## Datos ficticios en las capturas

Se reemplazaron los correos visibles en las capturas que los contienen por direcciones bajo `example.invalid`. En la captura 03, el asunto original «PRUEBA RF-SOP-03 - Asociación funcionario» se sustituyó por «Consulta sobre asignación de equipo». Las capturas editadas se re-renderizaron, por lo que sus dimensiones y espacios pueden diferir ligeramente de los originales. No se incluyen las imágenes originales. Se conservaron los nombres y otros datos visibles que no se solicitó cambiar.

## Reportes de ejecución

- [Resumen de pruebas frontend](resultado-pruebas-frontend.txt)
- [Resumen de pruebas backend](resultado-pruebas-backend.txt)
- [Integración PostgreSQL](reporte-surefire-integracion-postgresql.txt) y [reporte XML](reporte-surefire-integracion-postgresql.xml)
- [Servicio de consulta](reporte-surefire-consulta.txt) y [reporte XML](reporte-surefire-consulta.xml)
