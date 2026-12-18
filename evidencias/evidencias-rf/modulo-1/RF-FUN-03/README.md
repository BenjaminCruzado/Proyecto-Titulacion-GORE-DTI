# RF-FUN-03 — Visualización del equipamiento y activos asignados actualmente

Esta carpeta reúne las capturas y los reportes de ejecución del RF-FUN-03. La matriz enlaza cada criterio con los casos automatizados identificables en el código y con la captura que ilustra el comportamiento.

## Cómo ejecutar las pruebas automatizadas

Desde la carpeta `frontend`:

```powershell
npm test -- --watch=false --include src/app/features/funcionarios/pages/equipamiento-asignado.component.spec.ts --reporters=verbose
```

Desde la raíz del repositorio:

```powershell
mvn -f backend/pom.xml '-Dtest=EquipamientoFuncionarioControllerTest,EquipamientoFuncionarioServiceTest' test
```

Ejecución registrada el 18-12-2026 sobre la rama `prototipo7`, con base en el commit `91f4452`, Node.js 24.22.1 y OpenJDK 21.0.13. El comando frontend terminó con **11 pruebas aprobadas y 0 fallas**. Ocho casos verifican los criterios de este requisito y tres cubren observaciones e historial de activos. El comando backend terminó con **15 pruebas aprobadas y 0 fallas**, distribuidas entre controlador y servicio. Los totales corresponden a los archivos completos seleccionados. No se presentan como cantidad de pruebas únicas por criterio.

## Evidencia por criterio

| Criterio | Pruebas, código y captura | Resultado y alcance comprobado |
|---|---|---|
| **C1. Activos con custodia vigente, agrupados por tipo · 6 casos asociados** | Captura de [equipos asignados](captura-01-equipos-asignados.png). El frontend comprueba la agrupación y los datos de las tarjetas en [`muestra equipo principal, tipo, marca, modelo, etiqueta y número de serie`](../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.spec.ts#L58), y excluye asignaciones pendientes en [`no presenta asignaciones pendientes como equipo vigente y mantiene el aviso de ausencia`](../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.spec.ts#L105). El servicio verifica [`separaEquiposPrincipalesYAccesoriosEnLaRespuesta`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/EquipamientoFuncionarioServiceTest.java#L35), [`reportaAsignacionesPendientesSinIncluirlasComoActivosActuales`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/EquipamientoFuncionarioServiceTest.java#L65) y [`utilizaCustodiaVigenteComoFiltroYNoDeduceEstadoOperativo`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/EquipamientoFuncionarioServiceTest.java#L148). El controlador comprueba la respuesta agrupada en [`endpointDevuelveEquipamientoAgrupadoIncluyendoColeccionesVacias`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/controller/EquipamientoFuncionarioControllerTest.java#L34). | Las pruebas verifican la agrupación en el servicio, la respuesta del controlador y que el servicio solicite asignaciones vigentes. El repositorio se simula en la prueba de servicio, por lo que no valida la consulta de custodia en una base de datos activa. |
| **C2. Datos identificatorios disponibles para cada activo · 6 casos asociados** | En la captura de [equipos asignados](captura-01-equipos-asignados.png) se observan tipo, marca, modelo, etiqueta y número de serie. El caso frontend [`muestra equipo principal, tipo, marca, modelo, etiqueta y número de serie`](../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.spec.ts#L58) comprueba esos campos. En backend, [`conservaActivoSinDetalleDeComputador`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/EquipamientoFuncionarioServiceTest.java#L95), [`conservaDetalleTecnicoParcialSinInventarUnidadesDeAlmacenamiento`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/EquipamientoFuncionarioServiceTest.java#L110) y [`conservaFamiliaCuandoElModeloEspecificoEsNulo`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/EquipamientoFuncionarioServiceTest.java#L131) cubren datos completos y parciales. El controlador verifica el detalle en [`endpointExponeFamiliaYModeloEspecificoDelProcesador`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/controller/EquipamientoFuncionarioControllerTest.java#L56) y [`endpointConservaModeloEspecificoNuloSinTransformarlo`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/controller/EquipamientoFuncionarioControllerTest.java#L72). | La interfaz y la respuesta backend conservan los datos registrados. Los casos de detalle parcial comprueban que un campo ausente no se invente ni impida presentar los demás. |
| **C3. Consulta de especificaciones técnicas e interfaces de red · 8 casos asociados** | Captura de [especificaciones técnicas](captura-02-especificaciones-tecnicas.png). El frontend comprueba el detalle del procesador y una interfaz en [`muestra la marca, familia y modelo específico cuando están disponibles`](../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.spec.ts#L123), sistema operativo, antivirus, RAM y almacenamiento en [`muestra sistema operativo, antivirus, memoria RAM y almacenamiento registrados`](../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.spec.ts#L144), y múltiples interfaces en [`presenta todas las interfaces de red con sus direcciones registradas`](../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.spec.ts#L168). También verifica la omisión de paneles o campos no disponibles en [interfaces ausentes](../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.spec.ts#L191) y [modelo específico ausente](../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.spec.ts#L205). El servicio comprueba [`devuelveUnActivoUnaVezAunqueTengaVariasInterfaces`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/EquipamientoFuncionarioServiceTest.java#L78) y el controlador expone los datos del procesador en las pruebas de [modelo disponible](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/controller/EquipamientoFuncionarioControllerTest.java#L56) y [modelo ausente](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/controller/EquipamientoFuncionarioControllerTest.java#L72). | Los casos frontend abren el diálogo y comprueban su contenido. El servicio backend agrega las interfaces registradas al activo. Los datos de API usados por las pruebas frontend y el repositorio de la prueba de servicio son simulados. |
| **C4. Mensaje cuando no hay equipamiento con custodia vigente · 5 casos asociados** | Captura de [funcionario sin equipamiento](captura-03-sin-equipamiento.png). El componente comprueba el aviso en [`informa cuando el funcionario no tiene equipamiento asignado actualmente`](../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.spec.ts#L89) y separa pendientes de asignaciones vigentes en [`no presenta asignaciones pendientes como equipo vigente y mantiene el aviso de ausencia`](../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.spec.ts#L105). En backend, el servicio verifica [`devuelveListasVaciasCuandoNoHayActivosVigentes`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/EquipamientoFuncionarioServiceTest.java#L51) y [`reportaAsignacionesPendientesSinIncluirlasComoActivosActuales`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/EquipamientoFuncionarioServiceTest.java#L65). El controlador comprueba la respuesta agrupada con colecciones vacías en [su prueba de endpoint](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/controller/EquipamientoFuncionarioControllerTest.java#L34). | Las pruebas comprueban el texto de ausencia, que los registros pendientes no aparezcan como activos actuales y que la respuesta pueda contener colecciones vacías. |

## Capturas

### 1. Equipos asignados

![Equipos principales y accesorios asignados al funcionario](captura-01-equipos-asignados.png)

### 2. Especificaciones técnicas e interfaces de red

![Detalle técnico del equipo seleccionado](captura-02-especificaciones-tecnicas.png)

### 3. Estado sin equipamiento vigente

![Mensaje para un funcionario que no tiene equipamiento asignado actualmente](captura-03-sin-equipamiento.png)

## Reportes de ejecución

- [Salida completa de frontend](resultado-pruebas-frontend.txt)
- [Salida completa de backend](resultado-pruebas-backend.txt)
- [Reporte Surefire del controlador, XML](reporte-surefire-controlador.xml) y [resumen legible](reporte-surefire-controlador.txt)
- [Reporte Surefire del servicio, XML](reporte-surefire-servicio.xml) y [resumen legible](reporte-surefire-servicio.txt)

Las pruebas frontend comprueban el componente con un API simulado. Las pruebas unitarias del servicio usan repositorios simulados. Las pruebas del controlador emplean MockMvc independiente. Las capturas complementan esas pruebas con el aspecto de la pantalla. No se ejecutó una prueba extremo a extremo contra una base de datos activa para este requisito.

Las cantidades junto a los criterios cuentan ejecuciones asociadas entre frontend y backend. Una misma prueba puede respaldar más de un criterio. Por eso las cantidades no se suman para obtener el total de la suite.

La salida de Maven contiene una advertencia no fatal al consultar metadatos del repositorio de Flyway. La compilación y las 15 pruebas backend terminaron correctamente.

## Protección de datos

Las capturas pueden mostrar datos de funcionarios y activos. La autorización para publicar las imágenes con nombres y RUT se confirmó en esta conversación. Antes de sustituirlas por otras capturas, revisa que los datos sean ficticios o que exista autorización para difundirlos.
