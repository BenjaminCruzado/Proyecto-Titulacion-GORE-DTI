-- A synchronization token fences stale in-memory jobs and serializes folder analysis.
ALTER TABLE expediente_licitacion
    ADD COLUMN id_sincronizacion_actual UUID,
    ADD COLUMN sincronizacion_completa BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN sincronizacion_incompleta BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN id_analisis_bloqueado UUID;

ALTER TABLE expediente_documento
    ADD COLUMN estado_sincronizacion VARCHAR(32) NOT NULL DEFAULT 'PENDIENTE_ACTUALIZACION'
        CHECK (estado_sincronizacion IN ('PRESENTE','PENDIENTE_ACTUALIZACION','NO_PRESENTE')),
    ADD COLUMN id_sincronizacion_actual UUID,
    ADD COLUMN tamano_drive_actual BIGINT,
    ADD COLUMN modified_time_drive_actual TIMESTAMPTZ,
    ADD COLUMN drive_parent_folder_actual VARCHAR(256),
    ADD COLUMN tamano_drive_extraido BIGINT,
    ADD COLUMN modified_time_drive_extraido TIMESTAMPTZ,
    ADD COLUMN id_version_activa BIGINT REFERENCES expediente_documento_extraccion_version(id_version);

CREATE UNIQUE INDEX uq_expediente_version_documento_pair
    ON expediente_documento_extraccion_version(id_version,id_documento);
ALTER TABLE expediente_documento
    DROP CONSTRAINT expediente_documento_id_version_activa_fkey,
    ADD CONSTRAINT fk_expediente_documento_version_activa
        FOREIGN KEY (id_version_activa,id_documento)
        REFERENCES expediente_documento_extraccion_version(id_version,id_documento);

UPDATE expediente_documento d
SET estado_sincronizacion=CASE WHEN d.eliminado THEN 'NO_PRESENTE' ELSE 'PENDIENTE_ACTUALIZACION' END,
    id_version_activa=v.id_version
FROM expediente_documento_extraccion_version v
WHERE d.id_documento=v.id_documento AND d.sha256_contenido=v.sha256_contenido
  AND d.eliminado=FALSE;

-- Historical proposals do not carry source text hashes; force their documents through one current analysis.
UPDATE expediente_documento d SET sha256_analizado=NULL
WHERE EXISTS (
    SELECT 1 FROM expediente_propuesta p
    JOIN expediente_analisis a USING(id_analisis)
    WHERE a.id_expediente=d.id_expediente
      AND p.datos->>'sourceFileId'=d.drive_file_id
      AND p.datos->>'sourceTextHash' IS NULL
);

ALTER TABLE expediente_documento_extraccion_version
    DROP CONSTRAINT uq_expediente_documento_extraccion_version,
    ADD COLUMN id_sincronizacion UUID;
CREATE UNIQUE INDEX uq_expediente_extraccion_por_sync
    ON expediente_documento_extraccion_version(id_documento,id_sincronizacion)
    WHERE id_sincronizacion IS NOT NULL;

ALTER TABLE expediente_documento_intento
    ADD COLUMN id_sincronizacion UUID,
    ADD COLUMN drive_parent_folder_actual VARCHAR(256);

CREATE INDEX ix_expediente_documento_sync_actual
    ON expediente_documento(id_expediente,id_sincronizacion_actual,estado_sincronizacion,eliminado);
