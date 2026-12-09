UPDATE public.tipo_equipo
SET categoria_predeterminada = CASE
    WHEN LOWER(BTRIM(nombre_tipo)) IN ('notebook', 'all in one') THEN 'Principal'::public.activo_categoria_equipo
    ELSE 'Accesorio'::public.activo_categoria_equipo
END
WHERE categoria_predeterminada IS DISTINCT FROM CASE
    WHEN LOWER(BTRIM(nombre_tipo)) IN ('notebook', 'all in one') THEN 'Principal'::public.activo_categoria_equipo
    ELSE 'Accesorio'::public.activo_categoria_equipo
END;
