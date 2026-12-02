ALTER TABLE expediente_analisis_documento
    ADD COLUMN motivo_exclusion VARCHAR(64),
    ADD COLUMN detalle_exclusion VARCHAR(500);

ALTER TABLE expediente_analisis_documento
    ADD CONSTRAINT ck_expediente_analisis_documento_motivo_exclusion
    CHECK (motivo_exclusion IS NULL OR motivo_exclusion IN (
        'TEXTO_TRUNCADO',
        'ERROR_EXTRACCION',
        'EXTRACCION_NO_VIGENTE_O_VACIA',
        'TEXTO_SIN_CONTENIDO_UTIL',
        'DOCUMENTO_NO_VIGENTE',
        'EXTRACCION_NO_VIGENTE'
    ));
