# RF-FUN-01 — Búsqueda y filtrado multicriterio de funcionarios

Esta carpeta reúne las capturas y los reportes de ejecución del RF-FUN-01. La matriz enlaza cada criterio con casos automatizados identificables en el código y con la captura que ilustra el comportamiento.

## Cómo ejecutar las pruebas automatizadas

Desde la carpeta `frontend`:

```powershell
npm test -- --watch=false --include src/app/features/funcionarios/pages/funcionarios-page.component.spec.ts --include src/app/features/funcionarios/pages/funcionario-detail-page.component.spec.ts --reporters=verbose
```

Desde la raíz del repositorio:

```powershell
mvn -f backend/pom.xml '-Dtest=FuncionarioControllerTest,FuncionarioServiceTest' test
```

Ejecución registrada el 18-12-2026 sobre la rama `prototipo7`, con base en el commit `91f4452`, Node.js 24.22.1 y OpenJDK 21.0.13. El comando frontend terminó con **35 pruebas aprobadas y 0 fallas**. Ese total cubre dos archivos de prueba. Incluye el componente del directorio y el detalle del funcionario, cuyas pruebas cubren otras funciones como accesos y tickets. El total no equivale a 35 pruebas exclusivas de este requisito. El comando backend terminó con **15 pruebas aprobadas y 0 fallas** entre controlador y servicio. Los resultados completos y reportes están en esta carpeta.

## Evidencia por criterio

| Criterio | Pruebas, código y captura | Resultado y alcance comprobado |
|---|---|---|
| **C1. Búsqueda parcial por RUT, nombre, apellido o código Methasys · 8 casos asociados** | Captura de [resultados del directorio](captura-01-directorio-con-resultados.png). El frontend ejecuta cinco variantes en [`envía el criterio de búsqueda parcial o compuesto`](../../../../frontend/src/app/features/funcionarios/pages/funcionarios-page.component.spec.ts#L97). El servicio backend comprueba [`normalizaTildesEnBusquedasDelDirectorioYJefaturas`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/funcionario/service/FuncionarioServiceTest.java#L96), [`directorioSeparaTodasLasPalabrasDeLaBusqueda`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/funcionario/service/FuncionarioServiceTest.java#L108) y [`cadaTerminoSeBuscaEnTodosLosCamposYSeExigenTodosLosTerminos`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/funcionario/service/FuncionarioServiceTest.java#L120). [Salida frontend](resultado-pruebas-frontend.txt) y [reporte del servicio](reporte-surefire-service.xml). | Las pruebas verifican que el texto ingresado se envía al servicio y que la consulta backend genera condiciones para los campos previstos. El frontend usa un servicio simulado y la prueba backend inspecciona la especificación con Mockito, sin consultar una base de datos activa. |
| **C2. Filtro por unidad y estado, combinado con texto · 7 casos asociados** | La captura del [directorio filtrado](captura-01-directorio-con-resultados.png) muestra la búsqueda y la unidad seleccionada. La interfaz verifica los parámetros combinados en [`combina búsqueda por texto, unidad organizacional y estado operativo`](../../../../frontend/src/app/features/funcionarios/pages/funcionarios-page.component.spec.ts#L110), el reinicio de filtros en [`inicia sin filtros y Limpiar filtros restaura la consulta completa`](../../../../frontend/src/app/features/funcionarios/pages/funcionarios-page.component.spec.ts#L137), la jerarquía en [`recorre cualquier cantidad de niveles y filtra por el ID de la unidad elegida`](../../../../frontend/src/app/features/funcionarios/pages/funcionarios-page.component.spec.ts#L186) y la raíz de Unidad de Control en [su prueba](../../../../frontend/src/app/features/funcionarios/pages/funcionarios-page.component.spec.ts#L256). El backend verifica filtro de texto y unidad en [`buscaPaginadaNormalizaTextoYFiltraUnidadExacta`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/funcionario/service/FuncionarioServiceTest.java#L44), la combinación de unidad y estado en [`especificacionCombinaUnidadYEstadoInactivoEnLaMismaConsulta`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/funcionario/service/FuncionarioServiceTest.java#L162) y el paso de parámetros al servicio en [`endpointDirectorioPasaBusquedaUnidadYPaginacionAlServicio`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/funcionario/controller/FuncionarioControllerTest.java#L32). | La prueba combinada de interfaz y la prueba de especificación verifican en conjunto texto, unidad y estado. Los demás casos cubren selección jerárquica, unidad, reinicio y paso de parámetros. La captura ilustra el filtro organizacional. La selección de estado se acredita mediante las pruebas automatizadas. |
| **C3. Actualización de resultados y aviso sin coincidencias · 7 casos asociados** | [`busca funcionarios, muestra coincidencias o estado vacío y abre la ficha seleccionada`](../../../../frontend/src/app/features/funcionarios/pages/funcionarios-page.component.spec.ts#L32) escribe en el campo, espera la respuesta, verifica coincidencias, cambia el texto y comprueba el aviso vacío. Las cinco variantes de texto en [`envía el criterio de búsqueda parcial o compuesto`](../../../../frontend/src/app/features/funcionarios/pages/funcionarios-page.component.spec.ts#L97) comprueban que los cambios de consulta se envían al servicio. [`busquedaVaciaSeTrataComoAusenciaDeTexto`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/funcionario/service/FuncionarioServiceTest.java#L71) comprueba el tratamiento de una consulta vacía. La captura de [búsqueda sin coincidencias](captura-03-busqueda-sin-resultados.png) muestra el estado vacío. | El caso de interfaz comprueba el refresco y el mensaje sin coincidencias. Los otros casos refuerzan la reconsulta al cambiar el texto y el tratamiento del filtro vacío. El API de la prueba frontend está simulado. |
| **C4. Acceso a la Ficha Unificada desde un resultado · 6 casos asociados** | El flujo de búsqueda hace clic en una fila y verifica la navegación a la ficha. [`ofrece acceso a la ficha desde el enlace de RUT, nombre, cargo, unidad y código Methasys`](../../../../frontend/src/app/features/funcionarios/pages/funcionarios-page.component.spec.ts#L67) se ejecuta para las cinco columnas enlazadas. La [captura de la Ficha Unificada](captura-02-ficha-funcionario.png) muestra el destino. | Las pruebas verifican la navegación desde la fila y desde cada enlace habilitado de sus datos. La captura complementa la comprobación visual del destino. |

## Capturas

### 1. Directorio con resultados y filtros

![Directorio con resultados de búsqueda y filtros organizacionales](captura-01-directorio-con-resultados.png)

### 2. Ficha Unificada

![Ficha Unificada del funcionario seleccionado](captura-02-ficha-funcionario.png)

### 3. Búsqueda sin coincidencias

![Mensaje mostrado cuando no hay funcionarios que coincidan](captura-03-busqueda-sin-resultados.png)

## Reportes de ejecución

- [Salida completa de frontend](resultado-pruebas-frontend.txt)
- [Salida completa de backend](resultado-pruebas-backend.txt)
- [Reporte Surefire del controlador, XML](reporte-surefire-controller.xml) y [resumen legible](reporte-surefire-controller.txt)
- [Reporte Surefire del servicio, XML](reporte-surefire-service.xml) y [resumen legible](reporte-surefire-service.txt)

Las pruebas frontend comprueban el componente con un API simulado. Las pruebas de servicio backend usan dependencias simuladas y verifican la construcción de la consulta. La prueba del controlador comprueba el traspaso de parámetros al servicio. No se ejecutó una prueba de navegador extremo a extremo ni una consulta de integración a una base de datos activa para este requisito.

Las cantidades junto a los criterios cuentan ejecuciones asociadas entre frontend y backend. Una misma prueba puede respaldar más de un criterio. Por eso las cantidades no se suman para obtener el total de la suite. En las variantes parametrizadas se cuenta cada entrada ejecutada, tal como aparece en el reporte.

La salida de Maven contiene una advertencia no fatal al consultar metadatos del repositorio de Flyway. La compilación y las 15 pruebas backend terminaron correctamente.

## Protección de datos

Las capturas muestran nombres y RUT. La autorización para publicar estas imágenes se confirmó en esta conversación. Antes de sustituirlas por otras capturas, revisa que los datos sean ficticios o que exista autorización para difundirlos.
