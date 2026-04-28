ALTER TABLE tenants
    ADD COLUMN webhook_url    TEXT,
    ADD COLUMN webhook_secret VARCHAR(64);
