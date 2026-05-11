UPDATE municipio_config
SET url_homologacao = 'https://homologacao.webiss.com.br/ws/nfse.asmx',
    updated_at      = NOW()
WHERE codigo_ibge = '2800308';
