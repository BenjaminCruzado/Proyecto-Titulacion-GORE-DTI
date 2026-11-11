ALTER TABLE public.acceso_funcionario
    ADD CONSTRAINT uq_acceso_funcionario_sistema
    UNIQUE (id_funcionario, id_sistema);
