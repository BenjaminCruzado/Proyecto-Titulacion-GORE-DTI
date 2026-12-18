# RF-FUN-05 — Gestión de solicitudes de acceso institucional

Esta carpeta reúne los criterios de aceptación y su matriz de evidencia, ocho capturas seleccionadas, los resultados de las suites automatizadas y los reportes JUnit de backend. Las capturas cubren los cinco criterios sin repetir cada paso del flujo.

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

<table width="100%">
  <thead>
    <tr><th width="168">Criterio</th><th width="822">Pruebas, código y evidencia</th><th width="275">Resultado y alcance comprobado</th></tr>
  </thead>
  <tbody>
    <tr><td width="168"><strong>C1. Bandeja con los datos de recepción</strong></td><td width="822"><a href="captura-01-bandeja-solicitudes.png">Captura de la bandeja</a>. <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/solicitud/controller/ConsultaSolicitudFichaControllerTest.java#L32"><code>lista<wbr>Incluye<wbr>Los<wbr>Estados<wbr>YTipos<wbr>Reales<wbr>De<wbr>La<wbr>Pagina</code></a> verifica tipo, estado y total de la página en la respuesta del endpoint. <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/solicitud/service/SolicitudFichaServiceTest.java#L40"><code>consulta<wbr>Todos<wbr>Los<wbr>Tipos<wbr>Cuando<wbr>No<wbr>Se<wbr>Indica<wbr>Filtro</code></a> verifica la consulta sin filtro de tipo.</td><td width="275">La captura presenta código, tipo, funcionario, RUT, estado y recepción. No hay una prueba del componente de bandeja que compruebe la presentación visual de esos campos.</td></tr>
    <tr><td width="168"><strong>C2. Búsqueda y filtros</strong></td><td width="822"><a href="captura-02-busqueda-y-filtros.png">Captura con búsqueda y tipo seleccionado</a>. <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/solicitud/service/SolicitudFichaServiceTest.java#L54"><code>normaliza<wbr>Filtro<wbr>YRechaza<wbr>Tipo<wbr>Desconocido</code></a> comprueba la normalización de la consulta y del tipo, y el rechazo de un tipo inválido. La <a href="../../../../frontend/src/app/features/solicitudes/pages/solicitudes-page.component.ts#L104">página de solicitudes</a> conecta búsqueda, tipo y estado con la consulta.</td><td width="275">La captura muestra una búsqueda por nombre junto con el tipo de solicitud. No existe una prueba automatizada de la bandeja que verifique coincidencias por código, RUT y nombre, ni la combinación de los filtros de tipo y estado. La cobertura automatizada de este criterio es parcial.</td></tr>
    <tr><td width="168"><strong>C3. Preparación y aprobación de habilitación</strong></td><td width="822">Capturas de <a href="captura-03-preparacion-habilitacion.png">preparación</a>, <a href="captura-04-confirmacion-habilitacion.png">confirmación</a> y <a href="captura-05-habilitacion-procesada.png">resultado de habilitación</a>. <a href="../../../../frontend/src/app/features/solicitudes/pages/solicitud-detalle-page.component.spec.ts#L41"><code>permite<wbr>Guardar<wbr>Desde<wbr>Recibida<wbr>YRefleja<wbr>El<wbr>Estado<wbr>Devuelto<wbr>Al<wbr>Completar<wbr>El<wbr>Guardado</code></a> y <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/solicitud/service/SolicitudPreparacionServiceTest.java#L72"><code>guardado<wbr>Completo<wbr>Persiste<wbr>YRecupera<wbr>Decisiones<wbr>De<wbr>Varios<wbr>Perfiles<wbr>De<wbr>La<wbr>Misma<wbr>Plataforma</code></a> cubren la preparación. <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/solicitud/service/SolicitudAprobacionServiceTest.java#L51"><code>aprueba<wbr>Crea<wbr>Funcionario<wbr>Accesos<wbr>Grupos<wbr>Auditoria<wbr>YProcesa<wbr>Solicitud</code></a> y <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/solicitud/SolicitudAprobacionPostgresIntegrationTest.java#L81"><code>approves<wbr>Request<wbr>And<wbr>Persists<wbr>Employee<wbr>Access<wbr>Group<wbr>Audit<wbr>And<wbr>Responsible<wbr>Actor</code></a> comprueban la aprobación y sus efectos en PostgreSQL.</td><td width="275">Las pruebas de integración verifican creación de la ficha, accesos, grupos, auditoría y estado procesado. No se encontraron pruebas automatizadas que comparen permisos de <code>PersonalDTI</code> y <code>JefeDTI</code> para la revisión y aprobación.</td></tr>
    <tr><td width="168"><strong>C4. Aprobación de deshabilitación y efectos</strong></td><td width="822">Capturas de <a href="captura-06-revision-deshabilitacion.png">revisión y checklist</a>, <a href="captura-07-deshabilitacion-procesada.png">solicitud procesada</a> y <a href="captura-08-funcionario-inactivo.png">funcionario inactivo</a>. <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/solicitud/service/SolicitudDeshabilitacionPostgresIntegrationTest.java#L86"><code>checklist<wbr>Persists<wbr>Across<wbr>Service<wbr>Instances<wbr>Is<wbr>Reversible<wbr>And<wbr>Does<wbr>Not<wbr>Disable<wbr>Relations</code></a> verifica que el checklist incompleto bloquea la aprobación y que se habilita al completar las tareas. <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/solicitud/service/SolicitudDeshabilitacionPostgresIntegrationTest.java#L156"><code>pending<wbr>Correction<wbr>Is<wbr>Cancelled<wbr>And<wbr>Asset<wbr>Returns<wbr>To<wbr>Stock<wbr>When<wbr>Disable<wbr>Is<wbr>Approved</code></a> verifica la desactivación y devolución del activo a stock. La <a href="../../../../frontend/src/app/features/solicitudes/components/solicitud-deshabilitacion.component.spec.ts#L47">prueba del componente</a> revisa la presentación del checklist.</td><td width="275">La captura de revisión corresponde a una solicitud sin tareas operativas pendientes, por eso muestra 0 de 0. El caso con tareas activas y la devolución del activo quedan comprobados por integración con PostgreSQL.</td></tr>
    <tr><td width="168"><strong>C5. Estado final, responsable y fecha</strong></td><td width="822"><a href="captura-07-deshabilitacion-procesada.png">Captura de deshabilitación aprobada</a>. <a href="../../../../frontend/src/app/features/solicitudes/pages/solicitud-detalle-page.component.spec.ts#L325"><code>muestra<wbr>El<wbr>Responsable<wbr>Autenticado<wbr>En<wbr>La<wbr>Confirmación<wbr>YLos<wbr>Metadatos<wbr>De<wbr>Auditoría<wbr>En<wbr>La<wbr>Solicitud<wbr>Procesada</code></a>, <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/solicitud/service/SolicitudFichaServiceTest.java#L99"><code>detalle<wbr>Procesada<wbr>Incluye<wbr>Metadatos<wbr>De<wbr>Aprobacion<wbr>Nueva<wbr>Desde<wbr>Auditoria</code></a> y <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/solicitud/service/SolicitudFichaServiceTest.java#L116"><code>detalle<wbr>Deshabilitacion<wbr>Procesada<wbr>Expone<wbr>Responsable<wbr>YFecha<wbr>Desde<wbr>Auditoria</code></a> cubren los metadatos de aprobación.</td><td width="275">La captura muestra responsable y fecha, pero la ficha mantiene el encabezado fijo <strong>“SOLICITUD RECIBIDA”</strong> y no presenta ahí el estado final <strong>“Procesada”</strong>. El backend conserva ese estado y las pruebas lo verifican, aunque la evidencia visual del criterio queda incompleta. No modifiqué el frontend.</td></tr>
  </tbody>
</table>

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

## Reportes y límites de la evidencia

- [Salida completa de frontend](resultado-pruebas-frontend.txt)
- [Salida completa de backend](resultado-pruebas-backend.txt)
- [Índice de reportes Surefire por clase](reportes-surefire/README.md)

Los reportes contienen los casos ejecutados y sus resultados. Las pruebas automatizadas respaldan comportamientos específicos del backend y de varios componentes del flujo. No prueban por sí solas que cada interacción visual mostrada en las capturas funcione en el navegador. En particular, C2 carece de una prueba automatizada de la bandeja y C5 carece de una presentación visual explícita del estado final.

Las capturas incluyen nombres y RUT. Mantenerlas en una publicación requiere que esos datos sean ficticios o estén autorizados para difusión. La ejecución de Maven mostró una advertencia HTTP 401 al consultar metadatos de Flyway, pero la compilación y las pruebas terminaron correctamente.
