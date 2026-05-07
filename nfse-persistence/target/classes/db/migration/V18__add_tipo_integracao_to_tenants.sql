ALTER TABLE tenants
    ADD COLUMN tipo_integracao    VARCHAR(30)  NOT NULL DEFAULT 'PORTAL_NACIONAL',
    ADD COLUMN inscricao_municipal VARCHAR(20),
    ADD COLUMN webiss_url_homologacao VARCHAR(255),
    ADD COLUMN webiss_url_producao    VARCHAR(255);
