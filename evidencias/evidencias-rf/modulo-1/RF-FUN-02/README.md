# RF-FUN-02 — Consulta y edición de accesos institucionales

Esta carpeta reúne en un solo lugar las capturas y los reportes automatizados asociados a los cinco criterios de aceptación. Las imágenes se muestran aquí y cada criterio enlaza las evidencias que permiten revisarlo.

## Criterios y evidencias

| Criterio | Qué se verifica | Evidencia visual | Pruebas automatizadas |
|---|---|---|---|
| **1. Consulta del estado de accesos** | La ficha muestra los accesos institucionales registrados y permite consultar su estado habilitado o deshabilitado. | [Captura 1: accesos consultados](captura-01-consulta-accesos.png) | [Frontend: lectura y presentación de accesos](resultado-pruebas-frontend.txt) · [Backend: servicio de accesos](reporte-surefire-accesos.txt) |
| **2. Edición por usuarios autorizados** | La interfaz permite editar accesos y perfiles. Las pruebas verifican la disponibilidad de gestión para PersonalDTI y JefeDTI y las reglas para habilitar o deshabilitar recursos. | [Captura 2: edición de accesos](captura-02-edicion-accesos.png) | [Frontend: permisos y edición](resultado-pruebas-frontend.txt) · [Backend: reglas de actualización](reporte-surefire-accesos.txt) |
| **3. Confirmación previa al guardado** | Antes de aplicar los cambios, la interfaz presenta una confirmación con el funcionario y los cambios que se guardarán. | [Captura 3: confirmación de cambios](captura-03-confirmacion-cambios.png) | [Frontend: pruebas de edición](resultado-pruebas-frontend.txt) · [Backend: actualización de accesos](reporte-surefire-accesos.txt) |
| **4. Cambios reflejados al volver a consultar** | Después de guardar, la ficha muestra el resultado actualizado y los accesos habilitados. | [Captura 4: cambios guardados](captura-04-cambios-guardados.png) | [Frontend: lectura de accesos](resultado-pruebas-frontend.txt) · [Backend: actualización de accesos](reporte-surefire-accesos.txt) |
| **5. Registro de responsable y fecha** | El historial presenta las operaciones, su fecha, el responsable y los cambios de estado realizados. Las pruebas del servicio verifican el registro y consulta de auditoría. | [Captura 5: historial de accesos](captura-05-historial-accesos.png) | [Backend: pruebas de auditoría e historial](reporte-surefire-accesos.txt) · [Reporte Surefire XML](reporte-surefire-accesos.xml) |

## Auditoría de pruebas por criterio

Cada criterio tiene al menos cinco pruebas directas entre frontend y backend. Se listan por el nombre del caso registrado en los reportes.

| Criterio y cantidad | Pruebas identificadas |
|---|---|
| **1 · 5** | `conserva todos los grupos, subgrupos, perfiles, permisos y estados recibidos`; `agrupaRecursosDirectosYSubgruposSinInventarNivelParaSubgrupoNulo`; `dtoDeAccesosExponeComoCarpetaUnRecursoSinFilaNiPermiso`; `catalogoCompletoUsaLaConsultaDeEdicionYConservaClasificacionYJerarquia`; `ordenaLosGruposConLaPrioridadDtiYEntregaPerfilesYPermiso`. |
| **2 · 5** | `permite a PersonalDTI y JefeDTI gestionar accesos e historiales`; `actualizaPerfilesSinCambiarUnAccesoYaHabilitado`; `quitarPerfilEscribeLaListaRestanteYAuditaPerfilesEliminados`; `rechazaPerfilesFueraDelCatalogoSinSobrescribirObservaciones`; `rechazaCambiosSobreSistemasInactivosSinEscribir`. |
| **3 · 5** | `solicita confirmación si existen cambios válidos`; `no abre confirmación cuando no hay cambios pendientes`; `bloquea la confirmación cuando hay validaciones pendientes`; `permite cancelar la confirmación antes de guardar`; `mantiene abierta la confirmación mientras se está guardando`. |
| **4 · 5** | `registra únicamente el permiso que cambia y permite volver a su valor original`; `actualizaPerfilesSinCambiarUnAccesoYaHabilitado`; `alHabilitarPorPrimeraVezUsaActorAutenticadoEnAccesoYAuditoria`; `alActualizarAccesoExistenteActualizaEstadoYResponsable`; `habilitaCarpetaSinAccesoPrevioCreandoFilaConPermisoYAuditandoElAccesoNuevo`. |
| **5 · 5** | `alHabilitarPorPrimeraVezUsaActorAutenticadoEnAccesoYAuditoria`; `deshabilitarUltimoPerfilAuditaEstadoYPerfilesEnUnSoloEvento`; `auditoriaUsaAlFuncionarioAutenticadoComoResponsable`; `historialDeserializaCambiosPorEventoYUsaPaginacion`; `historialCalculaPerfilesAgregadosYEliminadosConNombreDelSistema`. |

## Capturas

### 1. Consulta de accesos institucionales

![Accesos institucionales consultados en la ficha](captura-01-consulta-accesos.png)

### 2. Edición de accesos

![Controles para editar estados de acceso y perfiles](captura-02-edicion-accesos.png)

### 3. Confirmación de los cambios

![Resumen de cambios antes de confirmar y guardar](captura-03-confirmacion-cambios.png)

### 4. Resultado después de guardar

![Confirmación de guardado y accesos actualizados](captura-04-cambios-guardados.png)

### 5. Historial de accesos

![Historial con fecha, responsable y detalle de los cambios](captura-05-historial-accesos.png)

## Reportes automatizados

- [Ejecución frontend](resultado-pruebas-frontend.txt) — **17 pruebas aprobadas** del componente de ficha, incluyendo cinco casos específicos de confirmación.
- [Ejecución backend](resultado-pruebas-backend.txt) — **31 pruebas aprobadas** del servicio de accesos.
- [Surefire XML de accesos](reporte-surefire-accesos.xml) y [resumen legible](reporte-surefire-accesos.txt).

### Cómo repetir las pruebas

Desde la carpeta `frontend`:

```powershell
npm test -- --watch=false --include src/app/features/funcionarios/pages/funcionario-detail-page.component.spec.ts --reporters=verbose
```

Desde la raíz del repositorio:

```powershell
mvn -f backend/pom.xml '-Dtest=AccesoServiceTest' test
```

Las pruebas frontend ejecutan el componente con servicios simulados. Las pruebas backend verifican las reglas del servicio, incluidos cambios de estado, perfiles y auditoría. Las capas se probaron por separado y este conjunto no representa una prueba extremo a extremo contra una base de datos activa.

> **Privacidad:** las capturas muestran nombres y RUT. Antes de publicar el repositorio, confirma que sean ficticios o estén autorizados para difusión.
