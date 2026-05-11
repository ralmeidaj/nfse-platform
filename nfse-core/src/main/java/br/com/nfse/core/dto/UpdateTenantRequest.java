package br.com.nfse.core.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateTenantRequest(
        @NotBlank @Size(min = 2, max = 255)
        String name,

        @Size(max = 255)
        String nomeFantasia,

        @NotBlank @Size(max = 50)
        String plan,

        @NotBlank
        String status,

        @NotBlank @Size(min = 3, max = 100)
        String username,

        @Size(min = 8, max = 100)
        String newPassword,

        @Size(max = 255)
        String email,

        @Size(max = 9)
        String codigoMunicipio,

        @Pattern(regexp = "[123]", message = "opSimpNac deve ser 1, 2 ou 3")
        String opSimpNac,

        @Size(max = 20)
        String inscricaoMunicipal
) {}
