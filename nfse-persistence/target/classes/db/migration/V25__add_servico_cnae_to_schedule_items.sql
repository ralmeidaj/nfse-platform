ALTER TABLE nfse_schedule_items
    ADD COLUMN IF NOT EXISTS servico_cnae VARCHAR(10);
