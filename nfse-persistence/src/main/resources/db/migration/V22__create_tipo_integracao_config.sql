CREATE TABLE tipo_integracao_config (
    id         UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    codigo     VARCHAR(30) NOT NULL UNIQUE,
    label      VARCHAR(100) NOT NULL,
    descricao  VARCHAR(500),
    cor        VARCHAR(20) NOT NULL DEFAULT 'gray',
    ativo      BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

INSERT INTO tipo_integracao_config (codigo, label, descricao, cor) VALUES
    ('PORTAL_NACIONAL',  'Portal Nacional (gov.br)',  'Integração com o Portal Nacional de NFS-e (gov.br)',          'blue'),
    ('WEBISS',           'WebISS',                    'Integração com sistemas WebISS (ex: Aracaju/SE)',             'teal'),
    ('ABRASF_MUNICIPAL', 'ABRASF Municipal',          'Integração com sistemas ABRASF municipais (ex: Salvador/BA)', 'violet'),
    ('SAO_PAULO',        'São Paulo/SP',              'Nota Fiscal Paulistana — ABRASF v2 (São Paulo/SP)',           'orange');
