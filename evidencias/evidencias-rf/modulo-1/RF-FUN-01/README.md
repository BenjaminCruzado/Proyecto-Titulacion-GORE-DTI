# RF-FUN-01 — Búsqueda y filtrado multicriterio de funcionarios

Esta carpeta reúne las capturas y los reportes automatizados que respaldan los cuatro criterios de aceptación. Las evidencias están en esta misma carpeta. Las capturas se muestran aquí y cada criterio indica qué archivo permite revisarlo.

## Criterios y evidencias

| Criterio | Qué se verifica | Evidencia visual | Pruebas automatizadas |
|---|---|---|---|
| **1. Búsqueda parcial** | El directorio recibe el texto ingresado y presenta coincidencias. El servicio busca en los campos admitidos y exige que coincidan todos los términos escritos. | [Captura 1: búsqueda con resultados](captura-01-directorio-con-resultados.png) | [Frontend: búsqueda y resultados](resultado-pruebas-frontend.txt) · [Backend: búsqueda por términos y campos](reporte-surefire-service.txt) |
| **2. Filtro por unidad y estado** | La interfaz envía texto, unidad organizacional y grupo de estado en la misma consulta. El backend combina el filtro de unidad con el de estado. La captura muestra una unidad seleccionada y la pestaña **Activos**. | [Captura 1: directorio filtrado](captura-01-directorio-con-resultados.png) | [Frontend: consulta combinada](resultado-pruebas-frontend.txt) · [Backend: composición de filtros](reporte-surefire-service.txt) |
| **3. Actualización y ausencia de coincidencias** | Al cambiar el texto, la interfaz realiza una nueva búsqueda y muestra un mensaje cuando no hay resultados. | [Captura 3: búsqueda sin resultados](captura-03-busqueda-sin-resultados.png) | [Frontend: actualización de búsqueda y estado vacío](resultado-pruebas-frontend.txt) |
| **4. Acceso a la ficha** | Al seleccionar un resultado, la interfaz ofrece la navegación a la ficha mediante la fila y sus enlaces de datos. | [Captura 2: ficha del funcionario](captura-02-ficha-funcionario.png) | [Frontend: navegación a la ficha desde fila y enlaces](resultado-pruebas-frontend.txt) |

## Auditoría de pruebas por criterio

Cada criterio cuenta con al menos cinco casos automatizados directos. Los casos con entradas distintas de `it.each` cuentan como ejecuciones de prueba separadas.

| Criterio y cantidad | Pruebas identificadas |
|---|---|
| **1 · 5** | `envía el criterio de búsqueda parcial o compuesto` con RUT, nombre, apellido, código y nombre compuesto (5 ejecuciones). |
| **2 · 5** | `combina búsqueda por texto, unidad organizacional y estado operativo`; `recorre cualquier cantidad de niveles y filtra por el ID de la unidad elegida`; `usa Unidad de Control como raíz seleccionada`; `buscaPaginadaNormalizaTextoYFiltraUnidadExacta`; `especificacionCombinaUnidadYEstadoInactivoEnLaMismaConsulta`. |
| **3 · 5** | `busca funcionarios, muestra coincidencias o estado vacío y abre la ficha seleccionada`; `inicia sin filtros y Limpiar filtros restaura la consulta completa`; `directorioSinFiltrosBuscaTodoConPaginacionPorDefecto`; `busquedaVaciaSeTrataComoAusenciaDeTexto`; `directorioSeparaTodasLasPalabrasDeLaBusqueda`. |
| **4 · 6** | `busca funcionarios, muestra coincidencias o estado vacío y abre la ficha seleccionada`; `ofrece acceso a la ficha desde el enlace de 'RUT'`; `ofrece acceso a la ficha desde el enlace de 'nombre'`; `ofrece acceso a la ficha desde el enlace de 'cargo'`; `ofrece acceso a la ficha desde el enlace de 'unidad'`; `ofrece acceso a la ficha desde el enlace de 'código Methasys'`. |

## Capturas

### 1. Directorio con búsqueda y filtros

![Directorio con resultados de búsqueda](captura-01-directorio-con-resultados.png)

### 2. Ficha del funcionario

![Ficha del funcionario seleccionado](captura-02-ficha-funcionario.png)

### 3. Búsqueda sin coincidencias

![Mensaje mostrado cuando no hay coincidencias](captura-03-busqueda-sin-resultados.png)

## Reportes de pruebas

- [Resultado detallado de frontend](resultado-pruebas-frontend.txt) — **35 pruebas aprobadas** en dos archivos de especificación.
- [Resultado detallado de backend](resultado-pruebas-backend.txt) — **15 pruebas aprobadas** entre controlador y servicio.
- [Reporte XML del controlador](reporte-surefire-controller.xml) y [resumen del controlador](reporte-surefire-controller.txt).
- [Reporte XML del servicio](reporte-surefire-service.xml) y [resumen del servicio](reporte-surefire-service.txt).

### Cómo repetir las pruebas

Desde la carpeta `frontend`:

```powershell
npm test -- --watch=false --include src/app/features/funcionarios/pages/funcionarios-page.component.spec.ts --include src/app/features/funcionarios/pages/funcionario-detail-page.component.spec.ts --reporters=verbose
```

Desde la raíz del repositorio:

```powershell
mvn -f backend/pom.xml '-Dtest=FuncionarioControllerTest,FuncionarioServiceTest' test
```

Las pruebas frontend ejecutan los componentes con el servicio simulado. Las pruebas backend verifican el endpoint y la composición de los filtros de consulta. Ambas capas se probaron por separado. Estos reportes no representan una prueba extremo a extremo contra una base de datos activa.

> **Privacidad:** antes de publicar el repositorio, confirma que los nombres, RUT y demás datos visibles en las capturas sean ficticios o estén autorizados para difusión. El nombre de la cuenta que aparece en la barra superior también es visible.
