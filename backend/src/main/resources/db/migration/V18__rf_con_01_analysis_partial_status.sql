ALTER TABLE expediente_analisis DROP CONSTRAINT expediente_analisis_estado_check;
ALTER TABLE expediente_analisis ADD CONSTRAINT expediente_analisis_estado_check
    CHECK (estado IN ('EN_PROCESO','COMPLETADO','COMPLETADO_CON_ERRORES','SIN_CAMBIOS','ERROR'));
ALTER TABLE expediente_analisis ADD COLUMN documentos_con_error INT NOT NULL DEFAULT 0;
