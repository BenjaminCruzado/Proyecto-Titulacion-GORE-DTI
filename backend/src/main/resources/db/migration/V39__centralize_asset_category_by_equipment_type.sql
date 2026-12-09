ALTER TABLE public.tipo_equipo
    ADD COLUMN categoria_equipo public.activo_categoria_equipo;

UPDATE public.tipo_equipo
SET categoria_equipo = CASE
    WHEN LOWER(BTRIM(nombre_tipo)) IN ('notebook', 'all in one') THEN 'Principal'::public.activo_categoria_equipo
    ELSE 'Accesorio'::public.activo_categoria_equipo
END;

ALTER TABLE public.tipo_equipo
    ALTER COLUMN categoria_equipo SET NOT NULL;

DO $$
DECLARE
    activos_sin_serie BIGINT;
BEGIN
    SELECT COUNT(*) INTO activos_sin_serie
    FROM public.activo_inventario ai
    JOIN public.tipo_equipo te ON te.id_tipo_equipo = ai.id_tipo_equipo
    WHERE te.categoria_equipo = 'Principal'::public.activo_categoria_equipo
      AND ai.numero_serie IS NULL;

    IF activos_sin_serie > 0 THEN
        RAISE EXCEPTION 'No se puede centralizar la categoría: % activos Notebook/All in One no tienen número de serie y la base exige serie para Principal.', activos_sin_serie;
    END IF;
END $$;

UPDATE public.activo_inventario ai
SET categoria_equipo = te.categoria_equipo
FROM public.tipo_equipo te
WHERE te.id_tipo_equipo = ai.id_tipo_equipo
  AND ai.categoria_equipo IS DISTINCT FROM te.categoria_equipo;

CREATE OR REPLACE FUNCTION public.sincronizar_categoria_activo_desde_tipo()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    SELECT te.categoria_equipo
    INTO NEW.categoria_equipo
    FROM public.tipo_equipo te
    WHERE te.id_tipo_equipo = NEW.id_tipo_equipo
    FOR SHARE;

    IF NEW.categoria_equipo IS NULL THEN
        RAISE EXCEPTION 'El tipo de equipo debe tener una categoría configurada.';
    END IF;

    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_activo_categoria_desde_tipo
BEFORE INSERT OR UPDATE ON public.activo_inventario
FOR EACH ROW
EXECUTE FUNCTION public.sincronizar_categoria_activo_desde_tipo();

CREATE OR REPLACE FUNCTION public.propagar_categoria_tipo_a_activos()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    IF OLD.categoria_equipo IS DISTINCT FROM NEW.categoria_equipo THEN
        UPDATE public.activo_inventario
        SET categoria_equipo = NEW.categoria_equipo
        WHERE id_tipo_equipo = NEW.id_tipo_equipo
          AND categoria_equipo IS DISTINCT FROM NEW.categoria_equipo;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_tipo_categoria_a_activos
AFTER UPDATE OF categoria_equipo ON public.tipo_equipo
FOR EACH ROW
WHEN (OLD.categoria_equipo IS DISTINCT FROM NEW.categoria_equipo)
EXECUTE FUNCTION public.propagar_categoria_tipo_a_activos();
