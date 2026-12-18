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

<table width="100%">
  <thead>
    <tr><th width="168">Criterio</th><th width="822">Pruebas, código y evidencia</th><th width="275">Resultado y alcance comprobado</th></tr>
  </thead>
  <tbody>
    <tr><td width="168"><strong>C1. Búsqueda parcial por RUT, nombre, apellido o código Methasys · 8 casos asociados</strong></td><td width="822">Captura de <a href="captura-01-directorio-con-resultados.png">resultados del directorio</a>. El frontend ejecuta cinco variantes en <a href="../../../../frontend/src/app/features/funcionarios/pages/funcionarios-page.component.spec.ts#L97"><code>envía el criterio de búsqueda parcial o compuesto</code></a>. El servicio backend comprueba <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/funcionario/service/FuncionarioServiceTest.java#L96"><code>normaliza<wbr>Tildes<wbr>En<wbr>Busquedas<wbr>Del<wbr>Directorio<wbr>YJefaturas</code></a>, <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/funcionario/service/FuncionarioServiceTest.java#L108"><code>directorio<wbr>Separa<wbr>Todas<wbr>Las<wbr>Palabras<wbr>De<wbr>La<wbr>Busqueda</code></a> y <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/funcionario/service/FuncionarioServiceTest.java#L120"><code>cada<wbr>Termino<wbr>Se<wbr>Busca<wbr>En<wbr>Todos<wbr>Los<wbr>Campos<wbr>YSe<wbr>Exigen<wbr>Todos<wbr>Los<wbr>Terminos</code></a>. <a href="resultado-pruebas-frontend.txt">Salida frontend</a> y <a href="reporte-surefire-service.xml">reporte del servicio</a>.</td><td width="275">Las pruebas verifican que el texto ingresado se envía al servicio y que la consulta backend genera condiciones para los campos previstos. El frontend usa un servicio simulado y la prueba backend inspecciona la especificación con Mockito, sin consultar una base de datos activa.</td></tr>
    <tr><td width="168"><strong>C2. Filtro por unidad y estado, combinado con texto · 7 casos asociados</strong></td><td width="822">La captura del <a href="captura-01-directorio-con-resultados.png">directorio filtrado</a> muestra la búsqueda y la unidad seleccionada. La interfaz verifica los parámetros combinados en <a href="../../../../frontend/src/app/features/funcionarios/pages/funcionarios-page.component.spec.ts#L110"><code>combina búsqueda por texto, unidad organizacional y estado operativo</code></a>, el reinicio de filtros en <a href="../../../../frontend/src/app/features/funcionarios/pages/funcionarios-page.component.spec.ts#L137"><code>inicia sin filtros y Limpiar filtros restaura la consulta completa</code></a>, la jerarquía en <a href="../../../../frontend/src/app/features/funcionarios/pages/funcionarios-page.component.spec.ts#L186"><code>recorre cualquier cantidad de niveles y filtra por el ID de la unidad elegida</code></a> y la raíz de Unidad de Control en <a href="../../../../frontend/src/app/features/funcionarios/pages/funcionarios-page.component.spec.ts#L256">su prueba</a>. El backend verifica filtro de texto y unidad en <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/funcionario/service/FuncionarioServiceTest.java#L44"><code>busca<wbr>Paginada<wbr>Normaliza<wbr>Texto<wbr>YFiltra<wbr>Unidad<wbr>Exacta</code></a>, la combinación de unidad y estado en <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/funcionario/service/FuncionarioServiceTest.java#L162"><code>especificacion<wbr>Combina<wbr>Unidad<wbr>YEstado<wbr>Inactivo<wbr>En<wbr>La<wbr>Misma<wbr>Consulta</code></a> y el paso de parámetros al servicio en <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/funcionario/controller/FuncionarioControllerTest.java#L32"><code>endpoint<wbr>Directorio<wbr>Pasa<wbr>Busqueda<wbr>Unidad<wbr>YPaginacion<wbr>Al<wbr>Servicio</code></a>.</td><td width="275">La prueba combinada de interfaz y la prueba de especificación verifican en conjunto texto, unidad y estado. Los demás casos cubren selección jerárquica, unidad, reinicio y paso de parámetros. La captura ilustra el filtro organizacional. La selección de estado se acredita mediante las pruebas automatizadas.</td></tr>
    <tr><td width="168"><strong>C3. Actualización de resultados y aviso sin coincidencias · 7 casos asociados</strong></td><td width="822"><a href="../../../../frontend/src/app/features/funcionarios/pages/funcionarios-page.component.spec.ts#L32"><code>busca funcionarios, muestra coincidencias o estado vacío y abre la ficha seleccionada</code></a> escribe en el campo, espera la respuesta, verifica coincidencias, cambia el texto y comprueba el aviso vacío. Las cinco variantes de texto en <a href="../../../../frontend/src/app/features/funcionarios/pages/funcionarios-page.component.spec.ts#L97"><code>envía el criterio de búsqueda parcial o compuesto</code></a> comprueban que los cambios de consulta se envían al servicio. <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/funcionario/service/FuncionarioServiceTest.java#L71"><code>busqueda<wbr>Vacia<wbr>Se<wbr>Trata<wbr>Como<wbr>Ausencia<wbr>De<wbr>Texto</code></a> comprueba el tratamiento de una consulta vacía. La captura de <a href="captura-03-busqueda-sin-resultados.png">búsqueda sin coincidencias</a> muestra el estado vacío.</td><td width="275">El caso de interfaz comprueba el refresco y el mensaje sin coincidencias. Los otros casos refuerzan la reconsulta al cambiar el texto y el tratamiento del filtro vacío. El API de la prueba frontend está simulado.</td></tr>
    <tr><td width="168"><strong>C4. Acceso a la Ficha Unificada desde un resultado · 6 casos asociados</strong></td><td width="822">El flujo de búsqueda hace clic en una fila y verifica la navegación a la ficha. <a href="../../../../frontend/src/app/features/funcionarios/pages/funcionarios-page.component.spec.ts#L67"><code>ofrece acceso a la ficha desde el enlace de RUT, nombre, cargo, unidad y código Methasys</code></a> se ejecuta para las cinco columnas enlazadas. La <a href="captura-02-ficha-funcionario.png">captura de la Ficha Unificada</a> muestra el destino.</td><td width="275">Las pruebas verifican la navegación desde la fila y desde cada enlace habilitado de sus datos. La captura complementa la comprobación visual del destino.</td></tr>
  </tbody>
</table>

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
