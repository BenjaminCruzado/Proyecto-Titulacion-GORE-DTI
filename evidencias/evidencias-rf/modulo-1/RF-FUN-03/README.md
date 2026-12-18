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

<table width="100%">
  <thead>
    <tr><th width="168">Criterio</th><th width="822">Pruebas, código y evidencia</th><th width="275">Resultado y alcance comprobado</th></tr>
  </thead>
  <tbody>
    <tr><td width="168"><strong>C1. Activos con custodia vigente, agrupados por tipo · 6 casos asociados</strong></td><td width="822">Captura de <a href="captura-01-equipos-asignados.png">equipos asignados</a>. El frontend comprueba la agrupación y los datos de las tarjetas en <a href="../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.spec.ts#L58"><code>muestra equipo principal, tipo, marca, modelo, etiqueta y número de serie</code></a>, y excluye asignaciones pendientes en <a href="../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.spec.ts#L105"><code>no presenta asignaciones pendientes como equipo vigente y mantiene el aviso de ausencia</code></a>. El servicio verifica <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/EquipamientoFuncionarioServiceTest.java#L35"><code>separa​Equipos​Principales​YAccesorios​En​La​Respuesta</code></a>, <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/EquipamientoFuncionarioServiceTest.java#L65"><code>reporta​Asignaciones​Pendientes​Sin​Incluirlas​Como​Activos​Actuales</code></a> y <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/EquipamientoFuncionarioServiceTest.java#L148"><code>utiliza​Custodia​Vigente​Como​Filtro​YNo​Deduce​Estado​Operativo</code></a>. El controlador comprueba la respuesta agrupada en <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/controller/EquipamientoFuncionarioControllerTest.java#L34"><code>endpoint​Devuelve​Equipamiento​Agrupado​Incluyendo​Colecciones​Vacias</code></a>.</td><td width="275">Las pruebas verifican la agrupación en el servicio, la respuesta del controlador y que el servicio solicite asignaciones vigentes. El repositorio se simula en la prueba de servicio, por lo que no valida la consulta de custodia en una base de datos activa.</td></tr>
    <tr><td width="168"><strong>C2. Datos identificatorios disponibles para cada activo · 6 casos asociados</strong></td><td width="822">En la captura de <a href="captura-01-equipos-asignados.png">equipos asignados</a> se observan tipo, marca, modelo, etiqueta y número de serie. El caso frontend <a href="../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.spec.ts#L58"><code>muestra equipo principal, tipo, marca, modelo, etiqueta y número de serie</code></a> comprueba esos campos. En backend, <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/EquipamientoFuncionarioServiceTest.java#L95"><code>conserva​Activo​Sin​Detalle​De​Computador</code></a>, <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/EquipamientoFuncionarioServiceTest.java#L110"><code>conserva​Detalle​Tecnico​Parcial​Sin​Inventar​Unidades​De​Almacenamiento</code></a> y <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/EquipamientoFuncionarioServiceTest.java#L131"><code>conserva​Familia​Cuando​El​Modelo​Especifico​Es​Nulo</code></a> cubren datos completos y parciales. El controlador verifica el detalle en <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/controller/EquipamientoFuncionarioControllerTest.java#L56"><code>endpoint​Expone​Familia​YModelo​Especifico​Del​Procesador</code></a> y <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/controller/EquipamientoFuncionarioControllerTest.java#L72"><code>endpoint​Conserva​Modelo​Especifico​Nulo​Sin​Transformarlo</code></a>.</td><td width="275">La interfaz y la respuesta backend conservan los datos registrados. Los casos de detalle parcial comprueban que un campo ausente no se invente ni impida presentar los demás.</td></tr>
    <tr><td width="168"><strong>C3. Consulta de especificaciones técnicas e interfaces de red · 8 casos asociados</strong></td><td width="822">Captura de <a href="captura-02-especificaciones-tecnicas.png">especificaciones técnicas</a>. El frontend comprueba el detalle del procesador y una interfaz en <a href="../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.spec.ts#L123"><code>muestra la marca, familia y modelo específico cuando están disponibles</code></a>, sistema operativo, antivirus, RAM y almacenamiento en <a href="../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.spec.ts#L144"><code>muestra sistema operativo, antivirus, memoria RAM y almacenamiento registrados</code></a>, y múltiples interfaces en <a href="../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.spec.ts#L168"><code>presenta todas las interfaces de red con sus direcciones registradas</code></a>. También verifica la omisión de paneles o campos no disponibles en <a href="../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.spec.ts#L191">interfaces ausentes</a> y <a href="../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.spec.ts#L205">modelo específico ausente</a>. El servicio comprueba <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/EquipamientoFuncionarioServiceTest.java#L78"><code>devuelve​Un​Activo​Una​Vez​Aunque​Tenga​Varias​Interfaces</code></a> y el controlador expone los datos del procesador en las pruebas de <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/controller/EquipamientoFuncionarioControllerTest.java#L56">modelo disponible</a> y <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/controller/EquipamientoFuncionarioControllerTest.java#L72">modelo ausente</a>.</td><td width="275">Los casos frontend abren el diálogo y comprueban su contenido. El servicio backend agrega las interfaces registradas al activo. Los datos de API usados por las pruebas frontend y el repositorio de la prueba de servicio son simulados.</td></tr>
    <tr><td width="168"><strong>C4. Mensaje cuando no hay equipamiento con custodia vigente · 5 casos asociados</strong></td><td width="822">Captura de <a href="captura-03-sin-equipamiento.png">funcionario sin equipamiento</a>. El componente comprueba el aviso en <a href="../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.spec.ts#L89"><code>informa cuando el funcionario no tiene equipamiento asignado actualmente</code></a> y separa pendientes de asignaciones vigentes en <a href="../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.spec.ts#L105"><code>no presenta asignaciones pendientes como equipo vigente y mantiene el aviso de ausencia</code></a>. En backend, el servicio verifica <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/EquipamientoFuncionarioServiceTest.java#L51"><code>devuelve​Listas​Vacias​Cuando​No​Hay​Activos​Vigentes</code></a> y <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/EquipamientoFuncionarioServiceTest.java#L65"><code>reporta​Asignaciones​Pendientes​Sin​Incluirlas​Como​Activos​Actuales</code></a>. El controlador comprueba la respuesta agrupada con colecciones vacías en <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/controller/EquipamientoFuncionarioControllerTest.java#L34">su prueba de endpoint</a>.</td><td width="275">Las pruebas comprueban el texto de ausencia, que los registros pendientes no aparezcan como activos actuales y que la respuesta pueda contener colecciones vacías.</td></tr>
  </tbody>
</table>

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
