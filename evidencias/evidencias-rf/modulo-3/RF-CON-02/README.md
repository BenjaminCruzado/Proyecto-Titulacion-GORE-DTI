# RF-CON-02 — Sistema de alertas de vencimientos y garantías

Esta carpeta reúne capturas funcionales y resultados de prueba del módulo de alertas y de los registros contractuales.

## Evidencia por criterio

| Criterio | Evidencia y verificación |
|---|---|
| **C1. Configurar días de anticipación** | [Configuración de umbrales](captura-01-configuracion-umbrales-anonimizada.png) muestra campos para licitaciones, contratos y garantías. La prueba frontend de [configuración de alertas](../../../../frontend/src/app/features/contratos/services/modulo3-api.service.spec.ts) y la integración [de configuración con auditoría](reporte-surefire-integracion-modulo3.txt) verifican el envío y persistencia de los valores. |
| **C2. Generar alertas dentro del umbral** | [Alertas visibles](captura-02-alertas-vencimiento-anonimizadas.png) muestra un vencimiento y uno próximo. La integración verifica la sincronización de alertas desde los registros habilitados. |
| **C3. Identificar vencimientos superados** | La captura de alertas muestra el estado **VENCIDA** para un contrato vencido. Las fechas se ocultaron para proteger datos del registro. |
| **C4. Habilitar, inhabilitar y filtrar registros** | [Extracto de registros](captura-03-registros-contratos-anonimizados.png) conserva los estados y controles de registro. La captura de alertas muestra filtros por categoría, tipo y estado, y la integración verifica sus combinaciones y paginación. Las capturas recibidas no muestran una acción de inhabilitación ya aplicada ni un filtro de registros por vigencia ya ejecutado. |

## Pruebas

El frontend terminó con **5 pruebas aprobadas**. El backend terminó con **15 pruebas aprobadas**, sin fallos ni errores. Las pruebas backend incluyen sincronización de alertas, lectura y actualización de umbrales con auditoría y filtros de alertas por categoría, tipo y estado.

Consulta el [resumen](resumen-pruebas.txt), el [resultado frontend](resultado-pruebas-frontend.txt), el [resultado backend](resultado-pruebas-backend.txt) y los [reportes Surefire](reporte-surefire-alertas.txt) y [de integración](reporte-surefire-integracion-modulo3.txt).

Comandos ejecutados

```powershell
npm test -- --watch=false --include src/app/features/contratos/services/modulo3-api.service.spec.ts
mvn -f backend/pom.xml '-Dtest=Modulo3AlertServiceTest,Modulo3CorePostgresIntegrationTest' test
```

## Capturas

### Configuración de umbrales

![Configuración de umbrales para licitaciones, contratos y garantías](captura-01-configuracion-umbrales-anonimizada.png)

### Alertas de vencimiento

![Alertas de vencimiento con fechas anonimizadas](captura-02-alertas-vencimiento-anonimizadas.png)

### Registros contractuales

![Registros de contratos con estados y controles](captura-03-registros-contratos-anonimizados.png)

## Privacidad y alcance

Se reemplazaron el nombre de la persona usuaria, identificadores de contratos y licitación, nombres de proveedores, RUT, fechas y monto exacto. Se conservaron los umbrales visibles y los estados para mantener el contexto funcional de la prueba. El extracto de la tabla se recortó al área relevante para evitar distorsionar la captura completa.

Las capturas de interfaz editadas se generaron con una herramienta de imagen. Pueden presentar pequeñas diferencias visuales frente a la aplicación original. No se modificó lógica de producción para esta evidencia.
