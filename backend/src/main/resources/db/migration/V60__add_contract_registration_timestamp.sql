-- Preserve unknown registration dates for existing contracts.
ALTER TABLE contrato ADD COLUMN fecha_registro TIMESTAMPTZ NULL;

-- New contracts receive the database registration time.
ALTER TABLE contrato ALTER COLUMN fecha_registro SET DEFAULT NOW();
