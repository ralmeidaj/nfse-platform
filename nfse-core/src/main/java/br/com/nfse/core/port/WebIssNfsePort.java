package br.com.nfse.core.port;

import java.util.Map;

public interface WebIssNfsePort {

    WebIssEmissaoResult emitir(Map<String, Object> payload, long rpsNumero, byte[] certContent, String certPassword, String wsUrl);

    WebIssCancelamentoResult cancelar(String nfseNumber, String cnpj, String inscricaoMunicipal,
                                      String codigoMunicipio, byte[] certContent, String certPassword, String wsUrl);

    record WebIssEmissaoResult(
            String nfseNumber,
            String codigoVerificacao,
            String xmlEnviado,
            String rawResponse
    ) {}

    record WebIssCancelamentoResult(
            String xmlEnviado,
            String rawResponse
    ) {}
}
