package br.com.nfse.govbr.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record GovBrNfseResponse(
        String numero,
        String codigoVerificacao,
        String urlDanfse,
        String status,
        String mensagem
) {}
