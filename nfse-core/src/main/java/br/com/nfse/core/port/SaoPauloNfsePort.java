package br.com.nfse.core.port;

import java.util.Map;
import java.util.Optional;

public interface SaoPauloNfsePort {

    /**
     * Envia lote de RPS ao WebService assíncrono de São Paulo.
     * Retorna o protocolo para polling posterior.
     */
    String emitirLote(Map<String, Object> payload, long rpsNumero,
                      byte[] certContent, String certPassword, String wsBaseUrl);

    /**
     * Consulta status do lote e, se pronto, retorna a NFS-e emitida.
     * Retorna Optional.empty() enquanto o lote ainda está em processamento.
     */
    Optional<SaoPauloEmissaoResult> consultarNfse(String protocolo, long rpsNumero,
                                                   String cnpjPrestador, String inscricaoMunicipal,
                                                   byte[] certContent, String certPassword, String wsBaseUrl);

    record SaoPauloEmissaoResult(
            String nfseNumber,
            String codigoVerificacao,
            String rawResponse
    ) {}
}
