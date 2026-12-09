ALTER TYPE public.licencia_tipo_evento ADD VALUE IF NOT EXISTS 'Inactivacion';

ALTER TABLE public.licencia_suscripcion
    ADD COLUMN activa BOOLEAN NOT NULL DEFAULT TRUE;
