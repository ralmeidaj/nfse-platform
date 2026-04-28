package br.com.nfse.core.exception;

public class ResourceNotFoundException extends NfseException {

    public ResourceNotFoundException(String resource, String id) {
        super("RESOURCE_NOT_FOUND", resource + " não encontrado: " + id);
    }
}
