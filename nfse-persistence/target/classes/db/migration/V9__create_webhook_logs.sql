CREATE TABLE webhook_logs (
    id                UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id         UUID        NOT NULL REFERENCES tenants(id),
    nfse_request_id   UUID        NOT NULL REFERENCES nfse_requests(id),
    event             VARCHAR(50) NOT NULL,
    payload           TEXT        NOT NULL,
    status            VARCHAR(20) NOT NULL DEFAULT 'PENDING'
                          CHECK (status IN ('PENDING', 'DELIVERED', 'FAILED')),
    attempt_count     INT         NOT NULL DEFAULT 0,
    last_attempt_at   TIMESTAMPTZ,
    response_status   INT,
    error_message     TEXT,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_webhook_logs_tenant_id   ON webhook_logs (tenant_id);
CREATE INDEX idx_webhook_logs_status      ON webhook_logs (status);
CREATE INDEX idx_webhook_logs_request_id  ON webhook_logs (nfse_request_id);
