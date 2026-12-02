ALTER TABLE licitacion ADD COLUMN id_expediente_origen BIGINT NULL REFERENCES expediente_licitacion(id_expediente);
ALTER TABLE contrato ADD COLUMN id_expediente_origen BIGINT NULL REFERENCES expediente_licitacion(id_expediente);
ALTER TABLE contrato ADD COLUMN url_expediente_digital VARCHAR(500) NULL;
CREATE INDEX ix_licitacion_expediente_origen ON licitacion(id_expediente_origen);
CREATE INDEX ix_contrato_expediente_origen ON contrato(id_expediente_origen);
