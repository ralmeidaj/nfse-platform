CREATE TABLE audit_logs (
    id              UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id       UUID        REFERENCES tenants(id),
    method          VARCHAR(10) NOT NULL,
    path            VARCHAR(500) NOT NULL,
    request_body    TEXT,
    response_status SMALLINT,
    duration_ms     INTEGER,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_audit_logs_tenant_id ON audit_logs (tenant_id, created_at DESC);
