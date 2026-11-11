-- Garantiza una relacion padre-hijo minima de 1 para los historiales definidos.
-- Los registros iniciales los insertan los servicios en la misma transaccion.

-- Tipos de evento inicial solicitados.
ALTER TYPE public.activo_tipo_movimiento
    ADD VALUE IF NOT EXISTS 'Registro_Inicial';

ALTER TYPE public.ticket_evento
    ADD VALUE IF NOT EXISTS 'Registro_Inicial';

-- Distingue los hitos extraidos de documentos del registro administrativo
-- necesario para representar la creacion de una evaluacion.
CREATE TYPE public.hito_tipo AS ENUM ('Documental', 'Registro_Evaluacion');

ALTER TABLE public.hito_licitacion
    ADD COLUMN tipo_hito public.hito_tipo NOT NULL DEFAULT 'Documental';

-- No instalar las reglas si existen padres sin historial: esos registros
-- requieren resolucion con datos reales antes de activar la cardinalidad.
DO $migration$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM public.activo_inventario p
        WHERE NOT EXISTS (
            SELECT 1 FROM public.historial_activo c WHERE c.id_activo = p.id_activo
        )
    ) THEN
        RAISE EXCEPTION 'V2 abortada: hay activos sin historial_activo';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM public.licencia_suscripcion p
        WHERE NOT EXISTS (
            SELECT 1 FROM public.historial_licencia c WHERE c.id_licencia = p.id_licencia
        )
    ) THEN
        RAISE EXCEPTION 'V2 abortada: hay licencias sin historial_licencia';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM public.ticket_soporte p
        WHERE NOT EXISTS (
            SELECT 1 FROM public.bitacora_ticket c WHERE c.id_ticket = p.id_ticket
        )
    ) THEN
        RAISE EXCEPTION 'V2 abortada: hay tickets sin bitacora_ticket';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM public.historial_evaluacion_ia p
        WHERE NOT EXISTS (
            SELECT 1 FROM public.hito_licitacion c WHERE c.id_evaluacion_ia = p.id_evaluacion_ia
        )
    ) THEN
        RAISE EXCEPTION 'V2 abortada: hay evaluaciones IA sin hito_licitacion';
    END IF;
END;
$migration$;

-- Funcion comun para los constraint triggers diferibles.
-- Cada comprobacion bloquea la fila padre antes de contar hijos, serializando
-- las eliminaciones/cambios concurrentes de hijos del mismo padre.
CREATE FUNCTION public.assert_parent_has_required_child()
RETURNS trigger
LANGUAGE plpgsql
AS $function$
DECLARE
    v_parent_id BIGINT;
    v_locked_parent_id BIGINT;
    v_has_child BOOLEAN;
    v_parent_table TEXT := TG_ARGV[1];
    v_parent_pk TEXT := TG_ARGV[2];
    v_child_table TEXT := TG_ARGV[3];
    v_child_fk TEXT := TG_ARGV[4];
BEGIN
    IF TG_ARGV[0] = 'PARENT' THEN
        v_parent_id := (to_jsonb(NEW) ->> v_parent_pk)::BIGINT;
    ELSE
        v_parent_id := (to_jsonb(OLD) ->> v_child_fk)::BIGINT;
    END IF;

    EXECUTE format(
        'SELECT %I FROM public.%I WHERE %I = $1 FOR UPDATE',
        v_parent_pk, v_parent_table, v_parent_pk
    ) INTO v_locked_parent_id USING v_parent_id;

    -- Si el padre fue borrado en esta misma transaccion, la regla ya no aplica.
    IF v_locked_parent_id IS NULL THEN
        RETURN NULL;
    END IF;

    EXECUTE format(
        'SELECT EXISTS (SELECT 1 FROM public.%I WHERE %I = $1)',
        v_child_table, v_child_fk
    ) INTO v_has_child USING v_parent_id;

    IF NOT v_has_child THEN
        RAISE EXCEPTION USING
            ERRCODE = '23514',
            MESSAGE = format(
                'El registro %s con id %s debe tener al menos un registro en %s',
                v_parent_table, v_parent_id, v_child_table
            );
    END IF;

    RETURN NULL;
END;
$function$;

-- Activos -> historial_activo
CREATE CONSTRAINT TRIGGER ct_activo_requiere_historial_insert
AFTER INSERT ON public.activo_inventario
DEFERRABLE INITIALLY DEFERRED
FOR EACH ROW
EXECUTE FUNCTION public.assert_parent_has_required_child(
    'PARENT', 'activo_inventario', 'id_activo', 'historial_activo', 'id_activo'
);

CREATE CONSTRAINT TRIGGER ct_historial_activo_requiere_padre_delete
AFTER DELETE ON public.historial_activo
DEFERRABLE INITIALLY DEFERRED
FOR EACH ROW
EXECUTE FUNCTION public.assert_parent_has_required_child(
    'CHILD', 'activo_inventario', 'id_activo', 'historial_activo', 'id_activo'
);

CREATE CONSTRAINT TRIGGER ct_historial_activo_requiere_padre_update
AFTER UPDATE OF id_activo ON public.historial_activo
DEFERRABLE INITIALLY DEFERRED
FOR EACH ROW
EXECUTE FUNCTION public.assert_parent_has_required_child(
    'CHILD', 'activo_inventario', 'id_activo', 'historial_activo', 'id_activo'
);

-- Licencias -> historial_licencia
CREATE CONSTRAINT TRIGGER ct_licencia_requiere_historial_insert
AFTER INSERT ON public.licencia_suscripcion
DEFERRABLE INITIALLY DEFERRED
FOR EACH ROW
EXECUTE FUNCTION public.assert_parent_has_required_child(
    'PARENT', 'licencia_suscripcion', 'id_licencia', 'historial_licencia', 'id_licencia'
);

CREATE CONSTRAINT TRIGGER ct_historial_licencia_requiere_padre_delete
AFTER DELETE ON public.historial_licencia
DEFERRABLE INITIALLY DEFERRED
FOR EACH ROW
EXECUTE FUNCTION public.assert_parent_has_required_child(
    'CHILD', 'licencia_suscripcion', 'id_licencia', 'historial_licencia', 'id_licencia'
);

CREATE CONSTRAINT TRIGGER ct_historial_licencia_requiere_padre_update
AFTER UPDATE OF id_licencia ON public.historial_licencia
DEFERRABLE INITIALLY DEFERRED
FOR EACH ROW
EXECUTE FUNCTION public.assert_parent_has_required_child(
    'CHILD', 'licencia_suscripcion', 'id_licencia', 'historial_licencia', 'id_licencia'
);

-- Tickets -> bitacora_ticket
CREATE CONSTRAINT TRIGGER ct_ticket_requiere_bitacora_insert
AFTER INSERT ON public.ticket_soporte
DEFERRABLE INITIALLY DEFERRED
FOR EACH ROW
EXECUTE FUNCTION public.assert_parent_has_required_child(
    'PARENT', 'ticket_soporte', 'id_ticket', 'bitacora_ticket', 'id_ticket'
);

CREATE CONSTRAINT TRIGGER ct_bitacora_ticket_requiere_padre_delete
AFTER DELETE ON public.bitacora_ticket
DEFERRABLE INITIALLY DEFERRED
FOR EACH ROW
EXECUTE FUNCTION public.assert_parent_has_required_child(
    'CHILD', 'ticket_soporte', 'id_ticket', 'bitacora_ticket', 'id_ticket'
);

CREATE CONSTRAINT TRIGGER ct_bitacora_ticket_requiere_padre_update
AFTER UPDATE OF id_ticket ON public.bitacora_ticket
DEFERRABLE INITIALLY DEFERRED
FOR EACH ROW
EXECUTE FUNCTION public.assert_parent_has_required_child(
    'CHILD', 'ticket_soporte', 'id_ticket', 'bitacora_ticket', 'id_ticket'
);

-- Evaluaciones IA -> hito_licitacion
CREATE CONSTRAINT TRIGGER ct_evaluacion_requiere_hito_insert
AFTER INSERT ON public.historial_evaluacion_ia
DEFERRABLE INITIALLY DEFERRED
FOR EACH ROW
EXECUTE FUNCTION public.assert_parent_has_required_child(
    'PARENT', 'historial_evaluacion_ia', 'id_evaluacion_ia', 'hito_licitacion', 'id_evaluacion_ia'
);

CREATE CONSTRAINT TRIGGER ct_hito_licitacion_requiere_padre_delete
AFTER DELETE ON public.hito_licitacion
DEFERRABLE INITIALLY DEFERRED
FOR EACH ROW
EXECUTE FUNCTION public.assert_parent_has_required_child(
    'CHILD', 'historial_evaluacion_ia', 'id_evaluacion_ia', 'hito_licitacion', 'id_evaluacion_ia'
);

CREATE CONSTRAINT TRIGGER ct_hito_licitacion_requiere_padre_update
AFTER UPDATE OF id_evaluacion_ia ON public.hito_licitacion
DEFERRABLE INITIALLY DEFERRED
FOR EACH ROW
EXECUTE FUNCTION public.assert_parent_has_required_child(
    'CHILD', 'historial_evaluacion_ia', 'id_evaluacion_ia', 'hito_licitacion', 'id_evaluacion_ia'
);

-- TRUNCATE no ejecuta triggers por fila. Bloquea vaciar hijos si hay padres,
-- para que esa operacion no eluda las cardinalidades diferibles.
CREATE FUNCTION public.prevent_truncate_required_children()
RETURNS trigger
LANGUAGE plpgsql
AS $function$
DECLARE
    v_has_parent BOOLEAN;
BEGIN
    -- Evita que un INSERT concurrente de padre pase entre la comprobacion y
    -- el TRUNCATE de la tabla hija.
    EXECUTE format('LOCK TABLE public.%I IN SHARE ROW EXCLUSIVE MODE', TG_ARGV[0]);

    EXECUTE format('SELECT EXISTS (SELECT 1 FROM public.%I)', TG_ARGV[0])
        INTO v_has_parent;

    IF v_has_parent THEN
        RAISE EXCEPTION USING
            ERRCODE = '23514',
            MESSAGE = format(
                'No se puede truncar %s mientras existan registros en %s',
                TG_TABLE_NAME, TG_ARGV[0]
            );
    END IF;

    RETURN NULL;
END;
$function$;

CREATE TRIGGER trg_no_truncate_historial_activo
BEFORE TRUNCATE ON public.historial_activo
FOR EACH STATEMENT
EXECUTE FUNCTION public.prevent_truncate_required_children('activo_inventario');

CREATE TRIGGER trg_no_truncate_historial_licencia
BEFORE TRUNCATE ON public.historial_licencia
FOR EACH STATEMENT
EXECUTE FUNCTION public.prevent_truncate_required_children('licencia_suscripcion');

CREATE TRIGGER trg_no_truncate_bitacora_ticket
BEFORE TRUNCATE ON public.bitacora_ticket
FOR EACH STATEMENT
EXECUTE FUNCTION public.prevent_truncate_required_children('ticket_soporte');

CREATE TRIGGER trg_no_truncate_hito_licitacion
BEFORE TRUNCATE ON public.hito_licitacion
FOR EACH STATEMENT
EXECUTE FUNCTION public.prevent_truncate_required_children('historial_evaluacion_ia');
