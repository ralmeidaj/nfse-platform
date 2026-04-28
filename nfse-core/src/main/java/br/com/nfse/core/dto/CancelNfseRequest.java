package br.com.nfse.core.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CancelNfseRequest(
        @NotBlank @Size(max = 255)
        String motivo
) {}
