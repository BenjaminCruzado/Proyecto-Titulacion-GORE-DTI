# Análisis para el prototipado de interfaces

**Proyecto:** Sistema web de gestión del Departamento de Tecnologías de la Información (DTI), Gobierno Regional de La Araucanía  
**Base revisada:** `00-Contexto/principal.pdf`, `01-Requerimientos/TABLAS FASE 1.xlsx`, `02-Modelado/Modelo de Vistas de Arquitectura 4+1.xlsx` y los 23 PNG de `03-Arquitectura/`.  
**Propósito:** definir el inventario funcional de interfaces y las decisiones que deben resolverse antes de diseñar pantallas. Este análisis no altera las fuentes y no convierte los diagramas PNG en archivos editables.

## 1. Síntesis del sistema

El proyecto propone un prototipo web centralizado, auditable y modular para la operación interna del DTI. Los cinco módulos comparten la identidad del sistema, autenticación y los datos centrales del funcionario. La arquitectura propuesta es cliente-servidor desacoplada en tres capas y una base de datos relacional centralizada. El informe prioriza marcha blanca en la red local; la puesta en producción definitiva, migración masiva e integración directa con plataformas institucionales externas quedan fuera del alcance inmediato. Se mencionan insumos de Google Forms/Drive y correo como fuentes/entradas.

Los módulos son:

1. **Ficha Unificada del Funcionario:** consolida identidad y datos institucionales, accesos, activos vigentes, historial de activos, tickets vinculados y auditoría; también tramita solicitudes de alta, modificación y desactivación.
2. **Gestión de Activos TI:** inventario operativo, insumos, bodega, asignaciones, parque computacional, historial y licencias/suscripciones.
3. **Gestión de Contratos y Licitaciones:** metadatos, expedientes, proveedores, hitos, garantías, alertas y análisis asistido por IA con validación humana.
4. **Solicitudes y Tickets de Soporte:** recepción por correo, clasificación y asignación, ciclo de vida, historial, solución/notificación, SLA, alertas y dashboard.
5. **Onboarding e Inducción DTI:** catálogo de guías, administración de fichas, categorías y enlaces a fuentes oficiales para personal DTI/practicantes.

## 2. Actores y permisos transversales

| Actor | Lectura | Gestión documentada | Observaciones |
|---|---|---|---|
| Jefe DTI | Los módulos según CU | Gestión en módulos 1, 2, 4 y 5; único actor explícito de CU-09/CU-10; aprobación de correcciones administrativas de activos | RNF indica CRUD para Jefe y Funcionario DTI. Para módulo 3 existe discrepancia con CU-11. |
| Personal / Funcionario DTI | Los módulos según CU | Accesos y fichas, activos, tickets, contenido de inducción. RF-CON-03 y CU-11 lo señalan para análisis IA | El Excel de hallazgos propone un “Editor exclusivo” para contratos (Diego Iturra), pero la matriz de casos dice Jefe DTI para CU-09/10. |
| Practicante DTI | Consulta en pantallas de los CU que lo incluyen | Ninguna edición; RNF-01 limita explícitamente a solo lectura | Puede consultar fichas, stock/parque/bodega según CU-04/06/07, tickets/dashboard y catálogo de inducción. Bodega incluye practicante en CU aunque RF-ACT-01 no delimita permisos por rol. |
| Sistema / procesos automáticos | Ingesta, cálculo, alertas, auditoría y notificación según RF/CU | No es usuario interactivo | Fuente: correo, formulario/webhook, reloj del sistema o procesos IA. No implica que integraciones estén dentro del prototipo. |

**Regla visual:** los permisos deben afectar acciones, no ocultar el contexto necesario. Para rol lector, mostrar datos y acciones en modo no editable; no inventar permisos granulares distintos de los definidos. RNF-01 restringe administración/edición/eliminación a Jefe/Funcionario y exige autenticación, RBAC, sesiones y contraseñas con hash seguro.

## 3. Inventario por módulo

### Módulo 1 — Ficha Unificada del Funcionario

**Responsabilidad e integración.** Núcleo de datos institucionales. Actores CU-01: Jefe, Personal y Practicante; CU-02 y CU-03: Jefe y Personal, con sistema de solicitudes en CU-03. Se relaciona directamente con asignaciones y hoja de vida de activos (M2), tickets (M4), y creador/registrador de operaciones y fichas (M2, M3, M5).

| Pantalla / vista | Contenido, controles y acciones | Requisitos / casos |
|---|---|---|
| Directorio de funcionarios | Búsqueda en vivo por RUT o nombre parcial/completo; filtros combinables de división, departamento, sección, unidad y marcas Auth, DocDigital, Lobby e Intranet; tabla con RUT, nombre, cargo, unidad jerárquica, estado, accesos resumidos; estados vacío/cargando/sin coincidencias; seleccionar fila abre ficha | RF-FUN-01, CU-01 |
| Ficha unificada | Encabezado con nombre/RUT, cargo, vínculo, unidad, estado operativo, correo institucional y ubicación si se dispone; secciones/tabs: datos institucionales, accesos, activos actuales, historial de activos, tickets relacionados e historial/auditoría según disponibilidad | RF-FUN-02/03/04/05, CU-01/02/03; el detalle debe reflejar relaciones con M2 y M4 |
| Edición de accesos | Lista por sistema con estado Habilitado/Deshabilitado; editar (Jefe/Personal), confirmar antes de guardar; mostrar resultado y registro de fecha/usuario; refrescar inmediatamente | RF-FUN-02, CU-02 |
| Bandeja de solicitudes de ficha | Tabla de solicitudes recibidas: código/ID Forms, tipo (Habilitación/Modificación/Deshabilitación), fecha recepción, estado (Pendiente/En Proceso/Procesada/Rechazado), RUT, nombre si disponible; identificar alta/modificación/desvinculación comparando RUT; abrir revisión | RF-FUN-05, CU-03 |
| Revisión y resolución de solicitud | Comparación de datos recibidos y ficha existente; permitir completar/corregir campos (división/unidad/cargo entre otros existentes), datos del solicitante, motivo, observaciones y respaldo URL si viene en payload; aprobar/rechazar; en desactivación mostrar consecuencia de impedir nuevas asignaciones; registrar ID de origen, cambios y aprobador | RF-FUN-05, CU-03 |

**Datos que sustenta el modelo:** `funcionario`: RUT único, nombres/apellidos, código Methasys opcional, cargo, correos institucional/personal, teléfono, vínculo (PLANTA, CONTRATA, HONORARIOS, PRACTICANTE, OTRO), rol (JefeDTI/PersonalDTI/Practicante/null), estado (Activo/Pendiente/Desactivado), fecha ingreso, unidad, jefe directo y fechas de creación/actualización. `unidad_organizacional` jerárquica (Gobernación/Administración/División/Departamento/Unidad de Control/Sección/Unidad). `sistema_institucional` catálogo y `acceso_funcionario` estado, sistema, registrador y fechas. `solicitud_ficha` guarda tipo, código, JSON recibido, estado y fecha; `auditoria_ficha` acción, origen, operador, resumen de cambios y fecha.

**Contenido en detalle.** Activos actuales: categoría/tipo, marca, modelo, serie, código patrimonial cuando exista y estado; hay tensión documental entre periféricos/accesorios y foco en computadores, ver decisiones pendientes. Historial: activo, evento, fecha, observación y técnico registrado. Tickets asociados: código, asunto, categoría, estado, asignación y fechas; detalle accesible en M4. Mantener enlaces contextuales a ficha del activo/ticket.

### Módulo 2 — Gestión de Activos TI

**Responsabilidad e integración.** Gestiona el catálogo de activos, su ubicación/ciclo de vida y custodia. CU-04/06 permiten consulta a practicantes; CU-05/07/08 requieren Jefe/Personal, aunque CU-07 también incluye practicante en el actor general. Funcionario y registro de operaciones provienen del M1. Licencias referencian proveedor del M3.

| Pantalla / vista | Contenido, controles y acciones | Requisitos / casos |
|---|---|---|
| Resumen de stock operativo | Indicadores/gráficos por categoría; listado/búsqueda por categoría, marca, especificación; columnas identificador/código, tipo, marca, modelo, estado y ubicación/destino; registrar/editar para quien tenga permiso; estados vacío/sin resultados | RF-ACT-02, CU-04 |
| Formulario de activo/insumo | Tipo/categoría, marca, modelo, número de serie cuando aplique, código de inventario/patrimonio, estado, fecha ingreso; si corresponde computador: procesador, RAM, almacenamiento, SO/versión, antivirus e interfaces (tipo/MAC/IP); validación de duplicado por código/serie | RF-ACT-02, CU-04 |
| Bodega DTI | Tabla por ubicación, categoría, marca y estado; métricas por ubicación/categoría/marca; ingreso con ubicación, motivo y observación física/técnica; acciones de reparación, salida a stock operativo y baja definitiva | RF-ACT-01, CU-07 |
| Movimiento de bodega / baja | Estado y destino; para reparación registrar observación técnica y luego salida a stock; para baja registrar motivo formal, comentario y respaldo documental antes de fijar Dado de Baja; confirmar acción y dejar historial | RF-ACT-01, CU-07 |
| Asignar/desasignar equipo | Selector de activo disponible y búsqueda de funcionario por RUT/nombre; mostrar datos clave del equipo y funcionario; al desasignar exigir motivo y nuevo destino (stock o bodega); confirmación; dejar visible estado actualizado | RF-ACT-03, CU-05; iniciable desde M1 o M2 |
| Parque computacional asignado | Lista de computadores asignados con custodio actual (nombre/RUT); búsqueda/filtros por serie, marca, datos de custodio; detalle técnico; hoja de vida cronológica de custodios; acción de corrección administrativa sujeta a dos usuarios DTI | RF-ACT-04, CU-06 |
| Corrección administrativa de asignación | Solicitud de corrección, motivo obligatorio, solicitante; vista de aprobación/rechazo por segundo usuario Jefe/Admin; resultado devuelve activo a disponible sin registrar uso falso ni ingreso a bodega; trazabilidad de la corrección | RF-ACT-04 y modelo `solicitud_correccion` |
| Licencias y suscripciones (SCL) | Listado con búsqueda/filtros software, proveedor, tipo, vigencia; ficha/formulario de registro: software, tipo, proveedor, cantidad, inicio, vencimiento, días previos de alerta; estado calculado Vigente/Por Vencer/Vencida y días restantes; alertas del panel; historial de licencia | RF-ACT-05, CU-08 |

**Datos y entidades:** `activo_inventario` con tipo, bodega, categoría Principal/Accesorio, marca/modelo, estado Disponible/Asignado/En Bodega/En Mantención/Dado de Baja, fechas y resolución de baja; `tipo_equipo`; detalle de computador y catálogo de procesador; `interfaz_red` con MAC única e IP opcional; `ubicacion_bodega`; `asignacion_activo` enlaza funcionario, activo, solicitud opcional, técnico registrador, estado de custodia y fecha; `historial_activo` conserva movimientos (Ingreso_Bodega, Traslado_Bodega, Asignación, Devolución, Mantención, Baja, Correccion_Admin); `solicitud_correccion` relaciona solicitante y aprobador; `licencia_suscripcion` enlaza proveedor M3, cantidad, vigencia y umbral; `historial_licencia` conserva renovaciones, modificaciones, alertas y vencimiento.

### Módulo 3 — Gestión de Contratos y Licitaciones

**Responsabilidad y actores.** CU-09 y CU-10 señalan Jefe DTI; RF-CON-03 identifica Jefe DTI para confirmación, pero CU-11 asigna Personal DTI como actor. El Excel de hallazgos propone editor exclusivo Diego Iturra y lectores para el resto del equipo. No asumir cuál regla prevalece.

| Pantalla / vista | Contenido, controles y acciones | Requisitos / casos |
|---|---|---|
| Listado de procesos | Tabla de licitaciones/contratos con identificador, servicio, proveedor, fechas, monto, estado y expediente; indicadores próximos a vencer/garantías; búsqueda/filtros específicos no completamente definidos | RF-CON-01/02/03, CU-09/10/11 |
| Registro/edición de licitación o contrato | Tipo registro, nombre del servicio, proveedor/RUT, ID licitación/Mercado Público, fechas inicio/término, monto, estado y URL del expediente; validación de URL y fechas; hipervínculo a expediente | RF-CON-01, CU-09 |
| Revisión de extracción IA | Estado de procesamiento; campos propuestos por IA editables para revisión; evidencias/documentos fuente si existen; aceptar/corregir/rechazar y guardar responsable, fecha, datos extraídos, certeza y justificación | RF-CON-01, CU-09 |
| Alertas de contratos y garantías | Panel y lista con contrato/garantía, fecha de término/vencimiento, días restantes y nivel visual; configuración de anticipación; registro de una o varias boletas con vencimientos independientes; alertas se actualizan y se retiran al finalizar/renovar según criterio documentado | RF-CON-02, CU-10 |
| Ciclo de vida y revisión IA | Hitos detectados (bases, adjudicación, orden de compra, recepción conforme), archivo de respaldo, fecha, estado sugerido, certeza y justificación; confirmar/corregir manualmente antes de aplicar; historial sugerido vs confirmado | RF-CON-03, CU-11 |

**Datos y entidades:** `licitacion` con expediente/estado/ID y técnico registrador; `contrato` ligado opcionalmente a licitación, proveedor, modalidad, montos/fechas/estado y posible contrato origen/anexo; `boleta_garantia` asociada al contrato con tipo, emisor, monto, vencimiento, alerta y estado; catálogos de proveedor, estado de licitación y tipo de contrato; `historial_evaluacion_ia` con JSON extraído, evaluador, fechas, estado de revisión, estado sugerido/confirmado, score y justificación; `hito_licitacion` enlaza evaluación con nombre, fecha y documento. Proveedor se comparte con SCL del M2.

### Módulo 4 — Solicitudes y Tickets de Soporte

**Responsabilidad e integración.** Ingesta correo con folio, clasificación/asignación por DTI, seguimiento y resolución. CU-14/16 incluyen practicante en lectura. CU-12/13/15/17 son Jefe/Personal. Ticket puede vincular solicitante M1 por correo; su historial se muestra en ficha; técnicos asignados son usuarios DTI activos.

| Pantalla / vista | Contenido, controles y acciones | Requisitos / casos |
|---|---|---|
| Dashboard técnico | Tarjetas total abiertos, en proceso, resueltos y promedio de resolución; gráficos por categoría; carga activa por técnico; filtros por mes actual, trimestre, año; promedio por categoría y prioridad; indicadores de alertas/SLA | RF-SOP-06/07, CU-16/17 |
| Bandeja/listado de tickets | Tabla buscable por código, asunto y RUT/nombre; filtros simultáneos estado, categoría, técnico, prioridad y rango de creación; columnas ID, ingreso, solicitante, asunto, categoría, prioridad, asignado, estado y alerta; abrir detalle | RF-SOP-01/02/03/04, CU-12/13/14 |
| Detalle del ticket | ID, asunto, remitente, solicitante vinculado o sin vínculo, cuerpo/historial de mensajes, adjuntos/enlace correo original, categoría, prioridad/SLA, técnico, estado, tiempos y solución; cronología de interacciones/auditoría y notas; nuevo correo puede marcar respuestas no vistas | RF-SOP-04/05/07, CU-14/15/17 |
| Gestión/clasificación | Categoría (Hardware, Software, Redes, Accesos/Permisos, Telefonía), prioridad Baja/Media/Alta/Crítica, técnico DTI activo, estado y comentario opcional; registrar cambios en bitácora | RF-SOP-02, CU-13 |
| Resolver/cerrar | Solución aplicada obligatoria para resolver; confirmación; notificación por correo con resumen de solución y vinculación con M1; estado y fecha de resolución visibles | RF-SOP-05, CU-15 |
| Centro de alertas | Nuevo ingreso; pendiente sin asignar >2 horas; primer aviso SLA según umbral; riesgo 80%; incumplimiento. Ver ticket relacionado, leído/no leído y fecha; evitar duplicados | RF-SOP-07, CU-17 |

**Datos y entidades:** `ticket_soporte`: código, solicitante opcional, correo/remitente, asunto, hilo/mensajes, correo original, adjuntos, categoría y técnico opcionales, prioridad/SLA, estado, solución, fechas de ingreso/actualización/asignación/resolución y límite SLA. Categorías y `configuracion_sla` parametrizan urgencia, horas máximas (ejemplos: Crítica 4, Alta 8, Media 24, Baja 48) y umbrales 50%/80%; son valores sujetos a validación. `bitacora_ticket`: actor, evento, anterior/nuevo, nota, fecha. `alerta_ticket`: tipo, mensaje, lectura y fecha. `filtro_spam`/`registro_spam` aparecen en modelo y diagrama ER, pero no tienen RF/CU de interfaz explícitos: no diseñar administración de filtros como funcionalidad acordada sin validar alcance.

### Módulo 5 — Onboarding e Inducción DTI

**Responsabilidad y actores.** Catálogo de consulta de guías técnicas para DTI/practicantes; administración por Jefe/Personal (CU-18), lectura para los tres perfiles (CU-19). Prioridad Could Have para los tres RF.

| Pantalla / vista | Contenido, controles y acciones | Requisitos / casos |
|---|---|---|
| Catálogo de inducción | Tarjetas de fichas publicadas con título, resumen y categoría; búsqueda en tiempo real por título/resumen; filtro de categoría; estados vacío/sin resultados | RF-IND-02, CU-19 |
| Detalle de ficha | Título, contenido/resumen y categoría en solo lectura; botón a URL oficial opcional en nueva pestaña | RF-IND-02/03, CU-19 |
| Administración de fichas | Listado de borradores/publicadas; crear/editar/cambiar estado/eliminar; campos título, bajada/resumen obligatorios, categoría, estado Borrador/Publicado, URL opcional validada http/https; confirmación de eliminación | RF-IND-01/03, CU-18 |

**Datos:** `categoria_induccion` (nombre, descripción y activo); `ficha_induccion` (título, bajada/resumen, URL opcional, estado, creador DTI y fecha); `ficha_induccion_categoria` relaciona cada ficha con cero o más categorías. Las categorías son dinámicas y una categoría puede agrupar varias fichas.

## 4. Navegación y flujos entre pantallas

1. Inicio de sesión → marco común y dashboard. El informe no especifica un dashboard global de todos los módulos; el dashboard expresamente requerido es el técnico de soporte. La ruta inicial debe decidirse.
2. Menú Funcionarios → directorio/filtros → ficha unificada → pestañas de accesos, activos, historial y tickets. Edición de accesos termina con confirmación/auditoría.
3. Funcionarios → bandeja de solicitudes → revisión/comparación por RUT → corrección de datos → aprobación/rechazo → alta/actualización/desactivación y auditoría. La desactivación bloquea futuras asignaciones.
4. Módulo Activos → stock → asignación a persona → ficha del funcionario; o ficha → asignar equipo → stock actualizado. Desasignar desde cualquiera de los dos puntos lleva a motivo y destino (stock/bodega). Operaciones de bodega dejan movimiento histórico.
5. Parque → detalle de equipo → hoja de vida/custodios; corrección excepcional → solicitud → aprobación de segundo usuario → activo vuelve a disponible.
6. Contratos → registro/URL → análisis IA → revisión humana → guardar; listado → detalle → configuración/panel de alertas. Proceso de licitación muestra hitos y revisión de estado IA.
7. Ticket recibido por correo → nuevo en bandeja → clasificar/asignar/prioridad → seguimiento e interacciones → solución obligatoria → notificación y ficha del funcionario. Dashboard y alertas enlazan al ticket.
8. Inducción → catálogo/búsqueda/filtro → detalle → fuente externa; administración → formulario → borrador/publicación → catálogo.

## 5. Componentes visuales compartidos

- **Marco de aplicación:** navegación lateral con cinco módulos, encabezado institucional, nombre/rol del usuario, acceso a perfil/cierre de sesión y área de notificaciones. La documentación exige coherencia y RBAC; distribución exacta no está especificada.
- **Inicio/dashboard:** evitar inventar KPIs globales; accesos o resumen pueden permanecer como navegación hasta definir contenido de inicio. Soporte tiene dashboard propio documentado.
- **Patrones de datos:** tablas con encabezado, orden/paginación solo si se decide, filtros combinables, búsqueda, contador y estados cargando/vacío/error/sin resultados. No se documentan paginación ni exportaciones.
- **Formularios:** grupos por entidad, campos obligatorios identificados, ayuda contextual, validación en línea, errores, cancelar/guardar; URL y fechas con las validaciones explícitas de RF.
- **Confirmaciones:** diálogo para cambios de permisos, bajas/eliminaciones, desasignaciones, aprobación y otras acciones destructivas; resumir consecuencias y conservar anterior estado ante error.
- **Estados y notificaciones:** etiquetas consistentes de estado operativo, vigencia, prioridad, riesgo y revisión; color acompañado por texto/icono para no depender solo del color. Toast de éxito/error y notificaciones visibles para eventos/alertas documentados.
- **Auditoría/cronología:** patrón de solo lectura con fecha/hora, actor, evento, valores/cambios y comentario cuando el modelo/RF lo indique.
- **Identidad institucional:** entrevistas piden colores GORE, interfaz limpia y no recargada; no se proporciona guía oficial de marca, paleta, tipografía o logotipo en los archivos revisados. No fijar valores cromáticos sin fuente.
- **Responsive y rendimiento:** layout adaptativo para escritorio 1920×1080 y pantallas desde 768 px; coherencia tipográfica, color e iconografía; indicador de carga si petición >500 ms. Criterios: carga inicial ≤2 s y búsquedas/filtrado ≤1,5 s bajo condiciones indicadas.

## 6. Relaciones e integraciones

| Relación | Uso en interfaz | Fuente / límite |
|---|---|---|
| Funcionario ↔ unidad organizacional y jefe directo | Filtros jerárquicos y ficha | M1; relación jerárquica del ER |
| Funcionario ↔ accesos ↔ catálogo de sistemas | Estados de acceso, gestión y auditoría | M1; el listado inicial de marcas varía entre fuentes |
| Funcionario ↔ activos mediante asignación | Equipamiento actual e histórico por funcionario; navegación M1↔M2 | M1/M2, cardinalidad 1:N |
| Activo ↔ historial, bodega, detalle de PC e interfaces de red | Estado, ubicación, ficha técnica e historial del equipo | M2 |
| Funcionario ↔ tickets solicitante/técnico | Tickets en ficha; asignación de técnico desde catálogo de funcionarios DTI | M1/M4; solicitante puede quedar sin vincular si no coincide correo |
| Proveedor ↔ contratos y licencias | Catálogo compartido y selección de proveedor | M3↔M2 |
| Solicitud de ficha ↔ ticket | Referencia opcional de solicitud original | Modelo M1; la interfaz debe mostrarla solo si está vinculada |
| Correo/Google Forms/Drive | Entrada de solicitud/ticket y expediente/enlace | Se mencionan webhook, lectura IMAP/correo y análisis de Drive; informe acota APIs/integraciones externas. Confirmar qué se simula o queda operativo en el prototipo. |

## 7. Cobertura íntegra de requerimientos

La prioridad funcional registrada es: **Must Have:** FUN-01/02/03/05, ACT-01/02/03, SOP-01/02/03/05; **Should Have:** FUN-04, ACT-04/05, CON-01/02, SOP-04/06/07; **Could Have:** CON-03, IND-01/02/03. Prioridad es MoSCoW y no elimina criterios del inventario de análisis.

| Requisito | Cobertura de criterios de aceptación en interfaz / estados |
|---|---|
| FUN-01 | Buscar RUT/nombre parcial o completo; filtrar división/departamento/sección/unidad y Auth/DocDigital/Lobby/Intranet; resultado en vivo o mensaje sin coincidencias; abrir ficha. |
| FUN-02 | Mostrar Habilitado/Deshabilitado; Jefe/Personal cambia; confirmar; auditar fecha y técnico; refrescar ficha inmediatamente. |
| FUN-03 | Listar activos ligados por RUT; tipo/categoría, marca, modelo, serie, código patrimonial; distinguir principal/accesorio; indicar estado; vacío claro. La amplitud de accesorios está en duda. |
| FUN-04 | Sección histórica; categoría, marca, modelo, serie, código, tipo de evento y fecha; responsable/técnico; mensaje vacío. El criterio 5 está vacío en Excel. |
| FUN-05 | Bandeja y comparación RUT para alta/modificación/desvinculación; marcar inactivo y bloquear asignaciones; editar/completar antes de aprobación; crear/actualizar/desactivar; auditar ID Form, cambios y aprobador. |
| ACT-01 | Vista de bodega y ubicación/filtro; registrar ingreso con ubicación/motivo/observación; reparar y regresar a stock con nota; baja con motivo/comentario/respaldo e historial; métricas ubicación/categoría/marca. |
| ACT-02 | Crear/editar activos e insumos; buscar categoría/marca; mover a bodega o disponibilidad para asignación; dashboard global por categoría; bloquear duplicados por código/serie. |
| ACT-03 | Elegir computador disponible y persona por RUT/nombre; cambiar a asignado y reflejar en ficha; desasignar desde M1 o M2; exigir motivo y destino; fecha/hora/usuario auditados. |
| ACT-04 | Lista parque con equipo y custodio nombre/RUT; detalle técnico; historial cronológico de custodios; corrección exige dos usuarios y revierte a disponible sin evento de uso/bodega; buscar serie/marca/custodio. |
| ACT-05 | Lista y filtros por software/proveedor/tipo/estado; obligatorios software, cantidad, inicio, vencimiento, proveedor nombre/RUT; cálculo días y semáforo; alerta preventiva con anticipación configurada. |
| CON-01 | Capturar URL; IA propone servicio, RUT/nombre proveedor, ID Mercado Público, inicio/término/monto; Jefe revisa/corrige/valida; validar URL y fechas/estado. |
| CON-02 | Configurar días anticipados; indicadores en lista; panel de contratos y garantías; fecha de garantía independiente; actualizar según fecha y quitar al finalizar/renovar. |
| CON-03 | Analizar documentación; detectar hitos; sugerir estado y certeza/justificación; Jefe confirma/corrige; registrar evaluación, sugerido y confirmado. |
| SOP-01 | Ingestar remitente/asunto/cuerpo del correo usuario@example.invalid; folio correlativo; estado inicial Nuevo pendiente de clasificación. Criterios 4–5 vacíos. |
| SOP-02 | Categoría técnica; asignar/reasignar técnico DTI activo; flujo de estados descrito en RF; bitácora con fecha/hora/actor/cambios y nota opcional. Criterios 5 vacío. |
| SOP-03 | Buscar código/asunto/RUT-nombre; filtros simultáneos estado/categoría/técnico/prioridad/fechas. Criterios 3–5 vacíos. |
| SOP-04 | Detalle por selección; cronología de interacciones, notas, respuestas y cambios. Criterios 2–5 vacíos. |
| SOP-05 | Solución requerida al resolver; correo automático con resumen; enlazar ticket resuelto/cerrado a ficha. Criterios 4–5 vacíos. |
| SOP-06 | Tarjetas de abiertos/en proceso/resueltos/promedio horas; distribución categoría; carga por técnico; filtros mes/trimestre/año; promedio por categoría y prioridad. |
| SOP-07 | Alerta visual inmediata nuevo ingreso; sin asignar >2 h; riesgo si pasa 80% del SLA según prioridad; umbrales/tiempos son configurables o pendientes de confirmar. Criterios 4–5 vacíos. |
| IND-01 | Crear con título, bajada/resumen, categoría, estado; editar; pasar a borrador o eliminar; título/resumen obligatorios. |
| IND-02 | Solo fichas publicadas en tarjetas/bloques lectura; buscar título/resumen en vivo; filtro por categoría. |
| IND-03 | URL externa opcional en formulario; botón abre pestaña nueva; validar protocolo http/https. |

## 8. Contradicciones, vacíos y decisiones pendientes

1. **Permiso de M3:** hallazgo inicial da edición exclusiva a Diego Iturra y lectura al resto; RF/criterios dicen Jefe DTI, CU-09/10 solo Jefe, pero CU-11 asigna análisis a Personal DTI. Definir matriz única por rol y actividad.
2. **Estados del ticket:** criterios RF-SOP-02 usan Pendiente, En Proceso, Resuelto, Cerrado; RF-SOP-01 inicia Nuevo; ER usa Nuevo, En Progreso, Resuelto, Descartado y además describe solución obligatoria para Cerrado. Unificar nombres y transiciones antes de rotular UI.
3. **Accesos:** matriz de datos de personal enumera Auth, Lobby, DocDigital, Correo GORE, Firmas e Intranet2; RF-FUN-01/02 y CU hablan Auth, DocDigital, Ley del Lobby e Intranet. Precisar catálogos y equivalencias (Lobby/Ley del Lobby; Intranet/Intranet2), y si Correo/Firmas se gestionan aquí.
4. **Equipamiento en ficha:** RF-FUN-03 incluye periféricos/accesorios y categorías Principal/Accesorio están en ER; anotaciones preguntan si mostrar solo computador. Decidir alcance y metadatos por tipo. No omitir el estado de activo del requisito aunque el propio modelo operacional y el ejemplo “Disponible/En mantención” pueden no ser coherentes para activo asignado.
5. **Trazabilidad y autoría:** requisitos/modelo guardan técnico que registra/ejecuta. Anotaciones preguntan quién realizó materialmente la acción vs quién la registró. Definir si se distinguen ambos; por ahora diseñar campos identificados por el modelo como “registrado por” y evento/fecha.
6. **Fechas de asignación:** el ER usa fecha de entrega como timestamp de registro; anotación pregunta por fecha real de entrega y fecha de registro separadas. Resolver para evitar presentar fecha falsa.
7. **Metadatos/códigos:** anotaciones piden código de inventario, códigos Methasys “y esas cosas”; modelo M2 no muestra campo `codigo_inventario` en las filas transcritas de entidad aunque RF-FUN-03 lo exige y hay observación marginal. Acordar nombre/campo y origen del identificador patrimonial. `codigo_methasys` sí está en funcionario; formulario de acceso tiene `codigo_methasys_historico` marcado “no usar”, por lo que no confundirlos.
8. **Campos variables por activo:** el modelo especializa computadores con CPU/RAM/disco/SO/versión/antivirus/redes, pero la matriz pregunta qué especificaciones corresponden a cada activo/insumo. Definir formulario dinámico por tipo y qué atributos son obligatorios.
9. **Bodega/stock:** vocabulario mezcla “En Bodega”, “En Mantención”, “En Reparación”, “Operativo” y “Disponible”; el catálogo de estados de activo enumera Disponible, Asignado, En Bodega, En Mantención, Dado de Baja. Definir estados, transiciones y si reparación implica bodega o mantención.
10. **Corrección de asignación:** RF-ACT-04 habla autorización de dos usuarios DTI; modelo establece solicitante + aprobador, cuya aprobación debe ser superior (Administrador/Jefatura). Confirmar si solicitante puede ser cualquier técnico y quién es segundo aprobador.
11. **Contratos/IA/expedientes:** una nota pregunta si se accederá directamente con link; alcance excluye integraciones mediante API con plataformas externas; diagrama de proceso presupone API de IA/Drive. Confirmar capacidades realmente disponibles, URL permisible, documentos analizables y fallback. No simular certeza/IA como hecho real sin respaldo.
12. **Estados y datos de contratos:** catálogo de estados no está consolidado; se citan Enviado a funcionamiento → Publicación → Ofertas → Orden de compra → Resuelto/Modificado/Cancelado en hallazgos, y Publicada/Adjudicada/En Ejecución/Finalizada en aceptación. También deben definir estados de contrato y garantía.
13. **Alertas de contrato/licencia:** RF-CON-02 ofrece ejemplo 30/60/90 días; ER fija 30 como default. RF-ACT-05 ejemplo <30 días. Confirmar valor inicial, reglas y canales; la UI documentada es alerta visual/panel, no correo.
14. **SOP / tiempos y canales:** validar campos reales que ingiere el correo y formato del folio (ejemplos TK260760 y TCK-2026-0001); decidir si formularios/manual DTI son canales, pues aparecen en proceso/modelo pero RF habla de email. Definir SLA por prioridad (ejemplos ER), umbral 2 h y comportamiento de alerta 50/80/100. Confirmar si el usuario puede consultar estado fuera del panel; RF-SOP-05 lo nombra, criterios solo describen notificación y ficha.
15. **Notificación de solución:** anotación pregunta si el correo explica cómo se cumplió o solo comunica cumplimiento; el criterio dice resumen de solución, mantener ese nivel hasta que se acuerde.
16. **M1 datos/estados:** perfiles Pendiente/Activo/Desactivado en ER; criterio usa Desactivado/Inactivo. Confirmar etiqueta de interfaz. Aclarar qué significa el PDF del formulario, quién puede revisar solicitudes y si rechazo necesita motivo (no se precisa en criterios).
17. **Dashboard inicial y usuarios fuera de DTI:** propuesta habla de sistema para DTI; la inducción inicialmente se describe para nuevo personal DTI/practicantes. RNF/RF no define acceso a personas de otras divisiones. No diseñar experiencia externa hasta aclararlo.
18. **Criterios incompletos:** varias filas de aceptación están vacías (FUN-04 criterio 5, SOP-01, 02, 03, 04, 05, 07); no se deben inferir más condiciones. Preguntas marginales de Excel no son criterios aprobados.
19. **RNF cubiertos globalmente:** RBAC/lectura, auditoría inalterable, rendimiento/indicador de carga, responsive, arquitectura modular y compatibilidad Chrome/Edge/Firefox; son restricciones para las cinco experiencias, no pantallas funcionales nuevas. El registro de auditoría debe ser de solo lectura.

## 9. Recomendaciones para el diseño coherente

1. Acordar primero las decisiones de la sección 8 con la contraparte DTI y registrar una única fuente de verdad para roles, catálogos y estados.
2. Diseñar el marco común, navegación, estilos de campos, tablas, filtros, estados, alertas y modales una vez; aplicarlos de forma consistente a los cinco módulos. Respetar identidad institucional después de obtener lineamientos oficiales.
3. Prototipar primero M1 como eje de navegación: directorio, ficha integrada y bandeja de revisión. Validar que M2 y M4 se enlacen de ida y vuelta sin duplicar información.
4. Definir las entidades y transiciones críticas visualmente antes de los detalles: funcionario y solicitud; activo/custodia/bodega; ticket/estado/SLA; licitación/contrato/garantía; ficha/publicación.
5. Trabajar por flujos de extremo a extremo, incluyendo estados normal, vacío, carga, error, permisos de solo lectura y confirmación. Dar especial atención a la revisión humana de IA, aprobaciones dobles y movimientos irreversibles.
6. Usar datos de ejemplo coherentes con el ER y mostrar identificadores, fechas y custodios con etiquetas inequívocas. Evitar exponer tokens de aprobación/edición crudos al usuario: los documentos los almacenan como campos de integración, pero no solicitan mostrarlos.
7. Mantener diferencia explícita entre interfaz planificada y conexión realmente disponible a Google, correo o IA. El prototipo debe reflejar la limitación de integraciones del alcance.
8. Validar layouts de escritorio y tablet/móvil (mínimo 768 px) y los umbrales de respuesta indicados; mostrar feedback si una acción demora y estados legibles sin depender solo del color.
9. Trazar cada pantalla y control a códigos RF/CU. Revisar prioridad MoSCoW durante la secuencia de diseño, sin excluir del análisis los requisitos Should/Could.

## Fuentes de análisis

- Informe de avance `docs/Prototipado/00-Contexto/principal.pdf`.
- Requerimientos y criterios `docs/Prototipado/01-Requerimientos/TABLAS FASE 1.xlsx` (hojas de hallazgos, insumos, RF general, criterios M1–M5 y RNF).
- Casos de uso, procesos, arquitectura y modelos ER `docs/Prototipado/02-Modelado/Modelo de Vistas de Arquitectura 4+1.xlsx`.
- Referencias visuales revisadas sin editar: `docs/Prototipado/03-Arquitectura/*.png` (casos de uso, actividades por módulo, ER, vista general, despliegue físico/desarrollo).
