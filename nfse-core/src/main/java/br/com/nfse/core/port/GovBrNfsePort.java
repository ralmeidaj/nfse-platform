package br.com.nfse.core.port;

import br.com.nfse.core.dto.MunicipioDto;

import java.util.List;
import java.util.Map;

public interface GovBrNfsePort {

    NfseEmissaoResult emitir(Map<String, Object> payload, byte[] certContent, String certPassword, String ambiente);

    java.util.Optional<NfseEmissaoResult> consultarLote(String protocolo, byte[] certContent, String certPassword, String ambiente);

    NfseCancelamentoResult cancelar(String nfseNumber, String cnpjPrestador, String motivo, byte[] certContent, String certPassword, String ambiente);

    byte[] downloadPdf(String pdfUrl, byte[] certContent, String certPassword);

    List<MunicipioDto> listMunicipios(String ambiente, byte[] certContent, String certPassword);

    record NfseEmissaoResult(
            String nfseNumber,
            String verificationCode,
            String xmlSigned,
            String pdfUrl,
            String govbrResponse,
            boolean isAsync,
            String protocolNumber
    ) {
        public static NfseEmissaoResult sync(String nfseNumber, String verificationCode,
                                             String xmlSigned, String pdfUrl, String govbrResponse) {
            return new NfseEmissaoResult(nfseNumber, verificationCode, xmlSigned, pdfUrl, govbrResponse, false, null);
        }

        public static NfseEmissaoResult async(String xmlSigned, String govbrResponse, String protocolNumber) {
            return new NfseEmissaoResult(null, null, xmlSigned, null, govbrResponse, true, protocolNumber);
        }
    }

    record NfseCancelamentoResult(
            String cancellationXmlSigned,
            String govbrResponse
    ) {}
}
