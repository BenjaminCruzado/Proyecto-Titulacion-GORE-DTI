# RF-FUN-04 — Consulta del historial de trazabilidad de activos del funcionario

Esta carpeta reúne las capturas de la aplicación, la matriz de evidencia por criterio y los reportes automatizados del RF-FUN-04. Los enlaces llevan al código de cada prueba y a su resultado de ejecución.

## Cómo ejecutar las pruebas automatizadas

Desde la carpeta `frontend`:

```powershell
npm test -- --watch=false --include src/app/features/funcionarios/pages/equipamiento-asignado.component.spec.ts --reporters=verbose
```

Desde la raíz del repositorio:

```powershell
mvn -f backend/pom.xml '-Dtest=EquipamientoFuncionarioControllerTest,HistorialEquipamientoServiceTest,HistorialEquipamientoRepositoryTest' test
```

Ejecución registrada el 18-12-2026 en la rama `prototipo7`, con Node.js 24.22.1 y OpenJDK 21.0.13. El frontend terminó con **11 pruebas aprobadas y 0 fallas**. Solo una prueba del archivo seleccionado trata el acceso al historial por rol. No prueba la apertura de la vista, los filtros, la paginación ni el mensaje vacío. Las otras pruebas del archivo cubren equipamiento actual. El backend terminó con **14 pruebas aprobadas y 0 fallas**, distribuidas en controlador, servicio y repositorio. Los reportes completos están en esta carpeta.

## Evidencia por criterio

<table width="100%">
  <thead>
    <tr><th width="168">Criterio</th><th width="822">Pruebas, código y evidencia</th><th width="275">Resultado y alcance comprobado</th></tr>
  </thead>
  <tbody>
    <tr><td width="168"><strong>C1. Abrir el historial desde Equipamiento asignado</strong></td><td width="822">La <a href="captura-01-historial-solo-principales.png">captura del historial</a> muestra la vista abierta. El botón aparece en el <a href="../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.ts#L33">componente de equipamiento</a>. La prueba <a href="../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.spec.ts#L46"><code>reserva la consulta del historial de activos a PersonalDTI</code></a> verifica el permiso por rol, y <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/controller/EquipamientoFuncionarioControllerTest.java#L87"><code>endpoint<wbr>Historial<wbr>Devuelve<wbr>Pagina<wbr>De<wbr>Eventos</code></a> verifica el endpoint paginado.</td><td width="275">La pantalla y el endpoint tienen respaldo. No existe una prueba automatizada que haga clic en el botón desde la ficha y compruebe que abre esta vista. La cobertura automatizada de la interacción visual queda pendiente.</td></tr>
    <tr><td width="168"><strong>C2. Mostrar datos del movimiento y del activo disponibles</strong></td><td width="822">Las <a href="captura-02-historial-movimientos-y-responsables.png">capturas de movimientos</a> muestran tipo, fecha, equipo, serie y etiqueta. <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/HistorialEquipamientoServiceTest.java#L34"><code>conserva<wbr>Asignaciones<wbr>Devoluciones<wbr>YEventos<wbr>Repetidos<wbr>Del<wbr>Mismo<wbr>Activo</code></a> comprueba el mapeo de tipo, fecha, categoría, tipo de equipo, marca, modelo, serie y código de inventario. <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/controller/EquipamientoFuncionarioControllerTest.java#L87"><code>endpoint<wbr>Historial<wbr>Devuelve<wbr>Pagina<wbr>De<wbr>Eventos</code></a> verifica esos campos en la respuesta JSON. La prueba de consulta del <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/repository/HistorialEquipamientoRepositoryTest.java#L28">repositorio</a> revisa que la consulta incluya esos datos.</td><td width="275">La prueba del servicio comprueba que los campos del evento se conservan. El controlador comprueba su serialización. Los datos del repositorio en estas pruebas se simulan, sin consultar una base de datos activa.</td></tr>
    <tr><td width="168"><strong>C3. Identificar al responsable del registro</strong></td><td width="822">Las capturas de <a href="captura-02-historial-movimientos-y-responsables.png">movimientos y responsables</a> muestran el responsable y su RUT. La prueba del servicio de <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/HistorialEquipamientoServiceTest.java#L34">mapeo de movimientos</a> comprueba nombre, RUT y el texto alternativo cuando no hay responsable. La prueba del <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/controller/EquipamientoFuncionarioControllerTest.java#L87">endpoint de historial</a> comprueba nombre y RUT en la respuesta. El <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/repository/HistorialEquipamientoRepositoryTest.java#L28">repositorio</a> comprueba la unión con el funcionario responsable.</td><td width="275">El mapeo y la respuesta del backend identifican al responsable cuando existe y manejan el dato ausente. No hay una prueba frontend que verifique su presentación en la tarjeta del movimiento.</td></tr>
    <tr><td width="168"><strong>C4. Filtrar principales o todos, con páginas ordenadas de más reciente a más antiguo</strong></td><td width="822">Las capturas muestran el filtro y fechas descendentes. <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/HistorialEquipamientoServiceTest.java#L106"><code>pagina<wbr>Siguiente<wbr>Usa<wbr>Offset<wbr>YConserva<wbr>Total</code></a> comprueba la página siguiente y el total. La prueba de consulta del <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/repository/HistorialEquipamientoRepositoryTest.java#L28">repositorio</a> comprueba el orden descendente estable y <code>LIMIT/OFFSET</code>. El <a href="../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.ts#L25">componente</a> presenta los filtros y <a href="../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.ts#L307">aplica el filtro a los eventos recibidos</a>.</td><td width="275">La paginación y el orden descendente tienen pruebas backend. Detecté una limitación en el filtro. “Solo principales” filtra solo los eventos de la página ya descargada, mientras el total de páginas sigue contando todos los movimientos. Una página sin equipos principales puede mostrar el aviso de ausencia aunque existan movimientos principales en otras páginas. No hay una prueba automatizada del filtro visual. <strong>Este criterio requiere revisión antes de marcarlo como completamente acreditado.</strong></td></tr>
    <tr><td width="168"><strong>C5. Avisar cuando el filtro no tiene movimientos</strong></td><td width="822">La <a href="captura-03-historial-sin-movimientos.png">captura de historial vacío</a> muestra el mensaje del filtro. <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/HistorialEquipamientoServiceTest.java#L56"><code>devuelve<wbr>Pagina<wbr>Vacia<wbr>Para<wbr>Funcionario<wbr>Sin<wbr>Eventos</code></a> comprueba la página vacía del servicio, y <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/controller/EquipamientoFuncionarioControllerTest.java#L105"><code>endpoint<wbr>Devuelve<wbr>Pagina<wbr>Vacia<wbr>Cuando<wbr>No<wbr>Hay<wbr>Movimientos</code></a> comprueba la respuesta vacía del endpoint. El <a href="../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.ts#L43">componente</a> define el texto mostrado.</td><td width="275">El servicio y el endpoint devuelven ausencia de movimientos, y la captura demuestra el mensaje visible. Falta una prueba automatizada del componente que verifique el mensaje. La limitación de C4 también puede hacer que el mensaje se refiera solo a la página actual cuando está seleccionado “Solo principales”.</td></tr>
  </tbody>
</table>

## Capturas

### Historial con solo equipos principales

![Historial de activos con el filtro Solo principales](captura-01-historial-solo-principales.png)

### Movimientos y responsable

![Eventos de devolución y asignación con fecha, activo y responsable](captura-02-historial-movimientos-y-responsables.png)

### Historial sin movimientos para el filtro

![Mensaje cuando no hay movimientos de equipos principales](captura-03-historial-sin-movimientos.png)

## Reportes de ejecución

- [Salida completa de frontend](resultado-pruebas-frontend.txt)
- [Salida completa de backend](resultado-pruebas-backend.txt)
- [Reporte Surefire del controlador, XML](reporte-surefire-controlador.xml) y [resumen](reporte-surefire-controlador.txt)
- [Reporte Surefire del servicio, XML](reporte-surefire-servicio.xml) y [resumen](reporte-surefire-servicio.txt)
- [Reporte Surefire del repositorio, XML](reporte-surefire-repositorio.xml) y [resumen](reporte-surefire-repositorio.txt)

Las pruebas backend del servicio y repositorio usan dependencias simuladas. Las pruebas del controlador emplean MockMvc independiente. No se ejecutó una prueba extremo a extremo contra una base de datos activa. No se añadieron pruebas frontend en esta revisión. Las imágenes muestran datos identificatorios. Antes de redistribuirlas, confirma que sean ficticios o que exista autorización para difundirlos.

La salida de Maven incluye una advertencia no fatal de HTTP 401 al consultar metadatos del repositorio de Flyway. La compilación y las 14 pruebas backend finalizaron correctamente.

## Auditoría de cobertura

El conjunto ejecutado no alcanza cinco pruebas directas por criterio. Los totales de las suites no se pueden redistribuir como si cada prueba verificara todos los criterios. La matriz identifica los casos que realmente cubren cada comportamiento y deja pendientes las pruebas de la interacción visual. C4 también tiene la limitación descrita arriba. No asocié casos ajenos al historial para completar una cantidad.
