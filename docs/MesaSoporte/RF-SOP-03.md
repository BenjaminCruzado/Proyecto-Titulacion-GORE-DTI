# RF-SOP-03 — Búsqueda, filtros e historial

## Asociación del solicitante

Al crear un ticket desde Gmail, `SupportTicketProcessor` toma `originalSender` si el parser lo proporcionó y usa el remitente exterior como respaldo. Solo los correos cuyo valor normalizado coincide con el dominio exacto `@gorearaucania.cl` se consultan en `funcionario.correo_institucional`. La comparación elimina espacios exteriores y no distingue mayúsculas. La relación se asigna solo si existe una fila coincidente; ninguna coincidencia o más de una deja `id_funcionario_solicitante` en `NULL`. El correo del mensaje se conserva en `email_remitente`. Los mensajes siguientes de la conversación no alteran la relación del ticket.

No se ejecuta backfill ni se modifican las asociaciones históricas. El endpoint protegido `GET /api/support/tickets/requester-association/summary` devuelve cantidades de tickets institucionales con coincidencia única, sin coincidencia, ambigua y ya asociados. Debe revisarse ese resumen antes de proponer una conciliación histórica; la implementación actual no cambia filas existentes.

## Búsqueda y filtros

`GET /api/support/tickets` recibe `q`, `estado`, `categoriaId`, `tecnicoId`, `prioridad`, `fechaDesde`, `fechaHasta`, `page` y `size`. La búsqueda se ejecuta en PostgreSQL sobre código, asunto, nombre completo y RUT del funcionario asociado, y correo original del solicitante. Todos los filtros se combinan en servidor. La consulta de resultados y `COUNT` comparten el mismo predicado y la paginación es server-side.

Las fechas son días locales inclusivos en `America/Santiago`, aplicados a `ticket_soporte.fecha_ingreso` como intervalo semiabierto desde el comienzo de `fechaDesde` hasta el comienzo del día posterior a `fechaHasta`. La pantalla reinicia la página al cambiar una búsqueda o filtro y permite limpiar todos los criterios. La columna Funcionario muestra nombre, RUT y correo institucional cuando existe relación; de lo contrario muestra solo el correo original.

## Historial del funcionario

La ficha de funcionario ofrece la pestaña “Historial de tickets” a PersonalDTI y JefeDTI. `GET /api/support/tickets/requester/{requesterId}?page=0&size=20` filtra exclusivamente por `id_funcionario_solicitante`, incluye todos los estados y devuelve metadatos paginados: código, asunto, estado, categoría, prioridad, creación y técnico responsable. No devuelve correo, mensajes, bitácora, comentarios, canales ni notificaciones. El endpoint usa la misma autorización de clase que el resto de consultas del controlador de Soporte. La navegación al detalle conserva las protecciones existentes de Mesa de Soporte.

## Persistencia y migración

Se reutiliza la relación nullable ya existente `ticket_soporte.id_funcionario_solicitante`; no se agregó una relación paralela ni se cambiaron datos. V52 agrega únicamente índices para el historial por solicitante y filtros frecuentes por creación, categoría, técnico y estado. Es aditiva y no realiza backfill.

## Validación

- Backend: `SupportTicketPostgresIntegrationTest` y `SupportTicketQueryServiceTest`, 32 pruebas correctas en total. Testcontainers ejecutó PostgreSQL 16 aislado; Flyway validó y aplicó las 52 migraciones en esa base efímera, incluida V52.
- Frontend: pruebas dirigidas de Soporte, ficha/historial de Funcionarios y servicio HTTP: 19 correctas; Angular omitió 22 casos no coincidentes con el filtro de pruebas.
- `npm run build`: correcto.

En una ejecución adicional de toda la especificación histórica `funcionario-detail-page.component.spec.ts`, 5 aserciones existentes de otras funciones de Funcionarios fallaron (grupos de accesos, etiqueta de ubicación y permisos de carpeta). Las pruebas de RF-SOP-03 de historial pasaron en la ejecución filtrada; no se cambió comportamiento de esas funciones.

Limitación: las asociaciones históricas candidatas solo se cuentan; no se corrigen automáticamente.
