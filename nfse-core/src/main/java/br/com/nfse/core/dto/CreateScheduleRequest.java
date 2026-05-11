package br.com.nfse.core.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.List;

public record CreateScheduleRequest(
        @NotBlank @Size(max = 150) String nome,
        @Min(1) @Max(28) int diaExecucao,
        @Min(1) @Max(10) int maxTentativas,
        @Valid List<CreateScheduleItemRequest> items
) {
    public record CreateScheduleItemRequest(
            @NotBlank @Pattern(regexp = "\\d{14}", message = "CNPJ do prestador deve ter 14 dígitos") String prestadorCnpj,
            @NotBlank @Size(max = 150) String prestadorRazaoSocial,
            @Size(max = 150) String prestadorNomeFantasia,
            @NotBlank @Size(max = 9) String prestadorCodigoMunicipio,
            @Pattern(regexp = "\\d{14}", message = "CNPJ deve ter 14 dígitos") String tomadorCnpj,
            @Pattern(regexp = "\\d{11}", message = "CPF deve ter 11 dígitos") String tomadorCpf,
            @NotBlank @Size(max = 150) String tomadorRazaoSocial,
            @NotBlank @Email @Size(max = 255) String tomadorEmail,
            @NotBlank @Size(max = 9) String servicoCodigo,
            @NotBlank @Size(max = 2000) String servicoDiscriminacao,
            @NotNull @DecimalMin("0.01") BigDecimal servicoValor,
            @NotNull @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal servicoAliquota,
            @NotBlank @Size(max = 9) String servicoCodigoMunicipioIncidencia,
            @Size(max = 10) String servicoCnae,
            @Size(max = 100) String externalRef
    ) {}
}
