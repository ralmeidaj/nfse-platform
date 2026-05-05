package br.com.nfse.govbr.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record GovBrLoteStatusResponse(
        String protocolo,
        String situacao,
        GovBrNfseResponse nfse,
        String mensagem
) {}
