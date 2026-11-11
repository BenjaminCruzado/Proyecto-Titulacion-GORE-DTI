ALTER TYPE public.unidad_tipo_nivel
    RENAME VALUE 'Gobernación' TO 'Gobernador Regional';

ALTER TYPE public.unidad_tipo_nivel
    RENAME VALUE 'Administración' TO 'Administradora Regional';

ALTER TYPE public.unidad_tipo_nivel
    ADD VALUE 'Gabinete y Comunicaciones';

ALTER TYPE public.unidad_tipo_nivel
    ADD VALUE 'Consejo Regional';

ALTER TYPE public.unidad_tipo_nivel
    ADD VALUE 'Secretaría Ejecutiva del Consejo Regional';