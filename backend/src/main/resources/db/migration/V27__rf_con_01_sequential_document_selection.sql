ALTER TABLE expediente_analisis_contexto
    ADD COLUMN etapa_actual VARCHAR(32) NOT NULL DEFAULT 'ANALISIS_SECUENCIAL',
    ADD COLUMN documento_drive_actual VARCHAR(256),
    ADD COLUMN consolidacion_ia_completada BOOLEAN NOT NULL DEFAULT FALSE,
    ADD CONSTRAINT ck_expediente_analisis_contexto_etapa CHECK (etapa_actual IN
        ('SELECCION_INICIAL','ANALISIS_SECUENCIAL','CONSOLIDACION','COMPLETADO','ERROR'));

CREATE TABLE expediente_analisis_seleccion_documento (
    id_analisis UUID NOT NULL REFERENCES expediente_analisis(id_analisis) ON DELETE CASCADE,
    id_documento BIGINT NOT NULL REFERENCES expediente_documento(id_documento) ON DELETE CASCADE,
    drive_file_id VARCHAR(256) NOT NULL,
    nombre_documento VARCHAR(500) NOT NULL,
    sha256_extraccion VARCHAR(64) NOT NULL,
    clasificacion VARCHAR(32) NOT NULL CHECK (clasificacion IN ('SELECCIONADO','POSPUESTO','RELEVANCIA_DESCONOCIDA')),
    motivo VARCHAR(1000) NOT NULL,
    secuencia INTEGER,
    estado_analisis VARCHAR(24) NOT NULL DEFAULT 'PENDIENTE' CHECK (estado_analisis IN ('NO_SELECCIONADO','PENDIENTE','EN_PROCESO','COMPLETADO','ERROR')),
    error_usuario VARCHAR(500),
    fecha_clasificacion TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    fecha_inicio_analisis TIMESTAMPTZ,
    fecha_fin_analisis TIMESTAMPTZ,
    PRIMARY KEY(id_analisis,drive_file_id),
    UNIQUE(id_analisis,id_documento),
    CHECK ((clasificacion='SELECCIONADO' AND estado_analisis<>'NO_SELECCIONADO') OR
           (clasificacion<>'SELECCIONADO' AND estado_analisis='NO_SELECCIONADO'))
);

CREATE INDEX ix_expediente_analisis_seleccion_orden
    ON expediente_analisis_seleccion_documento(id_analisis,clasificacion,secuencia);
