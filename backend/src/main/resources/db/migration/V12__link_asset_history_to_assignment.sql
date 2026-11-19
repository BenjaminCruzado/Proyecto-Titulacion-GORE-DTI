ALTER TABLE public.historial_activo
    ADD COLUMN id_asignacion INT NULL;

ALTER TABLE public.historial_activo
    ADD CONSTRAINT fk_historial_activo_asignacion
    FOREIGN KEY (id_asignacion)
    REFERENCES public.asignacion_activo (id_asignacion);

CREATE INDEX ix_historial_activo_asignacion
    ON public.historial_activo (id_asignacion, tipo_movimiento, fecha_movimiento);
