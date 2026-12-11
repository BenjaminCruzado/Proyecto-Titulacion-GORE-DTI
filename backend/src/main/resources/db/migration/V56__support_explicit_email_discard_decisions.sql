-- Legacy DESCARTAR events may also represent the old IGNORAR action. Keep them
-- unclassified rather than inventing a decision; new review actions are explicit.
ALTER TABLE public.ticket_mensaje_revision_evento
    ADD COLUMN descarte_explicito BOOLEAN NULL,
    ADD CONSTRAINT ck_ticket_mensaje_revision_evento_descarte_explicito CHECK
        (descarte_explicito IS NULL OR descarte_explicito=FALSE OR
         (tipo_decision='DESCARTAR' AND id_funcionario IS NOT NULL));

CREATE INDEX ix_ticket_revision_descarte_explicito_fecha
    ON public.ticket_mensaje_revision_evento(fecha_registro,id_mensaje)
    WHERE descarte_explicito IS TRUE;
