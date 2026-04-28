package br.com.nfse.core.exception;

public class NfseException extends RuntimeException {

    private final String errorCode;

    public NfseException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public NfseException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
