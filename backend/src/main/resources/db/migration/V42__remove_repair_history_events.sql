-- Borra los registros históricos de reparación y elimina el tipo del enum
-- para impedir que se vuelvan a guardar como eventos del historial.
DELETE FROM public.historial_activo
WHERE tipo_movimiento::text = 'Mantencion';

-- Ejecuta las restricciones diferibles generadas por el borrado antes de
-- modificar el tipo de la columna en la misma transacción.
SET CONSTRAINTS ALL IMMEDIATE;

-- Esta restricción compara el enum con Correccion_Admin; se recrea luego
-- de volver a asignar el tipo enum a la columna.
ALTER TABLE public.historial_activo
    DROP CONSTRAINT ck_historial_correccion_tipo;

ALTER TABLE public.historial_activo
    ALTER COLUMN tipo_movimiento TYPE text
    USING tipo_movimiento::text;

DROP TYPE public.activo_tipo_movimiento;

CREATE TYPE public.activo_tipo_movimiento AS ENUM (
    'Ingreso_Bodega',
    'Traslado_Bodega',
    'Asignacion',
    'Devolucion',
    'Baja',
    'Correccion_Admin',
    'Registro_Inicial',
    'Salida_Stock',
    'Modificacion_Activo'
);

ALTER TABLE public.historial_activo
    ALTER COLUMN tipo_movimiento TYPE public.activo_tipo_movimiento
    USING tipo_movimiento::public.activo_tipo_movimiento;

ALTER TABLE public.historial_activo
    ADD CONSTRAINT ck_historial_correccion_tipo
    CHECK ((tipo_movimiento = 'Correccion_Admin') = (id_correccion IS NOT NULL));
