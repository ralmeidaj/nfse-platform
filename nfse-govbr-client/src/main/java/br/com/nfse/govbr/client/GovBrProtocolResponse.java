package br.com.nfse.govbr.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record GovBrProtocolResponse(
        String protocolo,
        String situacao,
        String mensagem
) {}
