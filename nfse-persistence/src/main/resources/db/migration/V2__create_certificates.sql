CREATE TABLE certificates (
    id                  UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id           UUID        NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    content_encrypted   BYTEA       NOT NULL,
    password_encrypted  TEXT        NOT NULL,
    valid_from          DATE        NOT NULL,
    valid_until         DATE        NOT NULL,
    active              BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_certificates_tenant_id ON certificates (tenant_id);
CREATE INDEX idx_certificates_active ON certificates (tenant_id, active);
