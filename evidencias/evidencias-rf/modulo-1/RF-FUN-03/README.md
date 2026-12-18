# RF-FUN-03 — Visualización del equipamiento y activos asignados actualmente

Esta carpeta reúne las capturas y los reportes automatizados asociados a los cuatro criterios de aceptación. Las evidencias están en esta misma carpeta. Las imágenes se muestran aquí y cada criterio enlaza los archivos que permiten revisarlo.

## Criterios y evidencias

| Criterio | Qué se verifica | Evidencia visual | Pruebas automatizadas |
|---|---|---|---|
| **1. Activos asignados y agrupados** | La ficha muestra los activos con custodia vigente, diferenciando equipos principales y accesorios o periféricos. | [Captura 1: equipos asignados](captura-01-equipos-asignados.png) | [Frontend: componente de equipamiento asignado](resultado-pruebas-frontend.txt) · [Backend: servicio de equipamiento](reporte-surefire-servicio.txt) |
| **2. Datos de identificación del activo** | Las tarjetas muestran tipo, marca, modelo, etiqueta de inventario y número de serie cuando esos datos están disponibles. | [Captura 1: datos de los equipos](captura-01-equipos-asignados.png) | [Backend: respuesta del servicio y datos de equipamiento](reporte-surefire-servicio.txt) |
| **3. Especificaciones técnicas e interfaces de red** | El usuario puede abrir las especificaciones del equipo y consultar sus características técnicas e interfaces de red registradas. | [Captura 2: especificaciones técnicas](captura-02-especificaciones-tecnicas.png) | [Frontend: apertura y presentación de especificaciones](resultado-pruebas-frontend.txt) · [Backend: servicio y controlador](resultado-pruebas-backend.txt) |
| **4. Funcionario sin activos vigentes** | Cuando no hay equipo con custodia vigente, la ficha muestra un mensaje explícito. Las asignaciones pendientes se excluyen del equipamiento actual. | [Captura 3: funcionario sin equipamiento](captura-03-sin-equipamiento.png) | [Frontend: mensaje vacío y exclusión de pendientes](resultado-pruebas-frontend.txt) · [Backend: respuesta vacía y asignaciones pendientes](reporte-surefire-servicio.txt) |

## Auditoría de pruebas por criterio

Se identificaron al menos cinco casos automatizados directos para cada criterio. Los nombres corresponden a las pruebas frontend o backend que aparecen en el código y los reportes enlazados.

| Criterio y cantidad | Pruebas identificadas |
|---|---|
| **1 · 5** | `muestra equipo principal, tipo, marca, modelo, etiqueta y número de serie`; `separaEquiposPrincipalesYAccesoriosEnLaRespuesta`; `utilizaCustodiaVigenteComoFiltroYNoDeduceEstadoOperativo`; `reportaAsignacionesPendientesSinIncluirlasComoActivosActuales`; `endpointDevuelveEquipamientoAgrupadoIncluyendoColeccionesVacias`. |
| **2 · 5** | `muestra equipo principal, tipo, marca, modelo, etiqueta y número de serie`; `conservaActivoSinDetalleDeComputador`; `conservaDetalleTecnicoParcialSinInventarUnidadesDeAlmacenamiento`; `conservaFamiliaCuandoElModeloEspecificoEsNulo`; `endpointExponeFamiliaYModeloEspecificoDelProcesador`. |
| **3 · 5** | `muestra la marca, familia y modelo específico cuando están disponibles`; `muestra sistema operativo, antivirus, memoria RAM y almacenamiento registrados`; `presenta todas las interfaces de red con sus direcciones registradas`; `omite el panel de interfaces de red si el activo no tiene interfaces registradas`; `omite la línea de modelo específico cuando es null y conserva la familia`. |
| **4 · 5** | `informa cuando el funcionario no tiene equipamiento asignado actualmente`; `no presenta asignaciones pendientes como equipo vigente y mantiene el aviso de ausencia`; `devuelveListasVaciasCuandoNoHayActivosVigentes`; `reportaAsignacionesPendientesSinIncluirlasComoActivosActuales`; `endpointDevuelveEquipamientoAgrupadoIncluyendoColeccionesVacias`. |

## Capturas

### 1. Equipos asignados

![Equipos principales asignados al funcionario](captura-01-equipos-asignados.png)

### 2. Especificaciones técnicas e interfaces de red

![Detalle técnico del equipo seleccionado](captura-02-especificaciones-tecnicas.png)

### 3. Estado sin equipamiento vigente

![Mensaje para un funcionario que no tiene equipo asignado](captura-03-sin-equipamiento.png)

## Reportes automatizados

- [Ejecución frontend](resultado-pruebas-frontend.txt) — **11 pruebas aprobadas** del componente de equipamiento asignado, incluidos agrupación, datos visibles, especificaciones, interfaces de red y estado vacío.
- [Ejecución backend](resultado-pruebas-backend.txt) — **15 pruebas aprobadas** entre controlador y servicio.
- [Surefire XML del controlador](reporte-surefire-controlador.xml) y [resumen legible](reporte-surefire-controlador.txt).
- [Surefire XML del servicio](reporte-surefire-servicio.xml) y [resumen legible](reporte-surefire-servicio.txt).

### Cómo repetir las pruebas

Desde la carpeta `frontend`:

```powershell
npm test -- --watch=false --include src/app/features/funcionarios/pages/equipamiento-asignado.component.spec.ts --reporters=verbose
```

Desde la raíz del repositorio:

```powershell
mvn -f backend/pom.xml '-Dtest=EquipamientoFuncionarioControllerTest,EquipamientoFuncionarioServiceTest' test
```

Las pruebas frontend verifican la presentación de datos, especificaciones y el estado vacío con el servicio simulado. Las pruebas backend comprueban controlador y servicio. Las capas se probaron por separado, sin una ejecución extremo a extremo contra una base de datos activa.

> **Privacidad:** las capturas muestran nombres, RUT y datos de activos. Antes de publicar el repositorio, confirma que sean ficticios o estén autorizados para difusión.
