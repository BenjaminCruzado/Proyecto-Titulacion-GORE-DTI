-- Datos completamente ficticios para pruebas locales del prototipo.
-- Los correos .invalid no son direcciones reales. No usar en producción.
BEGIN;

-- El backend usa id_unidad_org = 10 para identificar la unidad DTI.
INSERT INTO public.unidad_organizacional
    (id_unidad_org, id_unidad_org_padre, nombre_unidad_org, tipo_nivel, sigla)
VALUES
    (10, NULL, 'Departamento DTI (pruebas locales)', 'Departamento', 'DTI')
ON CONFLICT (id_unidad_org) DO NOTHING;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM public.unidad_organizacional
        WHERE id_unidad_org = 10
          AND tipo_nivel = 'Departamento'::public.unidad_tipo_nivel
          AND (lower(nombre_unidad_org) LIKE '%dti%'
               OR lower(nombre_unidad_org) LIKE '%tecnolog%')
    ) THEN
        RAISE EXCEPTION 'La unidad con ID 10 no parece ser el DTI. Revisa la base de datos antes de cargar estos datos.';
    END IF;
END
$$;

SELECT setval(
    pg_get_serial_sequence('public.unidad_organizacional', 'id_unidad_org'),
    GREATEST(COALESCE(MAX(id_unidad_org), 1), 1),
    true
)
FROM public.unidad_organizacional;

INSERT INTO public.funcionario
    (id_unidad_org, id_jefe_directo, password_hash, rut, primer_nombre,
     primer_apellido, correo_institucional, cargo, rol_sistema,
     vinculo_institucional, estado_operativo, fecha_ingreso)
VALUES
    (10, NULL, NULL, '11111111-1', 'Javier', 'Ejemplo',
     'jefe.demo@gore-dti.example.invalid', 'Jefe de Departamento (prueba)',
     'JefeDTI', 'CONTRATA', 'Activo', DATE '2026-01-01')
ON CONFLICT (correo_institucional) DO UPDATE SET
    id_unidad_org = EXCLUDED.id_unidad_org,
    id_jefe_directo = NULL,
    rut = EXCLUDED.rut,
    primer_nombre = EXCLUDED.primer_nombre,
    primer_apellido = EXCLUDED.primer_apellido,
    cargo = EXCLUDED.cargo,
    rol_sistema = EXCLUDED.rol_sistema,
    vinculo_institucional = EXCLUDED.vinculo_institucional,
    estado_operativo = EXCLUDED.estado_operativo,
    fecha_ingreso = EXCLUDED.fecha_ingreso,
    fecha_actualizacion = NOW();

INSERT INTO public.funcionario
    (id_unidad_org, id_jefe_directo, password_hash, rut, primer_nombre,
     primer_apellido, correo_institucional, cargo, rol_sistema,
     vinculo_institucional, estado_operativo, fecha_ingreso)
SELECT 10, jefe.id_funcionario, NULL, '22222222-2', 'Patricia', 'Muestra',
       'personal.demo@gore-dti.example.invalid', 'Analista de soporte (prueba)',
       'PersonalDTI', 'CONTRATA', 'Activo', DATE '2026-01-01'
FROM public.funcionario jefe
WHERE jefe.correo_institucional = 'jefe.demo@gore-dti.example.invalid'
ON CONFLICT (correo_institucional) DO UPDATE SET
    id_unidad_org = EXCLUDED.id_unidad_org,
    id_jefe_directo = EXCLUDED.id_jefe_directo,
    rut = EXCLUDED.rut,
    primer_nombre = EXCLUDED.primer_nombre,
    primer_apellido = EXCLUDED.primer_apellido,
    cargo = EXCLUDED.cargo,
    rol_sistema = EXCLUDED.rol_sistema,
    vinculo_institucional = EXCLUDED.vinculo_institucional,
    estado_operativo = EXCLUDED.estado_operativo,
    fecha_ingreso = EXCLUDED.fecha_ingreso,
    fecha_actualizacion = NOW();

INSERT INTO public.funcionario
    (id_unidad_org, id_jefe_directo, password_hash, rut, primer_nombre,
     primer_apellido, correo_institucional, cargo, rol_sistema,
     vinculo_institucional, estado_operativo, fecha_ingreso)
SELECT 10, jefe.id_funcionario, NULL, '33333333-3', 'Alex', 'Prueba',
       'practicante.demo@gore-dti.example.invalid', 'Practicante de TI (prueba)',
       'Practicante', 'PRACTICANTE', 'Activo', DATE '2026-01-01'
FROM public.funcionario jefe
WHERE jefe.correo_institucional = 'jefe.demo@gore-dti.example.invalid'
ON CONFLICT (correo_institucional) DO UPDATE SET
    id_unidad_org = EXCLUDED.id_unidad_org,
    id_jefe_directo = EXCLUDED.id_jefe_directo,
    rut = EXCLUDED.rut,
    primer_nombre = EXCLUDED.primer_nombre,
    primer_apellido = EXCLUDED.primer_apellido,
    cargo = EXCLUDED.cargo,
    rol_sistema = EXCLUDED.rol_sistema,
    vinculo_institucional = EXCLUDED.vinculo_institucional,
    estado_operativo = EXCLUDED.estado_operativo,
    fecha_ingreso = EXCLUDED.fecha_ingreso,
    fecha_actualizacion = NOW();

COMMIT;

-- Revisa los registros ficticios creados.
SELECT id_funcionario, id_unidad_org, rut, primer_nombre, primer_apellido,
       correo_institucional, cargo, rol_sistema, estado_operativo
FROM public.funcionario
WHERE correo_institucional IN (
    'jefe.demo@gore-dti.example.invalid',
    'personal.demo@gore-dti.example.invalid',
    'practicante.demo@gore-dti.example.invalid'
)
ORDER BY id_funcionario;
