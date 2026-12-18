# RF-FUN-01 — Búsqueda y filtrado multicriterio de funcionarios

Esta carpeta reúne las capturas y los reportes automatizados que respaldan los cuatro criterios de aceptación. Las evidencias están en esta misma carpeta. Las capturas se muestran aquí y cada criterio indica qué archivo permite revisarlo.

## Criterios y evidencias

| Criterio | Qué se verifica | Evidencia visual | Pruebas automatizadas |
|---|---|---|---|
| **1. Búsqueda parcial** | El directorio recibe el texto ingresado y presenta coincidencias. El servicio busca en los campos admitidos y exige que coincidan todos los términos escritos. | [Captura 1: búsqueda con resultados](captura-01-directorio-con-resultados.png) | [Frontend: búsqueda y resultados](resultado-pruebas-frontend.txt) · [Backend: búsqueda por términos y campos](reporte-surefire-service.txt) |
| **2. Filtro por unidad y estado** | La interfaz envía texto, unidad organizacional y grupo de estado en la misma consulta. El backend combina el filtro de unidad con el de estado. La captura muestra una unidad seleccionada y la pestaña **Activos**. | [Captura 1: directorio filtrado](captura-01-directorio-con-resultados.png) | [Frontend: consulta combinada](resultado-pruebas-frontend.txt) · [Backend: composición de filtros](reporte-surefire-service.txt) |
| **3. Actualización y ausencia de coincidencias** | Al cambiar el texto, la interfaz realiza una nueva búsqueda y muestra un mensaje cuando no hay resultados. | [Captura 3: búsqueda sin resultados](captura-03-busqueda-sin-resultados.png) | [Frontend: actualización de búsqueda y estado vacío](resultado-pruebas-frontend.txt) |
| **4. Acceso a la ficha** | Al seleccionar una fila, la interfaz navega a la ficha del funcionario y presenta los datos recibidos. | [Captura 2: ficha del funcionario](captura-02-ficha-funcionario.png) | [Frontend: navegación a la ficha y pruebas del detalle](resultado-pruebas-frontend.txt) |

## Capturas

### 1. Directorio con búsqueda y filtros

![Directorio con resultados de búsqueda](captura-01-directorio-con-resultados.png)

### 2. Ficha del funcionario

![Ficha del funcionario seleccionado](captura-02-ficha-funcionario.png)

### 3. Búsqueda sin coincidencias

![Mensaje mostrado cuando no hay coincidencias](captura-03-busqueda-sin-resultados.png)

## Reportes de pruebas

- [Resultado detallado de frontend](resultado-pruebas-frontend.txt) — **20 pruebas aprobadas** en dos archivos de especificación.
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
