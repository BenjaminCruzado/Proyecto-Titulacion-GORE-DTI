# RF-CON-01 — Registro de metadatos de licitaciones y contratos asistido por IA

Esta carpeta reúne la ficha del requisito como referencia y capturas del flujo de selección de expedientes, extracción y revisión de sugerencias.

## Evidencia por criterio

| Criterio | Evidencia y verificación |
|---|---|
| **C1. Seleccionar una carpeta de Drive y extraer sus documentos** | [Selección de carpeta](captura-01-seleccion-expediente-anonimizado.png) y [procesamiento de documentos](captura-02-extraccion-documentos-anonimizada.png). Las pruebas de [selección, navegación y extracción persistida](../../../../frontend/src/app/features/contratos/pages/google-drive-page.component.spec.ts) y [política de carpetas](reporte-surefire-GoogleDriveFolderPolicyTest.txt) cubren este flujo. |
| **C2. Analizar el contenido y proponer metadatos y estado** | [Sugerencia de metadatos](captura-03-sugerencias-metadatos-anonimizadas.png) y [sugerencia de datos de adjudicación](captura-04-sugerencia-presupuesto-anonimizada.png). La integración de [consolidación RF-CON-01](reporte-surefire-RfConsolidationPostgresIntegrationTest.txt), el análisis incremental y la normalización de estados se incluyen en los reportes backend. |
| **C3. Mostrar propuestas con documentos y evidencia** | Las capturas [de sugerencias](captura-03-sugerencias-metadatos-anonimizadas.png) y [de adjudicación](captura-04-sugerencia-presupuesto-anonimizada.png) conservan el origen y fragmentos de respaldo con los identificadores y títulos anonimizados. La prueba `jsonbRoundTripPreservesAlternativeAndCrossDocumentEvidence` está en el reporte de integración RF-CON-01. |
| **C4. Usar una sugerencia o editar metadatos y guardar explícitamente** | Las capturas muestran la acción para aplicar una sugerencia y los campos editables. Las pruebas frontend de revisión y guardado, junto con la integración PostgreSQL RF-CON-01, verifican los flujos relacionados. Las imágenes recibidas no incluyen una pantalla posterior que confirme el guardado de estos mismos metadatos. |

## Resultados de prueba

El grupo frontend terminó con **44 pruebas aprobadas en 7 archivos**, sin fallos. El grupo backend terminó con **45 pruebas ejecutadas, 44 aprobadas, 1 omitida y ningún fallo ni error**. La prueba omitida requiere una segunda base PostgreSQL desechable separada para verificar una migración desde la versión 19.

La integración RF-CON-01 se ejecutó contra PostgreSQL 18.6 en un contenedor local desechable, que se detuvo al finalizar. Consulta el [resumen de pruebas](resumen-pruebas.txt), las [salidas completas del frontend](resultado-pruebas-frontend.txt) y [backend](resultado-pruebas-backend.txt), y los reportes Surefire en texto y XML.

Las pruebas frontend actualizaron sus datos de prueba para incluir la fecha de cierre obligatoria y para reflejar la firma vigente del servicio de configuración. La integración RF-CON-01 actualizó un fixture de consolidación al esquema de la versión 61 y amplió el tiempo de espera del helper usado por el documento largo. Estos cambios son solo de pruebas. No se modificó lógica de producción en esta tarea.

```powershell
# Frontend, desde frontend/
npm test -- --watch=false --include src/app/features/contratos/pages/google-drive-page.component.spec.ts --include src/app/features/contratos/pages/expediente-review-page.component.spec.ts --include src/app/features/contratos/components/ai-field-suggestions.component.spec.ts --include src/app/features/contratos/pages/licitacion-save-flow.integration.spec.ts --include src/app/features/contratos/pages/modulo3-forms.component.spec.ts --include src/app/features/contratos/services/google-drive-api.service.spec.ts --include src/app/features/contratos/services/modulo3-api.service.spec.ts

# Backend, con RFCON_TEST_DB_DISPOSABLE=true y RFCON_TEST_JDBC_URL apuntando a una base PostgreSQL 18.6 desechable
mvn -f backend/pom.xml '-Dtest=RfConsolidationPostgresIntegrationTest,Modulo3CorePostgresIntegrationTest,GoogleDriveFolderPolicyTest,GoogleDriveProcessingJobServiceTest,ExpedienteAnalysisIncrementalTest,ConsolidatedFieldStateNormalizerTest' test
```

## Capturas

La ficha del requisito se conserva sin cambios.

### Ficha del requisito

![Ficha RF-CON-01](captura-00-requisito-rf-con-01.png)

### Selección del expediente

![Selección de carpeta de Drive](captura-01-seleccion-expediente-anonimizado.png)

### Extracción y análisis

![Procesamiento del documento](captura-02-extraccion-documentos-anonimizada.png)

### Revisión de sugerencias

![Sugerencias de metadatos](captura-03-sugerencias-metadatos-anonimizadas.png)

![Sugerencia de datos de adjudicación](captura-04-sugerencia-presupuesto-anonimizada.png)

## Privacidad y alcance

En las capturas de la aplicación se sustituyeron el nombre de la persona usuaria, los nombres de carpetas y expedientes, los identificadores de Drive, los títulos de documentos y proyectos, el número de resolución y los montos exactos. Se conservaron la navegación, los estados, los conteos y las fechas visibles. La ficha del requisito quedó intacta.

Las cuatro capturas de interfaz son copias editadas con una herramienta de imagen generativa. Se revisaron visualmente, aunque pueden conservar pequeñas diferencias de renderizado respecto de la pantalla original.
