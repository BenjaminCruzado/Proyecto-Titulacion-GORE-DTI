ALTER TABLE public.ticket_mensaje
    ADD COLUMN fecha_envio_original TIMESTAMPTZ NULL;

COMMENT ON COLUMN public.ticket_mensaje.fecha_envio_original IS
    'Fecha original de envío obtenida del encabezado Date o de un bloque de reenvío reconocido; NULL cuando no es confiable o no está disponible.';
