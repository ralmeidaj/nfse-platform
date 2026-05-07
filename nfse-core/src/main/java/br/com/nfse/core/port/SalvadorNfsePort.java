package br.com.nfse.core.port;

import java.util.Map;
import java.util.Optional;

public interface SalvadorNfsePort {

    /**
     * Envia lote de RPS para Salvador. Retorna o protocolo para consulta posterior.
     */
    String emitirLote(Map<String, Object> payload, long rpsNumero,
                      byte[] certContent, String certPassword, String wsBaseUrl);

    /**
     * Consulta o status do lote e, se pronto, retorna a NFS-e emitida.
     * Retorna Optional.empty() se ainda estiver processando.
     */
    Optional<SalvadorEmissaoResult> consultarNfse(String protocolo, long rpsNumero,
                                                   String cnpjPrestador, String inscricaoMunicipal,
                                                   byte[] certContent, String certPassword, String wsBaseUrl);

    record SalvadorEmissaoResult(
            String nfseNumber,
            String codigoVerificacao,
            String rawResponse
    ) {}
}
