# RF-ACT-05 — Gestión, trazabilidad y alertas de licencias y suscripciones TI

Esta carpeta reúne evidencia por criterio de aceptación. Incluye capturas de la aplicación, referencias al código y pruebas automatizadas, y sus reportes. La imagen de la ficha del requisito sirvió para transcribir los criterios y no se adjunta como evidencia funcional.

## Ejecución de pruebas

Desde `frontend`:

```powershell
npm test -- --watch=false --include src/app/features/licencias/pages/licencias-page.component.spec.ts --include src/app/features/licencias/services/licencia-api.service.spec.ts
```

Desde la raíz del repositorio:

```powershell
mvn -f backend/pom.xml "-Dtest=LicenciaServiceTest,LicenciaPostgresIntegrationTest" test
```

La ejecución registrada el 18-12-2026 en `prototipo7` aprobó 18 pruebas frontend en 2 archivos y 23 pruebas backend, sin fallas, errores ni omisiones. Las pruebas frontend son de componentes y del servicio HTTP con respuestas simuladas. La integración backend usa PostgreSQL mediante Testcontainers. No se ejecutó una prueba de navegador de extremo a extremo.

## Evidencia por criterio

<table width="100%">
  <thead>
    <tr><th width="168">Criterio</th><th width="822">Pruebas, código y evidencia</th><th width="275">Resultado y alcance comprobado</th></tr>
  </thead>
  <tbody>
    <tr>
      <td width="168"><strong>C1. Consulta, búsqueda y filtros</strong></td>
      <td width="822">La <a href="captura-01-listado-y-vigencia-datos-ficticios.png">captura del listado</a> muestra licencias y sus estados. La <a href="captura-02-filtros-por-proveedor-y-estado.png">captura de filtros</a> muestra una búsqueda por software junto con proveedor y vigencia. La prueba de componente <a href="../../../../frontend/src/app/features/licencias/pages/licencias-page.component.spec.ts#L24"><code>aplica búsqueda, proveedor y estado en las vistas activas e inactivas</code></a> comprueba los filtros de ambas vistas. La integración PostgreSQL <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/licencia/LicenciaPostgresIntegrationTest.java#L129"><code>createsNewProviderAndKeepsCalculatedAlertBandAndSearchFilters</code></a> valida búsquedas por proveedor, software, tipo y RUT escrito con o sin puntuación. La normalización del RUT está en <a href="../../../../backend/src/main/java/cl/gorearaucania/dti/modules/licencia/repository/LicenciaRepository.java#L201"><code>LicenciaRepository.filtros</code></a>.</td>
      <td width="275">Se consultan licencias activas e inactivas y se filtra por texto, proveedor y estado de vigencia. La búsqueda de proveedor acepta el RUT normalizado aunque se ingrese con puntos.</td>
    </tr>
    <tr>
      <td width="168"><strong>C2. Registro de licencia y proveedor</strong></td>
      <td width="822">La <a href="captura-03-registro-de-licencia.png">captura del formulario</a> muestra software, tipo, proveedor, cantidad, días de alerta y fechas. La prueba frontend <a href="../../../../frontend/src/app/features/licencias/pages/licencias-page.component.spec.ts#L124"><code>confirma un proveedor nuevo y lo envía asociado al registrar la licencia</code></a> comprueba la validación y el envío de razón social y RUT normalizado. La prueba de API <a href="../../../../frontend/src/app/features/licencias/services/licencia-api.service.spec.ts#L14"><code>envía alta de licencia con proveedor nuevo en una solicitud</code></a> valida la petición. En backend, <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/licencia/LicenciaPostgresIntegrationTest.java#L129"><code>createsNewProviderAndKeepsCalculatedAlertBandAndSearchFilters</code></a> verifica persistencia del nuevo proveedor y licencia.</td>
      <td width="275">El formulario registra los datos de la licencia con un proveedor existente o con uno nuevo. La integración comprueba que el nuevo proveedor y la licencia queden guardados y vinculados.</td>
    </tr>
    <tr>
      <td width="168"><strong>C3. Días restantes y estado de vigencia</strong></td>
      <td width="822">La <a href="captura-01-listado-y-vigencia-datos-ficticios.png">captura del listado</a> presenta días restantes y estados vencidos, en alerta y vigentes. La prueba de componente <a href="../../../../frontend/src/app/features/licencias/pages/licencias-page.component.spec.ts#L31"><code>clasifica los días restantes con el umbral configurado y los estados prioritarios</code></a> comprueba el umbral configurado y los estados visibles. La prueba parametrizada <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/licencia/service/LicenciaServiceTest.java#L48"><code>calculaEstadoConLimitesInclusivos</code></a> verifica el límite inclusivo. La integración <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/licencia/LicenciaPostgresIntegrationTest.java#L168"><code>schedulerRecordsAlertTransitionAtTheConfiguredThreshold</code></a> comprueba la transición al rango configurado y el registro del evento.</td>
      <td width="275">El estado se calcula a partir de los días restantes y el plazo de alerta guardado para cada licencia. La interfaz reserva «Alerta &lt;14» para vencimientos próximos, por debajo de 14 días.</td>
    </tr>
    <tr>
      <td width="168"><strong>C4. Actualización diaria e historial</strong></td>
      <td width="822">La <a href="captura-04-historial-licencia-datos-ficticios.png">captura del historial</a> muestra los eventos de una licencia al seleccionarla en el listado. El historial de entrada al rango de alerta se valida en la prueba de componente <a href="../../../../frontend/src/app/features/licencias/pages/licencias-page.component.spec.ts#L40"><code>muestra en el historial el evento de entrada al rango de alerta</code></a>. Las pruebas de integración <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/licencia/LicenciaPostgresIntegrationTest.java#L149"><code>schedulerStateSyncWritesTransitionOnlyWhenStoredStateChanges</code></a> y <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/licencia/LicenciaPostgresIntegrationTest.java#L168"><code>schedulerRecordsAlertTransitionAtTheConfiguredThreshold</code></a> verifican el cambio de vigencia y que no se dupliquen eventos al sincronizar de nuevo. La ejecución automática diaria está programada en <a href="../../../../backend/src/main/java/cl/gorearaucania/dti/modules/licencia/service/LicenciaEstadoScheduler.java#L15"><code>LicenciaEstadoScheduler</code></a> para la 01:00, hora de Chile.</td>
      <td width="275">La captura y prueba de componente confirman la consulta visual del historial. El código programa la sincronización diaria y las pruebas de integración comprueban la transición de estado y su evento. No se simuló el paso real de un día.</td>
    </tr>
  </tbody>
</table>

## Capturas

La ficha del requisito no se incluye entre las capturas funcionales.

### C1. Listado y vigencia

![Listado de licencias con días restantes y estados de vigencia, con datos de proveedor ficticios](captura-01-listado-y-vigencia-datos-ficticios.png)

### C1. Búsqueda y filtros

![Listado filtrado por texto, proveedor y estado de vigencia](captura-02-filtros-por-proveedor-y-estado.png)

### C2. Registro de licencia

![Formulario de registro con proveedor y días de alerta](captura-03-registro-de-licencia.png)

### C4. Historial de licencia

![Historial que se abre al seleccionar una licencia, con el responsable anonimizado](captura-04-historial-licencia-datos-ficticios.png)

## Datos ficticios

En la copia de la captura 01 se sustituyeron los proveedores «benja» y «adasdas» y sus RUT por «Proveedor Prueba» y `76.000.099-7`. En la captura 04 se reemplazaron las dos apariciones de «claudia sofia cruzado fuentes» por «Camila Torres Riquelme». Ambas imágenes fueron re-renderizadas para anonimizar los datos, por lo que dimensiones y espaciados de la interfaz pueden diferir ligeramente de las capturas originales. Los archivos originales no se incluyen. Las pruebas automatizadas y sus reportes sustentan los resultados funcionales descritos arriba.

## Reportes de ejecución

- [Resumen de pruebas frontend](resultado-pruebas-frontend.txt)
- [Resumen de pruebas backend](resultado-pruebas-backend.txt)
- [Integración PostgreSQL](reporte-surefire-integracion-postgresql.txt) y [reporte XML](reporte-surefire-integracion-postgresql.xml)
- [Servicio de licencias](reporte-surefire-servicio-licencias.txt) y [reporte XML](reporte-surefire-servicio-licencias.xml)

Las capturas documentan las vistas proporcionadas para este requisito. Las pruebas automatizadas comprueban componentes, llamadas del servicio HTTP, reglas del servicio y operaciones persistidas en PostgreSQL temporal. La programación diaria está definida en el código, pero no se hizo una prueba de navegador ni se esperó al siguiente día para observar su ejecución real.
