ALTER TABLE public.solicitud_ficha
    ADD COLUMN datos_json_preparacion JSONB NULL;

COMMENT ON COLUMN public.solicitud_ficha.datos_json_preparacion IS
    'Estado temporal de preparación DTI; separado del JSON original recibido desde Janis.';
