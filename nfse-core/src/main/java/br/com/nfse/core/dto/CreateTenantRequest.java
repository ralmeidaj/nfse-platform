package br.com.nfse.core.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateTenantRequest(
        @NotBlank @Size(min = 2, max = 255)
        String name,

        @NotBlank @Pattern(regexp = "\\d{14}", message = "CNPJ deve conter 14 dígitos numéricos")
        String cnpj,

        @Size(max = 255)
        String nomeFantasia,

        @Size(max = 50)
        String plan,

        @NotBlank @Size(min = 3, max = 100)
        String username,

        @NotBlank @Size(min = 8, max = 100)
        String password,

        @Size(max = 255)
        String email,

        @Size(max = 9)
        String codigoMunicipio,

        @Pattern(regexp = "[123]", message = "opSimpNac deve ser 1 (Simples Nacional), 2 (Não optante) ou 3 (MEI)")
        String opSimpNac,

        String tipoIntegracao,

        @Size(max = 20)
        String inscricaoMunicipal,

        @Size(max = 255)
        String webissUrlHomologacao,

        @Size(max = 255)
        String webissUrlProducao
) {}
