ALTER TABLE tenants
    ADD COLUMN username     VARCHAR(100) UNIQUE,
    ADD COLUMN password_hash VARCHAR(60);
