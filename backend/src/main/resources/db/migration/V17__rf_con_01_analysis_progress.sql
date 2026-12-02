ALTER TABLE expediente_analisis
    ADD COLUMN documentos_totales INT NOT NULL DEFAULT 0,
    ADD COLUMN documentos_completados INT NOT NULL DEFAULT 0,
    ADD COLUMN documento_actual VARCHAR(500) NULL,
    ADD COLUMN intentos SMALLINT NOT NULL DEFAULT 0 CHECK (intentos BETWEEN 0 AND 5);
