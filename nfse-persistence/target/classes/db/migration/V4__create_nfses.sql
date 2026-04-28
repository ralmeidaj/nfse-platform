CREATE TABLE nfses (
    id                  UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id           UUID        NOT NULL REFERENCES tenants(id),
    request_id          UUID        NOT NULL UNIQUE REFERENCES nfse_requests(id),
    nfse_number         VARCHAR(50),
    verification_code   VARCHAR(100),
    xml_signed          TEXT,
    pdf_url             TEXT,
    ambiente            VARCHAR(20) NOT NULL DEFAULT 'HOMOLOGACAO',
    issued_at           TIMESTAMPTZ
);

CREATE INDEX idx_nfses_tenant_id ON nfses (tenant_id);
CREATE INDEX idx_nfses_nfse_number ON nfses (tenant_id, nfse_number);
CREATE INDEX idx_nfses_issued_at ON nfses (tenant_id, issued_at DESC);
