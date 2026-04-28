package br.com.nfse.core.exception;

public class PdfUnavailableException extends NfseException {

    public PdfUnavailableException() {
        super("PDF_UNAVAILABLE", "PDF ainda não disponível no gov.br. Tente novamente em instantes.");
    }
}
