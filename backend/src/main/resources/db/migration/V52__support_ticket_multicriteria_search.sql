CREATE INDEX ix_ticket_solicitante_fecha
    ON public.ticket_soporte(id_funcionario_solicitante, fecha_ingreso DESC, id_ticket DESC)
    WHERE id_funcionario_solicitante IS NOT NULL;

CREATE INDEX ix_ticket_fecha_ingreso
    ON public.ticket_soporte(fecha_ingreso DESC, id_ticket DESC);

CREATE INDEX ix_ticket_categoria_fecha
    ON public.ticket_soporte(id_categoria, fecha_ingreso DESC, id_ticket DESC)
    WHERE id_categoria IS NOT NULL;

CREATE INDEX ix_ticket_tecnico_fecha
    ON public.ticket_soporte(id_funcionario_ti_asignado, fecha_ingreso DESC, id_ticket DESC)
    WHERE id_funcionario_ti_asignado IS NOT NULL;

CREATE INDEX ix_ticket_estado_fecha
    ON public.ticket_soporte(estado_ticket, fecha_ingreso DESC, id_ticket DESC);
