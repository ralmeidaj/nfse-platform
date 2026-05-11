package br.com.nfse.core.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateMunicipioConfigRequest(
        @NotBlank @Pattern(regexp = "\\d{7}", message = "Código IBGE deve ter 7 dígitos") String codigoIbge,
        @NotBlank @Size(max = 255) String nome,
        @NotBlank String tipoIntegracao,
        @Size(max = 500) String urlHomologacao,
        @Size(max = 500) String urlProducao,
        boolean ativo
) {}
