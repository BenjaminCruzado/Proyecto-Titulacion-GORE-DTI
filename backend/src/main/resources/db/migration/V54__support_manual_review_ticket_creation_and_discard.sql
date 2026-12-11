-- Manual review can create an explicitly confirmed ticket and use DESCARTADO
-- as the current message state while retaining historical IGNORADO values.
ALTER TABLE public.ticket_mensaje
    DROP CONSTRAINT ticket_mensaje_estado_check,
    ADD CONSTRAINT ticket_mensaje_estado_check CHECK
        (estado IN ('PENDIENTE','PROCESANDO','PROCESADO','IGNORADO','DESCARTADO','FALLIDO','REVISION_MANUAL'));

ALTER TABLE public.ticket_mensaje_revision_evento
    DROP CONSTRAINT ticket_mensaje_revision_evento_tipo_decision_check,
    ADD CONSTRAINT ticket_mensaje_revision_evento_tipo_decision_check CHECK
        (tipo_decision IN ('IGNORADO_AUTOMATICO','REVISION_AUTOMATICA','ERROR_PROCESAMIENTO','REINTENTAR',
            'ASOCIAR_TICKET','CREAR_TICKET','IGNORAR','DESCARTAR','OMITIR_LEGACY','RESULTADO_PROCESAMIENTO'));

ALTER TYPE public.ticket_evento ADD VALUE IF NOT EXISTS 'Creacion_Manual';
