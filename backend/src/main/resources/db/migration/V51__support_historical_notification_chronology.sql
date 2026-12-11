ALTER TABLE public.ticket_notificacion_outbox
    DROP CONSTRAINT ticket_notificacion_outbox_estado_check,
    ADD CONSTRAINT ticket_notificacion_outbox_estado_check
        CHECK (estado IN ('PENDIENTE','PROCESANDO','ENVIADA','FALLIDA','RESULTADO_INCIERTO','ESPERA_DECISION')),
    ADD COLUMN decision_historica_resuelta_por INTEGER NULL
        REFERENCES public.funcionario(id_funcionario),
    ADD COLUMN decision_historica_resuelta_en TIMESTAMPTZ NULL,
    ADD COLUMN decision_historica_incluye BOOLEAN NULL,
    ADD CONSTRAINT ck_ticket_outbox_decision_historica_completa CHECK (
        (decision_historica_resuelta_por IS NULL AND decision_historica_resuelta_en IS NULL AND decision_historica_incluye IS NULL)
        OR
        (decision_historica_resuelta_por IS NOT NULL AND decision_historica_resuelta_en IS NOT NULL AND decision_historica_incluye IS NOT NULL)
    ),
    ADD CONSTRAINT ck_ticket_outbox_decision_pendiente_sin_resolver CHECK (
        estado <> 'ESPERA_DECISION' OR decision_historica_resuelta_en IS NULL
    );

ALTER TABLE public.ticket_notificacion_historica_evento
    ADD COLUMN estado_evento VARCHAR(12) NOT NULL DEFAULT 'VINCULADO',
    ADD CONSTRAINT ck_ticket_evento_historico_estado
        CHECK (estado_evento IN ('VINCULADO','RESERVADO','SUPERADO'));

-- A send can make older, previously unlinked events permanently out of order.
-- Those rows are superseded by the dispatcher, which has no human actor.
ALTER TABLE public.ticket_notificacion_historica_evento
    ALTER COLUMN id_funcionario_informa DROP NOT NULL;

CREATE INDEX ix_ticket_historica_decision_pendiente
    ON public.ticket_notificacion_historica_evento(id_ticket, id_notificacion, estado_evento);

CREATE INDEX ix_ticket_historica_cronologia
    ON public.bitacora_ticket(id_ticket, fecha_registro, id_bitacora)
    WHERE modo_comunicacion = 'INTERNO'
      AND tipo_evento IN ('Asignacion_Tecnico','Reasignacion_Tecnico','Resolucion');
