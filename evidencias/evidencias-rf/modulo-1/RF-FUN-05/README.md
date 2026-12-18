# RF-FUN-05 — Gestión de solicitudes de acceso institucional

Esta carpeta reúne la ficha de criterios, ocho capturas seleccionadas, los resultados de las suites automatizadas y los reportes JUnit de backend. Las capturas cubren los cinco criterios sin repetir cada paso del flujo.

## Ejecución de las pruebas

Desde `frontend` se ejecutaron las siete especificaciones de solicitudes:

```powershell
npm test -- --watch=false --include src/app/features/solicitudes/pages/solicitud-detalle-page.component.spec.ts --include src/app/features/solicitudes/components/accesos-solicitud.component.spec.ts --include src/app/features/solicitudes/components/grupos-correo-solicitud.component.spec.ts --include src/app/features/solicitudes/components/methasys-preparacion.component.spec.ts --include src/app/features/solicitudes/components/usuario-preparacion.component.spec.ts --include src/app/features/solicitudes/components/solicitud-deshabilitacion.component.spec.ts --include src/app/features/solicitudes/services/solicitudes-api.service.spec.ts --reporters=verbose
```

Desde la raíz del repositorio se ejecutaron los casos backend de recepción, consulta, preparación, aprobación y deshabilitación:

```powershell
mvn -f backend/pom.xml '-Dtest=ConsultaSolicitudFichaControllerTest,SolicitudFichaControllerTest,SolicitudFichaServiceTest,SolicitudFichaRepositoryTest,SolicitudPreparacionServiceTest,SolicitudAprobacionServiceTest,SolicitudAprobacionRepositoryTest,SolicitudAprobacionPostgresIntegrationTest,SolicitudDeshabilitacionServiceTest,SolicitudDeshabilitacionPostgresIntegrationTest,SolicitudFichaJpaPostgresIntegrationTest' test
```

Ejecución registrada el 18-12-2026 con Node.js 24.22.1, OpenJDK 21.0.13 y PostgreSQL 16.16 para las pruebas de integración. El frontend terminó con **63 pruebas aprobadas en 7 archivos**. El backend terminó con **113 pruebas aprobadas, 0 fallas y 0 errores** en 11 clases. Los reportes por clase están en [`reportes-surefire/`](reportes-surefire/). Los totales corresponden a las suites completas y no se atribuyen por igual a cada criterio.

## Evidencia por criterio

| Criterio | Captura y pruebas relacionadas | Alcance y observaciones |
|---|---|---|
| **C1. Bandeja con los datos de recepción** | [Captura de la bandeja](captura-01-bandeja-solicitudes.png). [`listaIncluyeLosEstadosYTiposRealesDeLaPagina`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/solicitud/controller/ConsultaSolicitudFichaControllerTest.java#L32) verifica tipo, estado y total de la página en la respuesta del endpoint. [`consultaTodosLosTiposCuandoNoSeIndicaFiltro`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/solicitud/service/SolicitudFichaServiceTest.java#L40) verifica la consulta sin filtro de tipo. | La captura presenta código, tipo, funcionario, RUT, estado y recepción. No hay una prueba del componente de bandeja que compruebe la presentación visual de esos campos. |
| **C2. Búsqueda y filtros** | [Captura con búsqueda y tipo seleccionado](captura-02-busqueda-y-filtros.png). [`normalizaFiltroYRechazaTipoDesconocido`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/solicitud/service/SolicitudFichaServiceTest.java#L54) comprueba la normalización de la consulta y del tipo, y el rechazo de un tipo inválido. La [página de solicitudes](../../../../frontend/src/app/features/solicitudes/pages/solicitudes-page.component.ts#L104) conecta búsqueda, tipo y estado con la consulta. | La captura muestra una búsqueda por nombre junto con el tipo de solicitud. No existe una prueba automatizada de la bandeja que verifique coincidencias por código, RUT y nombre, ni la combinación de los filtros de tipo y estado. La cobertura automatizada de este criterio es parcial. |
| **C3. Preparación y aprobación de habilitación** | Capturas de [preparación](captura-03-preparacion-habilitacion.png), [confirmación](captura-04-confirmacion-habilitacion.png) y [resultado de habilitación](captura-05-habilitacion-procesada.png). [`permiteGuardarDesdeRecibidaYReflejaElEstadoDevueltoAlCompletarElGuardado`](../../../../frontend/src/app/features/solicitudes/pages/solicitud-detalle-page.component.spec.ts#L41) y [`guardadoCompletoPersisteYRecuperaDecisionesDeVariosPerfilesDeLaMismaPlataforma`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/solicitud/service/SolicitudPreparacionServiceTest.java#L72) cubren la preparación. [`apruebaCreaFuncionarioAccesosGruposAuditoriaYProcesaSolicitud`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/solicitud/service/SolicitudAprobacionServiceTest.java#L51) y [`approvesRequestAndPersistsEmployeeAccessGroupAuditAndResponsibleActor`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/solicitud/SolicitudAprobacionPostgresIntegrationTest.java#L81) comprueban la aprobación y sus efectos en PostgreSQL. | Las pruebas de integración verifican creación de la ficha, accesos, grupos, auditoría y estado procesado. No se encontraron pruebas automatizadas que comparen permisos de `PersonalDTI` y `JefeDTI` para la revisión y aprobación. |
| **C4. Aprobación de deshabilitación y efectos** | Capturas de [revisión y checklist](captura-06-revision-deshabilitacion.png), [solicitud procesada](captura-07-deshabilitacion-procesada.png) y [funcionario inactivo](captura-08-funcionario-inactivo.png). [`checklistPersistsAcrossServiceInstancesIsReversibleAndDoesNotDisableRelations`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/solicitud/service/SolicitudDeshabilitacionPostgresIntegrationTest.java#L86) verifica que el checklist incompleto bloquea la aprobación y que se habilita al completar las tareas. [`pendingCorrectionIsCancelledAndAssetReturnsToStockWhenDisableIsApproved`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/solicitud/service/SolicitudDeshabilitacionPostgresIntegrationTest.java#L156) verifica la desactivación y devolución del activo a stock. La [prueba del componente](../../../../frontend/src/app/features/solicitudes/components/solicitud-deshabilitacion.component.spec.ts#L47) revisa la presentación del checklist. | La captura de revisión corresponde a una solicitud sin tareas operativas pendientes, por eso muestra 0 de 0. El caso con tareas activas y la devolución del activo quedan comprobados por integración con PostgreSQL. |
| **C5. Estado final, responsable y fecha** | [Captura de deshabilitación aprobada](captura-07-deshabilitacion-procesada.png). [`muestraElResponsableAutenticadoEnLaConfirmaciónYLosMetadatosDeAuditoríaEnLaSolicitudProcesada`](../../../../frontend/src/app/features/solicitudes/pages/solicitud-detalle-page.component.spec.ts#L325), [`detalleProcesadaIncluyeMetadatosDeAprobacionNuevaDesdeAuditoria`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/solicitud/service/SolicitudFichaServiceTest.java#L99) y [`detalleDeshabilitacionProcesadaExponeResponsableYFechaDesdeAuditoria`](../../../../backend/src/test/java/cl/gorearaucania/dti/modules/solicitud/service/SolicitudFichaServiceTest.java#L116) cubren los metadatos de aprobación. | La captura muestra responsable y fecha, pero la ficha mantiene el encabezado fijo **“SOLICITUD RECIBIDA”** y no presenta ahí el estado final **“Procesada”**. El backend conserva ese estado y las pruebas lo verifican, aunque la evidencia visual del criterio queda incompleta. No modifiqué el frontend. |

## Capturas

### C1. Bandeja

![Bandeja de solicitudes recibidas](captura-01-bandeja-solicitudes.png)

### C2. Búsqueda y filtro

![Búsqueda por nombre y filtro por tipo](captura-02-busqueda-y-filtros.png)

### C3. Habilitación

![Confirmación de una habilitación con accesos seleccionados](captura-04-confirmacion-habilitacion.png)

Las capturas de [preparación](captura-03-preparacion-habilitacion.png) y [resultado aplicado](captura-05-habilitacion-procesada.png) complementan el paso de confirmación.

### C4. Deshabilitación

![Revisión de una solicitud de deshabilitación y su checklist](captura-06-revision-deshabilitacion.png)

La evidencia del resultado está en [la solicitud procesada](captura-07-deshabilitacion-procesada.png) y [el funcionario inactivo en el directorio](captura-08-funcionario-inactivo.png).

### C5. Responsable y fecha

![Responsable y fecha de aprobación de la solicitud](captura-07-deshabilitacion-procesada.png)

### Ficha de criterios de aceptación

![Criterios de aceptación del RF-FUN-05](criterios-aceptacion-rf-fun-05.png)

## Reportes y límites de la evidencia

- [Salida completa de frontend](resultado-pruebas-frontend.txt)
- [Salida completa de backend](resultado-pruebas-backend.txt)
- [Índice de reportes Surefire por clase](reportes-surefire/README.md)

Los reportes contienen los casos ejecutados y sus resultados. Las pruebas automatizadas respaldan comportamientos específicos del backend y de varios componentes del flujo. No prueban por sí solas que cada interacción visual mostrada en las capturas funcione en el navegador. En particular, C2 carece de una prueba automatizada de la bandeja y C5 carece de una presentación visual explícita del estado final.

Las capturas incluyen nombres y RUT. Mantenerlas en una publicación requiere que esos datos sean ficticios o estén autorizados para difusión. La ejecución de Maven mostró una advertencia HTTP 401 al consultar metadatos de Flyway, pero la compilación y las pruebas terminaron correctamente.
