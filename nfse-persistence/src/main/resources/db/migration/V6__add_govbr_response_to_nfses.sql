ALTER TABLE nfses
    ADD COLUMN govbr_emission_response      TEXT,
    ADD COLUMN cancelled_at                 TIMESTAMP WITH TIME ZONE,
    ADD COLUMN cancellation_motivo          TEXT,
    ADD COLUMN cancellation_xml_signed      TEXT,
    ADD COLUMN govbr_cancellation_response  TEXT;
