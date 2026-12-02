CREATE TABLE expediente_analisis_catalogo_documento (
    id_analisis UUID NOT NULL REFERENCES expediente_analisis(id_analisis) ON DELETE CASCADE,
    drive_file_id VARCHAR(256) NOT NULL,
    id_documento BIGINT REFERENCES expediente_documento(id_documento) ON DELETE SET NULL,
    nombre_documento VARCHAR(500) NOT NULL,
    estado_extraccion VARCHAR(32),
    version_extraccion INTEGER,
    sha256_extraccion VARCHAR(64),
    enviado_a_groq BOOLEAN NOT NULL DEFAULT FALSE,
    estado_catalogo VARCHAR(24) NOT NULL,
    clasificacion VARCHAR(32),
    motivo_clasificacion VARCHAR(1000),
    motivo_exclusion VARCHAR(64),
    detalle_exclusion VARCHAR(500),
    fecha_catalogo TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (id_analisis, drive_file_id),
    CONSTRAINT ck_expediente_analisis_catalogo_estado CHECK (estado_catalogo IN ('CONSIDERADO','NO_ENVIADO','ENVIADO','CLASIFICADO','ERROR')),
    CONSTRAINT ck_expediente_analisis_catalogo_clasificacion CHECK (clasificacion IS NULL OR clasificacion IN ('SELECCIONADO','POSPUESTO','RELEVANCIA_DESCONOCIDA'))
);

CREATE INDEX ix_expediente_analisis_catalogo_estado
    ON expediente_analisis_catalogo_documento(id_analisis, estado_catalogo, clasificacion);
