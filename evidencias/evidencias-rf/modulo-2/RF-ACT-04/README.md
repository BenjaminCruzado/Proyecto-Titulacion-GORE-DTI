# RF-ACT-04 — Gestión y trazabilidad del parque computacional asignado

Esta carpeta reúne evidencia del RF-ACT-04 por criterio de aceptación. Incluye capturas de la aplicación, referencias a pruebas y código, y reportes de ejecución. La imagen de la ficha del requisito sirvió para transcribir los criterios y no se adjunta como evidencia funcional.

## Ejecución de pruebas

Desde `frontend`:

```powershell
npm test -- --watch=false --include src/app/features/activos/pages/parque-computacional-page.component.spec.ts --include src/app/features/activos/pages/computador-detail-page.component.spec.ts --include src/app/features/activos/pages/activo-historial-page.component.spec.ts --include src/app/features/activos/components/solicitud-correccion-dialog.component.spec.ts --include src/app/features/activos/pages/correcciones-asignacion-page.component.spec.ts
```

Desde la raíz del repositorio:

```powershell
mvn -f backend/pom.xml "-Dtest=AsignacionServiceTest,CorreccionServiceTest,ActivoJpaPostgresIntegrationTest,ActivoEquipamientoRepositoryTest,HistorialActivoServiceTest,HistorialActivoRepositoryTest,HistorialActivoControllerTest" test
```

La ejecución registrada el 18-12-2026 en `prototipo7` aprobó 11 pruebas frontend en 5 archivos y 45 pruebas backend, sin fallas, errores ni omisiones. Las pruebas de frontend son de componentes con servicios simulados. La integración backend usa PostgreSQL mediante Testcontainers. Los resultados y reportes Surefire se adjuntan en esta carpeta. La base de trabajo era `4fc2da9`, más los cambios de RF-ACT-04 presentes en esta rama.

## Evidencia por criterio

<table width="100%">
  <thead>
    <tr><th width="168">Criterio</th><th width="822">Pruebas, código y evidencia</th><th width="275">Resultado y alcance comprobado</th></tr>
  </thead>
  <tbody>
    <tr>
      <td width="168"><strong>C1. Listado de computadores asignados y datos del custodio</strong></td>
      <td width="822">La <a href="captura-01-parque-computacional-datos-ficticios.png">captura del parque computacional</a> presenta tipo, marca y modelo, serie, funcionario custodio y RUT. La prueba frontend <a href="../../../../frontend/src/app/features/activos/pages/parque-computacional-page.component.spec.ts#L10"><code>consulta solo computadores y presenta los datos del equipo y custodio</code></a> verifica la vista y sus datos. La integración PostgreSQL <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/ActivoJpaPostgresIntegrationTest.java#L213"><code>computerParkSearchFindsBySerialBrandModelCustodianNamesAndRut</code></a> verifica resultados y conteos de búsqueda. La consulta está en <a href="../../../../backend/src/main/java/cl/gorearaucania/dti/modules/activo/repository/AsignacionRepository.java#L99"><code>AsignacionRepository.listarVigentes</code></a>.</td>
      <td width="275">La vista filtra computadores con asignación vigente y presenta los datos del equipo y del custodio. La prueba de integración verifica búsquedas por serie, marca, modelo, nombres, apellidos y RUT.</td>
    </tr>
    <tr>
      <td width="168"><strong>C2. Consulta de datos técnicos</strong></td>
      <td width="822">La <a href="captura-02-ficha-tecnica.png">captura de la ficha técnica</a> muestra procesador, memoria, almacenamiento, sistema operativo y antivirus. La prueba frontend <a href="../../../../frontend/src/app/features/activos/pages/computador-detail-page.component.spec.ts#L10"><code>muestra detalle técnico y hoja de vida en períodos</code></a> comprueba el detalle presentado. La integración <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/ActivoJpaPostgresIntegrationTest.java#L118"><code>nativeJpaQueriesPreserveAssetAssignmentWarehouseCorrectionAndHistoryFlows</code></a> registra y consulta los datos técnicos persistidos.</td>
      <td width="275">La ficha muestra las características técnicas guardadas para el computador. La integración comprueba que los valores persistidos se puedan volver a consultar.</td>
    </tr>
    <tr>
      <td width="168"><strong>C3. Hoja de vida con períodos de custodia</strong></td>
      <td width="822">La <a href="captura-03-historial.png">captura del historial del activo</a> documenta sus movimientos. La prueba de componente <a href="../../../../frontend/src/app/features/activos/pages/computador-detail-page.component.spec.ts#L10"><code>muestra detalle técnico y hoja de vida en períodos</code></a> comprueba la presentación del custodio anterior y su fecha de término. La sección de hoja de vida está implementada en <a href="../../../../frontend/src/app/features/activos/pages/computador-detail-page.component.ts#L8"><code>computador-detail-page.component.ts</code></a>, y el servicio la consulta en <a href="../../../../backend/src/main/java/cl/gorearaucania/dti/modules/activo/service/CorreccionService.java#L102"><code>CorreccionService.hojaVida</code></a>.</td>
      <td width="275">La prueba de componente verifica funcionario y fechas de un período cerrado. La captura adjunta muestra el historial de movimientos del activo, que complementa esa comprobación.</td>
    </tr>
    <tr>
      <td width="168"><strong>C4. Solicitud y resolución independiente de corrección</strong></td>
      <td width="822">Las capturas muestran el <a href="captura-04-solicitud-correccion.png">formulario para solicitar una corrección</a> y la <a href="captura-05-revision-correccion-datos-ficticios.png">bandeja de revisión pendiente</a>. En frontend, <a href="../../../../frontend/src/app/features/activos/components/solicitud-correccion-dialog.component.spec.ts#L12"><code>no envía la solicitud si el motivo está vacío</code></a> valida el motivo, y <a href="../../../../frontend/src/app/features/activos/pages/correcciones-asignacion-page.component.spec.ts#L14"><code>impide mostrar acciones al solicitante</code></a> junto con <a href="../../../../frontend/src/app/features/activos/pages/correcciones-asignacion-page.component.spec.ts#L16"><code>permite a otro funcionario DTI aprobar</code></a> verifican la separación entre solicitante y revisor. Backend, <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/CorreccionServiceTest.java#L81"><code>aprobacionCierraLaAsignacionActualYRegistraSoloCorreccionAdmin</code></a> y <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/ActivoJpaPostgresIntegrationTest.java#L181"><code>approvedAssignmentCorrectionReturnsAssetToStockAndDoesNotCreateCustodyPeriod</code></a> comprueban el efecto de aprobar. <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/CorreccionServiceTest.java#L95"><code>rechazoMantieneLaAsignacionYGuardaMotivoEnEventoAdministrativo</code></a> cubre el rechazo.</td>
      <td width="275">La interfaz exige motivo para solicitar y rechazar, y evita que la misma persona resuelva su solicitud. La aprobación cierra la asignación, devuelve el activo a Disponible y registra una corrección administrativa sin crear un período de custodia. La captura de revisión corresponde al estado pendiente; el resultado aprobado se comprueba con pruebas automatizadas.</td>
    </tr>
    <tr>
      <td width="168"><strong>C5. Búsqueda por computador o custodio</strong></td>
      <td width="822">La <a href="captura-06-busqueda-por-custodio.png">captura filtrada por custodio</a> muestra resultados de la búsqueda en el parque. La integración PostgreSQL <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/ActivoJpaPostgresIntegrationTest.java#L213"><code>computerParkSearchFindsBySerialBrandModelCustodianNamesAndRut</code></a> contrasta la serie, marca, modelo, nombres, ambos apellidos y RUT con y sin puntuación. La normalización para ambas consultas de página y conteo está en <a href="../../../../backend/src/main/java/cl/gorearaucania/dti/modules/activo/repository/AsignacionRepository.java#L99"><code>AsignacionRepository</code></a>.</td>
      <td width="275">La búsqueda encuentra coincidencias por los datos del computador y del custodio. El RUT se acepta con o sin puntos y guion, tal como se ingresa en pantalla.</td>
    </tr>
  </tbody>
</table>

## Capturas

La ficha del requisito no se incluye entre las capturas funcionales.

### C1. Parque computacional

![Listado de computadores asignados. La identidad de una fila fue reemplazada por datos ficticios.](captura-01-parque-computacional-datos-ficticios.png)

### C2. Ficha técnica

![Datos técnicos de un computador](captura-02-ficha-tecnica.png)

### C3. Historial del activo

![Historial de movimientos del activo](captura-03-historial.png)

### C4. Corrección administrativa

![Formulario de solicitud de corrección](captura-04-solicitud-correccion.png)

![Bandeja con solicitud pendiente. La identidad de sesión fue reemplazada por datos ficticios.](captura-05-revision-correccion-datos-ficticios.png)

### C5. Búsqueda por custodio

![Resultados del parque al buscar por nombre de custodio](captura-06-busqueda-por-custodio.png)

## Reportes de ejecución

- [Resumen de pruebas frontend](resultado-pruebas-frontend.txt)
- [Resumen de pruebas backend](resultado-pruebas-backend.txt)
- [Integración PostgreSQL](reporte-surefire-integracion-postgresql.txt) y [reporte XML](reporte-surefire-integracion-postgresql.xml)
- [Servicio de asignaciones](reporte-surefire-asignacion-servicio.txt) y [reporte XML](reporte-surefire-asignacion-servicio.xml)
- [Servicio de correcciones](reporte-surefire-correccion-servicio.txt) y [reporte XML](reporte-surefire-correccion-servicio.xml)
- [Controlador de historial](reporte-surefire-historial-controlador.txt) y [reporte XML](reporte-surefire-historial-controlador.xml)
- [Repositorio de equipamiento](reporte-surefire-equipamiento-repositorio.txt) y [reporte XML](reporte-surefire-equipamiento-repositorio.xml)
- [Repositorio de historial](reporte-surefire-historial-repositorio.txt) y [reporte XML](reporte-surefire-historial-repositorio.xml)
- [Servicio de historial](reporte-surefire-historial-servicio.txt) y [reporte XML](reporte-surefire-historial-servicio.xml)

Las pruebas frontend validan componentes y usan servicios simulados. Las pruebas unitarias de backend verifican reglas de los servicios y repositorios. La integración ejecuta consultas y operaciones persistidas en PostgreSQL temporal. Las capturas documentan las vistas de la aplicación y complementan las pruebas automatizadas. No se ejecutó una prueba de navegador de extremo a extremo.

## Datos ficticios

En las copias de las capturas 01 y 05 se reemplazó “Claudia Sofía Cruzado Fuentes” por “Camila Torres Riquelme” y el RUT por `99.000.031-K`. Esos datos son ficticios. Las dos imágenes fueron re-renderizadas y quedaron ligeramente más pequeñas que las originales. Los demás datos personales visibles en las otras capturas se conservaron.
