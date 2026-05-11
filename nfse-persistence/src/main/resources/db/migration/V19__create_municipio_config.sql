CREATE TABLE municipio_config (
    id            UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    codigo_ibge   VARCHAR(9)   NOT NULL UNIQUE,
    nome          VARCHAR(255) NOT NULL,
    tipo_integracao VARCHAR(30) NOT NULL,
    url_homologacao VARCHAR(500),
    url_producao    VARCHAR(500),
    ativo           BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);
