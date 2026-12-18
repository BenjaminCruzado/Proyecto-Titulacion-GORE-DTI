# RF-FUN-02 — Consulta y edición de accesos institucionales

Este directorio reúne en una sola carpeta las capturas, los resultados de pruebas y los reportes automatizados del RF-FUN-02. La matriz vincula cada criterio con los casos ejecutados y las capturas disponibles. Los nombres de pruebas enlazan al código fuente para que se pueda revisar qué comportamiento comprueban.

## Cómo ejecutar las pruebas automatizadas

Desde la carpeta `frontend`:

```powershell
npm test -- --watch=false --include src/app/features/funcionarios/pages/funcionario-detail-page.component.spec.ts --include src/app/features/funcionarios/pages/accesos-historial-page.component.spec.ts --reporters=verbose
```

Desde la raíz del repositorio:

```powershell
mvn -f backend/pom.xml "-Dtest=AccesoServiceTest,SecurityConfigurationCsrfTest" test
```

Para repetir la prueba de persistencia en PostgreSQL con Testcontainers:

```powershell
mvn -f backend/pom.xml "-Dtest=AccesoJpaPostgresIntegrationTest" test
```

Ejecución registrada el 18-12-2026 sobre la rama `prototipo7`, basada en `676dcfb`, con cambios locales de pruebas de backend, Node.js 24.22.1 y OpenJDK 21.0.13. El frontend terminó con **20 pruebas aprobadas, 0 fallas**. Las pruebas de backend del servicio y seguridad terminaron con **40 aprobadas, 0 fallas**, distribuidas en 31 de servicio y 9 de seguridad. La integración con PostgreSQL 18.6 en Docker terminó con **3 aprobadas, 0 fallas**. Los resultados están en [salida frontend](resultado-pruebas-frontend.txt), [salida backend](resultado-pruebas-backend.txt) y [salida PostgreSQL](resultado-pruebas-postgres.txt). Los reportes Surefire XML están incluidos en esta carpeta.

## Evidencia por criterio

<table width="100%">
  <thead>
    <tr><th width="168">Criterio</th><th width="822">Pruebas, código y evidencia</th><th width="275">Resultado y alcance comprobado</th></tr>
  </thead>
  <tbody>
    <tr><td width="168"><strong>C1. Consulta del estado de accesos</strong></td><td width="822">Captura de <a href="captura-01-consulta-accesos.png">accesos consultados</a>. En frontend, <a href="../../../../frontend/src/app/features/funcionarios/pages/funcionario-detail-page.component.spec.ts#L11"><code>conserva todos los grupos, subgrupos, perfiles, permisos y estados recibidos</code></a> verifica que la ficha presente los grupos, perfiles y permisos vigentes y no exponga recursos deshabilitados del catálogo. El <a href="../../../../frontend/src/app/features/funcionarios/pages/funcionario-detail-page.component.ts#L145">código de lectura</a> aplica ese filtro. <a href="resultado-pruebas-frontend.txt">Reporte frontend</a>.</td><td width="275">La evidencia representa el comportamiento esperado: se consultan los accesos vigentes. Los deshabilitados se omiten para no mostrar todos los recursos del catálogo. El criterio no requiere una etiqueta textual de estado para cada recurso.</td></tr>
    <tr><td width="168"><strong>C2. Edición por usuarios autorizados</strong></td><td width="822">Captura de <a href="captura-02-edicion-accesos.png">edición de accesos</a>. El caso frontend <a href="../../../../frontend/src/app/features/funcionarios/pages/funcionario-detail-page.component.spec.ts#L108"><code>permite a PersonalDTI y JefeDTI gestionar accesos e historiales</code></a> verifica los roles permitidos en la función de autorización. En backend, <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/security/SecurityConfigurationCsrfTest.java#L115"><code>protege<wbr>Consulta<wbr>Edicion<wbr>EHistorial<wbr>De<wbr>Accesos<wbr>Por<wbr>Rol</code></a> solicita los endpoints de consulta, edición e historial como PersonalDTI, JefeDTI y Practicante. <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/acceso/service/AccesoServiceTest.java#L341"><code>rechaza<wbr>Cambios<wbr>Sobre<wbr>Sistemas<wbr>Inactivos<wbr>Sin<wbr>Escribir</code></a> cubre una regla de actualización. <a href="reporte-surefire-seguridad.xml">Reportes backend</a> y <a href="reporte-surefire-accesos.xml">servicio</a>.</td><td width="275">Las pruebas backend confirman que las rutas aceptan los roles de gestión y rechazan escritura e historial para Practicante. La prueba frontend comprueba el método de autorización, mientras la captura complementa la apariencia de edición.</td></tr>
    <tr><td width="168"><strong>C3. Confirmación previa al guardado</strong></td><td width="822">Captura del <a href="captura-03-confirmacion-cambios.png">resumen de confirmación</a>. Los casos <a href="../../../../frontend/src/app/features/funcionarios/pages/funcionario-detail-page.component.spec.ts#L185"><code>solicita confirmación si existen cambios válidos</code></a>, <a href="../../../../frontend/src/app/features/funcionarios/pages/funcionario-detail-page.component.spec.ts#L193"><code>no abre confirmación cuando no hay cambios pendientes</code></a>, <a href="../../../../frontend/src/app/features/funcionarios/pages/funcionario-detail-page.component.spec.ts#L199"><code>bloquea la confirmación cuando hay validaciones pendientes</code></a> y <a href="../../../../frontend/src/app/features/funcionarios/pages/funcionario-detail-page.component.spec.ts#L206"><code>permite cancelar la confirmación antes de guardar</code></a> comprueban las reglas de apertura y cancelación. <a href="resultado-pruebas-frontend.txt">Reporte frontend</a>.</td><td width="275">La captura muestra el diálogo real. Las pruebas automatizadas comprueban las decisiones del componente, aunque no automatizan el flujo completo del diálogo en DOM ni la interacción con un navegador.</td></tr>
    <tr><td width="168"><strong>C4. Cambios reflejados al volver a consultar</strong></td><td width="822">Captura del <a href="captura-04-cambios-guardados.png">resultado guardado</a>. En backend, <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/acceso/service/AccesoServiceTest.java#L323"><code>al<wbr>Actualizar<wbr>Acceso<wbr>Existente<wbr>Actualiza<wbr>Estado<wbr>YResponsable</code></a> verifica el cambio de estado y responsable. <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/acceso/repository/AccesoJpaPostgresIntegrationTest.java#L72"><code>access<wbr>Changes<wbr>And<wbr>Audit<wbr>Commit<wbr>Atomically<wbr>And<wbr>Audit<wbr>Failure<wbr>Rolls<wbr>Back</code></a> actualiza contra PostgreSQL y comprueba el estado persistido y el rollback ante fallo de auditoría. Reportes <a href="reporte-surefire-accesos.xml">accesos</a> y <a href="reporte-surefire-postgres.xml">PostgreSQL</a>.</td><td width="275">La captura muestra el resultado observado en la aplicación. La prueba de integración verifica que el cambio persiste en la base de prueba y que una falla al registrar auditoría revierte la actualización.</td></tr>
    <tr><td width="168"><strong>C5. Registro de responsable y fecha</strong></td><td width="822">Captura del <a href="captura-05-historial-accesos.png">historial de accesos</a>. En backend, <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/acceso/service/AccesoServiceTest.java#L372"><code>auditoria<wbr>Usa<wbr>Al<wbr>Funcionario<wbr>Autenticado<wbr>Como<wbr>Responsable</code></a>, <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/acceso/service/AccesoServiceTest.java#L300"><code>al<wbr>Habilitar<wbr>Por<wbr>Primera<wbr>Vez<wbr>Usa<wbr>Actor<wbr>Autenticado<wbr>En<wbr>Acceso<wbr>YAuditoria</code></a> y <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/acceso/service/AccesoServiceTest.java#L388"><code>historial<wbr>Deserializa<wbr>Cambios<wbr>Por<wbr>Evento<wbr>YUsa<wbr>Paginacion</code></a> verifican actor y consulta del historial. <a href="../../../../backend/src/test/java/cl/gorearaucania/dti/modules/acceso/repository/AccesoJpaPostgresIntegrationTest.java#L72"><code>access<wbr>Changes<wbr>And<wbr>Audit<wbr>Commit<wbr>Atomically<wbr>And<wbr>Audit<wbr>Failure<wbr>Rolls<wbr>Back</code></a> comprueba que la auditoría se persiste con el cambio. El caso frontend <a href="../../../../frontend/src/app/features/funcionarios/pages/accesos-historial-page.component.spec.ts#L45"><code>muestra cambios de estado y perfiles del mismo evento con el sistema</code></a> verifica la presentación de cambios. Reportes <a href="reporte-surefire-accesos.xml">servicio</a>, <a href="reporte-surefire-postgres.xml">PostgreSQL</a> y <a href="resultado-pruebas-frontend.txt">frontend</a>.</td><td width="275">Las pruebas verifican la atribución al actor autenticado, la persistencia de la auditoría en la base de prueba y la presentación de cambios. La captura permite revisar responsable y fecha.</td></tr>
  </tbody>
</table>

## Capturas

### 1. Consulta de accesos

![Ficha con accesos institucionales consultados](captura-01-consulta-accesos.png)

### 2. Edición

![Edición de estados y perfiles de acceso](captura-02-edicion-accesos.png)

### 3. Confirmación

![Resumen de cambios antes de guardarlos](captura-03-confirmacion-cambios.png)

### 4. Resultado guardado

![Resultado que muestra la ficha después de guardar](captura-04-cambios-guardados.png)

### 5. Historial

![Historial con fecha, responsable y cambios](captura-05-historial-accesos.png)

## Reportes de ejecución

- [Salida completa de frontend](resultado-pruebas-frontend.txt)
- [Salida completa de backend](resultado-pruebas-backend.txt)
- [Reporte Surefire del servicio de accesos, XML](reporte-surefire-accesos.xml) y [resumen](reporte-surefire-accesos.txt)
- [Reporte Surefire de seguridad, XML](reporte-surefire-seguridad.xml) y [resumen](reporte-surefire-seguridad.txt)
- [Reporte Surefire de integración PostgreSQL, XML](reporte-surefire-postgres.xml) y [resumen](reporte-surefire-postgres.txt)

Las pruebas frontend ejecutan componentes y reglas con servicios simulados. Las pruebas unitarias del servicio backend también usan dependencias simuladas. La prueba de seguridad aplica la configuración real de Spring Security a endpoints de prueba. La integración usa un contenedor PostgreSQL efímero y verifica persistencia y atomicidad de la actualización y su auditoría. El error forzado que aparece en esa salida es intencional y permite comprobar que la actualización se revierte cuando falla la auditoría. No es una prueba de navegador de extremo a extremo.

## Protección de datos

Las capturas contienen datos identificatorios visibles. Antes de publicar este repositorio, confirma que sean ficticios o que exista autorización para difundirlos.
