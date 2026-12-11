ALTER TYPE public.ticket_evento
    ADD VALUE IF NOT EXISTS 'Cambio_Modo_Comunicacion';

ALTER TABLE public.bitacora_ticket
    ADD COLUMN modo_comunicacion VARCHAR(12) NULL,
    ADD COLUMN detalle_publico TEXT NULL,
    ADD COLUMN responsable_publico VARCHAR(300) NULL,
    ADD CONSTRAINT ck_bitacora_ticket_modo_comunicacion
        CHECK (modo_comunicacion IS NULL OR modo_comunicacion IN ('NORMAL','INTERNO'));

-- Before this migration the mode could only be selected on initial assignment and
-- reassignment preserved it, so the ticket's persisted mode is the historical snapshot.
UPDATE public.bitacora_ticket b
SET modo_comunicacion = t.modo_comunicacion
FROM public.ticket_soporte t
WHERE t.id_ticket = b.id_ticket;

-- Preserve a public, event-specific solution snapshot. Older resolution rows do not
-- retain each solution independently; only the latest one can be recovered safely.
WITH latest_resolution AS (
    SELECT DISTINCT ON (id_ticket) id_ticket, id_bitacora
    FROM public.bitacora_ticket
    WHERE tipo_evento = 'Resolucion'::public.ticket_evento
    ORDER BY id_ticket, fecha_registro DESC, id_bitacora DESC
)
UPDATE public.bitacora_ticket b
SET detalle_publico = t.solucion_aplicada
FROM latest_resolution lr
JOIN public.ticket_soporte t ON t.id_ticket = lr.id_ticket
WHERE b.id_bitacora = lr.id_bitacora
  AND t.solucion_aplicada IS NOT NULL;

ALTER TABLE public.bitacora_ticket
    ADD CONSTRAINT uq_bitacora_ticket_id UNIQUE (id_ticket, id_bitacora);
ALTER TABLE public.ticket_notificacion_outbox
    ADD CONSTRAINT uq_ticket_notificacion_id UNIQUE (id_ticket, id_notificacion);

CREATE TABLE public.ticket_notificacion_historica_evento (
    id_ticket INTEGER NOT NULL REFERENCES public.ticket_soporte(id_ticket) ON DELETE CASCADE,
    id_bitacora INTEGER PRIMARY KEY,
    id_notificacion BIGINT NOT NULL,
    id_funcionario_informa INTEGER NOT NULL
        REFERENCES public.funcionario(id_funcionario),
    fecha_vinculacion TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    id_funcionario_reintento INTEGER NULL REFERENCES public.funcionario(id_funcionario),
    fecha_reintento_manual TIMESTAMPTZ NULL,
    CONSTRAINT fk_historica_bitacora_mismo_ticket FOREIGN KEY (id_ticket, id_bitacora)
        REFERENCES public.bitacora_ticket(id_ticket, id_bitacora) ON DELETE CASCADE,
    CONSTRAINT fk_historica_outbox_mismo_ticket FOREIGN KEY (id_ticket, id_notificacion)
        REFERENCES public.ticket_notificacion_outbox(id_ticket, id_notificacion) ON DELETE CASCADE
);

CREATE INDEX ix_ticket_notificacion_historica_outbox
    ON public.ticket_notificacion_historica_evento(id_notificacion);

CREATE INDEX ix_bitacora_ticket_modo_evento
    ON public.bitacora_ticket(id_ticket, modo_comunicacion, tipo_evento, fecha_registro, id_bitacora);
