CREATE TABLE nfse_schedules (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenants(id),
    nome VARCHAR(150) NOT NULL,
    dia_execucao SMALLINT NOT NULL CHECK (dia_execucao BETWEEN 1 AND 28),
    ativo BOOLEAN NOT NULL DEFAULT TRUE,
    max_tentativas SMALLINT NOT NULL DEFAULT 3,
    proximo_envio DATE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE nfse_schedule_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    schedule_id UUID NOT NULL REFERENCES nfse_schedules(id) ON DELETE CASCADE,
    prestador_cnpj VARCHAR(14) NOT NULL,
    prestador_razao_social VARCHAR(150) NOT NULL,
    prestador_nome_fantasia VARCHAR(150),
    prestador_codigo_municipio VARCHAR(9) NOT NULL,
    tomador_cnpj VARCHAR(14),
    tomador_cpf VARCHAR(11),
    tomador_razao_social VARCHAR(150) NOT NULL,
    tomador_email VARCHAR(255) NOT NULL,
    servico_codigo VARCHAR(9) NOT NULL,
    servico_discriminacao TEXT NOT NULL,
    servico_valor NUMERIC(15,2) NOT NULL,
    servico_aliquota NUMERIC(5,2) NOT NULL,
    servico_codigo_municipio_incidencia VARCHAR(9) NOT NULL,
    ativo BOOLEAN NOT NULL DEFAULT TRUE,
    status_ciclo VARCHAR(20) NOT NULL DEFAULT 'PENDENTE',
    tentativas_ciclo SMALLINT NOT NULL DEFAULT 0,
    nfse_request_id UUID REFERENCES nfse_requests(id),
    external_ref VARCHAR(100),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE nfse_schedule_execucoes (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    schedule_id UUID NOT NULL REFERENCES nfse_schedules(id),
    item_id UUID NOT NULL REFERENCES nfse_schedule_items(id),
    executado_em TIMESTAMPTZ NOT NULL DEFAULT now(),
    tentativa SMALLINT NOT NULL,
    status VARCHAR(20) NOT NULL,
    nfse_request_id UUID REFERENCES nfse_requests(id),
    erro_detalhe TEXT
);

CREATE INDEX idx_nfse_schedules_tenant ON nfse_schedules(tenant_id);
CREATE INDEX idx_nfse_schedule_items_schedule ON nfse_schedule_items(schedule_id);
CREATE INDEX idx_nfse_schedule_execucoes_item ON nfse_schedule_execucoes(item_id);
CREATE INDEX idx_nfse_schedule_execucoes_schedule ON nfse_schedule_execucoes(schedule_id);
