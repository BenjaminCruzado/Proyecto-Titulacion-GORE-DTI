CREATE TABLE public.google_drive_credencial (
    id_funcionario INTEGER PRIMARY KEY REFERENCES public.funcionario(id_funcionario) ON DELETE CASCADE,
    correo_google VARCHAR(320) NOT NULL,
    refresh_token_cifrado BYTEA NOT NULL,
    scopes TEXT NOT NULL,
    estado VARCHAR(20) NOT NULL DEFAULT 'CONECTADO' CHECK (estado IN ('CONECTADO', 'REQUIERE_RECONEXION')),
    version_clave VARCHAR(40) NOT NULL DEFAULT 'v1',
    fecha_conexion TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fecha_actualizacion TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
