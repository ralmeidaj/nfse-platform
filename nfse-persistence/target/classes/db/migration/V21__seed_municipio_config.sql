-- Salvador/BA — ABRASF Municipal (protocolo ABRASF v1)
-- O client appende os paths: /rps/ENVIOLOTERPS/..., /rps/CONSULTASITUACAOLOTERPS/..., etc.
INSERT INTO municipio_config (id, codigo_ibge, nome, tipo_integracao, url_homologacao, url_producao, ativo)
VALUES (
    gen_random_uuid(),
    '2927408',
    'Salvador',
    'ABRASF_MUNICIPAL',
    'https://notahml.salvador.ba.gov.br',
    'https://nfse.salvador.ba.gov.br',
    true
);

-- Aracaju/SE — WebISS (protocolo ABRASF v2.02)
-- O client usa a URL diretamente como endpoint SOAP completo.
INSERT INTO municipio_config (id, codigo_ibge, nome, tipo_integracao, url_homologacao, url_producao, ativo)
VALUES (
    gen_random_uuid(),
    '2800308',
    'Aracaju',
    'WEBISS',
    'https://homologacao.nfse.aracaju.se.gov.br/ws/nfse.asmx',
    'https://nfse.aracaju.se.gov.br/ws/nfse.asmx',
    true
);

-- São Paulo/SP — Nota Fiscal Paulistana (ABRASF v2.02 + endpoints próprios)
-- O client appende: /lotenfeasync.asmx (envio) e /lotenfe.asmx (consultas).
-- Homologação e produção usam o mesmo host.
INSERT INTO municipio_config (id, codigo_ibge, nome, tipo_integracao, url_homologacao, url_producao, ativo)
VALUES (
    gen_random_uuid(),
    '3550308',
    'São Paulo',
    'SAO_PAULO',
    'https://nfews.prefeitura.sp.gov.br',
    'https://nfews.prefeitura.sp.gov.br',
    true
);
