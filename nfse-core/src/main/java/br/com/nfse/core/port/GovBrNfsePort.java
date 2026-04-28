package br.com.nfse.core.port;

import br.com.nfse.core.dto.MunicipioDto;

import java.util.List;
import java.util.Map;

public interface GovBrNfsePort {

    NfseEmissaoResult emitir(Map<String, Object> payload, byte[] certContent, String certPassword, String ambiente);

    NfseCancelamentoResult cancelar(String nfseNumber, String cnpjPrestador, String motivo, byte[] certContent, String certPassword, String ambiente);

    byte[] downloadPdf(String pdfUrl, byte[] certContent, String certPassword);

    List<MunicipioDto> listMunicipios(String ambiente);

    record NfseEmissaoResult(
            String nfseNumber,
            String verificationCode,
            String xmlSigned,
            String pdfUrl,
            String govbrResponse
    ) {}

    record NfseCancelamentoResult(
            String cancellationXmlSigned,
            String govbrResponse
    ) {}
}
