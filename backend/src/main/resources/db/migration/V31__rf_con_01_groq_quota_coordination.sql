ALTER TABLE expediente_analisis
    DROP CONSTRAINT IF EXISTS expediente_analisis_estado_check;
ALTER TABLE expediente_analisis
    ADD CONSTRAINT ck_expediente_analisis_estado CHECK (estado IN ('EN_PROCESO','PAUSADO_CUOTA','COMPLETADO','COMPLETADO_CON_ERRORES','SIN_CAMBIOS','ERROR'));

ALTER TABLE expediente_analisis_contexto
    DROP CONSTRAINT IF EXISTS expediente_analisis_contexto_estado_check;
ALTER TABLE expediente_analisis_contexto
    ADD CONSTRAINT ck_expediente_analisis_contexto_estado CHECK (estado IN ('EN_PROCESO','PAUSADO_CUOTA','VALIDADO','ERROR','RESULTADO_DESCONOCIDO'));

ALTER TABLE expediente_analisis_contexto
    DROP CONSTRAINT IF EXISTS ck_expediente_analisis_contexto_etapa;
ALTER TABLE expediente_analisis_contexto
    ADD CONSTRAINT ck_expediente_analisis_contexto_etapa CHECK (etapa_actual IN (
        'RECUPERACION_DOCUMENTOS','VALIDACION_DOCUMENTO','LECTURA_EXTRACCION',
        'CONSTRUCCION_CONTEXTO','PLANIFICACION_FRAGMENTOS','PREPARACION_SOLICITUD','CONFIGURACION_PROVEEDOR',
        'REGISTRO_INTERACCION','SOLICITUD_PROVEEDOR','SELECCION_INICIAL','VALIDACION_RESPUESTA',
        'CONSOLIDACION','PERSISTENCIA','CHECKPOINT','FINALIZACION',
        'ANALISIS_SECUENCIAL','COMPLETADO','ERROR','ESPERA_CUOTA'
    ));
ALTER TABLE expediente_analisis_contexto
    ADD COLUMN IF NOT EXISTS checkpoint_actualizado_en TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS grupo_actual JSONB NOT NULL DEFAULT '[]'::jsonb,
    ADD COLUMN IF NOT EXISTS cuota_espera_hasta TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS cuota_dimension VARCHAR(12),
    ADD COLUMN IF NOT EXISTS cuota_espera_desconocida BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE expediente_groq_cuota_reserva (
    id_reserva UUID PRIMARY KEY,
    id_analisis UUID REFERENCES expediente_analisis(id_analisis) ON DELETE SET NULL,
    modelo VARCHAR(120) NOT NULL,
    estado VARCHAR(16) NOT NULL CHECK (estado IN ('RESERVADA','CONSUMIDA','INCIERTA','RECHAZADA')),
    tokens_entrada_estimados INTEGER NOT NULL CHECK (tokens_entrada_estimados >= 0),
    tokens_salida_reservados INTEGER NOT NULL CHECK (tokens_salida_reservados >= 0),
    tokens_entrada_reales INTEGER CHECK (tokens_entrada_reales >= 0),
    tokens_salida_reales INTEGER CHECK (tokens_salida_reales >= 0),
    tipo_limite VARCHAR(12),
    limite_tokens INTEGER,
    uso_informado INTEGER,
    solicitud_informada INTEGER,
    reintentar_en TIMESTAMPTZ,
    creado_en TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    finalizado_en TIMESTAMPTZ,
    CHECK (tipo_limite IS NULL OR tipo_limite IN ('ITPM','OTPM','TPD','TPM','RPM','RATE_LIMIT'))
);

CREATE INDEX ix_expediente_groq_cuota_modelo_fecha
    ON expediente_groq_cuota_reserva(modelo, creado_en DESC);
CREATE INDEX ix_expediente_groq_cuota_reset
    ON expediente_groq_cuota_reserva(modelo, tipo_limite, reintentar_en)
    WHERE reintentar_en IS NOT NULL;
