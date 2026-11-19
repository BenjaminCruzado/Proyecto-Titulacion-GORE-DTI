-- Replace global serial uniqueness with uniqueness within each brand.
-- Fail before changing the index if the existing data conflicts with the new rule.
DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM public.activo_inventario
        WHERE numero_serie IS NOT NULL
        GROUP BY marca, numero_serie
        HAVING COUNT(*) > 1
    ) THEN
        RAISE EXCEPTION 'Cannot create uq_activo_marca_numero_serie_no_nulo: duplicate brand and serial pairs exist';
    END IF;
END;
$$;

DROP INDEX IF EXISTS public.uq_activo_numero_serie_no_nulo;

CREATE UNIQUE INDEX uq_activo_marca_numero_serie_no_nulo
    ON public.activo_inventario (marca, numero_serie)
    WHERE numero_serie IS NOT NULL;
