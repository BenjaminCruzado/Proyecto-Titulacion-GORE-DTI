-- Preserve every existing ficha/category pair before removing the legacy column.
CREATE TABLE public.ficha_induccion_categoria (
    id_ficha INT NOT NULL,
    id_categoria_induccion INT NOT NULL,
    CONSTRAINT ficha_induccion_categoria_pkey
        PRIMARY KEY (id_ficha, id_categoria_induccion),
    CONSTRAINT ficha_induccion_categoria_ficha_fkey
        FOREIGN KEY (id_ficha) REFERENCES public.ficha_induccion(id_ficha) ON DELETE CASCADE,
    CONSTRAINT ficha_induccion_categoria_categoria_fkey
        FOREIGN KEY (id_categoria_induccion) REFERENCES public.categoria_induccion(id_categoria_induccion)
);

CREATE INDEX idx_ficha_induccion_categoria_categoria
    ON public.ficha_induccion_categoria (id_categoria_induccion, id_ficha);

INSERT INTO public.ficha_induccion_categoria (id_ficha, id_categoria_induccion)
SELECT id_ficha, id_categoria_induccion
FROM public.ficha_induccion
WHERE id_categoria_induccion IS NOT NULL;

DO $$
DECLARE
    old_relationships BIGINT;
    migrated_relationships BIGINT;
BEGIN
    SELECT count(*) INTO old_relationships
    FROM public.ficha_induccion
    WHERE id_categoria_induccion IS NOT NULL;

    SELECT count(*) INTO migrated_relationships
    FROM public.ficha_induccion_categoria;

    IF old_relationships <> migrated_relationships THEN
        RAISE EXCEPTION 'V59 category migration count mismatch: legacy %, migrated %',
            old_relationships, migrated_relationships;
    END IF;

    IF EXISTS (
        SELECT 1
        FROM public.ficha_induccion f
        LEFT JOIN public.ficha_induccion_categoria fc
          ON fc.id_ficha = f.id_ficha
         AND fc.id_categoria_induccion = f.id_categoria_induccion
        WHERE f.id_categoria_induccion IS NOT NULL
          AND fc.id_ficha IS NULL
    ) THEN
        RAISE EXCEPTION 'V59 category migration integrity check failed: a legacy relationship was not copied';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM public.ficha_induccion_categoria fc
        LEFT JOIN public.ficha_induccion f ON f.id_ficha = fc.id_ficha
        LEFT JOIN public.categoria_induccion c ON c.id_categoria_induccion = fc.id_categoria_induccion
        WHERE f.id_ficha IS NULL OR c.id_categoria_induccion IS NULL
    ) THEN
        RAISE EXCEPTION 'V59 category migration integrity check failed: orphan relationship found';
    END IF;
END $$;

-- Keep the raw unique constraint while installing the normalized uniqueness rule.
-- If existing names collide after normalization, this migration aborts and rolls back.
CREATE UNIQUE INDEX uq_categoria_induccion_nombre_normalizado
    ON public.categoria_induccion (
        lower(normalize(regexp_replace(btrim(nombre_categoria), '[[:space:]]+', ' ', 'g'), NFC))
    );

ALTER TABLE public.categoria_induccion
    ADD CONSTRAINT ck_categoria_induccion_nombre_no_vacio
    CHECK (length(btrim(nombre_categoria)) > 0);

ALTER TABLE public.categoria_induccion
    DROP CONSTRAINT categoria_induccion_nombre_categoria_key;

ALTER TABLE public.ficha_induccion
    DROP COLUMN id_categoria_induccion;
