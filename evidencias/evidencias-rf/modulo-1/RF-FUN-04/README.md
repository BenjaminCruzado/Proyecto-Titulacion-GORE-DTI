# RF-FUN-04 — Consulta del historial de trazabilidad de activos del funcionario

Esta carpeta reúne las capturas de la aplicación, la ficha de criterios de aceptación y los reportes automatizados del RF-FUN-04. Los enlaces llevan al código de cada prueba y a su resultado de ejecución.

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

| Criterio | Pruebas, código y captura | Resultado y alcance comprobado |
|---|---|---|
| **C1. Abrir el historial desde Equipamiento asignado** | La [captura del historial](captura-01-historial-solo-principales.png) muestra la vista abierta. El botón aparece en el [componente de equipamiento](../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.ts#L33). La prueba [`reserva la consulta del historial de activos a PersonalDTI`](../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.spec.ts#L46) verifica el permiso por rol, y [`endpointHistorialDevuelvePaginaDeEventos`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/controller/EquipamientoFuncionarioControllerTest.java#L87) verifica el endpoint paginado. | La pantalla y el endpoint tienen respaldo. No existe una prueba automatizada que haga clic en el botón desde la ficha y compruebe que abre esta vista. La cobertura automatizada de la interacción visual queda pendiente. |
| **C2. Mostrar datos del movimiento y del activo disponibles** | Las [capturas de movimientos](captura-02-historial-movimientos-y-responsables.png) muestran tipo, fecha, equipo, serie y etiqueta. [`conservaAsignacionesDevolucionesYEventosRepetidosDelMismoActivo`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/HistorialEquipamientoServiceTest.java#L34) comprueba el mapeo de tipo, fecha, categoría, tipo de equipo, marca, modelo, serie y código de inventario. [`endpointHistorialDevuelvePaginaDeEventos`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/controller/EquipamientoFuncionarioControllerTest.java#L87) verifica esos campos en la respuesta JSON. La prueba de consulta del [repositorio](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/repository/HistorialEquipamientoRepositoryTest.java#L28) revisa que la consulta incluya esos datos. | La prueba del servicio comprueba que los campos del evento se conservan. El controlador comprueba su serialización. Los datos del repositorio en estas pruebas se simulan, sin consultar una base de datos activa. |
| **C3. Identificar al responsable del registro** | Las capturas de [movimientos y responsables](captura-02-historial-movimientos-y-responsables.png) muestran el responsable y su RUT. La prueba del servicio de [mapeo de movimientos](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/HistorialEquipamientoServiceTest.java#L34) comprueba nombre, RUT y el texto alternativo cuando no hay responsable. La prueba del [endpoint de historial](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/controller/EquipamientoFuncionarioControllerTest.java#L87) comprueba nombre y RUT en la respuesta. El [repositorio](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/repository/HistorialEquipamientoRepositoryTest.java#L28) comprueba la unión con el funcionario responsable. | El mapeo y la respuesta del backend identifican al responsable cuando existe y manejan el dato ausente. No hay una prueba frontend que verifique su presentación en la tarjeta del movimiento. |
| **C4. Filtrar principales o todos, con páginas ordenadas de más reciente a más antiguo** | Las capturas muestran el filtro y fechas descendentes. [`paginaSiguienteUsaOffsetYConservaTotal`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/HistorialEquipamientoServiceTest.java#L106) comprueba la página siguiente y el total. La prueba de consulta del [repositorio](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/repository/HistorialEquipamientoRepositoryTest.java#L28) comprueba el orden descendente estable y `LIMIT/OFFSET`. El [componente](../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.ts#L25) presenta los filtros y [aplica el filtro a los eventos recibidos](../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.ts#L307). | La paginación y el orden descendente tienen pruebas backend. Detecté una limitación en el filtro. “Solo principales” filtra solo los eventos de la página ya descargada, mientras el total de páginas sigue contando todos los movimientos. Una página sin equipos principales puede mostrar el aviso de ausencia aunque existan movimientos principales en otras páginas. No hay una prueba automatizada del filtro visual. **Este criterio requiere revisión antes de marcarlo como completamente acreditado.** |
| **C5. Avisar cuando el filtro no tiene movimientos** | La [captura de historial vacío](captura-03-historial-sin-movimientos.png) muestra el mensaje del filtro. [`devuelvePaginaVaciaParaFuncionarioSinEventos`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/service/HistorialEquipamientoServiceTest.java#L56) comprueba la página vacía del servicio, y [`endpointDevuelvePaginaVaciaCuandoNoHayMovimientos`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/activo/controller/EquipamientoFuncionarioControllerTest.java#L105) comprueba la respuesta vacía del endpoint. El [componente](../../../../frontend/src/app/features/funcionarios/pages/equipamiento-asignado.component.ts#L43) define el texto mostrado. | El servicio y el endpoint devuelven ausencia de movimientos, y la captura demuestra el mensaje visible. Falta una prueba automatizada del componente que verifique el mensaje. La limitación de C4 también puede hacer que el mensaje se refiera solo a la página actual cuando está seleccionado “Solo principales”. |

## Capturas

### Historial con solo equipos principales

![Historial de activos con el filtro Solo principales](captura-01-historial-solo-principales.png)

### Movimientos y responsable

![Eventos de devolución y asignación con fecha, activo y responsable](captura-02-historial-movimientos-y-responsables.png)

### Historial sin movimientos para el filtro

![Mensaje cuando no hay movimientos de equipos principales](captura-03-historial-sin-movimientos.png)

## Criterios de aceptación de referencia

![Ficha de criterios de aceptación del RF-FUN-04](criterios-aceptacion-rf-fun-04.png)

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
