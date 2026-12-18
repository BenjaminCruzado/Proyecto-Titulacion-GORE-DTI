# RF-ACT-02 — Gestión de activos e insumos TI disponibles

Esta carpeta reúne la evidencia del RF-ACT-02 por criterio de aceptación. La tabla relaciona cada criterio con capturas de la aplicación, pruebas automatizadas, código y resultados de ejecución. Los reportes originales de Surefire y los resúmenes de frontend se conservan aquí.

## Cómo ejecutar las pruebas automatizadas

Desde la carpeta `frontend`:

```powershell
npm test -- --watch=false --include src/app/features/activos/pages/activos-page.component.spec.ts --include src/app/features/activos/services/activo-api.service.spec.ts --include src/app/features/activos/components/asignacion-dialog.component.spec.ts --include src/app/features/activos/pages/metricas-inventario-page.component.spec.ts --include src/app/features/bodega/services/bodega-api.service.spec.ts --include src/app/features/bodega/components/operacion-bodega-dialog.component.spec.ts
```

Desde la raíz del repositorio:

```powershell
mvn -f backend/pom.xml "-Dtest=ActivoServiceTest,ActivoRepositoryTest,BodegaRepositoryTest,BodegaSecurityTest,AsignacionServiceTest,BodegaServiceTest,ActivoJpaPostgresIntegrationTest" test
```

Ejecución registrada el 18-12-2026 en la rama `prototipo7`, sobre el commit base `7c189b7` y los cambios de pruebas y evidencia descritos aquí. Se usaron Node.js 24.22.1 y OpenJDK 21.0.13. El frontend terminó con **74 pruebas aprobadas, 0 fallas**. El backend terminó con **79 pruebas aprobadas, 0 fallas ni errores**, entre pruebas de servicio, repositorio, seguridad e integración. La integración utilizó PostgreSQL 16.16 temporal mediante Testcontainers. Los reportes y resúmenes están adjuntos en esta carpeta.

## Evidencia por criterio

<table width="100%">
  <thead>
    <tr><th width="168">Criterio</th><th width="822">Pruebas, código y evidencia</th><th width="275">Resultado y alcance comprobado</th></tr>
  </thead>
  <tbody>
    <tr>
      <td width="168"><strong>C1. Registro, edición y especificaciones técnicas</strong></td>
      <td width="822">Capturas del <a href="captura-01-registro-activo-o-insumo.png">formulario de registro</a> y de la <a href="captura-02-edicion-y-especificaciones.png">edición con especificaciones</a>. En frontend, <a href="../../../../frontend/src/app/features/activos/services/activo-api.service.spec.ts#L19"><code>usa POST para registrar un activo con sus especificaciones e interfaces técnicas</code></a> comprueba el cuerpo enviado, y <a href="../../../../frontend/src/app/features/activos/pages/activos-page.component.spec.ts#L202"><code>edición: persiste opciones confirmadas y envía el comentario para el historial técnico</code></a> verifica el envío de especificaciones editadas. En backend, <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/ActivoServiceTest.java#L58"><code>altaGuardaLasEspecificacionesTecnicasDelActivo</code></a> y <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/ActivoServiceTest.java#L75"><code>edicionGuardaLasEspecificacionesTecnicasActualizadas</code></a> verifican la coordinación del servicio con el repositorio. La integración <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/ActivoJpaPostgresIntegrationTest.java#L114"><code>nativeJpaQueriesPreserveAssetAssignmentWarehouseCorrectionAndHistoryFlows</code></a> guarda y vuelve a leer RAM, almacenamiento, sistema operativo, versión y antivirus desde PostgreSQL. Las pruebas de permisos están en <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/security/BodegaSecurityTest.java#L81"><code>PersonalDTI</code></a> y <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/security/BodegaSecurityTest.java#L101"><code>JefeDTI</code></a>.</td>
      <td width="275">Los casos de frontend verifican los datos enviados. Las pruebas del servicio verifican alta y edición de las especificaciones. PostgreSQL confirma su persistencia y lectura. Las pruebas de seguridad usan MockMvc y la configuración real de Spring Security.</td>
    </tr>
    <tr>
      <td width="168"><strong>C2. Búsqueda y filtros del stock</strong></td>
      <td width="822">Captura de <a href="captura-03-busqueda-y-filtros-stock.png">búsqueda con filtros de tipo y categoría</a>. El frontend <a href="../../../../frontend/src/app/features/activos/services/activo-api.service.spec.ts#L10"><code>solicita el stock con filtros dinámicos</code></a> verifica parámetros de consulta, y <a href="../../../../frontend/src/app/features/activos/pages/activos-page.component.spec.ts#L32"><code>envía al stock la búsqueda y los filtros de tipo y categoría seleccionados</code></a> comprueba la interacción de la página. En backend, <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/ActivoJpaPostgresIntegrationTest.java#L209"><code>stockSearchFindsAssetsByIdIdentifierSerialBrandModelAndTypeAndCombinesTypeAndCategoryFilters</code></a> busca por ID, identificador visual, serie, marca, modelo y tipo en PostgreSQL y combina los filtros de tipo y categoría. <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/repository/ActivoRepositoryTest.java#L20"><code>consultaStockMantieneElPredicadoOperativoYBuscaEnEspecificaciones</code></a> comprueba los predicados y la consulta de especificaciones.</td>
      <td width="275">La prueba de integración ejecuta las búsquedas sobre PostgreSQL de prueba. Los casos de frontend verifican que la página y el servicio envíen correctamente la consulta y los filtros. No se ejecutó un flujo de navegador extremo a extremo.</td>
    </tr>
    <tr>
      <td width="168"><strong>C3. Asignación a funcionario e ingreso a bodega</strong></td>
      <td width="822">Capturas del <a href="captura-04-asignacion-de-activo.png">diálogo de asignación</a> y del <a href="captura-05-inicio-de-ingreso-a-bodega.png">formulario de ingreso a bodega</a>. En frontend, <a href="../../../../frontend/src/app/features/activos/components/asignacion-dialog.component.spec.ts#L27"><code>asigna un activo disponible al funcionario seleccionado</code></a> prueba categorías Principal y Accesorio, y <a href="../../../../frontend/src/app/features/activos/components/asignacion-dialog.component.spec.ts#L72"><code>dirige el envío a Bodega DTI al formulario de ingreso existente</code></a> verifica el acceso al flujo de ingreso. En backend, <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/AsignacionServiceTest.java#L49"><code>asignaActivoPrincipalYRegistraUnEvento</code></a>, <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/BodegaServiceTest.java#L42"><code>ingresoAsignaLaBodegaYDejaElMotivoEnLaObservacionDelEvento</code></a> y <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/BodegaServiceTest.java#L60"><code>ingresoDesdeAsignacionCierraCustodiaYRegistraUnSoloEventoAsociadoAlFuncionario</code></a> cubren ambos orígenes. La integración PostgreSQL ejecuta asignación e ingreso, y <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/security/BodegaSecurityTest.java#L101">la prueba de permisos de JefeDTI</a> verifica el acceso al stock y a la asignación.</td>
      <td width="275">Las pruebas cubren la asignación de activos disponibles y el ingreso a bodega desde stock o una custodia. También verifican rol autorizado, cambios de estado y registros asociados. Las capturas complementan los contratos de servicio y componente.</td>
    </tr>
    <tr>
      <td width="168"><strong>C4. Métricas por categoría, tipo y marca</strong></td>
      <td width="822">Captura de <a href="captura-06-metricas-de-stock.png">métricas del inventario disponible</a>. En frontend, <a href="../../../../frontend/src/app/features/activos/pages/metricas-inventario-page.component.spec.ts#L26"><code>uses donuts for small comparisons and bars for one or many categories</code></a>, <a href="../../../../frontend/src/app/features/activos/pages/metricas-inventario-page.component.spec.ts#L33"><code>sorts stock categories and types by received quantity</code></a>, <a href="../../../../frontend/src/app/features/activos/pages/metricas-inventario-page.component.spec.ts#L51"><code>discovers every warehouse, category, type and brand from metric dimensions</code></a> y <a href="../../../../frontend/src/app/features/activos/pages/metricas-inventario-page.component.spec.ts#L77"><code>presents warehouse totals grouped by location, category and brand</code></a> comprueban el mapeo y presentación de las dimensiones. En PostgreSQL, <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/ActivoJpaPostgresIntegrationTest.java#L234"><code>stockDashboardAggregatesAvailableAssetsByCategoryTypeAndBrand</code></a> valida las cantidades almacenadas para categoría, tipo y marca.</td>
      <td width="275">La prueba de integración contrasta cantidades calculadas desde activos persistidos. Las pruebas de frontend comprueban el orden y la presentación de las dimensiones recibidas. La cobertura automatizada no depende de la captura para verificar los valores agregados.</td>
    </tr>
    <tr>
      <td width="168"><strong>C5. Rechazo de serie duplicada por marca</strong></td>
      <td width="822">Captura del <a href="captura-07-rechazo-de-serie-duplicada.png">mensaje de serie ya registrada</a>. En frontend, <a href="../../../../frontend/src/app/features/activos/pages/activos-page.component.spec.ts#L223"><code>bloquea alta mientras verifica o si la serie ya existe, y habilita al quedar disponible tras cambiar marca</code></a> comprueba el bloqueo del guardado y la consulta. En backend, <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/ActivoServiceTest.java#L159"><code>serialDuplicadoSeRechazaAntesDeEscritura</code></a>, <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/ActivoServiceTest.java#L166"><code>serialDuplicadaSeRechazaEnLaMismaMarcaAunqueCambienModeloOTipo</code></a>, <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/ActivoServiceTest.java#L175"><code>mismoSerialEnOtraMarcaEsValido</code></a>, <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/ActivoServiceTest.java#L187"><code>edicionExcluyeElActivoActualAlComprobarSuPropiaSerie</code></a> y <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/ActivoServiceTest.java#L213"><code>colisionUnicaEnBaseDevuelveConflictoEspecificoDeMarcaYSerie</code></a> cubren alta, edición y conflicto. La base de datos lo verifica con <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/ActivoJpaPostgresIntegrationTest.java#L269"><code>databaseRejectsDuplicateSerialForSameBrandAndAllowsItForAnotherBrand</code></a>.</td>
      <td width="275">El servicio rechaza el duplicado sin persistir y permite repetir la serie en otra marca. PostgreSQL prueba además la restricción de unicidad para evitar colisiones incluso ante escrituras concurrentes. La interfaz bloquea el envío mientras la serie está duplicada.</td>
    </tr>
  </tbody>
</table>

## Ajuste de permisos encontrado

La revisión detectó que `JefeDTI` recibía una respuesta 403 al consultar o gestionar el stock operativo. Se ajustaron las reglas backend para permitir las operaciones de activos declaradas para `PersonalDTI` y `JefeDTI`. La prueba <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/security/BodegaSecurityTest.java#L101"><code>jefeDtiPuedeConsultarYGestionarElStockOperativo</code></a> verifica lectura, registro, edición y asignación. `Practicante` conserva acceso de lectura y no recibe permisos de escritura.

## Capturas

Se adjuntan capturas de la aplicación para los cinco criterios. La tabla de definición del requisito enviada como referencia se usó para transcribir los criterios y se excluyó de la evidencia visual.

### 1. Registro y edición

![Formulario para registrar un activo o insumo](captura-01-registro-activo-o-insumo.png)

![Edición de activo con especificaciones técnicas](captura-02-edicion-y-especificaciones.png)

### 2. Búsqueda y filtros

![Stock operativo con búsqueda y filtros aplicados](captura-03-busqueda-y-filtros-stock.png)

### 3. Asignación e ingreso a bodega

![Diálogo para asignar un activo disponible](captura-04-asignacion-de-activo.png)

![Inicio del ingreso de un activo a bodega](captura-05-inicio-de-ingreso-a-bodega.png)

### 4. Métricas

![Métricas de stock por categoría, tipo y marca](captura-06-metricas-de-stock.png)

### 5. Validación de número de serie

![Formulario que muestra el rechazo de una serie duplicada](captura-07-rechazo-de-serie-duplicada.png)

## Reportes de ejecución

- [Resultado de frontend](resultado-pruebas-frontend.txt)
- [Resumen de backend](resultado-pruebas-backend.txt)
- [Surefire de integración PostgreSQL](reporte-surefire-activos-postgresql.xml) y [resumen](reporte-surefire-activos-postgresql.txt)
- [Surefire del servicio de activos](reporte-surefire-activos-servicio.xml) y [resumen](reporte-surefire-activos-servicio.txt)
- [Surefire del repositorio de activos](reporte-surefire-stock-repositorio.xml) y [resumen](reporte-surefire-stock-repositorio.txt)
- [Surefire del repositorio de Bodega](reporte-surefire-bodega-repositorio.xml) y [resumen](reporte-surefire-bodega-repositorio.txt)
- [Surefire del servicio de asignaciones](reporte-surefire-asignacion-servicio.xml) y [resumen](reporte-surefire-asignacion-servicio.txt)
- [Surefire del servicio de Bodega](reporte-surefire-bodega-servicio.xml) y [resumen](reporte-surefire-bodega-servicio.txt)
- [Surefire de seguridad](reporte-surefire-seguridad-stock.xml) y [resumen](reporte-surefire-seguridad-stock.txt)

Las pruebas frontend son de componentes y servicios con API simulada. Las pruebas de servicio backend usan dobles de prueba. Las pruebas de seguridad ejercitan la configuración real de Spring Security sobre rutas de prueba. Las pruebas de integración ejecutan consultas y operaciones de persistencia contra PostgreSQL temporal. No se ejecutó una prueba de navegador extremo a extremo, por lo que las capturas complementan los resultados automatizados y no se presentan como sustituto de esas pruebas.

## Protección de datos

Las capturas contienen nombres y otros identificadores visibles. Se conservaron las imágenes enviadas bajo la autorización previa para publicar estos datos.
