CREATE TABLE nfse_requests (
    id              UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id       UUID         NOT NULL REFERENCES tenants(id),
    external_ref    VARCHAR(100),
    status          VARCHAR(20)  NOT NULL DEFAULT 'PENDING'
                        CHECK (status IN ('PENDING', 'PROCESSING', 'ISSUED', 'ERROR', 'CANCELLED')),
    payload         JSONB        NOT NULL,
    error_detail    TEXT,
    attempt_count   SMALLINT     NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_nfse_requests_tenant_id ON nfse_requests (tenant_id);
CREATE INDEX idx_nfse_requests_status ON nfse_requests (status) WHERE status = 'PENDING';
CREATE INDEX idx_nfse_requests_external_ref ON nfse_requests (tenant_id, external_ref);
CREATE INDEX idx_nfse_requests_created_at ON nfse_requests (tenant_id, created_at DESC);
