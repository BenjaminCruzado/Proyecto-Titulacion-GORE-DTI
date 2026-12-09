-- La baja definitiva puede registrarse sin número de resolución ni observación adicional.
-- El motivo formal permanece requerido por el endpoint y se guarda en el historial.
ALTER TABLE public.activo_inventario
    ALTER COLUMN numero_resolucion_baja DROP NOT NULL;

ALTER TABLE public.historial_activo
    ALTER COLUMN observacion DROP NOT NULL;
