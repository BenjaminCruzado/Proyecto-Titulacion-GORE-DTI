# RF-SOP-02 — Gestión de tickets

## Reglas aplicadas

- Estados canónicos: `Nuevo`, `En Progreso`, `Resuelto` y `Descartado`.
- `Nuevo` es inicial. Asignar por primera vez requiere prioridad, técnico elegible y comentario; la confirmación inicia `En Progreso`.
- Resolver requiere solución. Reabrir requiere comentario y vuelve a `En Progreso`.
- Descartar desde `Nuevo` y recuperar desde `Descartado` requieren comentario.
- Categoría, prioridad y reasignación se auditan; categoría y reasignación no cambian el estado.
- `JefeDTI` se conserva como rol autenticado y puede operar Soporte; también recibe la autoridad compatible `ROLE_PersonalDTI` para no perder accesos existentes. Los técnicos se consultan exclusivamente entre funcionarios DTI activos con rol `PersonalDTI` o `JefeDTI`.
- Prioridad operativa usa el enum ya existente `sla_prioridad`. `id_sla` queda asociado cuando hay una configuración SLA para esa prioridad; si no la hay, no se inventan horas SLA y el valor operativo se conserva en `prioridad_operativa`.

## Notificaciones

El modo `NORMAL`/`INTERNO` puede cambiarse durante la gestión. El cambio queda en bitácora con modo anterior/nuevo, actor y fecha; no cambia estado ni dispara correos. El modo vigente decide destinatarios de acontecimientos futuros y las reasignaciones lo conservan.

En modo normal, asignación, reasignación, resolución y reapertura notifican al solicitante en `TO`, al técnico actual y a Soporte en `CC`. En modo interno, notifican al técnico actual en `TO` y a Soporte en `CC`, excluyendo al solicitante. La resolución incluye la solución. Categorías, prioridades y comentarios internos no generan correo.

Cuando el ticket está en modo normal se pueden seleccionar acontecimientos de asignación, reasignación y resolución que ocurrieron en modo interno y aún no se han enviado. El backend crea un resumen cronológico desde la bitácora y conserva solamente detalles explícitamente públicos; no incorpora comentarios internos. Las soluciones de resoluciones nuevas se guardan como detalle público separado. En datos históricos, solo se recupera de forma segura la solución de la última resolución por ticket; una resolución sin detalle público queda visible pero no seleccionable.

Cada acontecimiento se asocia de manera permanente a una única notificación histórica mediante `ticket_notificacion_historica_evento`, cuya clave primaria es el ID de bitácora. El outbox guarda el estado y el Message-ID estable. Un envío `PENDIENTE`, `PROCESANDO` o `FALLIDA` no se ofrece para crear otro correo. Los errores conservan el evento como no informado y permiten reintentar la misma fila fallida; al estar `ENVIADA`, deja de figurar como pendiente. Los vínculos no dependen del modo vigente y los eventos nuevos en modo interno aparecen después de volver a NORMAL.

Los cambios de ticket y sus bitácoras/outbox se guardan en una transacción. El dispatcher procesa la outbox cada 15 segundos por defecto, con lease PostgreSQL `SKIP LOCKED`, Message-ID estable, consulta previa de `Sent` antes de reintentar y backoff exponencial (hasta una hora). El estado y el error controlado son visibles por ticket. No se registran cuerpos ni credenciales en logs.

Para activar el despacho en un entorno autorizado, configura `SUPPORT_GMAIL_NOTIFICATIONS_ENABLED=true`. El valor predeterminado es `false`; `SUPPORT_GMAIL_NOTIFICATIONS_DELAY_MS` cambia el intervalo. La cuenta debe tener ya concedidos `gmail.readonly` y `gmail.send`. Las pruebas automatizadas interceptan/mockean Gmail; no envían correos reales.

## Canales Gmail independientes — V50

V50 agrega `ticket_canal_comunicacion`, con un canal canónico por ticket y tipo. NORMAL conserva exclusivamente el hilo Gmail original; INTERNO crea un solo hilo privado la primera vez que se necesita. Cambiar NORMAL/INTERNO no cambia estos identificadores ni migra notificaciones ya encoladas entre canales. El mensaje inicial INTERNO contiene un resumen operativo y, si está disponible, un extracto de hasta 1.500 caracteres del primer correo entrante. No se copia íntegro el correo original ni se incorporan comentarios internos de plataforma.

Cada fila nueva del Outbox queda asociada al canal al generarse. El dispatcher conserva el orden por canal; el bootstrap INTERNO debe quedar enviado y asociado antes de liberar las notificaciones posteriores. Gmail devuelve el Message ID y thread ID, ambos se guardan, y las respuestas usan la referencia RFC del hilo recuperado. Antes de enviar se busca el Message-ID estable en Enviados. Un resultado ambiguo queda como `RESULTADO_INCIERTO` y no se reenvía automáticamente. PersonalDTI/JefeDTI pueden conciliar una fila fallida o incierta desde el detalle: el backend vuelve a buscarla; solo la confirmación expresa de ausencia permite reintentar el mismo registro. Esto reduce duplicados, pero no garantiza entrega exactamente una vez si Gmail no devuelve datos concluyentes.

La ingesta resuelve primero el thread ID contra los canales conocidos; mensajes de hilo conocido permanecen en ese ticket y esa conversación. El endpoint combinado anterior `/api/support/tickets/{id}/messages` se reemplaza por consultas separadas:

- `GET /api/support/tickets/{id}/channels`
- `GET /api/support/tickets/{id}/channels/NORMAL/messages?page=0&size=50`
- `GET /api/support/tickets/{id}/channels/INTERNO/messages?page=0&size=50`
- `POST /api/support/tickets/{id}/notifications/{notificationId}/reconcile` — `{ "confirmNotFound": true }`; conserva PersonalDTI/JefeDTI y CSRF.

La coordinación de PostgreSQL también incluye despacho y conciliación Gmail en el lock compartido que usa el reinicio: el reinicio no borra sus filas mientras un envío pueda terminar. V50 conserva ticket, mensajes, bitácoras, vínculos V49 y Outbox existentes. Solo asocia hilos originales inequívocos; tickets sin hilo o con `id_hilo_correo` duplicado reciben un canal NORMAL FALLIDO que requiere revisión. Los Outbox antiguos quedan sin clasificar para no inventar su canal ni alterar destinatario, contenido o thread ID. El reinicio local de Mesa de Soporte elimina además los canales y el Outbox dentro de la transacción existente, sin tocar las credenciales OAuth ni los datos de Gmail.

## API

- `GET /api/support/tickets/management/categories`
- `GET /api/support/tickets/management/priorities`
- `GET /api/support/tickets/management/technicians`
- `PATCH /api/support/tickets/{id}/category` — `{ "categoryId": 1, "comment": "..." }`; `categoryId: null` limpia la categoría.
- `PATCH /api/support/tickets/{id}/priority` — `{ "priority": "Alta", "comment": "..." }`
- `PATCH /api/support/tickets/{id}/assignment` — `{ "technicianId": 1, "comment": "...", "communicationMode": "NORMAL" }`
- `PATCH /api/support/tickets/{id}/communication-mode` — `{ "mode": "INTERNO" }` o `{ "mode": "NORMAL" }`
- `PATCH /api/support/tickets/{id}/state` — `{ "state": "Resuelto", "solution": "...", "comment": "..." }`
- `POST /api/support/tickets/{id}/comments` — `{ "comment": "..." }`
- `GET /api/support/tickets/{id}/audit`
- `GET /api/support/tickets/{id}/notifications`
- `GET /api/support/tickets/{id}/historical-events` — acontecimientos internos todavía no enviados, con estado del outbox si ya existe.
- `POST /api/support/tickets/{id}/historical-notifications` — `{ "eventIds": [1, 2] }`; confirma y encola un resumen. Los IDs se vuelven a validar en backend.
- `POST /api/support/tickets/{id}/historical-notifications/{notificationId}/retry` — reintenta solo una fila histórica `FALLIDA`, conservando su Message-ID y sus vínculos.

Las operaciones mutables conservan CSRF y autorización backend para `PersonalDTI`/`JefeDTI`. El actor se obtiene de la sesión.

## Migración y pruebas locales

V48 agrega el modo de comunicación, la prioridad operativa, el outbox y los índices de consulta, hace backfill de prioridad desde SLA cuando ya existía y agrega categorías sin duplicar nombres ni reemplazar identificadores. V49 agrega la bitácora del modo, snapshots públicos seguros y la asociación única acontecimiento/outbox. Las pruebas de integración migran una base PostgreSQL efímera con Testcontainers; no se ejecuta esta migración sobre la base habitual ni una base compartida.

El detalle de prioridad se debe comprobar en la base local luego de aplicar Flyway. Las pruebas PostgreSQL de Testcontainers validan la estructura V49, la permanencia de los vínculos entre cambios de modo, la concurrencia e idempotencia del outbox; si Docker no está disponible, esos casos quedan omitidos y no se deben considerar validados. La suite no envía correos reales.
