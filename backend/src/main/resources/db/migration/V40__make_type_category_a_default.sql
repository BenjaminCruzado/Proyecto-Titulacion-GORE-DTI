DROP TRIGGER IF EXISTS trg_activo_categoria_desde_tipo ON public.activo_inventario;
DROP TRIGGER IF EXISTS trg_tipo_categoria_a_activos ON public.tipo_equipo;

DROP FUNCTION IF EXISTS public.sincronizar_categoria_activo_desde_tipo();
DROP FUNCTION IF EXISTS public.propagar_categoria_tipo_a_activos();

ALTER TABLE public.tipo_equipo
    RENAME COLUMN categoria_equipo TO categoria_predeterminada;
