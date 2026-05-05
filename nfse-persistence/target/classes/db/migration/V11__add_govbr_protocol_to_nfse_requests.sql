ALTER TABLE nfse_requests
    ADD COLUMN govbr_protocol   VARCHAR(100),
    ADD COLUMN govbr_xml_signed TEXT;
