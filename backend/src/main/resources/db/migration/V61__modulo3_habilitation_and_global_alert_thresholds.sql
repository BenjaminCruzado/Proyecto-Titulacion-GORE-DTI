ALTER TABLE public.licitacion
    ADD COLUMN habilitada BOOLEAN NOT NULL DEFAULT TRUE;

ALTER TABLE public.contrato
    ADD COLUMN habilitada BOOLEAN NOT NULL DEFAULT TRUE;

ALTER TABLE public.boleta_garantia
    ADD COLUMN habilitada BOOLEAN NOT NULL DEFAULT TRUE;

ALTER TABLE public.configuracion_alerta_modulo3
    ADD COLUMN dias_anticipacion_contrato INTEGER NOT NULL DEFAULT 60
        CHECK (dias_anticipacion_contrato BETWEEN 0 AND 3650),
    ADD COLUMN dias_anticipacion_garantia INTEGER NOT NULL DEFAULT 30
        CHECK (dias_anticipacion_garantia BETWEEN 0 AND 3650);

CREATE INDEX ix_licitacion_habilitada ON public.licitacion(habilitada);
CREATE INDEX ix_contrato_habilitada ON public.contrato(habilitada);
CREATE INDEX ix_boleta_garantia_habilitada ON public.boleta_garantia(habilitada);

-- Legacy tenders without a closing date remain preserved but are inactivated until completed.
UPDATE public.licitacion SET habilitada=FALSE WHERE fecha_cierre IS NULL;
ALTER TABLE public.licitacion ADD CONSTRAINT ck_licitacion_habilitada_cierre
    CHECK (NOT habilitada OR fecha_cierre IS NOT NULL);

UPDATE public.alerta_modulo3
SET estado='RESUELTA', resuelta_en=COALESCE(resuelta_en,NOW()),
    nota_resolucion=COALESCE(nota_resolucion,'El recordatorio de renovación se integró a la alerta de vencimiento.')
WHERE tipo_evento='CONTRATO_RENOVACION' AND estado='ACTIVA';
