# RF-ACT-03 — Asignación y desasignación de equipamiento computacional

Esta carpeta reúne evidencia del RF-ACT-03 por criterio de aceptación. Incluye capturas de los flujos, enlaces a las pruebas y al código, y reportes de ejecución. La ficha del requisito enviada como referencia se usó para transcribir los criterios y no se adjunta como evidencia del comportamiento.

## Cómo ejecutar las pruebas automatizadas

Desde la carpeta `frontend`:

```powershell
npm test -- --watch=false --include src/app/features/activos/components/asignacion-dialog.component.spec.ts --include src/app/features/activos/pages/parque-computacional-page.component.spec.ts --include src/app/features/activos/pages/activo-historial-page.component.spec.ts --include src/app/features/funcionarios/pages/equipamiento-asignado.component.spec.ts
```

Desde la raíz del repositorio:

```powershell
mvn -f backend/pom.xml "-Dtest=AsignacionServiceTest,EquipamientoFuncionarioServiceTest,EquipamientoFuncionarioControllerTest,ActivoEquipamientoRepositoryTest,HistorialEquipamientoRepositoryTest,HistorialEquipamientoServiceTest,BodegaServiceTest,BodegaSecurityTest,ActivoJpaPostgresIntegrationTest" test
```

La ejecución registrada el 18-12-2026 corresponde a la rama `prototipo7`, con base en el commit `e79ea62` y el ajuste de permisos descrito más abajo. Se usaron Node.js 24.22.1 y OpenJDK 21.0.13.0.2. Las pruebas frontend aprobaron 20 casos en 4 archivos. El backend aprobó 76 casos, sin fallas ni errores. La integración se ejecutó con PostgreSQL 16.16 en Testcontainers. Los resúmenes y reportes Surefire están adjuntos en esta carpeta.

## Evidencia por criterio

<table width="100%">
  <thead>
    <tr><th width="168">Criterio</th><th width="822">Pruebas, código y evidencia</th><th width="275">Resultado y alcance comprobado</th></tr>
  </thead>
  <tbody>
    <tr>
      <td width="168"><strong>C1. Selección de funcionario activo y equipo disponible</strong></td>
      <td width="822">Las <a href="captura-01-asignacion-desde-stock.png">capturas de asignación desde Stock operativo</a> y de <a href="captura-02-asignacion-desde-ficha.png">asignación desde la ficha del funcionario</a> muestran la selección de los datos. En frontend, <a href="../../../../frontend/src/app/features/activos/components/asignacion-dialog.component.spec.ts#L27"><code>asigna un activo disponible al funcionario seleccionado</code></a> verifica el envío para categorías Principal y Accesorio, y <a href="../../../../frontend/src/app/features/activos/components/asignacion-dialog.component.spec.ts#L38"><code>solo mantiene funcionarios Activos en los resultados de selección</code></a> comprueba el filtro. En backend, <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/AsignacionServiceTest.java#L49"><code>asignaActivoPrincipalYRegistraUnEvento</code></a> y <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/AsignacionServiceTest.java#L76"><code>rechazaFuncionarioPendienteYDesactivadoAntesDeCambiarElActivo</code></a> verifican la asignación y el rechazo de funcionarios no activos. La prueba de permisos <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/security/BodegaSecurityTest.java#L43"><code>perfilesDtiPuedenConsultarHistorialYDevolverAStock</code></a> verifica las rutas para ambos perfiles DTI.</td>
      <td width="275">Las pruebas verifican el filtro de funcionarios activos, la solicitud de asignación y los controles del servicio para el estado del funcionario y la disponibilidad del activo. Las capturas documentan las dos entradas visibles.</td>
    </tr>
    <tr>
      <td width="168"><strong>C2. Estado asignado y equipamiento vigente</strong></td>
      <td width="822">La <a href="captura-03-equipamiento-vigente-del-funcionario.png">captura de equipamiento vigente</a> muestra el equipo en la ficha del funcionario. <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/AsignacionServiceTest.java#L49"><code>asignaActivoPrincipalYRegistraUnEvento</code></a> verifica el estado &quot;Asignado&quot;. La integración PostgreSQL <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/ActivoJpaPostgresIntegrationTest.java#L114"><code>nativeJpaQueriesPreserveAssetAssignmentWarehouseCorrectionAndHistoryFlows</code></a> persiste la custodia vigente y la consulta de equipamiento. <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/EquipamientoFuncionarioServiceTest.java#L35"><code>separaEquiposPrincipalesYAccesoriosEnLaRespuesta</code></a> verifica los equipos devueltos como vigentes, y <a href="../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.spec.ts#L58"><code>muestra equipo principal, tipo, marca, modelo, etiqueta y número de serie</code></a> comprueba su presentación.</td>
      <td width="275">La asignación cambia el estado del activo y crea una custodia consultable. La integración contrasta los registros persistidos en PostgreSQL. La prueba de componente verifica los datos que se muestran en la ficha.</td>
    </tr>
    <tr>
      <td width="168"><strong>C3. Inicio de devolución desde la ficha o el parque</strong></td>
      <td width="822">Las capturas muestran la acción <a href="captura-04-devolucion-desde-ficha.png">Desasignar en la ficha del funcionario</a> y el <a href="captura-05-devolucion-desde-parque-computacional.png">diálogo iniciado desde Parque Computacional</a>. El código enlaza la acción de ficha en <a href="../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.ts#L136"><code>equipamiento-asignado.component.ts</code></a> y la del parque en <a href="../../../../frontend/src/app/features/activos/pages/parque-computacional-page.component.ts#L69"><code>parque-computacional-page.component.ts</code></a>. El servicio de asignación y el de Bodega cubren la operación posterior en <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/AsignacionServiceTest.java#L117"><code>devuelveAStockCierraLaCustodiaYRegistraUnUnicoEventoConMotivoLibre</code></a> y <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/BodegaServiceTest.java#L60"><code>ingresoDesdeAsignacionCierraCustodiaYRegistraUnSoloEventoAsociadoAlFuncionario</code></a>.</td>
      <td width="275">Las dos capturas documentan el inicio de devolución desde las vistas solicitadas. Las pruebas backend verifican el cierre de la custodia y el movimiento resultante. No hay una prueba automatizada de navegador que recorra los clics de ambas vistas.</td>
    </tr>
    <tr>
      <td width="168"><strong>C4. Motivo y destino de la devolución</strong></td>
      <td width="822">Las capturas de <a href="captura-04-devolucion-desde-ficha.png">devolución desde la ficha</a> y <a href="captura-05-devolucion-desde-parque-computacional.png">devolución desde el parque</a> muestran el motivo obligatorio y los destinos Stock operativo y Bodega DTI. En frontend, <a href="../../../../frontend/src/app/features/activos/components/asignacion-dialog.component.spec.ts#L53"><code>no envía la devolución si falta el motivo</code></a>, <a href="../../../../frontend/src/app/features/activos/components/asignacion-dialog.component.spec.ts#L62"><code>devuelve a stock con motivo libre y destino explícito</code></a> y <a href="../../../../frontend/src/app/features/activos/components/asignacion-dialog.component.spec.ts#L72"><code>dirige el envío a Bodega DTI al formulario de ingreso existente</code></a> verifican ambos caminos. Backend, <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/BodegaServiceTest.java#L60"><code>ingresoDesdeAsignacionCierraCustodiaYRegistraUnSoloEventoAsociadoAlFuncionario</code></a> prueba el destino Bodega y <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/AsignacionServiceTest.java#L117"><code>devuelveAStockCierraLaCustodiaYRegistraUnUnicoEventoConMotivoLibre</code></a> prueba el destino stock.</td>
      <td width="275">La interfaz exige motivo y destino antes de confirmar. Las pruebas comprueban el rechazo del motivo vacío, la devolución a stock y el envío a la operación de ingreso a Bodega.</td>
    </tr>
    <tr>
      <td width="168"><strong>C5. Historial con fecha, funcionario y responsable DTI</strong></td>
      <td width="822">La <a href="captura-06-historial-devolucion-a-bodega.png">captura del historial de devolución a Bodega</a> presenta el tipo y fecha del movimiento, los datos del activo y la persona responsable. La <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/ActivoJpaPostgresIntegrationTest.java#L291">integración PostgreSQL</a> verifica la fecha, el funcionario asociado y el usuario responsable de una asignación. <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/AsignacionServiceTest.java#L49"><code>asignaActivoPrincipalYRegistraUnEvento</code></a> y <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/BodegaServiceTest.java#L60"><code>ingresoDesdeAsignacionCierraCustodiaYRegistraUnSoloEventoAsociadoAlFuncionario</code></a> cubren la trazabilidad de asignación y devolución. El repositorio y el servicio de historial se prueban en <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/repository/HistorialEquipamientoRepositoryTest.java#L28"><code>consultaSoloFuncionarioYEventosDeAsignacionODevolucionConOrdenEstable</code></a> y <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/HistorialEquipamientoServiceTest.java#L34"><code>conservaAsignacionesDevolucionesYEventosRepetidosDelMismoActivo</code></a>.</td>
      <td width="275">La integración confirma fecha y responsable para la asignación. Las pruebas de servicio verifican que cada operación registre el identificador del usuario DTI y que los movimientos de devolución lleguen al historial. La consulta ordena los eventos por fecha.</td>
    </tr>
  </tbody>
</table>

## Capturas

Se adjuntan seis capturas funcionales. La ficha del requisito se excluyó de esta sección.

### C1. Selección para asignación

![Asignación iniciada desde Stock operativo](captura-01-asignacion-desde-stock.png)

![Asignación iniciada desde la ficha del funcionario](captura-02-asignacion-desde-ficha.png)

### C2. Equipamiento vigente

![Equipo que aparece en la ficha del funcionario](captura-03-equipamiento-vigente-del-funcionario.png)

### C3 y C4. Inicio de devolución, motivo y destino

![Devolución iniciada desde la ficha del funcionario](captura-04-devolucion-desde-ficha.png)

![Devolución iniciada desde Parque Computacional](captura-05-devolucion-desde-parque-computacional.png)

### C5. Historial

![Historial de una devolución a Bodega DTI](captura-06-historial-devolucion-a-bodega.png)

## Reportes de ejecución

- [Resumen de pruebas frontend](resultado-pruebas-frontend.txt)
- [Resumen de pruebas backend](resultado-pruebas-backend.txt)
- [Surefire de integración PostgreSQL](reporte-surefire-asignaciones-postgresql.xml) y [resumen](reporte-surefire-asignaciones-postgresql.txt)
- [Surefire del controlador de equipamiento](reporte-surefire-equipamiento-funcionario-controlador.xml) y [resumen](reporte-surefire-equipamiento-funcionario-controlador.txt)
- [Surefire del repositorio de custodias](reporte-surefire-custodia-repositorio.xml) y [resumen](reporte-surefire-custodia-repositorio.txt)
- [Surefire del repositorio de historial](reporte-surefire-historial-funcionario-repositorio.xml) y [resumen](reporte-surefire-historial-funcionario-repositorio.txt)
- [Surefire del servicio de asignaciones](reporte-surefire-asignacion-servicio.xml) y [resumen](reporte-surefire-asignacion-servicio.txt)
- [Surefire del servicio de Bodega](reporte-surefire-bodega-servicio.xml) y [resumen](reporte-surefire-bodega-servicio.txt)
- [Surefire del servicio de equipamiento](reporte-surefire-equipamiento-funcionario-servicio.xml) y [resumen](reporte-surefire-equipamiento-funcionario-servicio.txt)
- [Surefire del servicio de historial](reporte-surefire-historial-funcionario-servicio.xml) y [resumen](reporte-surefire-historial-funcionario-servicio.txt)
- [Surefire de seguridad de activos y bodegas](reporte-surefire-seguridad-activos.xml) y [resumen](reporte-surefire-seguridad-activos.txt)

Las pruebas de frontend son de componentes y usan servicios simulados. Las pruebas unitarias de backend emplean dobles de prueba. Las de seguridad ejercitan las reglas de Spring Security sobre rutas de prueba. Las pruebas de integración usan PostgreSQL temporal. Las capturas complementan estas verificaciones y muestran el estado de la interfaz.

## Ajuste de permisos aplicado

La interfaz permite a `PersonalDTI` y `JefeDTI` consultar el historial y gestionar asignaciones, y la captura del historial muestra la sesión `JefeDTI`. La revisión encontró que las reglas backend restringían el historial y la devolución a Stock operativo a `PersonalDTI`. Se autorizaron esas dos operaciones para ambos perfiles DTI. La prueba de seguridad permite historial, asignación y devolución para ambos perfiles, y deniega las operaciones de escritura a `Practicante`. El cambio está en [`SecurityConfiguration.java`](../../../../backend/src/main/java/cl/gorearaucania/dti/security/SecurityConfiguration.java#L80) y [`BodegaSecurityTest.java`](../../../../backend/src/test/java/cl/gorearaucania/dti/security/BodegaSecurityTest.java#L43). La regla de devolución está en [`SecurityConfiguration.java`](../../../../backend/src/main/java/cl/gorearaucania/dti/security/SecurityConfiguration.java#L92). No se modificó el frontend.

## Protección de datos

Las capturas conservan nombres y otros datos visibles tal como fueron proporcionados para la evidencia. Antes de reutilizarlas fuera del repositorio, verifica que esos datos puedan divulgarse en ese contexto.