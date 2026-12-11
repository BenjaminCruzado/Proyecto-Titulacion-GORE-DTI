CREATE TABLE public.support_gmail_oauth_credential (
    id SMALLINT PRIMARY KEY CHECK (id = 1),
    mailbox_email VARCHAR(320) NOT NULL,
    refresh_token_encrypted BYTEA NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
