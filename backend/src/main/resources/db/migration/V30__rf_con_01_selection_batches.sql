ALTER TABLE expediente_analisis_error
    DROP CONSTRAINT IF EXISTS expediente_analisis_error_etapa_check;

ALTER TABLE expediente_analisis_error
    ADD CONSTRAINT expediente_analisis_error_etapa_check CHECK (etapa IN (
        'RECUPERACION_DOCUMENTOS','VALIDACION_DOCUMENTO','LECTURA_EXTRACCION',
        'CONSTRUCCION_CONTEXTO','PLANIFICACION_FRAGMENTOS','PREPARACION_SOLICITUD','CONFIGURACION_PROVEEDOR',
        'REGISTRO_INTERACCION','SOLICITUD_PROVEEDOR','SELECCION_INICIAL','VALIDACION_RESPUESTA',
        'CONSOLIDACION','PERSISTENCIA','CHECKPOINT','FINALIZACION'
    ));

ALTER TABLE expediente_analisis_catalogo_documento
    ADD COLUMN codigo_error_seleccion VARCHAR(80),
    ADD COLUMN detalle_error_seleccion VARCHAR(500);

CREATE TABLE expediente_analisis_seleccion_lote (
    id_lote UUID PRIMARY KEY,
    id_analisis UUID NOT NULL REFERENCES expediente_analisis(id_analisis) ON DELETE CASCADE,
    id_lote_padre UUID REFERENCES expediente_analisis_seleccion_lote(id_lote) ON DELETE SET NULL,
    numero_lote INTEGER NOT NULL CHECK (numero_lote > 0),
    documentos_drive_ids JSONB NOT NULL CHECK (jsonb_typeof(documentos_drive_ids) = 'array'),
    estado VARCHAR(20) NOT NULL CHECK (estado IN ('PENDIENTE','EN_PROCESO','COMPLETADO','ERROR','DIVIDIDO')),
    intentos INTEGER NOT NULL DEFAULT 0 CHECK (intentos >= 0),
    resultado_validado JSONB,
    codigo_error VARCHAR(80),
    detalle_error VARCHAR(500),
    fecha_inicio TIMESTAMPTZ,
    fecha_fin TIMESTAMPTZ,
    creado_en TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    actualizado_en TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (id_analisis, numero_lote),
    CHECK (estado <> 'COMPLETADO' OR resultado_validado IS NOT NULL),
    CHECK (estado <> 'DIVIDIDO' OR resultado_validado IS NULL)
);

CREATE INDEX ix_expediente_analisis_lote_pendiente
    ON expediente_analisis_seleccion_lote(id_analisis, estado, numero_lote);

CREATE INDEX ix_expediente_analisis_lote_padre
    ON expediente_analisis_seleccion_lote(id_lote_padre) WHERE id_lote_padre IS NOT NULL;
