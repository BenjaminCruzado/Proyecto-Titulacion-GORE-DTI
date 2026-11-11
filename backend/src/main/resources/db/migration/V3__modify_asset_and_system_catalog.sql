ALTER TABLE public.interfaz_red
    ALTER COLUMN direccion_mac DROP NOT NULL;

ALTER TABLE public.sistema_institucional
    DROP CONSTRAINT sistema_institucional_nombre_sistema_key;

ALTER TABLE public.activo_inventario
    ADD COLUMN identificador_visual VARCHAR(100) NULL;
