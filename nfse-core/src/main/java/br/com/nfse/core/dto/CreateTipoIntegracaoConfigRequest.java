package br.com.nfse.core.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateTipoIntegracaoConfigRequest(
        @NotBlank @Pattern(regexp = "[A-Z0-9_]{2,30}", message = "Código deve ter 2-30 caracteres maiúsculos, números ou underscore") String codigo,
        @NotBlank @Size(max = 100) String label,
        @Size(max = 500) String descricao,
        @NotBlank @Size(max = 20) String cor,
        boolean ativo
) {}
