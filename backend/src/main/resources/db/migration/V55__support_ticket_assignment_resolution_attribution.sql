-- Preserve each explicit assignment event and snapshot its effective owner/time
-- on new resolution audit rows. Existing ambiguous reassignment dates are not inferred.
ALTER TABLE public.bitacora_ticket
    ADD COLUMN id_funcionario_responsable INTEGER NULL REFERENCES public.funcionario(id_funcionario),
    ADD COLUMN fecha_asignacion_responsable TIMESTAMPTZ NULL;

CREATE TABLE public.ticket_asignacion_historial (
    id_ticket INTEGER NOT NULL REFERENCES public.ticket_soporte(id_ticket) ON DELETE CASCADE,
    id_bitacora INTEGER NOT NULL,
    id_funcionario_tecnico INTEGER NOT NULL REFERENCES public.funcionario(id_funcionario),
    fecha_asignacion TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (id_ticket,id_bitacora),
    CONSTRAINT fk_ticket_asignacion_bitacora_mismo_ticket
        FOREIGN KEY (id_ticket,id_bitacora)
        REFERENCES public.bitacora_ticket(id_ticket,id_bitacora) ON DELETE CASCADE,
    CONSTRAINT uq_ticket_asignacion_bitacora UNIQUE (id_bitacora)
);

CREATE INDEX ix_ticket_asignacion_historial_ultima
    ON public.ticket_asignacion_historial(id_ticket,fecha_asignacion DESC,id_bitacora DESC);
CREATE INDEX ix_ticket_asignacion_historial_tecnico
    ON public.ticket_asignacion_historial(id_funcionario_tecnico,fecha_asignacion DESC);
CREATE INDEX ix_bitacora_ticket_responsable_resolucion
    ON public.bitacora_ticket(id_funcionario_responsable,fecha_registro DESC)
    WHERE tipo_evento='Resolucion'::public.ticket_evento;

-- A ticket's legacy assignment date is trustworthy only if it was never reassigned.
-- Require the corresponding assignment audit; do not manufacture history rows.
INSERT INTO public.ticket_asignacion_historial(id_ticket,id_bitacora,id_funcionario_tecnico,fecha_asignacion)
SELECT t.id_ticket,assignment.id_bitacora,t.id_funcionario_ti_asignado,t.fecha_asignacion
FROM public.ticket_soporte t
JOIN LATERAL (
    SELECT b.id_bitacora FROM public.bitacora_ticket b
    WHERE b.id_ticket=t.id_ticket AND b.tipo_evento='Asignacion_Tecnico'::public.ticket_evento
    ORDER BY b.fecha_registro,b.id_bitacora LIMIT 1
) assignment ON TRUE
WHERE t.id_funcionario_ti_asignado IS NOT NULL AND t.fecha_asignacion IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM public.bitacora_ticket b
      WHERE b.id_ticket=t.id_ticket AND b.tipo_evento='Reasignacion_Tecnico'::public.ticket_evento
  );

-- Snapshot a historical owner only when the audit proves an assignment before the
-- resolution and no later assignment makes the then-current owner ambiguous.
-- A resolution's assignment time is retained only when no reassignment had occurred.
UPDATE public.bitacora_ticket resolution
SET id_funcionario_responsable=t.id_funcionario_ti_asignado,
    fecha_asignacion_responsable=CASE
        WHEN NOT EXISTS (
            SELECT 1 FROM public.bitacora_ticket reassignment
            WHERE reassignment.id_ticket=t.id_ticket
              AND reassignment.tipo_evento='Reasignacion_Tecnico'::public.ticket_evento
              AND (reassignment.fecha_registro,reassignment.id_bitacora)
                  <= (resolution.fecha_registro,resolution.id_bitacora)
        ) AND t.fecha_asignacion<=resolution.fecha_registro
        THEN t.fecha_asignacion ELSE NULL END
FROM public.ticket_soporte t
WHERE resolution.id_ticket=t.id_ticket
  AND resolution.tipo_evento='Resolucion'::public.ticket_evento
  AND t.id_funcionario_ti_asignado IS NOT NULL
  AND EXISTS (
      SELECT 1 FROM public.bitacora_ticket assignment
      WHERE assignment.id_ticket=t.id_ticket
        AND assignment.tipo_evento IN ('Asignacion_Tecnico'::public.ticket_evento,
                                       'Reasignacion_Tecnico'::public.ticket_evento)
        AND (assignment.fecha_registro,assignment.id_bitacora)
            <= (resolution.fecha_registro,resolution.id_bitacora)
  )
  AND NOT EXISTS (
      SELECT 1 FROM public.bitacora_ticket later_assignment
      WHERE later_assignment.id_ticket=t.id_ticket
        AND later_assignment.tipo_evento IN ('Asignacion_Tecnico'::public.ticket_evento,
                                             'Reasignacion_Tecnico'::public.ticket_evento)
        AND (later_assignment.fecha_registro,later_assignment.id_bitacora)
            > (resolution.fecha_registro,resolution.id_bitacora)
  );
