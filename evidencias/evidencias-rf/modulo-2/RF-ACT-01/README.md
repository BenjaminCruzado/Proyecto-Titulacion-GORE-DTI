# RF-ACT-01 — Gestión y control de activos en Bodega DTI

Esta carpeta reúne la evidencia del RF-ACT-01 en un solo lugar. La tabla relaciona cada criterio con capturas, casos automatizados, código y resultados de ejecución. Los reportes originales de Surefire y el resultado de frontend también se conservan aquí.

## Cómo ejecutar las pruebas automatizadas

Desde la carpeta `frontend`:

```powershell
npm test -- --watch=false --include src/app/features/bodega/services/bodega-api.service.spec.ts --include src/app/features/bodega/components/operacion-bodega-dialog.component.spec.ts --include src/app/features/activos/pages/metricas-inventario-page.component.spec.ts
```

Desde la raíz del repositorio:

```powershell
mvn -f backend/pom.xml "-Dtest=BodegaServiceTest,BodegaRepositoryTest,BodegaSecurityTest,ActivoJpaPostgresIntegrationTest" test
```

Ejecución registrada el 18-12-2026 en la rama `prototipo7`, sobre el commit base `18089d7` y los cambios locales identificados en esta evidencia. Se usaron Node.js 24.22.1 y OpenJDK 21.0.13. El frontend terminó con **16 pruebas aprobadas, 0 fallas**. Backend terminó con **37 pruebas aprobadas, 0 fallas**, entre pruebas de repositorio, servicio, seguridad e integración. La integración levantó un PostgreSQL 16.16 temporal mediante Testcontainers. Los resúmenes y reportes Surefire XML están adjuntos en esta carpeta.

## Evidencia por criterio

<table width="100%">
  <thead>
    <tr><th width="168">Criterio</th><th width="822">Pruebas, código y evidencia</th><th width="275">Resultado y alcance comprobado</th></tr>
  </thead>
  <tbody>
    <tr>
      <td width="168"><strong>C1. Consulta y filtros de activos en bodega</strong></td>
      <td width="822">Captura del <a href="captura-01-listado-y-filtros-bodega.png">listado filtrado por tipo, ubicación, categoría y texto de búsqueda</a>. El frontend <a href="../../../../frontend/src/app/features/bodega/services/bodega-api.service.spec.ts#L17"><code>envía filtros de ubicación, categoría, estado y búsqueda al listado</code></a> comprueba los parámetros enviados. En backend, <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/repository/BodegaRepositoryTest.java#L98"><code>listadoBuscaPorIdentificadorSerieMarcaModeloYTipoYCombinaFiltros</code></a> comprueba la búsqueda por identificador, número de serie, marca, modelo y tipo, junto con los filtros. <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/ActivoJpaPostgresIntegrationTest.java#L111"><code>nativeJpaQueriesPreserveAssetAssignmentWarehouseCorrectionAndHistoryFlows</code></a> ejecuta una consulta de bodega sobre PostgreSQL. <a href="reporte-surefire-bodega-repositorio.xml">Reporte de repositorio</a>, <a href="reporte-surefire-postgresql-activos.xml">integración</a> y <a href="resultado-pruebas-frontend.txt">frontend</a>.</td>
      <td width="275">La captura muestra resultados de la interfaz. Las pruebas verifican el envío de filtros y la construcción de la consulta SQL. La consulta de integración se ejecutó en PostgreSQL de prueba. No es una prueba de navegador extremo a extremo.</td>
    </tr>
    <tr>
      <td width="168"><strong>C2. Ingreso de activos desde stock o una asignación</strong></td>
      <td width="822">Captura del <a href="captura-02-ingreso-a-bodega.png">formulario de ingreso con activo seleccionado y observación</a>. En frontend, <a href="../../../../frontend/src/app/features/bodega/components/operacion-bodega-dialog.component.spec.ts#L90"><code>registra el ingreso y cierra la asignación vigente del activo seleccionado</code></a> comprueba el envío del formulario. En backend, <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/BodegaServiceTest.java#L42"><code>ingresoAsignaLaBodegaYDejaElMotivoEnLaObservacionDelEvento</code></a> cubre el activo disponible en stock, y <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/BodegaServiceTest.java#L60"><code>ingresoDesdeAsignacionCierraCustodiaYRegistraUnSoloEventoAsociadoAlFuncionario</code></a> cubre la devolución desde una asignación. Los casos <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/security/BodegaSecurityTest.java#L81">PersonalDTI</a> y <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/security/BodegaSecurityTest.java#L90">JefeDTI</a> verifican el acceso a las operaciones.</td>
      <td width="275">El servicio distingue el ingreso desde stock del retorno desde una custodia vigente y registra la observación. La configuración de seguridad permite consultar y gestionar Bodega a ambos roles. La prueba de seguridad usa rutas de prueba con la configuración real de Spring Security, no ejecuta el flujo completo del controlador con base de datos.</td>
    </tr>
    <tr>
      <td width="168"><strong>C3. Traslado entre bodegas y salida a stock</strong></td>
      <td width="822">Captura del <a href="captura-03-traslado-entre-bodegas.png">diálogo de traslado con destino y observación</a>. El frontend <a href="../../../../frontend/src/app/features/bodega/components/operacion-bodega-dialog.component.spec.ts#L31"><code>exige observación para un traslado y envía la bodega de destino</code></a> comprueba que no se envíe vacío. En backend, <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/BodegaServiceTest.java#L166"><code>trasladoConservaEstadoYRegistraOrigenYDestinoEnLaObservacion</code></a>, <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/BodegaServiceTest.java#L218"><code>salidaStockLimpiaUbicacionYRegistraElMovimientoCorrespondiente</code></a> y <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/BodegaServiceTest.java#L238"><code>salidaStockRequiereObservacionYNoModificaElActivoCuandoEstaVacia</code></a> verifican las operaciones. La integración <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/ActivoJpaPostgresIntegrationTest.java#L333"><code>concurrentWarehouseTransfersKeepLocationAndHistoryInSequence</code></a> comprueba traslados concurrentes y su historial en PostgreSQL.</td>
      <td width="275">La captura evidencia visualmente el traslado. La salida a stock se comprueba con pruebas automatizadas de componente y servicio. El backend rechaza la salida sin observación y la integración verifica ubicación e historial para traslados concurrentes.</td>
    </tr>
    <tr>
      <td width="168"><strong>C4. Baja con motivo, resolución opcional y fecha previa</strong></td>
      <td width="822">Captura del <a href="captura-04-baja-y-fecha-registro.png">formulario de baja antes de confirmar</a>. En frontend, <a href="../../../../frontend/src/app/features/bodega/components/operacion-bodega-dialog.component.spec.ts#L55"><code>muestra la fecha de registro de la baja antes de confirmar</code></a> verifica la fecha visible antes del guardado y <a href="../../../../frontend/src/app/features/bodega/components/operacion-bodega-dialog.component.spec.ts#L69"><code>envía los antecedentes administrativos completos de baja sin archivos</code></a> verifica el contenido enviado. En backend, <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/BodegaServiceTest.java#L252"><code>bajaGuardaResolucionYUnSoloEventoConMotivoDestinoYComentario</code></a> comprueba motivo, resolución y fecha, mientras <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/BodegaServiceTest.java#L272"><code>bajaPermiteNumeroDeResolucionOpcionalYConservaLaFecha</code></a> comprueba que el número sea opcional. La autorización de JefeDTI para la baja está en <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/security/BodegaSecurityTest.java#L90">la prueba de seguridad</a>.</td>
      <td width="275">La captura y prueba de componente comprueban la fecha visible antes de confirmar. Las pruebas de servicio verifican el registro del motivo, la fecha y la resolución opcional. No se afirma que una sola prueba recorra la interfaz, el controlador y la base de datos de extremo a extremo.</td>
    </tr>
    <tr>
      <td width="168"><strong>C5. Métricas de activos por ubicación, categoría y marca</strong></td>
      <td width="822">Captura de <a href="captura-05-metricas-por-ubicacion.png">métricas por bodega, categoría, tipo y marca</a>. En frontend, <a href="../../../../frontend/src/app/features/activos/pages/metricas-inventario-page.component.spec.ts#L51"><code>discovers every warehouse, category, type and brand from metric dimensions</code></a> comprueba la composición de dimensiones y <a href="../../../../frontend/src/app/features/activos/pages/metricas-inventario-page.component.spec.ts#L77"><code>presents warehouse totals grouped by location, category and brand</code></a> verifica los conteos asociados. La prueba de integración <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/ActivoJpaPostgresIntegrationTest.java#L168"><code>warehouseMetricsAggregateStoredAssetsByLocationCategoryAndBrand</code></a> inserta activos de prueba en dos bodegas y comprueba los totales reales agrupados. <a href="reporte-surefire-postgresql-activos.xml">Reporte PostgreSQL</a> y <a href="resultado-pruebas-frontend.txt">reporte frontend</a>.</td>
      <td width="275">La interfaz agrupa cantidades por ubicación, categoría y marca. La prueba de integración valida las consultas con datos temporales en PostgreSQL. Las pruebas de frontend comprueban el mapeo de las dimensiones recibidas a los conteos presentados.</td>
    </tr>
  </tbody>
</table>

## Capturas

La primera imagen enviada, con la tabla de definición del requisito, se usó para transcribir los criterios y no se incluyó como evidencia visual. Se adjunta una captura de la aplicación para cada criterio.

### 1. Listado y filtros

![Listado de activos de Bodega con filtros aplicados](captura-01-listado-y-filtros-bodega.png)

### 2. Ingreso a bodega

![Ingreso de un activo asignado con observación](captura-02-ingreso-a-bodega.png)

### 3. Traslado entre bodegas

![Diálogo de traslado con observación y destino](captura-03-traslado-entre-bodegas.png)

### 4. Baja y fecha previa

![Formulario de baja con la fecha visible antes de confirmar](captura-04-baja-y-fecha-registro.png)

### 5. Métricas

![Métricas de activos agrupadas por ubicación, categoría y marca](captura-05-metricas-por-ubicacion.png)

## Reportes de ejecución

- [Resultado completo de las pruebas frontend](resultado-pruebas-frontend.txt)
- [Resumen de ejecución backend](resultado-pruebas-backend.txt)
- [Surefire del servicio Bodega en XML](reporte-surefire-bodega-servicio.xml) y [resumen](reporte-surefire-bodega-servicio.txt)
- [Surefire del repositorio Bodega en XML](reporte-surefire-bodega-repositorio.xml) y [resumen](reporte-surefire-bodega-repositorio.txt)
- [Surefire de seguridad Bodega en XML](reporte-surefire-seguridad-bodega.xml) y [resumen](reporte-surefire-seguridad-bodega.txt)
- [Surefire de integración PostgreSQL en XML](reporte-surefire-postgresql-activos.xml) y [resumen](reporte-surefire-postgresql-activos.txt)

Las pruebas frontend son pruebas de servicio y componentes con API simulada. Las pruebas de servicio y repositorio backend usan dobles de prueba. La prueba de seguridad aplica la configuración real de Spring Security a endpoints de prueba. Las ocho pruebas de integración usan un PostgreSQL temporal. La prueba de métricas y la de traslados verifican consultas y persistencia en esa base. No se ejecutó una prueba de navegador extremo a extremo, por lo que las capturas complementan los resultados automatizados.

## Protección de datos

Las capturas contienen nombres y otros identificadores visibles. Se conservaron las capturas entregadas bajo la autorización previa para publicar estos datos.
