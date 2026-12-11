-- Re-run the existing paginated reconciliation once so the upgraded worker can
-- normalize labels on historic Gmail threads, including already-synchronized rows.
-- Use the same PostgreSQL maintenance barrier as support workers before resetting
-- a possibly in-progress cursor; the migration waits for any active support cycle.
SELECT pg_advisory_xact_lock(1398098000, 1380270932);

UPDATE public.ticket_gmail_label_reconciliation
SET fase='NO_INICIADA',
    cursor_ticket_id=0,
    tickets_revisados=0,
    mensajes_elegibles=0,
    mensajes_omitidos=0,
    errores=0,
    lease_owner=NULL,
    lease_until=NULL,
    ultimo_error=NULL,
    fecha_inicio=NULL,
    fecha_termino=NULL,
    fecha_actualizacion=NOW()
WHERE id=1 AND (fase<>'NO_INICIADA' OR cursor_ticket_id<>0);
