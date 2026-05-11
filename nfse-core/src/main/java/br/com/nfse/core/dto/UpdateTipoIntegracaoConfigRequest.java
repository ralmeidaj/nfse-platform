package br.com.nfse.core.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateTipoIntegracaoConfigRequest(
        @NotBlank @Size(max = 100) String label,
        @Size(max = 500) String descricao,
        @NotBlank @Size(max = 20) String cor,
        boolean ativo
) {}
